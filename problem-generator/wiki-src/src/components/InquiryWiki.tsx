import { createContext, useContext, useEffect, useMemo, useState } from 'react'
import { api } from '../lib/api'
import type { Page } from '../App'
import '../styles/inquiry.css'
import topics from '../data/inquiry.json'

// 국어·수학·통합사회·통합과학 Wiki — 정리 글은 자체 작성(src/data/inquiry.json, 수학은 inquiry-math.json을 열 때 읽음), 교재 그림은 원장 작업 공간의 문제은행 칸에서만 읽는다.
export type Topic = { id: string; subject: string; book: string; unit: string; title: string; line: string; points: string[]; table: string[][]; traps: string[]; exam?: string; ox: { text: string; right: boolean; why: string }[]; example?: { q: string; step: string; answer: string } }
export type Drill = { id: string; topic: string; level: number; clue: string; first: string; main: { ask: string; solution: string; answer: number }; again: { ask: string; solution: string; answer: number } }
type Figure = { bank_key: string; source_label: string; variant: { topic?: string; caption?: string; image?: string } | null }
const ALL = topics as Topic[]
export const SUBJECTS: [string, string][] = [['korean', '국어'], ['math', '수학'], ['science', '통합과학'], ['social', '통합사회'], ['physics', '물리학'], ['chemistry', '화학'], ['biology', '생명과학'], ['earth', '지구과학']]
export const figureType = (subject: string) => `${SUBJECTS.find(([id]) => id === subject)?.[1]} 그림`

/** 「$수식$」을 기준으로 글을 나눈다. 홀수 번째가 수식이다. */
export const splitMath = (text: string) => text.split(/\$(.+?)\$/)
const MathMl = createContext<Record<string, string>>({})
/** 「$수식$」을 미리 만들어 둔 MathML(자체 자료)로 보여 준다. */
function Rich({ text }: { text: string }) {
  const table = useContext(MathMl)
  return <>{splitMath(text).map((part, i) => i % 2 ? (table[part] ? <span key={i} className="inq-math" dangerouslySetInnerHTML={{ __html: table[part] }} /> : part) : part)}</>
}
/** 「[[핵심어]]」를 기준으로 글을 나눈다. 홀수 번째가 외울 말이다. */
export const splitKeywords = (text: string) => text.split(/\[\[|\]\]/)
/** 제목·정리·표에서 찾는다. 빈칸이면 전부. */
export const findTopics = (list: Topic[], q: string) => {
  const word = q.trim()
  return word ? list.filter(t => [t.title, t.line, ...t.points, ...t.traps, ...t.table.flat()].join(' ').replace(/\[\[|\]\]/g, '').includes(word)) : list
}

function Keyword({ text, hide }: { text: string; hide: boolean }) {
  const [open, setOpen] = useState(false)
  useEffect(() => setOpen(false), [hide])
  if (!hide || open) return <mark><Rich text={text} /></mark>
  return <button className="inq-hide" onClick={() => setOpen(true)} aria-label="가린 말 보기">{'　'.repeat(Math.max(2, Math.min(8, text.length)))}</button>
}
const Line = ({ text, hide }: { text: string; hide: boolean }) => <>{splitKeywords(text).map((part, i) => i % 2 ? <Keyword key={i} text={part} hide={hide} /> : <Rich key={i} text={part} />)}</>

function Quiz({ item }: { item: Topic['ox'][number] }) {
  const [pick, setPick] = useState<boolean | null>(null)
  return <li><p><Rich text={item.text} /></p><div className="inq-ox">{[true, false].map(v => <button key={String(v)} className={pick === v ? (v === item.right ? 'right' : 'wrong') : ''} aria-pressed={pick === v} onClick={() => setPick(v)}>{v ? 'O' : 'X'}</button>)}
    {pick !== null && <span role="status"><b>{pick === item.right ? '맞았어요' : `정답은 ${item.right ? 'O' : 'X'}`}</b> <Rich text={item.why} /></span>}</div></li>
}

function Example({ item }: { item: NonNullable<Topic['example']> }) {
  const [open, setOpen] = useState(false)
  return <><h3>바로 풀어 보기</h3><p className="inq-example"><Rich text={item.q} /> {open ? <span role="note"><Rich text={item.step} /> <b>답 <Rich text={item.answer} /></b></span> : <button onClick={() => setOpen(true)}>풀이와 답</button>}</p></>
}

const LEVELS = ['', '기본', '실전', '실전', '심화', '최상위']
function DrillItem({ item }: { item: Drill }) {
  const [open, setOpen] = useState(false)
  return <li><p><b>{LEVELS[item.level]}</b> <Rich text={item.main.ask} /></p>{open
    ? <div role="note"><p><b>단서</b> <Rich text={item.clue} /></p><p><Rich text={item.first} /></p><p><Rich text={item.main.solution} /></p><p><b>다시 풀기</b> <Rich text={item.again.ask} /></p><p><Rich text={item.again.solution} /></p></div>
    : <button onClick={() => setOpen(true)}>단서와 풀이</button>}</li>
}

export function TopicCard({ topic, hide, figures, drills = [] }: { topic: Topic; hide: boolean; figures: Figure[]; drills?: Drill[] }) {
  const [head, ...rows] = topic.table
  return <article className="work-panel inq-topic" id={topic.id}>
    <p className="kicker">{topic.book} · {topic.unit}</p><h2>{topic.title}</h2><p className="inq-line"><Rich text={topic.line} /></p>
    <ul className="inq-points">{topic.points.map(p => <li key={p}><Line text={p} hide={hide} /></li>)}</ul>
    {figures.map(f => <figure key={f.bank_key}><img src={f.variant?.image} alt={f.variant?.caption || topic.title} loading="lazy" /><figcaption>{f.variant?.caption} <small>그림 출처: {f.source_label}</small></figcaption></figure>)}
    {head && <div className="inq-scroll"><table><thead><tr>{head.map((c, i) => <th key={i}><Rich text={c} /></th>)}</tr></thead><tbody>{rows.map((r, i) => <tr key={i}>{r.map((c, j) => j ? <td key={j}><Line text={c} hide={hide} /></td> : <th key={j}><Rich text={c} /></th>)}</tr>)}</tbody></table></div>}
    {topic.example && <Example item={topic.example} />}
    <h3>자주 틀리는 곳</h3><ul className="inq-points inq-trap">{topic.traps.map(t => <li key={t}><Line text={t} hide={false} /></li>)}</ul>
    {topic.exam && <><h3>시험에 나오는 꼴</h3><p className="inq-line">{topic.exam}</p></>}
    <h3>O·X로 확인</h3><ol className="inq-quiz">{topic.ox.map(o => <Quiz key={o.text} item={o} />)}</ol>
    {drills.length > 0 && <><h3>코디와 연습</h3><ol className="inq-quiz inq-drill">{drills.map(d => <DrillItem key={d.id} item={d} />)}</ol></>}
  </article>
}

export default function InquiryWiki({ onNavigate }: { onNavigate: (page: Page) => void }) {
  const [subject, setSubject] = useState('science')
  const [unit, setUnit] = useState('')
  const [q, setQ] = useState('')
  const [hide, setHide] = useState(false)
  const [figures, setFigures] = useState<Figure[]>([])
  const [drills, setDrills] = useState<{ items: Drill[]; mathml: Record<string, string> }>({ items: [], mathml: {} })
  const [math, setMath] = useState<{ topics: Topic[]; mathml: Record<string, string> }>({ topics: [], mathml: {} })
  useEffect(() => {
    if (subject === 'math') import('../data/math-coach.json').then(m => setDrills(m.default as unknown as typeof drills)).catch(() => undefined)
    if (subject === 'math') import('../data/inquiry-math.json').then(m => setMath(m.default as unknown as typeof math)).catch(() => undefined)
  }, [subject])
  const mine = useMemo(() => subject === 'math' ? math.topics : ALL.filter(t => t.subject === subject), [subject, math])
  const units = [...new Set(mine.map(t => `${t.book} ${t.unit}`))]
  const active = units.includes(unit) ? unit : units[0] || ''
  const shown = q.trim() ? findTopics(mine, q) : mine.filter(t => `${t.book} ${t.unit}` === active)
  useEffect(() => {
    setFigures([])
    let on = true
    api(`csat/bank/items?limit=200&type_name=${encodeURIComponent(figureType(subject))}`).then(r => r.ok ? r.json() : { items: [] })
      .then(d => { if (on) setFigures((d.items || []).filter((f: Figure) => f.variant?.image?.startsWith('data:image/'))) }).catch(() => undefined)
    return () => { on = false }
  }, [subject])
  const mathml = useMemo(() => ({ ...math.mathml, ...drills.mathml }), [math, drills])
  return <MathMl.Provider value={mathml}><section className="naesin-v1 inq">
    <header>
      <div role="group" aria-label="Wiki 섹션">
        <button className="btn-ghost" onClick={() => onNavigate('state')}>[내신 Wiki]</button>
        <button className="btn-ghost" onClick={() => onNavigate('csatwiki')}>[수능영어 Wiki]</button>
        <button className="btn-ghost" disabled style={{ fontWeight: 700 }}>[국어·수학·사회·과학 Wiki]</button>
      </div>
      <h1>국어·수학·통합사회·통합과학 정리</h1>
      <p>단원 순서로 꼭 알아야 할 내용만 모았습니다. 고1 내신과 수능 준비에 함께 씁니다. 물리학·화학·생명과학·지구과학은 고2·3 내신용입니다.</p>
    </header>
    <nav className="provider-tabs" aria-label="과목">{SUBJECTS.map(([id, label]) => <button key={id} className={subject === id ? 'active' : ''} onClick={() => { setSubject(id); setUnit(''); setQ('') }}>{label}</button>)}</nav>
    <div className="inq-tools">
      <label>단원<select value={active} onChange={e => { setUnit(e.target.value); setQ('') }}>{units.map(u => <option key={u}>{u}</option>)}</select></label>
      <label>찾기<input value={q} onChange={e => setQ(e.target.value)} placeholder="음운 변동, 판별식, 엘니뇨" /></label>
      <button className={hide ? 'active' : ''} aria-pressed={hide} onClick={() => setHide(v => !v)}>{hide ? '핵심어 보기' : '핵심어 가리고 외우기'}</button>
    </div>
    {shown.map(t => <TopicCard key={t.id} topic={t} hide={hide} figures={figures.filter(f => f.variant?.topic === t.id)} drills={drills.items.filter(d => d.topic === t.id)} />)}
    {!shown.length && (subject !== 'math' || math.topics.length > 0) && <div className="empty-state"><b>찾는 내용이 없습니다.</b><p>다른 낱말로 찾아 보세요.</p></div>}
  </section></MathMl.Provider>
}
