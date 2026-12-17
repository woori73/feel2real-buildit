import json
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import MagicMock, patch

BACKEND = Path(__file__).resolve().parents[1] / 'backend'
sys.path.insert(0, str(BACKEND))
os.environ['BUILDIT_WIKI_DB_PATH'] = str(Path(tempfile.gettempdir()) / 'buildit-wiki-router-bootstrap.db')
os.environ['BUILDIT_WIKI_WORKSPACE'] = tempfile.gettempdir()
import ai_router  # noqa: E402
import main  # noqa: E402
import prompt_logic as pl  # noqa: E402


class AiRouterTest(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory(ignore_cleanup_errors=True)
        main.DB_PATH = str(Path(self.temp_dir.name) / 'router.db')
        main.init_db()
        env = patch.dict(os.environ, {'OPENAI_API_KEY': '', 'SITEWIDE_LUNA_ENABLED': ''})
        env.start()
        self.addCleanup(env.stop)

    def tearDown(self):
        self.temp_dir.cleanup()


    def _openrouter_ok(self, content='응답', model=None):
        response = MagicMock()
        response.__enter__.return_value.read.return_value = json.dumps(
            {'model': model or ai_router.TEXT_FALLBACK_MODEL, 'choices': [{'message': {'content': content}}]}).encode()
        return response

    def _luna_ok(self, text='Luna 응답'):
        response = MagicMock()
        response.__enter__.return_value.read.return_value = json.dumps({'status': 'completed', 'output': [
            {'type': 'message', 'role': 'assistant', 'content': [{'type': 'output_text', 'text': text}]}]}).encode()
        return response

    def test_legacy_keys_use_gemini_flash_first_and_report_real_model(self):
        # given: 예전 화면 선택 키(qwen·ox-alpha·openrouter-free·auto)와 서버 키 둘 다
        for provider in ('auto', 'qwen', 'ox-alpha', 'openrouter-free'):
            with self.subTest(provider=provider), \
                 patch.dict(os.environ, {'OPENAI_API_KEY': 'server-openai', 'OPENROUTER_API_KEY': 'server-key'}), \
                 patch('urllib.request.urlopen', return_value=self._openrouter_ok()) as call:
                # when
                result = ai_router.generate(provider, 'system', 'hello')
            # then: 값싼 Gemini Flash 1회, 실제 모델 표시
            self.assertEqual(ai_router.CHAT_URL, call.call_args.args[0].full_url)
            self.assertEqual('google/gemini-3.7-flash', json.loads(call.call_args.args[0].data)['model'])
            self.assertEqual(('openrouter', 'google/gemini-3.7-flash', '응답'), (result.provider, result.model, result.text))
            self.assertEqual(1, call.call_count)

    def test_without_openai_key_chain_uses_gemini_flash_on_openrouter(self):
        # given: OpenAI 키 없음, OpenRouter 키만 있음(지금 서버 상태)
        with patch.dict(os.environ, {'OPENAI_API_KEY': '', 'OPENROUTER_API_KEY': 'server-key'}), \
             patch('urllib.request.urlopen', return_value=self._openrouter_ok()) as call:
            # when
            result = ai_router.generate('qwen', 'system', 'hello')
        # then: Gemini Flash 1회로 끝남(Luna 호출 없음)
        self.assertEqual(1, call.call_count)
        self.assertEqual(ai_router.CHAT_URL, call.call_args.args[0].full_url)
        self.assertEqual('google/gemini-3.7-flash', json.loads(call.call_args.args[0].data)['model'])
        self.assertEqual(('openrouter', 'google/gemini-3.7-flash', '응답'), (result.provider, result.model, result.text))

    def test_gemini_flash_failure_falls_back_to_luna_once(self):
        # given: Gemini Flash가 시간 초과
        with patch.dict(os.environ, {'OPENAI_API_KEY': 'server-openai', 'OPENROUTER_API_KEY': 'server-key'}), \
             patch('urllib.request.urlopen', side_effect=[TimeoutError(), self._luna_ok()]) as call:
            # when
            result = ai_router.generate('auto', 'system', 'hello')
        # then: Luna로 한 번 넘어감
        self.assertEqual(2, call.call_count)
        self.assertEqual('https://api.openai.com/v1/responses', call.call_args.args[0].full_url)
        self.assertEqual(('openai', 'gpt-6-luna'), (result.provider, result.model))

    def test_no_keys_raises_without_network(self):
        with patch.dict(os.environ, {'OPENAI_API_KEY': '', 'OPENROUTER_API_KEY': ''}), patch('urllib.request.urlopen') as call:
            with self.assertRaises(ai_router.ProviderError):
                ai_router.generate('auto', 'system', 'hello')
        call.assert_not_called()

    def test_request_openrouter_key_is_ignored_and_not_returned(self):
        with patch.dict(os.environ, {'OPENAI_API_KEY': '', 'OPENROUTER_API_KEY': 'server-secret'}), \
             patch('urllib.request.urlopen', return_value=self._openrouter_ok('safe')) as call:
            result = ai_router.generate('ox-alpha', 'system', 'hello', openrouter_key='browser-secret')
        self.assertEqual('server', result.key_source)
        self.assertIn('server-secret', call.call_args.args[0].headers['Authorization'])
        self.assertNotIn('browser-secret', call.call_args.args[0].headers['Authorization'])
        self.assertNotIn('browser-secret', repr(result))
        self.assertNotIn('server-secret', repr(result))

    def test_provider_availability_never_returns_secret_values_or_chinese_model(self):
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'do-not-return', 'GEMINI_API_KEY': 'also-secret', 'OPENAI_API_KEY': ''}):
            body = json.dumps(main.ai_providers(), ensure_ascii=False)
        self.assertNotIn('do-not-return', body)
        self.assertNotIn('also-secret', body)
        self.assertNotIn('qwen/', body)
        self.assertNotIn('ox-alpha"', json.dumps(main.ai_providers()['providers']['ox-alpha']))
        self.assertEqual(ai_router.TEXT_CHAIN_LABEL, main.ai_providers()['providers']['qwen']['model'])
        self.assertNotEqual('gpt-6-luna', main.ai_providers()['defaultModel'])  # Luna 전용 화면 모드와 구분

    def test_free_models_use_pricing_metadata_and_drop_chinese_vendors(self):
        response = MagicMock()
        response.__enter__.return_value.read.return_value = json.dumps({'data': [
            {'id': 'google/zero', 'name': 'Zero', 'pricing': {'prompt': '0', 'completion': '0'}, 'context_length': 131072,
             'architecture': {'output_modalities': ['text']}, 'supported_parameters': ['response_format']},
            {'id': 'google/paid', 'pricing': {'prompt': '0.1', 'completion': '0'}},
            {'id': 'meta-llama/tagged:free', 'pricing': {'prompt': '1', 'completion': '1'}, 'architecture': {'output_modalities': ['text']}},
            {'id': 'qwen/qwen-free:free', 'pricing': {'prompt': '0', 'completion': '0'}},
            {'id': 'z-ai/glm-free:free', 'pricing': {'prompt': '0', 'completion': '0'}},
            {'id': 'deepseek/r-free:free', 'pricing': {'prompt': '0', 'completion': '0'}},
        ]}).encode()
        ai_router._models_cache = (0.0, [])
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'never-return'}), patch('urllib.request.urlopen', return_value=response):
            body = json.dumps(main.openrouter_models())
        self.assertIn('google/zero', body)
        self.assertIn('meta-llama/tagged:free', body)
        self.assertNotIn('google/paid', body)
        self.assertNotIn('qwen/', body)
        self.assertNotIn('z-ai/', body)
        self.assertNotIn('deepseek/', body)
        self.assertNotIn('never-return', body)

    def test_explicit_allowed_openrouter_model_does_not_fallback(self):
        with patch.dict(os.environ, {'GEMINI_API_KEY': 'gemini-key', 'OPENROUTER_API_KEY': 'router-key', 'OPENAI_API_KEY': 'k'}), \
             patch('urllib.request.urlopen', side_effect=TimeoutError()) as call, patch.object(ai_router.pl, 'call_gemini_text') as gemini:
            with self.assertRaises(ai_router.ProviderError):
                ai_router.generate('openrouter:google/model:free', 'system', 'hello')
        gemini.assert_not_called()
        self.assertEqual(1, call.call_count)

    def test_explicit_chinese_openrouter_model_is_rerouted_to_default_chain(self):
        # given: 예전에 저장된 중국 모델 선택값
        for model in ('qwen/qwen3.7-flash', 'z-ai/glm-5.2:free', 'deepseek/deepseek-chat', 'openrouter/free', 'stealth/ox-alpha'):
            with self.subTest(model=model), \
                 patch.dict(os.environ, {'OPENAI_API_KEY': '', 'OPENROUTER_API_KEY': 'router-key'}), \
                 patch('urllib.request.urlopen', return_value=self._openrouter_ok()) as call:
                # when
                ai_router.generate('openrouter:' + model, 'system', 'hello')
            # then
            self.assertEqual(ai_router.TEXT_FALLBACK_MODEL, json.loads(call.call_args.args[0].data)['model'])

    def test_allowed_openrouter_model_rule(self):
        self.assertTrue(ai_router.allowed_openrouter_model('google/gemini-3.7-flash'))
        self.assertTrue(ai_router.allowed_openrouter_model('meta-llama/llama-4:free'))
        for model in ('qwen/qwen3.7-flash', 'z-ai/glm-5.2:free', 'deepseek/x', 'moonshotai/kimi', 'minimax/m1', 'openrouter/free', 'stealth/ox-alpha', '', None):
            self.assertFalse(ai_router.allowed_openrouter_model(model), model)

    def test_structured_fallback_uses_strict_json_schema(self):
        schema = {'type': 'object', 'properties': {'ok': {'type': 'boolean'}}, 'required': ['ok']}
        with patch.dict(os.environ, {'OPENAI_API_KEY': '', 'OPENROUTER_API_KEY': 'server-key'}), \
             patch('urllib.request.urlopen', return_value=self._openrouter_ok('{"ok":true}')) as call:
            ai_router.generate('auto', 'system', 'hello', schema=schema)
        response_format = json.loads(call.call_args.args[0].data)['response_format']
        self.assertEqual('json_schema', response_format['type'])
        self.assertTrue(response_format['json_schema']['strict'])
        self.assertEqual({**schema, 'additionalProperties': False}, response_format['json_schema']['schema'])

    def test_strict_schema_recursively_closes_nested_objects(self):
        schema = {'type': 'object', 'properties': {'items': {'type': 'array', 'items': {
            'type': 'object', 'properties': {'value': {'type': 'string'}}, 'required': ['value'],
        }}}, 'required': ['items']}
        strict = ai_router.strict_object_schema(schema)
        self.assertFalse(strict['additionalProperties'])
        self.assertFalse(strict['properties']['items']['items']['additionalProperties'])

    def test_openrouter_timeout_is_normalized_without_html_or_secret(self):
        with patch.dict(os.environ, {'OPENAI_API_KEY': '', 'OPENROUTER_API_KEY': 'never-print-me'}), patch('urllib.request.urlopen', side_effect=TimeoutError()):
            with self.assertRaises(ai_router.ProviderError) as raised:
                ai_router.generate('ox-alpha', 'system', 'hello')
        self.assertEqual(504, raised.exception.status)
        self.assertIn('응답 시간이 초과', str(raised.exception))
        self.assertNotIn('never-print-me', str(raised.exception))

    def test_openrouter_uses_bounded_timeout(self):
        with patch.dict(os.environ, {'OPENAI_API_KEY': '', 'OPENROUTER_API_KEY': 'key', 'AI_PROVIDER_TIMEOUT_SECONDS': '90'}), \
             patch('urllib.request.urlopen', return_value=self._openrouter_ok('safe')) as call:
            ai_router.generate('ox-alpha', 'system', 'hello')
        self.assertEqual(90.0, call.call_args.kwargs['timeout'])

    def test_multimodal_replaces_chinese_model_with_vision_model(self):
        content = [{'type': 'text', 'text': 'read'}, {'type': 'image_url', 'image_url': {'url': 'data:image/png;base64,x'}}]
        with patch.dict(os.environ, {'OPENAI_API_KEY': '', 'OPENROUTER_API_KEY': 'key'}), \
             patch('urllib.request.urlopen', return_value=self._openrouter_ok('html')) as call:
            result = ai_router.generate_multimodal('qwen/qwen3.7-flash', 'system', content)
        self.assertEqual(ai_router.VISION_MODEL, json.loads(call.call_args.args[0].data)['model'])
        self.assertEqual('google/gemini-3.7-flash', result.model)

    def test_multimodal_falls_back_to_luna_when_openrouter_fails(self):
        content = [{'type': 'text', 'text': 'read'}, {'type': 'image_url', 'image_url': {'url': 'data:image/png;base64,x'}}]
        with patch.dict(os.environ, {'OPENAI_API_KEY': 'server-openai', 'OPENROUTER_API_KEY': ''}), \
             patch('urllib.request.urlopen', return_value=self._luna_ok('html')) as call:
            result = ai_router.generate_multimodal(ai_router.VISION_MODEL, 'system', content)
        parts = json.loads(call.call_args.args[0].data)['input'][0]['content']
        self.assertEqual(['input_text', 'input_image'], [p['type'] for p in parts])
        self.assertEqual(('openai', 'gpt-6-luna'), (result.provider, result.model))

    def test_ab_evaluation_save_and_read(self):
        created = main.save_ab_evaluation(main.AbEvaluationCreate(school='신구중', grade='중2', exam='중간', twin_id=1, question_type='어법', gemini_model='flash', gemini_result_id='g1', ox_model='gpt-6-luna', ox_result_id='o1', choice='ox-alpha'))
        rows = main.list_ab_evaluations()
        self.assertEqual(created['id'], rows[0]['id'])
        self.assertEqual(('gemini', 'ox-alpha', 'ox-alpha'), (rows[0]['gemini_provider'], rows[0]['ox_provider'], rows[0]['choice']))


    def test_quality_rejects_forbidden_because_in_answer_and_grading_rule(self):
        question = {
            'type': 'sa',
            'stem': "다음 문장을 because 절 없이 같은 의미로 바꾸어 쓰시오.",
            'conditions': ['because 절 사용 금지'],
            'answerFormat': '12단어 이내의 완전한 문장',
            'sampleAnswer': 'Every evening, Mina reads because she enjoys learning.',
            'acceptedAnswers': ['Mina reads because she enjoys learning.'],
            'gradingRule': "because 또는 as로 연결할 것.",
        }
        issues = pl.question_quality_issues(question)
        self.assertIn('because 사용 금지 조건과 모범답안이 모순됨', issues)
        self.assertIn('because 사용 금지 조건과 채점 기준이 모순됨', issues)


class QuestionWikiStructuredOutputTest(unittest.TestCase):
    MARKER = ('QUESTION_WIKI_PRIVATE_REFERENCE_REQUEST: '
              '{"questionWiki":true,"questionWikiId":31,"grade":2,"examYear":2024,'
              '"questionNo":31,"type":"vocabulary"}')

    def setUp(self):
        env = patch.dict(os.environ, {'OPENAI_API_KEY': '', 'SITEWIDE_LUNA_ENABLED': ''})
        env.start()
        self.addCleanup(env.stop)

    def _ok(self, content, model='google/gemini-3.7-flash'):
        response = MagicMock()
        response.__enter__.return_value.read.return_value = json.dumps(
            {'model': model, 'choices': [{'message': {'content': content}}]}).encode()
        return response

    def _valid_question(self):
        return json.dumps({'type': 'vocabulary', 'instruction': 'stem', 'passage': 'passage',
                           'choices': ['a', 'b', 'c', 'd', 'e'], 'answer': '1',
                           'explanation': 'why', 'sourceQuestionId': 31,
                           'generationMode': 'SERVER_AI'})

    def test_marker_request_sends_strict_schema_pinned_to_type_and_source_id(self):
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'server-key'}), \
             patch('private_reference_bank.enrich_prompt', side_effect=lambda p: p), \
             patch('private_reference_bank.output_issues', return_value=[]), \
             patch('urllib.request.urlopen', return_value=self._ok(self._valid_question())) as call:
            result = main.ai_complete(main.AiCompleteRequest(
                system='s', prompt='new variant\n' + self.MARKER, provider='openrouter-free'))
        body = json.loads(call.call_args.args[0].data)
        self.assertEqual(ai_router.TEXT_FALLBACK_MODEL, body['model'])
        response_format = body['response_format']
        self.assertEqual('json_schema', response_format['type'])
        self.assertTrue(response_format['json_schema']['strict'])
        schema = response_format['json_schema']['schema']
        self.assertEqual(['vocabulary'], schema['properties']['type']['enum'])
        self.assertEqual([31], schema['properties']['sourceQuestionId']['enum'])
        self.assertFalse(schema['additionalProperties'])
        self.assertEqual('google/gemini-3.7-flash', result['model'])
        self.assertEqual(1, call.call_count)

    def test_generic_caller_without_marker_keeps_the_old_contract(self):
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'server-key'}), \
             patch('urllib.request.urlopen', return_value=self._ok('plain text', model='q')) as call:
            main.ai_complete(main.AiCompleteRequest(
                system='s', prompt='summarize this sentence', provider='auto'))
        body = json.loads(call.call_args.args[0].data)
        self.assertNotIn('response_format', body)
        self.assertEqual(ai_router.TEXT_FALLBACK_MODEL, body['model'])

    def test_marker_request_never_uses_direct_gemini_key(self):
        with patch.dict(os.environ, {'GEMINI_API_KEY': 'g', 'OPENROUTER_API_KEY': 'server-key'}), \
             patch('private_reference_bank.enrich_prompt', side_effect=lambda p: p), \
             patch.object(ai_router.pl, 'call_gemini_text') as gemini, \
             patch.object(ai_router.pl, 'call_gemini_structured') as gemini_structured, \
             patch('urllib.request.urlopen', side_effect=TimeoutError()) as call:
            with self.assertRaises(main.HTTPException):
                main.ai_complete(main.AiCompleteRequest(
                    system='s', prompt='variant\n' + self.MARKER, provider='openrouter-free'))
        gemini.assert_not_called()
        gemini_structured.assert_not_called()
        for request in (c.args[0] for c in call.call_args_list):
            self.assertEqual(ai_router.TEXT_FALLBACK_MODEL, json.loads(request.data)['model'])

    def test_model_rejecting_json_schema_downgrades_to_json_object_once(self):
        import urllib.error
        http_error = urllib.error.HTTPError('u', 400, 'Bad Request', {}, None)
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'server-key'}), \
             patch('private_reference_bank.enrich_prompt', side_effect=lambda p: p), \
             patch('private_reference_bank.output_issues', return_value=[]), \
             patch('urllib.request.urlopen',
                   side_effect=[http_error, self._ok(self._valid_question())]) as call:
            result = main.ai_complete(main.AiCompleteRequest(
                system='s', prompt='variant\n' + self.MARKER, provider='openrouter-free'))
        self.assertEqual(2, call.call_count)
        first = json.loads(call.call_args_list[0].args[0].data)
        second = json.loads(call.call_args_list[1].args[0].data)
        self.assertEqual('json_schema', first['response_format']['type'])
        self.assertEqual('json_object', second['response_format']['type'])
        self.assertEqual(ai_router.TEXT_FALLBACK_MODEL, second['model'])
        self.assertEqual('google/gemini-3.7-flash', result['model'])

    def test_optional_schema_field_is_accepted_and_marker_schema_wins(self):
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'server-key'}), \
             patch('private_reference_bank.enrich_prompt', side_effect=lambda p: p), \
             patch('private_reference_bank.output_issues', return_value=[]), \
             patch('urllib.request.urlopen', return_value=self._ok(self._valid_question())) as call:
            main.ai_complete(main.AiCompleteRequest.model_validate({
                'system': 's', 'prompt': 'variant\n' + self.MARKER, 'provider': 'openrouter-free',
                'schema': {'type': 'object', 'properties': {'x': {'type': 'string'}}, 'required': ['x']}}))
        schema = json.loads(call.call_args.args[0].data)['response_format']['json_schema']['schema']
        self.assertIn('sourceQuestionId', schema['properties'])


if __name__ == '__main__':
    unittest.main()
