"""SAT·AP 「처음부터」 자료: python3 ops/sat-start/build.py → static/js/testprep_start_data.js
차시 원고 ?_*.txt: # 번호|과목|단원|영어, R 떠올리기, T 용어, S 문장, Q 종류|문제|해석, +정답 -오답|까닭, X 표, V 말하기, K 이어지는 곳, F 그림"""
import glob,json,os,random,re
os.chdir(os.path.dirname(os.path.abspath(__file__)))
import level,terms
# 정답(+)을 자리에 고르게 놓고, 숫자 보기는 작은 것부터 놓는다
def num(s):
    s=re.sub(r'(°C|°|%| dollars?| g| kg| mL| N| m)$','',s.replace('−','-').replace('$','').strip())
    m=re.fullmatch(r'(-?\d+(?:\.\d+)?)(?:/(\d+))?',s)
    return (float(m[1])/float(m[2] or 1)) if m else None
L=[];cur=None
for f in sorted(glob.glob('?_*.txt')):
  for ln in open(f,encoding='utf8'):
    ln=ln.rstrip('\n')
    if not ln: continue
    t,r=ln[0],ln[2:]
    p=r.split('|')
    if t=='#': cur=dict(n=int(p[0]),subj=p[1],ko=p[2],en=p[3],recall=[],terms=[],text=[],qs=[],fig=None);L.append(cur)
    elif t=='R': cur['recall'].append(r)
    elif t=='F': cur['fig']=r
    elif t=='T': assert len(p)==3,ln; cur['terms'].append(p)
    elif t=='S': assert len(p)==2,ln; cur['text'].append(p)
    elif t=='Q': cur['qs'].append(dict(kind=p[0],stem=p[1],ko=p[2] if len(p)>2 else '',c=[],table=[]))
    elif t=='X': cur['qs'][-1]['table'].append(p)
    elif t in '+-': assert len(p)==2,ln; cur['qs'][-1]['c'].append((p[0],('맞다. ' if t=='+' else '')+p[1],t=='+'))
    elif t=='V': assert len(p)==3,ln; cur['say']=p
    elif t=='K': cur['link']=r
    else: raise SystemExit(ln)
old=json.load(open('sample3.json',encoding='utf8'))
for o in old:
    n=int(re.search(r'(\d+)차시',o['no'])[1])
    o=dict(o,n=n,fig=None); o.pop('no'); L.append(o)
L.sort(key=lambda l:l['n'])
rnd=random.Random(7); wrong=[]
for l in L:
    if 'c' in l['qs'][0]:
        free=[i for i,x in enumerate(l['qs']) if any(num(c[0]) is None for c in x['c'])]
        slots=[0,1,2,3]*2; rnd.shuffle(slots); used=[]
        for i,x in enumerate(l['qs']):
            if i not in free:
                x['c'].sort(key=lambda c:num(c[0])); used.append([c[2] for c in x['c']].index(True))
        for u in used:
            if u in slots: slots.remove(u)
        for i in free:
            x=l['qs'][i]; good=[c for c in x['c'] if c[2]]; bad=[c for c in x['c'] if not c[2]]; s=slots.pop(); x['c']=bad[:s]+good+bad[s:]
        for x in l['qs']:
            c=x.pop('c'); x['ch']=[a[0] for a in c]; x['why']=[a[1] for a in c]; x['ans']=[a[2] for a in c].index(True)
    err=[]
    w=len(' '.join(a for a,_ in l['text']).split())
    if not 40<=w<=62: err.append(f'글 {w}단어')
    if not 6<=len(l['terms'])<=8 or len(l['qs'])!=8 or len(l['recall'])!=2: err.append(f"용어{len(l['terms'])} 문항{len(l['qs'])}")
    if [q['kind'] for q in l['qs']]!=['낱말']*2+['글 이해']*4+['시험 모양']*2: err.append('문항 종류')
    for i,q in enumerate(l['qs'],1):
        if len(q['ch'])!=4 or len(set(q['ch']))!=4 or sum(z.startswith('맞다') for z in q['why'])!=1: err.append(f'{i}번 보기')
        lens=[len(c) for c in q['ch']]; o=sorted(lens)
        if q['kind']!='낱말' and lens[q['ans']]==o[-1] and o[-1]>1.6*o[-2] and o[-1]>25: err.append(f'{i}번 정답만 김 {lens}')
        if q['kind']!='낱말' and not q['ko'] and re.search('[A-Za-z]{4}',q['stem']): err.append(f'{i}번 문제 해석 없음')
    wrong+=err
    print(l['n'],l['subj'],l['ko'],w,''.join('ABCD'[q['ans']] for q in l['qs']),err or '')
assert not wrong and [l['n'] for l in L]==list(range(1,25)),wrong
js='/* ops/sat-start/build.py가 만든 파일입니다. 원고를 고친 뒤 다시 만드세요. */\n(typeof window!=="undefined"?window:module.exports).TP_START='+json.dumps(dict(level=level.B,lessons=L,terms=terms.T),ensure_ascii=False,separators=(',',':'))+';\n'
open('../../src/main/resources/static/js/testprep_start_data.js','w',encoding='utf8').write(js)
