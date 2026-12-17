import json
import os
import sys
import unittest
from pathlib import Path
from unittest.mock import MagicMock, patch

BACKEND = Path(__file__).resolve().parents[1] / 'backend'
sys.path.insert(0, str(BACKEND))
import ai_router  # noqa: E402


class QuestionWikiRoutingTest(unittest.TestCase):
    MARKER = ('QUESTION_WIKI_PRIVATE_REFERENCE_REQUEST: '
              '{"questionWiki":true,"questionWikiId":31,"grade":2,"examYear":2026,'
              '"questionNo":31,"type":"vocabulary"}')

    def setUp(self):
        env = patch.dict(os.environ, {'OPENAI_API_KEY': '', 'SITEWIDE_LUNA_ENABLED': ''})
        env.start()
        self.addCleanup(env.stop)

    def _response(self, model=None):
        response = MagicMock()
        response.__enter__.return_value.read.return_value = json.dumps({
            'model': model or ai_router.TEXT_FALLBACK_MODEL,
            'choices': [{'message': {'content': '{"ok":true}'}}],
        }).encode()
        return response

    def test_question_wiki_uses_gemini_flash_fallback_with_throughput_routing(self):
        schema = {'type': 'object', 'properties': {'ok': {'type': 'boolean'}}, 'required': ['ok']}
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'server-key'}), \
             patch('private_reference_bank.enrich_prompt', side_effect=lambda p: p), \
             patch('private_reference_bank.output_issues', return_value=[]), \
             patch('urllib.request.urlopen', return_value=self._response()) as call:
            ai_router.generate('openrouter-free', 'system', 'variant\n' + self.MARKER, schema=schema)
        self.assertEqual(1, call.call_count)
        body = json.loads(call.call_args.args[0].data)
        self.assertEqual('google/gemini-3.7-flash', body['model'])
        self.assertNotIn('models', body)
        self.assertEqual({'sort': 'throughput', 'allow_fallbacks': True}, body['provider'])
        self.assertEqual('json_schema', body['response_format']['type'])

    def test_non_question_wiki_openrouter_free_key_uses_default_chain_without_provider_override(self):
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'server-key'}), \
             patch('urllib.request.urlopen', return_value=self._response()) as call:
            ai_router.generate('openrouter-free', 'system', 'ordinary free request')
        body = json.loads(call.call_args.args[0].data)
        self.assertEqual(ai_router.TEXT_FALLBACK_MODEL, body['model'])
        self.assertNotIn('models', body)
        self.assertNotIn('provider', body)

    def test_legacy_qwen_key_routes_to_non_chinese_model_without_provider_override(self):
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'server-key'}), \
             patch('urllib.request.urlopen', return_value=self._response()) as call:
            ai_router.generate('qwen', 'system', 'ordinary request')
        body = json.loads(call.call_args.args[0].data)
        self.assertEqual(ai_router.TEXT_FALLBACK_MODEL, body['model'])
        self.assertNotIn('provider', body)

    def test_quality_retry_keeps_question_wiki_throughput_routing(self):
        schema = {'type': 'object', 'properties': {'ok': {'type': 'boolean'}}, 'required': ['ok']}
        with patch.dict(os.environ, {'OPENROUTER_API_KEY': 'server-key'}), \
             patch('private_reference_bank.enrich_prompt', side_effect=lambda p: p), \
             patch('private_reference_bank.output_issues', side_effect=[['TYPE_MISMATCH'], []]), \
             patch('urllib.request.urlopen', side_effect=[self._response(), self._response()]) as call:
            ai_router.generate('openrouter-free', 'system', 'variant\n' + self.MARKER, schema=schema)
        self.assertEqual(2, call.call_count)
        for provider_call in call.call_args_list:
            body = json.loads(provider_call.args[0].data)
            self.assertEqual({'sort': 'throughput', 'allow_fallbacks': True}, body['provider'])
            self.assertEqual(ai_router.TEXT_FALLBACK_MODEL, body['model'])

    def test_router_has_no_chinese_model_constants(self):
        source = (BACKEND / 'ai_router.py').read_text(encoding='utf-8').lower()
        for banned in ('qwen/', 'z-ai/', 'glm-', 'deepseek/', 'moonshot', 'minimax/', 'openrouter/free', 'stealth/ox-alpha'):
            self.assertNotIn(banned, source)


if __name__ == '__main__':
    unittest.main()
