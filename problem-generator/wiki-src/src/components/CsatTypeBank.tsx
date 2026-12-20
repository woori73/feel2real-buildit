import { useEffect, useState } from 'react'
import JSZip from 'jszip'
import { api, apiUrl } from '../lib/api'

export type BankItem = {
  id: number; bank_key: string; type_name: string; hard: boolean; hard_reason: string; level: string
  source_label: string; other_sources: string[]; final_same: string; prompt: string; passage: string
  script: string; answer: string; has_audio: boolean; variant?: BankVariant | null
}
/** 풀이전략에 맞춘 변형 문항 + 정답해설(문장별 번역·선택지별 이유). */
export type BankVariant = {
  prompt?: string; answer?: string; topic?: string; strategy?: string[]; key_vocab?: string[]; confidence?: string
  given?: { en: string; ko: string }[]
  sentences?: { label?: string; en: string; ko: string; vocab?: string[] }[]
  choices?: { no: string; text: string; correct?: boolean; trap?: string; reason?: string }[]
  chart?: BankChart | null
}
/** 도표 문항의 도표 데이터(묶음 막대 또는 표). */
export type BankChart = {
  kind: 'bar' | 'table'; title?: string; unit?: string; note?: string
  categories: string[]; series: { name: string; values: (number | null)[] }[]
}

const CHART_COLORS = ['#2563eb', '#f59e0b', '#10b981', '#ef4444', '#8b5cf6', '#64748b']

/** 막대 높이 계산용 눈금 최댓값(가장 큰 값 위로 보기 좋은 수). */
export function chartMax(chart: BankChart): number {
  const top = Math.max(0, ...chart.series.flatMap(s => s.values.filter((v): v is number => typeof v === 'number' && Number.isFinite(v))))
  if (top <= 0) return 1
  const step = 10 ** Math.floor(Math.log10(top))
  return Math.ceil(top / step * 2) / 2 * step
}

/** 도표를 묶음 막대(SVG) 또는 표로 그린다. */
export function ChartView({ chart }: { chart: BankChart }) {
  const head = <p style={{ margin: '4px 0', fontWeight: 600 }}>{chart.title}{chart.unit ? ` (${chart.unit})` : ''}</p>
  if (chart.kind === 'table') return <div style={{ overflowX: 'auto' }}>{head}
    <table style={{ borderCollapse: 'collapse', fontSize: 12 }}><thead><tr><th style={{ border: '1px solid #cbd5e1', padding: '2px 6px' }} />
      {chart.series.map(s => <th key={s.name} style={{ border: '1px solid #cbd5e1', padding: '2px 6px' }}>{s.name}</th>)}</tr></thead>
      <tbody>{chart.categories.map((c, i) => <tr key={c}><th style={{ border: '1px solid #cbd5e1', padding: '2px 6px', textAlign: 'left' }}>{c}</th>
        {chart.series.map(s => <td key={s.name} style={{ border: '1px solid #cbd5e1', padding: '2px 6px', textAlign: 'right' }}>{s.values[i]}</td>)}</tr>)}</tbody></table>
    {chart.note && <p style={{ fontSize: 11, color: '#64748b' }}>{chart.note}</p>}</div>
  const max = chartMax(chart), n = chart.series.length || 1, groupW = Math.max(40, n * 18 + 12)
  const W = 40 + chart.categories.length * groupW, H = 180, base = 150, plot = 130
  return <div style={{ overflowX: 'auto' }}>{head}
    <svg role="img" aria-label={chart.title || '도표'} width={W} height={H + 18} style={{ fontSize: 10 }}>
      {[0, 0.5, 1].map(t => <g key={t}><line x1={36} x2={W} y1={base - plot * t} y2={base - plot * t} stroke="#e2e8f0" />
        <text x={32} y={base - plot * t + 3} textAnchor="end">{+(max * t).toFixed(2)}</text></g>)}
      {chart.categories.map((c, i) => <g key={c}>
        {chart.series.map((s, j) => { const v = s.values[i], x = 40 + i * groupW + 6 + j * 18
          if (typeof v !== 'number') return null
          const h = plot * v / max
          return <g key={s.name}><rect x={x} y={base - h} width={14} height={h} fill={CHART_COLORS[j % CHART_COLORS.length]} />
            <text x={x + 7} y={base - h - 2} textAnchor="middle">{v}</text></g> })}
        <text x={40 + i * groupW + groupW / 2} y={base + 14} textAnchor="middle">{c}</text></g>)}
      {chart.series.map((s, j) => <g key={s.name}><rect x={40 + j * 90} y={H} width={10} height={10} fill={CHART_COLORS[j % CHART_COLORS.length]} />
        <text x={54 + j * 90} y={H + 9}>{s.name}</text></g>)}
    </svg>{chart.note && <p style={{ fontSize: 11, color: '#64748b' }}>{chart.note}</p>}</div>
}
type BankSummary = { total: number; hard: number; types: { type_name: string; total: number; hard: number; scripts: number; audios: number; variants?: number }[] }

/** 표시 기호([[근거]]·{{신호}}·<u>밑줄</u>)를 화면용 글로 바꾼다. */
export function plainMarks(text: string): string {
  return text.replace(/\[\[|\]\]|\{\{|\}\}/g, '').replace(/<\/?u>/g, '')
}

export function VariantView({ variant }: { variant: BankVariant }) {
  return <div style={{ fontSize: 13 }}>
    <p><b>정답 {variant.answer}</b>{variant.confidence === 'check' && <span className="context-chip" style={{ fontSize: 11, marginLeft: 4 }}>확인 필요</span>}</p>
    {variant.prompt && <p>{variant.prompt}</p>}
    {variant.topic && <p>주제: {variant.topic}</p>}
    {!!variant.strategy?.length && <ol>{variant.strategy.map((step, i) => <li key={i}>{plainMarks(step)}</li>)}</ol>}
    {variant.chart && <ChartView chart={variant.chart} />}
    {[...(variant.given || []), ...(variant.sentences || [])].map((s, i) => <p key={i} style={{ margin: '6px 0' }}>
      {'label' in s && s.label ? <b>{String(s.label)} </b> : null}{plainMarks(s.en)}<br /><span style={{ color: '#2563eb' }}>{s.ko}</span>
    </p>)}
    {!!variant.choices?.length && <ul style={{ listStyle: 'none', padding: 0 }}>{variant.choices.map(c => <li key={c.no} style={c.correct ? { color: '#b91c1c', fontWeight: 600 } : undefined}>
      {c.no} {plainMarks(c.text)}{c.reason ? ` — ${c.reason}` : ''}
    </li>)}</ul>}
    {!!variant.key_vocab?.length && <p>핵심 단어: {variant.key_vocab.join(' · ')}</p>}
  </div>
}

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

/** 문항 파일(JSON)을 읽는다. 배열 또는 {items:[…]} 모두 받는다. */
export function parseBankFile(text: string): Record<string, unknown>[] {
  const data = JSON.parse(text)
  const items = Array.isArray(data) ? data : data?.items
  if (!Array.isArray(items)) throw new Error('문항 목록을 찾지 못했습니다.')
  return items
}

/** 서버가 한 번에 받는 500개씩 나눈다. */
export function chunk<T>(items: T[], size = 500): T[][] {
  const out: T[][] = []
  for (let i = 0; i < items.length; i += size) out.push(items.slice(i, i + size))
  return out
}

/** zip 안 mp3 경로에서 문항 key(파일 이름)를 꺼낸다. mp3가 아니면 null. */
export function audioKey(path: string): string | null {
  const name = path.split('/').pop() || ''
  if (name.startsWith('.') || !/\.mp3$/i.test(name)) return null
  return name.replace(/\.mp3$/i, '').normalize('NFC')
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

  const [busy, setBusy] = useState('')
  const importFiles = async (files: File[]) => {
    const ordered = [...files].sort((a, b) => Number(a.name.endsWith('.zip')) - Number(b.name.endsWith('.zip')))
    let created = 0, updated = 0, audios = 0
    const missing: string[] = []
    try {
      for (const file of ordered) {
        if (/\.json$/i.test(file.name)) {
          const parts = chunk(parseBankFile(await file.text()))
          for (const [index, part] of parts.entries()) {
            setBusy(`문항 넣는 중 ${index + 1}/${parts.length}`)
            const res = await api('csat/bank/items', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ items: part }) })
            if (!res.ok) throw new Error(res.status === 403 ? '원장 계정으로 로그인해야 넣을 수 있습니다.' : `문항 넣기 실패 (${res.status})`)
            const r = await res.json(); created += r.created; updated += r.updated
          }
        } else if (/\.zip$/i.test(file.name)) {
          const zip = await JSZip.loadAsync(file)
          const entries = Object.values(zip.files).filter(entry => !entry.dir && audioKey(entry.name))
          for (const [index, entry] of entries.entries()) {
            const key = audioKey(entry.name) as string
            setBusy(`듣기 파일 넣는 중 ${index + 1}/${entries.length}`)
            const form = new FormData()
            form.append('file', new Blob([await entry.async('arraybuffer')], { type: 'audio/mpeg' }), `${key}.mp3`)
            const res = await api(`csat/bank/audio?bank_key=${encodeURIComponent(key)}`, { method: 'PUT', body: form })
            if (res.ok) audios += 1
            else if (res.status === 404) missing.push(key)
            else throw new Error(res.status === 403 ? '원장 계정으로 로그인해야 넣을 수 있습니다.' : `듣기 파일 넣기 실패 (${res.status})`)
          }
        }
      }
      setNotice(`새 문항 ${created} · 바뀐 문항 ${updated} · 듣기 파일 ${audios}${missing.length ? ` · 맞는 문항 없음 ${missing.length} (${missing.slice(0, 3).join(', ')})` : ''}`)
      api('csat/bank/summary').then(r => r.ok ? r.json() : null).then(data => data && setSummary(data))
      load(0)
    } catch (error) {
      setNotice(error instanceof Error ? error.message : '파일을 넣지 못했습니다.')
    } finally { setBusy('') }
  }

  return <article className="work-panel">
    <div className="panel-heading"><div>
      <p className="kicker">TYPE BANK · 원장 전용</p>
      <h2>⑥ 유형별 문제은행</h2>
      <p>하프·오답·학습지·수능완성·수능특강 문항을 유형별로 모은 칸입니다. 같은 지문은 하나로 합쳤고, 다른 문제지끼리 겹치거나 오답 모의고사에 나온 문항은 고난도로 표시합니다. 원장 작업 공간에만 저장됩니다.</p>
    </div></div>
    {notice && <div className="tool-notice" role="status">{notice}<button onClick={() => setNotice('')}>×</button></div>}
    {summary && <p>전체 {summary.total}문항 · 고난도 {summary.hard}문항 · 변형·해설 {summary.types.reduce((sum, row) => sum + (row.variants || 0), 0)}문항</p>}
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
      <label className="btn-ghost" style={{ cursor: 'pointer' }}>{busy || '파일로 넣기 (문항 .json · 듣기 .zip)'}<input type="file" accept=".json,.zip" multiple hidden disabled={!!busy} aria-label="문제은행 파일" onChange={e => { const files = Array.from(e.target.files || []); e.target.value = ''; if (files.length) importFiles(files) }} /></label>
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
      {item.variant && <details><summary>변형·정답해설</summary><VariantView variant={item.variant} /></details>}
      {item.has_audio && <audio controls preload="none" src={apiUrl(`csat/bank/items/${item.id}/audio`)} aria-label={`${item.source_label} 듣기`} />}
    </div></article>)}</div>
    {!items.length && <div className="empty-state"><b>{summary?.total ? '조건에 맞는 문항이 없습니다.' : '아직 넣은 문항이 없습니다.'}</b></div>}
    {items.length < total && <button className="btn-ghost" onClick={() => load(items.length)}>더 보기</button>}
  </article>
}
