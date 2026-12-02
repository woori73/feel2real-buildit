import { ChangeEvent, useEffect, useRef, useState } from 'react'
import { api, selectedWorkspace } from '../lib/api'
import { PAPER_ACCEPT, PAPER_FORMATS, VERIFICATION_ACCEPT, readExamArtifact } from '../lib/examArtifactFile'

type ExamContext = { school:string; grade:string; year:number; semester:string; exam:string }
// 1단계 구조조정: 40/70/40A/40B 구분 제거. 신규는 'STD' 단일 유형.
// 기존 DB 값은 표시용으로 유지.
type SetType = 'STD'|'40'|'70'|'40A'|'40B'
// 2026-11-22: 등록하면 중간 관문 없이 바로 완성본으로 보인다. status는 서버 호환용 값이며 화면에 표시하지 않는다.
type WeeklyStatus = 'DRAFT'|'FINAL'
// 이미 올려 둔 FINAL 완성본 파일(final_deliverables, kind=final). 회차별 자료 칸에 함께 보여 준다.
/** 회차 칸 글 → 등록 값(원장 지시 2026-11-24). 숫자(「3」「3회」)면 그 회차, 「1-7회」처럼 다른 글이면 이름으로 쓰고
 *  정렬·중복 확인용 숫자는 다음 회차로 둔다. 비우면 다음 회차. */
export function parseRoundInput(text:string,nextRound:number):{round:number;roundLabel:string}{
  const t=text.trim()
  const m=t.match(/^(\d+)\s*회?$/)
  if(m&&Number(m[1])>=1)return{round:Number(m[1]),roundLabel:''}
  return{round:nextRound,roundLabel:t.slice(0,30)}
}
const roundName=(item:{round:number;round_name?:string})=>item.round_name||(item.round===0?'전체 모음':`${item.round}회`)
const materialKey=(item:{round:number;round_name?:string;set_type:SetType})=>`${item.round}|${item.set_type}|${item.round===0?roundName(item):''}`

export type FinalFile = { id:number; title:string; original_name:string; created_at:string; has_html?:number } & Partial<ExamContext>
type WeeklyExam = {
  id:number; school:string; grade:string; year:number; semester:string; exam:string
  round:number; round_name?:string; material_scope?:'round'|'collection'; paper_layout?:'separate'|'combined'; set_type:SetType; question_count:number; status:WeeklyStatus; version:number
  created_by:string; created_at:string; context_hash:string
  student_paper_name?:string; answer_explanation_name?:string; verification_name?:string
  context_snapshot?:{contextStatus?:'PARTIAL'|'LIVING'|'COMPLETE'}
}
type Props = {
  context:ExamContext; pastExamCount:number; schoolPrintCount:number; wrongCount:number
  aiWorkLogCount:number; hasDigitalTwin:boolean; lastContextUpdate?:string
  onOpenContext:()=>void; onOpenWeeklyWorkspace:()=>void; onOpenWrongReview:()=>void
  studentTotalWrongCount?:number|null; onOpenStudentWrongAnswers?:()=>void
  finals?:FinalFile[]
  onMaterialsChanged?:()=>void
}

const query=(context:ExamContext)=>new URLSearchParams({...context,year:String(context.year)}).toString()
// 회차별 자료 간소화: 3종 자료 × 보기/다운로드/교체
type MaterialKind='paper'|'expl'|'verify'
const MATERIALS:{kind:MaterialKind;label:string;apiKind:string;accept:string}[]=[
  {kind:'paper',label:'문제지',apiKind:'student-paper',accept:PAPER_ACCEPT},
  {kind:'expl',label:'해설지',apiKind:'answer-explanation',accept:PAPER_ACCEPT},
  {kind:'verify',label:'출제검수',apiKind:'production-verification',accept:VERIFICATION_ACCEPT},
]
const hasMaterial=(item:WeeklyExam,kind:MaterialKind):boolean=>{
  if(kind==='paper')return Boolean(item.student_paper_name)
  if(kind==='expl')return Boolean(item.answer_explanation_name)
  return Boolean(item.verification_name)
}
// 완성본 파일을 여는 API 경로. HTML 본문이 저장돼 있으면 HTML, 없으면 올린 원본(PDF 등). 둘 다 없으면 null.
export const finalFileOpenPath=(item:FinalFile):string|null=>
  item.has_html?`final-deliverables/${item.id}/html`:item.original_name?`final-deliverables/${item.id}/original`:null
// 목록에 보일 완성본 파일 이름. 제목이 비어 있으면 올린 파일 이름을 쓴다.
export const finalFileLabel=(item:FinalFile):string=>item.title?.trim()||item.original_name||'완성본'

export default function WeeklyExamHub(props:Props){
  const {context,pastExamCount,schoolPrintCount,wrongCount,aiWorkLogCount,hasDigitalTwin,lastContextUpdate,onOpenContext,onOpenWrongReview,finals=[]}=props
  const [items,setItems]=useState<WeeklyExam[]>([]),[canManage,setCanManage]=useState(false),[notice,setNotice]=useState('')
  const [showRegister,setShowRegister]=useState(false),[roundText,setRoundText]=useState(''),[setType,setSetType]=useState<SetType>('STD'),[questionCount,setQuestionCount]=useState(40)
  // 자료별 교체: 교체 대상 회차+자료를 지정하고 숨은 파일 입력으로 단일 파일 교체
  const [replaceTarget,setReplaceTarget]=useState<{id:number;kind:MaterialKind}|null>(null)
  const [replacing,setReplacing]=useState(false)
  const replaceInputRef=useRef<HTMLInputElement>(null)
  const [studentPaper,setStudentPaper]=useState(''),[answerExplanation,setAnswerExplanation]=useState(''),[verification,setVerification]=useState('')
  const [fileNames,setFileNames]=useState({paper:'',expl:'',verify:''})
  const [reading,setReading]=useState<Partial<Record<MaterialKind,boolean>>>({})
  const [registering,setRegistering]=useState(false)
  const [selected,setSelected]=useState<Set<string>>(new Set())
  const [deleting,setDeleting]=useState(false)
  const deleteInProgress=useRef(false)
  const mounted=useRef(true)
  useEffect(()=>{mounted.current=true;return()=>{mounted.current=false}},[])
  const [removedFinals,setRemovedFinals]=useState<Set<number>>(new Set())
  const contextKey=query(context)
  const activeContext=useRef(contextKey)
  activeContext.current=contextKey
  const availableFinals=finals.filter(item=>!removedFinals.has(item.id)&&(Object.keys(context) as (keyof ExamContext)[]).every(key=>item[key]===undefined||item[key]===context[key]))
  const toggleSelected=(key:string,checked:boolean)=>setSelected(previous=>{
    const next=new Set(previous);if(checked)next.add(key);else next.delete(key);return next
  })
  const selectGroup=(keys:string[],checked:boolean)=>setSelected(previous=>{
    const next=new Set(previous);for(const key of keys){if(checked)next.add(key);else next.delete(key)}return next
  })
  const [materialScope,setMaterialScope]=useState<'round'|'collection'>('round')
  const [paperLayout,setPaperLayout]=useState<'separate'|'combined'>('separate')
  const combined=materialScope==='collection'&&paperLayout==='combined'
  const readVersions=useRef<Record<MaterialKind,number>>({paper:0,expl:0,verify:0})
  const clearFiles=()=>{
    for(const kind of ['paper','expl','verify'] as const)readVersions.current[kind]+=1
    setStudentPaper('');setAnswerExplanation('');setVerification('')
    setFileNames({paper:'',expl:'',verify:''});setReading({})
  }
  const chooseFile=async(event:ChangeEvent<HTMLInputElement>,kind:MaterialKind)=>{
    const file=event.target.files?.[0];event.target.value='';if(!file)return
    const version=++readVersions.current[kind]
    const setter=kind==='paper'?setStudentPaper:kind==='expl'?setAnswerExplanation:setVerification
    setter('');setFileNames(names=>({...names,[kind]:''}));setReading(values=>({...values,[kind]:true}))
    try{
      const content=await readExamArtifact(file,kind==='verify')
      if(version!==readVersions.current[kind])return
      setter(content);setFileNames(names=>({...names,[kind]:file.name}));setNotice('')
    }catch(error){if(version===readVersions.current[kind])setNotice(error instanceof Error?error.message:'파일을 읽지 못했습니다.')}
    finally{if(version===readVersions.current[kind])setReading(values=>({...values,[kind]:false}))}
  }
  const load=async()=>{
    if(!context.school||!context.grade)return
    const requestedContext=query(context)
    const requestedWorkspace=selectedWorkspace()
    const [rows,me]=await Promise.all([
      api(`weekly-exams?${query(context)}`).then(r=>r.ok?r.json():[]),
      api('workspace/me').then(r=>r.ok?r.json():{}),
    ])
    if(activeContext.current!==requestedContext||selectedWorkspace()!==requestedWorkspace)return
    setItems(Array.isArray(rows)?rows:[]);setCanManage(Boolean((me as {user_id?:number|string}).user_id))
  }
  useEffect(()=>{setSetType('STD');clearFiles();setRoundText('');setShowRegister(false);setSelected(new Set());setRemovedFinals(new Set());setItems([]);setNotice('');void load()},[context.school,context.grade,context.year,context.semester,context.exam])
  const open=(path:string)=>window.open(`/problem-generator/wiki/api/${path}`,'_blank','noopener')
  const register=async()=>{
    if(registering)return
    setRegistering(true)
    try{
    const response=await api('weekly-exams/draft',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({
      school:context.school,grade:context.grade,year:context.year,semester:context.semester,examType:context.exam,
      ...(materialScope==='collection'?{round:0,roundLabel:roundText.trim()||'전체 모음'}:parseRoundInput(roundText,nextRound)),
      materialScope,paperLayout:combined?'combined':'separate',setType,questionCount:Number(questionCount)||0,studentPaper,answerExplanation:combined?'':answerExplanation,
      studentPaperName:fileNames.paper,answerExplanationName:fileNames.expl,
      ...(verification?{productionVerification:verification,productionVerificationName:fileNames.verify}:{}),
    })})
    const body=await response.json().catch(()=>({}))
    if(!response.ok){setNotice(body.detail||'등록에 실패했습니다.');return}
    setStudentPaper('');setAnswerExplanation('');setVerification('');setFileNames({paper:'',expl:'',verify:''});setRoundText('');setShowRegister(false)
    setNotice(materialScope==='collection'?'전체 모음을 등록했습니다. 전체 모음 자료에서 바로 볼 수 있습니다.':'시험 자료를 등록했습니다. 회차별 자료에서 바로 볼 수 있습니다.');await load()
    }catch(error){setNotice(error instanceof Error?`등록하지 못했습니다: ${error.message}`:'등록하지 못했습니다.')}
    finally{setRegistering(false)}
  }
  const startReplace=(id:number,kind:MaterialKind)=>{
    if(replacing)return
    const mat=MATERIALS.find(m=>m.kind===kind);if(!mat)return
    setReplaceTarget({id,kind})
    const input=replaceInputRef.current
    if(input){input.accept=mat.accept;input.value='';input.click()}
  }
  const handleReplaceFile=async(event:ChangeEvent<HTMLInputElement>)=>{
    const file=event.target.files?.[0]
    const target=replaceTarget
    if(!file||!target){setReplaceTarget(null);return}
    setReplacing(true)
    try{
      const content=await readExamArtifact(file,target.kind==='verify')
      const body:Record<string,string>={}
      if(target.kind==='paper'){body.studentPaper=content;body.studentPaperName=file.name}
      else if(target.kind==='expl'){body.answerExplanation=content;body.answerExplanationName=file.name}
      else{body.productionVerification=content;body.productionVerificationName=file.name}
      const response=await api(`weekly-exams/${target.id}/artifacts`,{method:'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)})
      const data=await response.json().catch(()=>({}))
      if(!response.ok){setNotice(`교체에 실패했습니다: ${data.detail||'자료 교체에 실패했습니다.'}`);return}
      const label=MATERIALS.find(m=>m.kind===target.kind)?.label||'자료'
      setNotice(`${label}를 교체했습니다.`);await load()
    }catch(error){setNotice(error instanceof Error?error.message:'파일을 교체하지 못했습니다.')}
    finally{setReplacing(false);setReplaceTarget(null)}
  }
  const latestFor=()=>items.filter(item=>item.round>0).slice().sort((a,b)=>b.round-a.round||b.version-a.version)[0]
  // 회차·세트별 최신 버전만 표시 (교체 시 구버전이 보존되는 경우가 있음)
  const visibleItems=(()=>{
    const map=new Map<string,WeeklyExam>()
    for(const item of items){
      const key=materialKey(item)
      const cur=map.get(key)
      if(!cur||item.version>cur.version)map.set(key,item)
    }
    return Array.from(map.values()).sort((a,b)=>b.round-a.round)
  })()
  const currentStatus=items.slice().sort((a,b)=>Date.parse(b.created_at)-Date.parse(a.created_at))[0]?.context_snapshot?.contextStatus||'PARTIAL'
  const nextRound=Math.max(0,...items.map(item=>item.round))+1
  const deleteMaterials=async(keys:string[])=>{
    if(deleteInProgress.current||replacing||registering)return
    // Delete all versions of a selected round, so older papers cannot reappear.
    const weekly=items.filter(item=>visibleItems.some(visible=>keys.includes(`weekly:${visible.id}`)&&materialKey(visible)===materialKey(item)))
    const files=availableFinals.filter(item=>keys.includes(`final:${item.id}`))
    const targets=[...weekly.map(item=>({path:`weekly-exams/${item.id}`,label:`${roundName(item)}${item.version>1?` v${item.version}`:''}`,id:item.id,source:'weekly'})),
      ...files.map(item=>({path:`final-deliverables/${item.id}`,label:finalFileLabel(item),id:item.id,source:'final'}))]
    if(!targets.length)return
    const title=`${context.school} ${context.grade} ${context.year}년 ${context.semester} ${context.exam}`
    if(!window.confirm(`${title}\n선택한 회차 ${weekly.length}건·완성본 파일 ${files.length}건을 영구 삭제합니다.\n회차의 문제지·정답해설·검수 자료와 모든 버전이 함께 삭제되며 복구할 수 없습니다.\n\n${targets.map(target=>target.label).join('\n')}\n\n삭제하시겠습니까?`))return
    deleteInProgress.current=true;setDeleting(true)
    const startedContext=contextKey
    const startedWorkspace=selectedWorkspace()
    const deletedWeekly=new Set<number>(),deletedFiles=new Set<number>(),failures:string[]=[]
    try{
      for(const target of targets){
        if(!mounted.current||activeContext.current!==startedContext||selectedWorkspace()!==startedWorkspace)break
        try{
          const response=await api(target.path,{method:'DELETE'})
          if(!response.ok){
            const body=await response.json().catch(()=>({}))
            failures.push(`${target.label}: ${typeof body.detail==='string'?body.detail:'삭제하지 못했습니다.'}`)
            continue
          }
          ;(target.source==='weekly'?deletedWeekly:deletedFiles).add(target.id)
        }catch{failures.push(`${target.label}: 연결 오류로 결과를 확인하지 못했습니다. 목록을 새로 확인해 주세요.`);break}
      }
      if(!mounted.current||activeContext.current!==startedContext||selectedWorkspace()!==startedWorkspace)return
      setItems(previous=>previous.filter(item=>!deletedWeekly.has(item.id)))
      setRemovedFinals(previous=>new Set([...previous,...deletedFiles]))
      setSelected(previous=>new Set([...previous].filter(key=>{
        const [source,id]=key.split(':');return !(source==='weekly'?deletedWeekly:deletedFiles).has(Number(id))
      })))
      setNotice(`회차 ${deletedWeekly.size}건·완성본 파일 ${deletedFiles.size}건을 삭제했습니다.${failures.length?` 삭제되지 않은 자료: ${failures.join(' / ')}`:''}`)
      if(deletedWeekly.size||deletedFiles.size)props.onMaterialsChanged?.()
    }finally{deleteInProgress.current=false;setDeleting(false)}
  }

  return <section className="naesin-repeat-hub" aria-label="반복 제작 허브">
    {notice&&<div className="tool-notice" role="status">{notice}<button onClick={()=>setNotice('')}>×</button></div>}
    <input ref={replaceInputRef} type="file" style={{display:'none'}} aria-hidden="true" tabIndex={-1} onChange={handleReplaceFile}/>
    <div className="repeat-entry-grid">
      <article className="repeat-entry-card weekly">
        <p className="kicker">WEEKLY EXAM</p><h2>주간 실전 모의고사</h2>
        <p>회차별 자료와 전체 문제·정답 모음을 보관합니다.</p>
        <div className="next-round-summary"><b>다음 회차 준비 · {nextRound}회</b>
          <span>현재 Context 전체를 다시 계산해 Blueprint를 준비합니다.</span>
          {(()=>{const latest=latestFor();return latest?.verification_name?<button onClick={()=>open(`weekly-exams/${latest.id}/artifacts/production-verification`)}>최근 검수 MD 참조</button>:null})()}
        </div>
        <div className="weekly-set-list" aria-label="주간 실전 모의고사 상태">
          {(()=>{const item=latestFor();return <span className={item||availableFinals.length?'weekly-status final':''}>
            <b>최근</b><small>{item?`${roundName(item)} · ${item.question_count}문항`:availableFinals.length?`완성본 파일 ${availableFinals.length}건`:'준비 전'}</small>
          </span>})()}
        </div>
        {canManage&&<div className="material-actions" aria-label="자료 삭제 관리"><button type="button" disabled={deleting||!selected.size} onClick={()=>void deleteMaterials([...selected])}>{deleting?'삭제 중…':`선택 자료 삭제 (${selected.size})`}</button><span className="field-hint">삭제한 자료는 복구할 수 없습니다.</span></div>}
        {(['collection','round'] as const).map(scope=>{const group=visibleItems.filter(item=>(item.round===0?'collection':'round')===scope);return group.length>0&&<div key={scope} className="weekly-rounds" aria-label={scope==='collection'?'전체 모음 자료':'회차별 자료'}><h3>{scope==='collection'?'전체 모음':'회차별 자료'}</h3>{canManage&&<label><input type="checkbox" disabled={deleting} checked={group.every(item=>selected.has(`weekly:${item.id}`))} onChange={event=>selectGroup(group.map(item=>`weekly:${item.id}`),event.target.checked)}/>{scope==='collection'?'전체 모음 전체 선택':'회차별 자료 전체 선택'}</label>}{group.map(item=><article key={item.id} className="weekly-exam-row simple">
          <div className="round-title"><b>{roundName(item)}</b>{item.version>1&&<small className="version-tag">v{item.version}</small>}{canManage&&<><label><input type="checkbox" disabled={deleting} checked={selected.has(`weekly:${item.id}`)} onChange={event=>toggleSelected(`weekly:${item.id}`,event.target.checked)}/>{roundName(item)} 선택</label><button type="button" disabled={deleting} onClick={()=>void deleteMaterials([`weekly:${item.id}`])}>{roundName(item)} 자료 삭제</button></>}</div>
          <div className="material-table" role="table" aria-label={`${roundName(item)} 자료`}>
            {MATERIALS.filter(mat=>item.paper_layout!=='combined'||mat.kind!=='expl').map(baseMat=>{
              const mat=item.paper_layout==='combined'&&baseMat.kind==='paper'?{...baseMat,label:'문제·정답 합본'}:baseMat
              const exists=hasMaterial(item,mat.kind)
              return <div key={mat.kind} className="material-row" role="row">
                <span className="material-label" role="cell" style={{flexShrink:1,minWidth:0,overflowWrap:'anywhere'}}>{mat.label}{exists&&<small className="field-hint" style={{display:'block'}}>{mat.kind==='paper'?item.student_paper_name:mat.kind==='expl'?item.answer_explanation_name:item.verification_name}</small>}</span>
                <div className="material-actions" role="cell">
                  {exists?<>
                    <button type="button" onClick={()=>open(`weekly-exams/${item.id}/artifacts/${mat.apiKind}`)}>{/\.(hwp|hwpx|doc|docx)$/i.test(mat.kind==='paper'?item.student_paper_name||'':item.answer_explanation_name||'')?'원본 열기':'보기'}</button>
                    <button type="button" onClick={()=>open(`weekly-exams/${item.id}/artifacts/${mat.apiKind}/download`)}>다운로드</button>
                    {canManage&&<button type="button" disabled={replacing} onClick={()=>startReplace(item.id,mat.kind)}>{replacing&&replaceTarget?.id===item.id&&replaceTarget?.kind===mat.kind?'교체 중…':'교체'}</button>}
                  </>:<>
                    {canManage
                      ?<button type="button" disabled={replacing} onClick={()=>startReplace(item.id,mat.kind)}>등록</button>
                      :<span className="material-missing">미등록</span>}
                  </>}
                </div>
              </div>
            })}
          </div>
        </article>)}</div>})}
        {availableFinals.length>0&&<div className="weekly-rounds" aria-label="완성본 파일"><article className="weekly-exam-row simple">
          <div className="round-title"><b>완성본 파일</b><small className="version-tag">{availableFinals.length}건</small>{canManage&&<label><input type="checkbox" disabled={deleting} checked={availableFinals.every(item=>selected.has(`final:${item.id}`))} onChange={event=>selectGroup(availableFinals.map(item=>`final:${item.id}`),event.target.checked)}/>완성본 파일 전체 선택</label>}</div>
          <div className="material-table" role="table" aria-label="완성본 파일 목록">
            {availableFinals.map(item=>{const path=finalFileOpenPath(item);return <div key={item.id} className="material-row" role="row">
              <span className="material-label" role="cell" style={{flexShrink:1,minWidth:0,overflowWrap:'anywhere'}}>{finalFileLabel(item)}</span>
              <div className="material-actions" role="cell">
                {path?<button type="button" onClick={()=>open(path)}>{item.has_html?'HTML 보기':'원본 열기'}</button>:<span className="material-missing">파일 없음</span>}
                {Boolean(item.has_html)&&Boolean(item.original_name)&&<button type="button" onClick={()=>open(`final-deliverables/${item.id}/original`)}>원본 열기</button>}
                {canManage&&<><label><input type="checkbox" aria-label={`${finalFileLabel(item)} 선택`} disabled={deleting} checked={selected.has(`final:${item.id}`)} onChange={event=>toggleSelected(`final:${item.id}`,event.target.checked)}/>선택</label><button type="button" disabled={deleting} onClick={()=>void deleteMaterials([`final:${item.id}`])}>삭제</button></>}
              </div>
            </div>})}
          </div>
        </article></div>}
        <button type="button" className="primary-action" onClick={()=>{clearFiles();setMaterialScope('round');setPaperLayout('separate');setQuestionCount(40);setRoundText('');setShowRegister(value=>!value)}}>시험 자료 등록</button>
        <button type="button" onClick={()=>{clearFiles();setMaterialScope('collection');setPaperLayout('separate');setRoundText('');setShowRegister(true)}}>전체 모음 등록</button>
      </article>



    </div>

    {showRegister&&<section className="work-panel weekly-register" aria-label="주간 실전 모의고사 등록">
      <div className="panel-heading"><div><p className="kicker">EXAM MATERIALS</p><h2>주간 실전 모의고사 등록</h2><p>{context.school} · {context.grade} · {context.year}년 {context.semester} {context.exam}</p></div><button onClick={()=>setShowRegister(false)}>닫기</button></div>
      <label>자료 구분<select value={materialScope} onChange={e=>{clearFiles();setMaterialScope(e.target.value as 'round'|'collection');setRoundText('');setQuestionCount(40)}}><option value="round">회차별 자료</option><option value="collection">전체 모음</option></select></label>
      {materialScope==='collection'&&<label>파일 구성<select value={paperLayout} onChange={e=>{clearFiles();setPaperLayout(e.target.value as 'separate'|'combined')}}><option value="separate">전체 문제지와 전체 정답·해설 각각</option><option value="combined">문제와 정답을 한 파일로 합본</option></select></label>}
      <div className="weekly-register-meta"><label>{materialScope==='collection'?'모음 이름':'회차'}<input type="text" maxLength={30} value={roundText} placeholder={materialScope==='collection'?'전체 모음 (예: 1~10회 전체 모음)':`${nextRound} (예: 3, 1-7회)`} onChange={e=>setRoundText(e.target.value)}/></label><label>문항 수<input type="number" min="1" max={materialScope==='collection'?10000:200} value={questionCount} onChange={e=>setQuestionCount(Number(e.target.value))}/></label></div>
      <label>{combined?'전체 문제·정답 합본':materialScope==='collection'?'전체 문제지':'학생용 문제지'} ({PAPER_FORMATS})<input type="file" accept={PAPER_ACCEPT} onChange={e=>void chooseFile(e,'paper')}/></label>
      {fileNames.paper&&<p className="field-hint">선택한 문제지: {fileNames.paper}</p>}
      {!combined&&<label>{materialScope==='collection'?'전체 정답·해설':'정답·해설'} ({PAPER_FORMATS})<input type="file" accept={PAPER_ACCEPT} onChange={e=>void chooseFile(e,'expl')}/></label>}
      {!combined&&fileNames.expl&&<p className="field-hint">선택한 해설지: {fileNames.expl}</p>}
      <label>제작·검수 MD (선택)<input type="file" accept={VERIFICATION_ACCEPT} onChange={e=>void chooseFile(e,'verify')}/></label>
      {fileNames.verify&&<p className="field-hint">선택한 제작·검수: {fileNames.verify} <button type="button" onClick={()=>{readVersions.current.verify+=1;setVerification('');setFileNames(names=>({...names,verify:''}));setReading(values=>({...values,verify:false}))}}>선택 취소</button></p>}
      <p className="field-hint">지원 형식: {PAPER_FORMATS} (파일당 30MB 이하). 한글·워드는 원본으로 내려받아 열 수 있습니다. 제작·검수 MD는 생략할 수 있습니다. 전체 모음은 회차별 자료와 따로 보관됩니다.</p>
      <button className="primary-action" disabled={registering||Object.values(reading).some(Boolean)||!studentPaper||(!combined&&!answerExplanation)||questionCount<1||questionCount>(materialScope==='collection'?10000:200)} onClick={()=>void register()}>{registering?'등록 중…':'등록하기'}</button>
    </section>}
    <p className="approval-gate-note">원문은 운영자 전용입니다.</p>
  </section>
}

