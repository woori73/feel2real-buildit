import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { api } from '../lib/api'
import { textbookShelves } from '../lib/originalLibraryBooks'
import '../styles/original-library.css'

const grades = ['중1', '중2', '중3', '고1', '고2', '고3'] as const
const subjects = ['영어', '수학'] as const
const kinds = ['교과서 원문', '모의고사 원본', '단원별 문제'] as const
const formats = '.pdf,.hwp,.hwpx,.doc,.docx,.html,.htm'
const examYears = Array.from({ length: 9 }, (_, index) => String(2026 - index))
const collator = new Intl.Collator('ko', { numeric: true })

type Grade = typeof grades[number]
type Subject = typeof subjects[number]
type Kind = typeof kinds[number]
type Shelf = { grade: Grade; subject: Subject; kind: Kind; book: string; year: string }
type Original = {
  id: number
  grade: string
  publisher: string
  lesson: string
  title: string
  tags: string
  original_name: string
}

const collectionTag = (shelf: Shelf) => `내신위키:${shelf.subject}:${shelf.kind}`

function displayBook(subject: Subject, kind: Kind, book: string) {
  if (subject === '수학' && kind === '단원별 문제' && book === '공통수학1 · EXAM4YOU') return '공통수학1'
  return book
}

const isHighEnglishExam = ({ grade, subject, kind }: Shelf) =>
  grade.startsWith('고') && subject === '영어' && kind === '모의고사 원본'
const examYear = (lesson: string) => lesson.match(/^(\d{4})(?=년|[\s./-]|$)/)?.[1]
const isListening = (row: Original) => /\.mp3$/i.test(row.original_name)

function readShelf(): Shelf {
  const query = new URLSearchParams(window.location.search)
  const subject = subjects.find(subject => subject === query.get('subject')) ?? '영어'
  const kind = kinds.find(kind => kind === query.get('kind') && (subject === '수학' || kind !== '단원별 문제')) ?? '교과서 원문'
  const book = displayBook(subject, kind, query.get('book') ?? '')
  const year = query.get('year') ?? ''
  return {
    grade: grades.find(grade => grade === query.get('grade')) ?? '중1',
    subject,
    kind,
    book,
    year: year === 'all' || examYears.includes(year) ? year : book ? 'all' : examYears[0],
  }
}

function shelfUrl(shelf: Shelf) {
  const url = new URL(window.location.href)
  url.searchParams.set('section', 'originals')
  for (const key of ['subject', 'grade', 'kind', 'book'] as const) {
    if (shelf[key]) url.searchParams.set(key, shelf[key])
    else url.searchParams.delete(key)
  }
  if (isHighEnglishExam(shelf)) url.searchParams.set('year', shelf.year)
  else url.searchParams.delete('year')
  return url
}

function matchesShelf(row: Original, shelf: Shelf) {
  if (!row.original_name || !row.publisher || !row.lesson) return false
  if (row.tags === collectionTag(shelf)) {
    return row.grade === shelf.grade
      && (!isHighEnglishExam(shelf) || shelf.year === 'all' || examYear(row.lesson) === shelf.year)
  }
  // Older English entries share storage with worksheets. Only match explicitly named originals.
  if (shelf.subject !== '영어' || shelf.kind !== '교과서 원문' || row.tags.startsWith('내신위키:')) return false
  const grade = row.grade.match(/^([중고][1-3])(?:\s|$)/)?.[1]
  const descriptors = `${row.title} ${row.original_name}`
  const originalLabel = /(?:^|[\s_])(?:(?:교과서\s*)?본문(?:[\s_]*(?:원문|원본))?|교과서\s*원문)$/
  return grade === shelf.grade
    && !/워크북|해석|분석|변형|문제|정답|해설|내용정리|어휘|어법/.test(descriptors)
    && [row.title, row.original_name.replace(/\.[^.]+$/, '')].some(label => originalLabel.test(label.trim()))
}

function groupBy(rows: Original[], key: 'publisher' | 'lesson', labels: readonly string[] = []) {
  const groups = new Map<string, Original[]>(labels.map(label => [label, []]))
  for (const row of rows) {
    const group = groups.get(row[key])
    if (group) group.push(row)
    else groups.set(row[key], [row])
  }
  return [...groups.entries()].sort(([left], [right]) => collator.compare(left, right))
}

async function uploadError(response: Response) {
  const body = await response.json().catch(() => null)
  return typeof body?.detail === 'string' ? body.detail : `서버 응답 ${response.status}`
}

export default function OriginalLibrary() {
  const [shelf, setShelf] = useState(readShelf)
  const [rows, setRows] = useState<Original[]>([])
  const [loading, setLoading] = useState(true)
  const [listError, setListError] = useState(false)
  const [notice, setNotice] = useState('')
  const [failedFiles, setFailedFiles] = useState<File[]>([])
  const [busy, setBusy] = useState(false)
  const [refresh, setRefresh] = useState(0)
  const submitting = useRef(false)
  const isBook = shelf.kind !== '모의고사 원본'
  const examArchive = isHighEnglishExam(shelf)
  const bookLabel = isBook ? '교과서·출판사(저자)' : '시험명'
  const unitLabel = isBook ? '단원' : '시행 연도·월'
  const bookLabels = isBook ? textbookShelves[`${shelf.subject}:${shelf.grade}`] : examArchive
    ? (shelf.grade === '고3' ? ['전국연합학력평가', '수능 모의평가'] : ['전국연합학력평가'])
    : undefined
  const shelfRows = rows.filter(row => matchesShelf(row, shelf)).map(row => ({
    ...row,
    publisher: displayBook(shelf.subject, shelf.kind, row.publisher),
  }))
  const groups = groupBy(shelfRows, 'publisher', bookLabels)
  const activeBook = groups.find(([name]) => name === shelf.book)
  const units = groupBy(activeBook?.[1] ?? [], 'lesson')

  useEffect(() => {
    const controller = new AbortController()
    setLoading(true)
    setListError(false)
    api('textbook-materials', { signal: controller.signal })
      .then(async response => {
        if (!response.ok) throw new Error()
        const materials: Original[] = await response.json()
        if (!controller.signal.aborted) setRows(materials)
      })
      .catch(() => { if (!controller.signal.aborted) setListError(true) })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [refresh])

  function navigate(next: Shelf) {
    if (submitting.current) return
    window.history.replaceState(window.history.state, '', shelfUrl(next))
    setShelf(next)
    setNotice('')
    setFailedFiles([])
  }

  async function download(row: Original) {
    try {
      const response = await api(`textbook-materials/${row.id}/original`)
      if (!response.ok) throw new Error()
      const url = URL.createObjectURL(await response.blob())
      const link = document.createElement('a')
      link.href = url
      link.download = row.original_name
      link.click()
      window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch {
      setNotice(`${row.original_name} 다운로드에 실패했습니다.`)
    }
  }

  async function upload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting.current) return
    const form = event.currentTarget
    const values = new FormData(form)
    const book = displayBook(shelf.subject, shelf.kind, shelf.book || String(values.get('book') ?? '').trim())
    const year = String(values.get('examYear') ?? '')
    const month = String(values.get('examMonth') ?? '')
    const unit = examArchive
      ? (examYears.includes(year) && /^(?:[1-9]|1[0-2])$/.test(month) ? `${year}년 ${month}월` : '')
      : String(values.get('unit') ?? '').trim()
    const files = values.getAll('files').filter((file): file is File => file instanceof File && !!file.name)
    const queue = files.length ? files : failedFiles
    if (!book || !unit || !queue.length) {
      setNotice(`${bookLabel}, ${unitLabel}, 원본 파일을 확인해 주세요.`)
      return
    }

    submitting.current = true
    setBusy(true)
    setNotice(`원본 파일 ${queue.length}개 저장 중…`)
    const saved: Original[] = []
    const failed: File[] = []
    const errors: string[] = []
    for (const file of queue) {
      const data = new FormData()
      data.set('grade', shelf.grade)
      data.set('publisher', book)
      data.set('lesson', unit)
      data.set('title', file.name.replace(/\.[^.]+$/, ''))
      data.set('tags', collectionTag(shelf))
      data.set('file', file)
      try {
        const response = await api('textbook-materials', { method: 'POST', body: data })
        if (!response.ok) throw new Error(await uploadError(response))
        saved.push(await response.json() as Original)
      } catch (error) {
        failed.push(file)
        errors.push(`${file.name} (${error instanceof Error ? error.message : '저장 실패'})`)
      }
    }
    const fileInput = form.elements.namedItem('files') as HTMLInputElement
    fileInput.value = ''
    setFailedFiles(failed)
    if (saved.length) {
      setRows(previous => [...previous.filter(row => !saved.some(item => item.id === row.id)), ...saved])
      setRefresh(value => value + 1)
      if (!failed.length && (!shelf.book || (examArchive && shelf.year !== year))) {
        const destination = { ...shelf, book, year: examArchive ? year : shelf.year }
        window.history.replaceState(window.history.state, '', shelfUrl(destination))
        setShelf(destination)
      }
    }
    setNotice(`원본 ${saved.length}개 저장${failed.length ? `, 실패 ${failed.length}개 · ${errors.join(' / ')}` : ' 완료'}.`)
    setBusy(false)
    submitting.current = false
  }

  function fileList(materials: Original[]) {
    if (!materials.length) return <p>등록된 파일 없음</p>
    return <ul>{materials.map(row => <li key={row.id}>
      <span>{row.original_name}</span>
      <button type="button" onClick={() => void download(row)} aria-label={`${row.original_name} 다운로드`}>다운로드</button>
    </li>)}</ul>
  }

  return <div className="original-library">
    <header className="original-library-header">
      <h2>원문 자료실</h2>
      <div className="original-filters">
        <fieldset disabled={busy}>
          <legend>과목</legend>
          {subjects.map(subject => <button type="button" key={subject} aria-pressed={shelf.subject === subject} onClick={() => navigate({ ...shelf, subject, book: '', kind: subject === '영어' && shelf.kind === '단원별 문제' ? '교과서 원문' : shelf.kind })}>{subject}</button>)}
        </fieldset>
        <fieldset disabled={busy}>
          <legend>학년</legend>
          {grades.map(grade => <button type="button" key={grade} aria-pressed={shelf.grade === grade} onClick={() => navigate({ ...shelf, grade, book: '' })}>{grade}</button>)}
        </fieldset>
        <fieldset disabled={busy}>
          <legend>자료</legend>
          {kinds.filter(kind => shelf.subject === '수학' || kind !== '단원별 문제').map(kind => <button type="button" key={kind} aria-pressed={shelf.kind === kind} onClick={() => navigate({ ...shelf, kind, book: '' })}>{kind}</button>)}
        </fieldset>
      </div>
      {examArchive && <div className="original-exam-years">
        <label>시행연도 <select value={shelf.year} disabled={busy} onChange={event => navigate({ ...shelf, year: event.target.value })}>
          {examYears.map(year => <option key={year} value={year}>{year}년</option>)}
          <option value="all">전체</option>
        </select></label>
        <a href={`https://www.ebsi.co.kr/ebs/xip/xipc/previousPaperList.ebs?targetCd=D${shelf.grade.slice(1)}00`} target="_blank" rel="noopener noreferrer">EBSi 기출문제</a>
      </div>}
    </header>
    <section aria-labelledby="original-shelf-heading" className="original-shelf">
      {shelf.book && <button type="button" className="original-back" disabled={busy} onClick={() => navigate({ ...shelf, book: '' })}>← {isBook ? '교과서 목록' : '시험 목록'}</button>}
      <h3 id="original-shelf-heading">{shelf.grade} {shelf.subject} · {shelf.book || shelf.kind}</h3>
      {loading ? <p role="status">원문 목록을 불러오는 중입니다.</p> : listError ? <p role="alert">원문 목록을 불러오지 못했습니다. <button type="button" onClick={() => setRefresh(value => value + 1)}>다시 불러오기</button></p> : shelf.book ? (
        units.length ? <div className="original-units">{units.map(([unit, materials]) => <section className="original-unit" key={unit}>
          <h4>{unit}</h4>
          {examArchive ? <div className="original-exam-files">
            <div><h5>문제지 원문</h5>{fileList(materials.filter(row => !isListening(row)))}</div>
            <div><h5>듣기 음원</h5>{fileList(materials.filter(isListening))}</div>
          </div> : fileList(materials)}
        </section>)}</div> : <p>{examArchive ? '등록된 문제지 또는 듣기 음원이 없습니다.' : '등록된 원문 파일이 없습니다.'}</p>
      ) : groups.length ? (
        <div className="original-books">{groups.map(([book, materials]) => <button type="button" key={book} disabled={busy} onClick={() => navigate({ ...shelf, book })}>
          <b>{book}</b><span>{examArchive
            ? `문제지 ${materials.filter(row => !isListening(row)).length}개 · 듣기 ${materials.filter(isListening).length}개`
            : materials.length ? `파일 ${materials.length}개` : '등록된 파일 없음'}</span>
        </button>)}</div>
      ) : <p>등록된 원문 파일이 없습니다.</p>}
    </section>
    <details className="original-upload" key={`${shelf.grade}:${shelf.kind}:${shelf.subject}:${shelf.book}:${examArchive ? shelf.year : ''}`}>
      <summary>원문 파일 등록</summary>
      <form onSubmit={event => void upload(event)}>
        <p>내신위키에 올릴 수 있는 원본 파일을 선택하세요.</p>
        <fieldset disabled={busy}>
          {!shelf.book && <label>{bookLabel}<input name="book" required maxLength={180} list="original-book-options" placeholder={isBook ? '예: 공통영어1 · 동아(이병민)' : '예: 전국연합학력평가'} />
            <datalist id="original-book-options">{groups.map(([book]) => <option key={book} value={book} />)}</datalist>
          </label>}
          {examArchive ? <>
            <label>등록 시행연도 <select name="examYear" defaultValue={shelf.year === 'all' ? examYears[0] : shelf.year} required>
              {examYears.map(year => <option key={year} value={year}>{year}년</option>)}
            </select></label>
            <label>시행 월 <select name="examMonth" defaultValue="" required>
              <option value="" disabled>월 선택</option>
              {Array.from({ length: 12 }, (_, index) => index + 1).map(month => <option key={month} value={month}>{month}월</option>)}
            </select></label>
          </> : <label>{unitLabel}<input name="unit" required maxLength={120} placeholder={isBook ? '예: 4과 또는 Ⅰ. 수와 연산' : '예: 2026년 10월'} /></label>}
          <label>{examArchive ? '문제지·듣기 파일' : '원본 파일'} <input type="file" name="files" accept={examArchive ? `${formats},.mp3` : formats} multiple /></label>
          <button type="submit">{busy ? '저장 중…' : failedFiles.length ? '파일 저장 / 실패 파일 재시도' : '원본 저장'}</button>
        </fieldset>
      </form>
    </details>
    {notice && <p className="original-notice" role="status">{notice}</p>}
  </div>
}
