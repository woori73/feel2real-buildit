"""Server-side AI router. Secret values never leave this process."""
import json,logging,os,socket,time,urllib.error,urllib.request
from dataclasses import dataclass
import prompt_logic as pl
import private_reference_bank
DEFAULT_PROVIDER_TIMEOUT_SECONDS=45.0;_LOG=logging.getLogger(__name__)
MODELS_URL='https://openrouter.ai/api/v1/models';CHAT_URL='https://openrouter.ai/api/v1/chat/completions'
GEMINI_PROBLEM_MODEL='google/gemini-3.7-flash';LUNA_MODEL='gpt-6-luna';_models_cache=(0.0,[])
# 2026-12-17 원장 결정: 운영 경로에서 중국 모델을 쓰지 않는다.
# 글: OpenAI Luna → (실패·키 없음) Gemini Flash(OpenRouter). 사진: Gemini Flash(OpenRouter) → OpenAI Luna.
TEXT_FALLBACK_MODEL=GEMINI_PROBLEM_MODEL;VISION_MODEL=GEMINI_PROBLEM_MODEL;OPENROUTER_PROVIDER='openrouter'
# 화면 표시용 체인 이름. 'gpt-6-luna'만 보내면 화면이 Luna 전용 모드로 오해하므로 체인 전체를 적는다.
TEXT_CHAIN_LABEL=f'{LUNA_MODEL} → {TEXT_FALLBACK_MODEL}'
# 예전 화면·저장값이 보내는 선택 키. 모두 위 기본 체인으로 간다(실제 모델은 응답에 그대로 표시).
LEGACY_CHAIN_KEYS=('auto','qwen','ox-alpha','openrouter-free')
# OpenRouter에서 직접 고를 수 있는 모델 제작사(비중국). 이 밖의 모델은 기본 체인으로 돌린다.
ALLOWED_OPENROUTER_VENDORS=('google/','openai/','anthropic/','meta-llama/','mistralai/','x-ai/','microsoft/','nvidia/','cohere/','amazon/')
def allowed_openrouter_model(model):
    return isinstance(model,str) and model.strip().lower().startswith(ALLOWED_OPENROUTER_VENDORS)
def provider_timeout_seconds():
    try:value=float(os.getenv('AI_PROVIDER_TIMEOUT_SECONDS',DEFAULT_PROVIDER_TIMEOUT_SECONDS))
    except ValueError:value=DEFAULT_PROVIDER_TIMEOUT_SECONDS
    return max(10.0,min(value,120.0))
class ProviderError(Exception):
    def __init__(self,message,provider,status=None,code='QUESTION_WIKI_AI_ERROR',retryable=False):super().__init__(message);self.provider=provider;self.status=status;self.code=code;self.retryable=retryable
@dataclass
class ProviderResult:text:str;provider:str;model:str;key_source:str
def _server_keys():return os.getenv('GEMINI_API_KEY','').strip(),os.getenv('OPENROUTER_API_KEY','').strip()
def _zero(value):
    try:return float(value)==0
    except (TypeError,ValueError):return False
def _free(model):
    pricing=model.get('pricing') or {};return str(model.get('id','')).endswith(':free') or (_zero(pricing.get('prompt')) and _zero(pricing.get('completion')))
def _normalized(model):
    architecture=model.get('architecture') or {};supported=model.get('supported_parameters') or [];return {'id':str(model.get('id','')),'name':str(model.get('name') or model.get('id') or ''),'contextLength':model.get('context_length'),'textGeneration':not architecture.get('output_modalities') or 'text' in architecture.get('output_modalities',[]),'structuredOutput':'response_format' in supported or 'structured_outputs' in supported,'free':True}
def strict_object_schema(value):
    if isinstance(value,list):return [strict_object_schema(x) for x in value]
    if not isinstance(value,dict):return value
    result={k:strict_object_schema(v) for k,v in value.items()}
    if result.get('type')=='object':result['additionalProperties']=False
    return result
def openrouter_free_models(force=False):
    global _models_cache;now=time.time()
    if not force and _models_cache[1] and now-_models_cache[0]<900:return _models_cache[1]
    request=urllib.request.Request(MODELS_URL,headers={'Accept':'application/json','User-Agent':'BuildIt-Wiki/1.0'})
    try:
        with urllib.request.urlopen(request,timeout=min(provider_timeout_seconds(),20)) as response:payload=json.loads(response.read().decode())
        models=[_normalized(x) for x in payload.get('data',[]) if _free(x) and allowed_openrouter_model(x.get('id'))];models=sorted((m for m in models if m['id'] and m['textGeneration']),key=lambda m:(not m['structuredOutput'],-(m['contextLength'] or 0),m['name']));_models_cache=(now,models);return models
    except Exception:return _models_cache[1]
def luna_enabled():
    return os.getenv('SITEWIDE_LUNA_ENABLED', '').lower() in ('true', '1', 'yes')

def _luna(system, prompt, schema=None):
    key = os.getenv('OPENAI_API_KEY', '').strip()
    if not key:
        raise ProviderError('AI 서버 키가 설정되지 않았습니다.', 'openai', 503)
    if schema:
        prompt += '\n\n다음 JSON Schema를 따르는 JSON 객체만 반환하세요:\n' + json.dumps(schema, ensure_ascii=False)
    body = {'model': LUNA_MODEL, 'instructions': system or ' ',
            'input': prompt if isinstance(prompt, str) else [{'role': 'user', 'content': prompt}],
            'reasoning': {'effort': 'low'}, 'max_output_tokens': 16384, 'store': False}
    if schema:
        body['text'] = {'format': {'type': 'json_object'}}
    request = urllib.request.Request('https://api.openai.com/v1/responses',
        data=json.dumps(body, ensure_ascii=False).encode(), method='POST',
        headers={'Authorization': f'Bearer {key}', 'Content-Type': 'application/json'})
    try:
        with urllib.request.urlopen(request, timeout=provider_timeout_seconds()) as response:
            payload = json.loads(response.read().decode())
        if not isinstance(payload, dict) or payload.get('status') != 'completed':
            raise ValueError('incomplete response')
        text = ''.join(part.get('text', '') for item in payload.get('output', [])
            if item.get('type') == 'message' and item.get('role') == 'assistant'
            for part in item.get('content', []) if part.get('type') == 'output_text').strip()
        if not text:
            raise ValueError('empty response')
        if schema:
            parsed = json.loads(text)
            if not isinstance(parsed, dict):
                raise ValueError('expected JSON object')
        usage = payload.get('usage') or {}
        _LOG.info('openai-luna model=%s inputTokens=%s outputTokens=%s', LUNA_MODEL,
                  usage.get('input_tokens', 0), usage.get('output_tokens', 0))
        return ProviderResult(text, 'openai', LUNA_MODEL, 'server')
    except urllib.error.HTTPError as exc:
        raise ProviderError(f'AI 요청 실패 ({exc.code})', 'openai', exc.code,
                            retryable=exc.code == 429 or exc.code >= 500) from exc
    except (TimeoutError, socket.timeout) as exc:
        raise ProviderError('AI 응답 시간이 초과되었습니다. 다시 시도해 주세요.', 'openai', 504, retryable=True) from exc
    except urllib.error.URLError as exc:
        raise ProviderError('AI 연결에 실패했습니다. 다시 시도해 주세요.', 'openai', 502, retryable=True) from exc
    except (ValueError, TypeError, AttributeError) as exc:
        raise ProviderError('AI 응답을 해석하지 못했습니다.', 'openai', 502, retryable=True) from exc

def availability():
    if luna_enabled():
        ready = bool(os.getenv('OPENAI_API_KEY', '').strip())
        # Preserve legacy selector keys for existing clients, report the actual paid model.
        providers = {name: {'available': ready, 'experimental': False,
            'serverKeyConfigured': ready, 'model': LUNA_MODEL, 'free': False}
            for name in ('auto', 'qwen', 'gpt-5.6-luna', 'gpt-6-luna', 'gemini', 'openrouter', 'openrouter-free', 'ox-alpha')}
        return {'defaultProvider': 'auto', 'defaultModel': LUNA_MODEL, 'providers': providers}
    gemini,openrouter=_server_keys();chain_model=TEXT_CHAIN_LABEL;chain_ready=bool(_openai_key() or openrouter)
    chain={'available':chain_ready,'experimental':False,'serverKeyConfigured':chain_ready,'model':chain_model}
    providers={name:dict(chain) for name in LEGACY_CHAIN_KEYS if name!='auto'}
    providers.update({'gpt-5.6-luna':{'available':False,'experimental':True,'serverKeyConfigured':False,'model':LUNA_MODEL,'purpose':'future-transform-review'},'gemini':{'available':bool(gemini),'experimental':False,'serverKeyConfigured':bool(gemini),'model':'gemini-flash'},'openrouter':{'available':bool(openrouter),'experimental':False,'serverKeyConfigured':bool(openrouter)}})
    return {'defaultProvider':'auto','defaultModel':chain_model,'providers':providers}
def _openai_key():return os.getenv('OPENAI_API_KEY','').strip()
def _openrouter(key,model,provider,system,prompt,schema,temperature,models=None,provider_routing=None):
    schema=strict_object_schema(schema) if schema else None
    if schema:prompt+='\n\n반드시 다음 JSON Schema를 따르는 JSON 객체만 반환하라:\n'+json.dumps(schema,ensure_ascii=False)
    try:return _openrouter_request(key,model,provider,system,prompt,schema,temperature,models=models,provider_routing=provider_routing)
    except ProviderError as exc:
        if schema and exc.status in (400,404,415,422,501):
            _LOG.warning('ai_provider_schema_downgrade provider=%s model=%s status=%s',provider,model,exc.status);return _openrouter_request(key,model,provider,system,prompt,None,temperature,force_json_object=True,models=models,provider_routing=provider_routing)
        raise
def _openrouter_request(key,model,provider,system,prompt,schema,temperature,force_json_object=False,models=None,provider_routing=None):
    body={'model':model,'messages':[{'role':'system','content':system},{'role':'user','content':prompt}],'temperature':temperature}
    if models:body['models']=list(models)
    if provider_routing:body['provider']=dict(provider_routing)
    if schema:body['response_format']={'type':'json_schema','json_schema':{'name':'buildit_response','strict':True,'schema':schema}}
    elif force_json_object:body['response_format']={'type':'json_object'}
    request_bytes=json.dumps(body,ensure_ascii=False).encode();request=urllib.request.Request(CHAT_URL,data=request_bytes,method='POST',headers={'Authorization':f'Bearer {key}','Content-Type':'application/json','HTTP-Referer':'https://feel2real.com','X-Title':'BuildIt Wiki'});started=time.perf_counter()
    _LOG.info('ai_provider_start provider=%s model=%s models=%s routing=%s prompt_chars=%s estimated_tokens=%s request_bytes=%s timeout_seconds=%s',provider,model,list(models) if models else None,provider_routing,len(prompt),(len(prompt)+3)//4,len(request_bytes),provider_timeout_seconds())
    try:
        with urllib.request.urlopen(request,timeout=provider_timeout_seconds()) as response:payload=json.loads(response.read().decode())
        text=payload.get('choices',[{}])[0].get('message',{}).get('content','')
        if isinstance(text,list):text=''.join(x.get('text','') for x in text if isinstance(x,dict))
        if not str(text).strip():raise ProviderError('OpenRouter 응답 내용이 없습니다.',provider)
        return ProviderResult(str(text),payload.get('provider') or provider,payload.get('model') or model,'server')
    except urllib.error.HTTPError as exc:raise ProviderError(f'OpenRouter 요청 실패 ({exc.code})',provider,exc.code,'QUESTION_WIKI_FREE_AI_RATE_LIMIT' if exc.code==429 else 'QUESTION_WIKI_FREE_AI_UPSTREAM',exc.code in (429,502,503,504)) from exc
    except (TimeoutError,socket.timeout) as exc:raise ProviderError('AI 응답 시간이 초과되었습니다. 잠시 후 다시 시도해 주세요.',provider,504,'QUESTION_WIKI_FREE_AI_TIMEOUT',True) from exc
    except urllib.error.URLError as exc:raise ProviderError('OpenRouter 연결에 실패했습니다. 잠시 후 다시 시도해 주세요.',provider,502) from exc
    except json.JSONDecodeError as exc:raise ProviderError('OpenRouter 응답을 해석하지 못했습니다.',provider,502,'QUESTION_WIKI_FREE_AI_INVALID_RESPONSE',True) from exc
    finally:_LOG.info('ai_provider_done provider=%s model=%s routing=%s provider_total_ms=%.2f',provider,model,provider_routing,(time.perf_counter()-started)*1000)
def _luna_multimodal(content):
    parts = []
    for part in content:
        if part.get('type') == 'text':
            parts.append({'type': 'input_text', 'text': part.get('text', '')})
        elif part.get('type') == 'image_url':
            image = part.get('image_url')
            url = image.get('url', '') if isinstance(image, dict) else image
            if not isinstance(url, str) or not url:
                raise ProviderError('이미지 입력이 올바르지 않습니다.', 'openai', 400)
            parts.append({'type': 'input_image', 'image_url': url})
        else:
            raise ProviderError('지원하지 않는 이미지 입력입니다.', 'openai', 400)
    return parts
def generate_multimodal(model,system,content,temperature=.15):
    """사진 읽기. 비중국 모델만 쓴다: 허용 목록 밖 model(예전 저장값 포함)은 VISION_MODEL로 바꾼다."""
    if luna_enabled():return _luna(system,_luna_multimodal(content))
    model=model if allowed_openrouter_model(model) else VISION_MODEL
    try:return _openrouter_multimodal(model,system,content,temperature)
    except ProviderError as exc:
        if not _openai_key():raise
        _LOG.warning('vision_fallback_to_luna provider=%s status=%s',exc.provider,exc.status)
        return _luna(system,_luna_multimodal(content))
def _openrouter_multimodal(model,system,content,temperature):
    _,openrouter=_server_keys()
    if not openrouter:raise ProviderError('OpenRouter 서버 키가 설정되지 않았습니다.','openrouter',503)
    body={'model':model,'messages':[{'role':'system','content':system},{'role':'user','content':content}],'temperature':temperature};request=urllib.request.Request(CHAT_URL,data=json.dumps(body,ensure_ascii=False).encode(),method='POST',headers={'Authorization':f'Bearer {openrouter}','Content-Type':'application/json','HTTP-Referer':'https://feel2real.com','X-Title':'BuildIt Wiki'})
    try:
        with urllib.request.urlopen(request,timeout=provider_timeout_seconds()) as response:payload=json.loads(response.read().decode())
        text=payload.get('choices',[{}])[0].get('message',{}).get('content','')
        if not str(text).strip():raise ProviderError('OpenRouter 응답 내용이 없습니다.','openrouter')
        return ProviderResult(str(text),payload.get('provider') or 'openrouter',payload.get('model') or model,'server')
    except urllib.error.HTTPError as exc:raise ProviderError(f'OpenRouter 요청 실패 ({exc.code})','openrouter',exc.code) from exc
    except (TimeoutError,socket.timeout) as exc:raise ProviderError('AI 응답 시간이 초과되었습니다. 다시 시도해 주세요.','openrouter',504) from exc
    except urllib.error.URLError as exc:raise ProviderError('OpenRouter 연결에 실패했습니다. 잠시 후 다시 시도해 주세요.','openrouter',502) from exc
def _question_wiki_checked_call(openrouter,model,provider_name,system,prompt,schema,temperature,models):
    routing={'sort':'throughput','allow_fallbacks':True}
    call_started=time.perf_counter();result=_openrouter(openrouter,model,provider_name,system,prompt,schema,temperature,models=models,provider_routing=routing);_LOG.info('question_wiki_generation_attempt attempt=1 total_ms=%.2f provider=%s model=%s',(time.perf_counter()-call_started)*1000,result.provider,result.model);issues=private_reference_bank.output_issues(prompt,result.text)
    if not issues:return result
    _LOG.warning('question_wiki_output_rejected issues=%s model=%s',issues,result.model)
    retry_prompt=prompt+'\n\nQUALITY RETRY: the previous output was rejected for '+','.join(issues)+'. Regenerate ONCE. Obey the requested TYPE CONTRACT exactly; make instruction, problem, answer and explanation describe the same student task.'
    call_started=time.perf_counter();result=_openrouter(openrouter,model,provider_name,system,retry_prompt,schema,temperature,models=models,provider_routing=routing);_LOG.info('question_wiki_generation_attempt attempt=2 total_ms=%.2f provider=%s model=%s',(time.perf_counter()-call_started)*1000,result.provider,result.model);issues=private_reference_bank.output_issues(prompt,result.text)
    if issues:
        _LOG.warning('question_wiki_output_rejected_final issues=%s model=%s',issues,result.model);raise ProviderError('선택한 문제 유형과 생성 결과가 일치하지 않아 차단했습니다. 다시 생성해 주세요.',provider_name,422,'QUESTION_WIKI_FREE_AI_INVALID_RESPONSE',True)
    return result
def _luna_checked(system,prompt,schema,question_wiki):
    result=_luna(system,prompt,schema)
    if not question_wiki:return result
    issues=private_reference_bank.output_issues(prompt,result.text)
    if not issues:return result
    retry_prompt=prompt+'\n\nQUALITY RETRY: previous output rejected for '+','.join(issues)+'. Regenerate ONCE, obey TYPE CONTRACT; instruction, problem, answer and explanation must match.'
    result=_luna(system,retry_prompt,schema)
    if private_reference_bank.output_issues(prompt,result.text):
        raise ProviderError('선택한 문제 유형과 생성 결과가 일치하지 않아 차단했습니다. 다시 생성해 주세요.','openai',422,'QUESTION_WIKI_FREE_AI_INVALID_RESPONSE',True)
    return result
def _openrouter_text(openrouter,model,provider_name,system,prompt,schema,temperature,question_wiki):
    if not openrouter:raise ProviderError('OpenRouter 서버 키가 설정되지 않았습니다.',provider_name,503)
    if question_wiki:return _question_wiki_checked_call(openrouter,model,provider_name,system,prompt,schema,temperature,None)
    return _openrouter(openrouter,model,provider_name,system,prompt,schema,temperature)
def generate(provider,system,prompt,*,schema=None,temperature=.25,gemini_key='',openrouter_key='',allow_noncritical_fallback=False):
    """글 생성. 기본 체인 = OpenAI Luna → Gemini Flash(OpenRouter). 중국 모델은 부르지 않는다.
    allow_noncritical_fallback은 예전 호출 호환용이며, 기본 체인은 늘 두 단계로 넘어간다."""
    requested=provider or 'auto';gemini,openrouter=_server_keys();question_wiki=requested=='openrouter-free' and private_reference_bank.has_request(prompt)
    if question_wiki:
        try:prompt=private_reference_bank.enrich_prompt(prompt)
        except private_reference_bank.ReferenceNotFoundError as exc:raise ProviderError('현재 문항의 변형 Reference를 찾지 못했습니다.',requested,422,'QUESTION_WIKI_REFERENCE_NOT_FOUND',False) from exc
    if luna_enabled():return _luna_checked(system,prompt,schema,question_wiki)
    if requested=='gemini':
        if not gemini:raise ProviderError('Gemini 서버 키가 설정되지 않았습니다.',requested)
        text=pl.call_gemini_structured(gemini,system,prompt,schema,temperature) if schema else pl.call_gemini_text(gemini,system,prompt,temperature);return ProviderResult(text,'gemini','gemini-flash','server')
    if requested=='gpt-5.6-luna':raise ProviderError('GPT-5.6 Luna는 향후 변형문제 제작·중요 검수 확장용이며 아직 연결되지 않았습니다.',requested,503)
    if requested.startswith('openrouter:'):
        model=requested.removeprefix('openrouter:')
        if allowed_openrouter_model(model):return _openrouter_text(openrouter,model,requested,system,prompt,schema,temperature,question_wiki)
        _LOG.warning('openrouter_model_not_allowed model=%s -> default chain',model)
    elif requested not in LEGACY_CHAIN_KEYS:raise ProviderError('지원하지 않는 AI provider입니다.',requested,400)
    steps=(lambda:_luna_checked(system,prompt,schema,question_wiki),
           lambda:_openrouter_text(openrouter,TEXT_FALLBACK_MODEL,OPENROUTER_PROVIDER,system,prompt,schema,temperature,question_wiki))
    last_error=None
    for step in steps:
        try:return step()
        except ProviderError as exc:
            last_error=exc;_LOG.warning('ai_chain_step_failed provider=%s status=%s',exc.provider,exc.status)
    raise last_error
