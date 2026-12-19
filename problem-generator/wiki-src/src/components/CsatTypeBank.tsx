import { useEffect, useState } from 'react'
import { api, apiUrl } from '../lib/api'

export type BankItem = {
  id: number; bank_key: string; type_name: string; hard: boolean; hard_reason: string; level: string
  source_label: string; other_sources: string[]; final_same: string; prompt: string; passage: string
  script: string; answer: string; has_audio: boolean
}
type BankSummary = { total: number; hard: number; types: { type_name: string; total: number; hard: number; scripts: number; audios: number }[] }

const PAGE = 50

/** 문항 목록 조회 주소를 만든다(유형·고난도·수준·찾기·쪽). */
export function bankQuery(filter: { type: string; hardOnly: boolean; level: string; q: string }, offset: number): string {
  const params = new URLSearchParams({ limit: String(PAGE), offset: String(offset) })
  if (filter.type) params.set('type_name', filter.type)
  if (filter.hardOnly) params.set('hard', 'true')
  if (filter.level) params.set('level', filter.level)
  if (filter.q.trim()) params.set('q', filter.q.trim())
  return `csat/bank/items?${params}`
}

export default function CsatTypeBank() {
  const [summary, setSummary] = useState<BankSummary | null>(null)
  const [type, setType] = useState('')
  const [hardOnly, setHardOnly] = useState(false)
  const [level, setLevel] = useState('')
  const [q, setQ] = useState('')
  const [search, setSearch] = useState('')
  const [items, setItems] = useState<BankItem[]>([])
  const [total, setTotal] = useState(0)
  const [notice, setNotice] = useState('')

  useEffect(() => {
    api('csat/bank/summary').then(r => r.ok ? r.json() : Promise.reject()).then(setSummary).catch(() => setNotice('문제은행 요약을 불러오지 못했습니다.'))
  }, [])

  const load = (offset: number) => api(bankQuery({ type, hardOnly, level, q: search }, offset))
    .then(r => r.ok ? r.json() : Promise.reject())
    .then((data: { total: number; items: BankItem[] }) => { setTotal(data.total); setItems(prev => offset ? [...prev, ...data.items] : data.items) })
    .catch(() => setNotice('문항을 불러오지 못했습니다.'))

  useEffect(() => { load(0) }, [type, hardOnly, level, search])

  return <article className="work-panel">
    <div className="panel-heading"><div>
      <p className="kicker">TYPE BANK · 원장 전용</p>
      <h2>⑥ 유형별 문제은행</h2>
      <p>하프·오답·학습지·수능완성·수능특강 문항을 유형별로 모은 칸입니다. 같은 지문은 하나로 합쳤고, 다른 문제지끼리 겹치거나 오답 모의고사에 나온 문항은 고난도로 표시합니다. 원장 작업 공간에만 저장됩니다.</p>
    </div></div>
    {notice && <div className="tool-notice" role="status">{notice}<button onClick={() => setNotice('')}>×</button></div>}
    {summary && <p>전체 {summary.total}문항 · 고난도 {summary.hard}문항</p>}
    <div className="provider-tabs" aria-label="유형 선택">
      <button className={type === '' ? 'active' : ''} onClick={() => setType('')}>전체</button>
      {summary?.types.map(row => <button key={row.type_name} className={type === row.type_name ? 'active' : ''} onClick={() => setType(row.type_name)}>{row.type_name} {row.total}</button>)}
    </div>
    <div role="group" aria-label="문항 거르기" style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'center', margin: '8px 0 14px' }}>
      <label><input type="checkbox" checked={hardOnly} onChange={e => setHardOnly(e.target.checked)} /> 고난도만</label>
      <select aria-label="수준" value={level} onChange={e => setLevel(e.target.value)}><option value="">모든 수준</option><option value="고2 수준">고2 수준</option></select>
      <input aria-label="찾기" placeholder="출처·발문·지문·대본 찾기" value={q} onChange={e => setQ(e.target.value)} onKeyDown={e => { if (e.key === 'Enter') setSearch(q) }} />
      <button className="btn-ghost" onClick={() => setSearch(q)}>찾기</button>
      <span>{total}문항</span>
    </div>
    <div className="csat-question-grid">{items.map(item => <article key={item.id}><div>
      <b>{item.type_name} · {item.source_label}</b>
      {item.hard && <span className="context-chip" style={{ fontSize: 11, marginLeft: 4, background: '#5c1f2e' }}>고난도{item.hard_reason ? ` · ${item.hard_reason}` : ''}</span>}
      {item.level && <span className="context-chip" style={{ fontSize: 11, marginLeft: 4 }}>{item.level}</span>}
      {item.other_sources.length > 0 && <p style={{ fontSize: 12 }}>같은 문항: {item.other_sources.join(' / ')}</p>}
      {item.final_same && <p style={{ fontSize: 12 }}>Final과 같음: {item.final_same}</p>}
      {item.prompt && <p>{item.prompt}</p>}
      {item.passage && <details><summary>지문·선택지</summary><p style={{ whiteSpace: 'pre-wrap' }}>{item.passage}</p></details>}
      {item.script && <details><summary>듣기 대본</summary><p style={{ whiteSpace: 'pre-wrap' }}>{item.script}</p></details>}
      {item.has_audio && <audio controls preload="none" src={apiUrl(`csat/bank/items/${item.id}/audio`)} aria-label={`${item.source_label} 듣기`} />}
    </div></article>)}</div>
    {!items.length && <div className="empty-state"><b>{summary?.total ? '조건에 맞는 문항이 없습니다.' : '아직 넣은 문항이 없습니다.'}</b></div>}
    {items.length < total && <button className="btn-ghost" onClick={() => load(items.length)}>더 보기</button>}
  </article>
}
