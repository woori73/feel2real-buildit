import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import '@testing-library/jest-dom/vitest'
import CsatTypeBank, { ChartView, VariantView, audioKey, chartMax, bankQuery, chunk, parseBankFile, plainMarks } from './CsatTypeBank'

const json = (body: unknown) => new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } })
const summary = { total: 2, hard: 1, types: [{ type_name: '듣기', total: 1, hard: 0, scripts: 1, audios: 1 }, { type_name: '빈칸', total: 1, hard: 1, scripts: 0, audios: 0 }] }
const listen = { id: 1, bank_key: 'k1', type_name: '듣기', hard: false, hard_reason: '', level: '', source_label: '수능특강 영어듣기 (26006-0002)', other_sources: [], final_same: '', prompt: '다음을 듣고, 목적을 고르시오.', passage: '', script: 'M: Attention, students.', answer: '', has_audio: true }
const blank = { ...listen, id: 2, bank_key: 'k2', type_name: '빈칸', hard: true, hard_reason: '중복', level: '고2 수준', source_label: '수능특강 Light 영어 (9664-0060)', other_sources: ['하프 3회 5번'], script: '', has_audio: false }

afterEach(() => { cleanup(); vi.unstubAllGlobals() })

describe('⑥ 유형별 문제은행', () => {
  it('bankQuery는 고른 조건만 주소에 담는다', () => {
    // given/when: 유형·고난도·수준·찾기를 고른다
    const url = bankQuery({ type: '빈칸', hardOnly: true, level: '고2 수준', q: ' mind ' }, 50)
    // then: 쪽 위치와 함께 조건이 모두 들어간다
    expect(url).toContain('type_name=%EB%B9%88%EC%B9%B8')
    expect(url).toContain('hard=true')
    expect(url).toContain('level=%EA%B3%A02+%EC%88%98%EC%A4%80')
    expect(url).toContain('q=mind')
    expect(url).toContain('offset=50')
    // and: 고르지 않은 조건은 빠진다
    expect(bankQuery({ type: '', hardOnly: false, level: '', q: '' }, 0)).toBe('csat/bank/items?limit=50&offset=0')
  })

  it('유형 탭·고난도·수준·대본·듣기 파일을 보여 주고 유형을 바꾸면 다시 부른다', async () => {
    // given: 요약과 문항 두 개
    const calls: string[] = []
    vi.stubGlobal('fetch', vi.fn(async (url: RequestInfo | URL) => {
      const u = String(url); calls.push(u)
      if (u.includes('/csat/bank/summary')) return json(summary)
      return json(u.includes('type_name=') ? { total: 1, items: [blank] } : { total: 2, items: [listen, blank] })
    }))
    // when: 화면을 연다
    const { container } = render(<CsatTypeBank />)
    // then: 유형 탭과 문항 표시가 보인다
    expect(await screen.findByRole('button', { name: '듣기 1' })).toBeInTheDocument()
    expect(await screen.findByText('듣기 · 수능특강 영어듣기 (26006-0002)')).toBeInTheDocument()
    expect(screen.getAllByText('고2 수준')).toHaveLength(2) // 수준 거르기 목록 + 문항 표시
    expect(screen.getByText('고난도 · 중복')).toBeInTheDocument()
    expect(screen.getByText('M: Attention, students.')).toBeInTheDocument()
    expect(container.querySelector('audio')?.getAttribute('src')).toBe('/problem-generator/wiki/api/csat/bank/items/1/audio')
    // when: 빈칸 탭을 누른다
    fireEvent.click(screen.getByRole('button', { name: '빈칸 1' }))
    // then: 그 유형으로 다시 불러 빈칸 문항만 남는다
    await waitFor(() => expect(calls.some(u => u.includes('type_name='))).toBe(true))
    await waitFor(() => expect(screen.queryByText('듣기 · 수능특강 영어듣기 (26006-0002)')).not.toBeInTheDocument())
  })
})

describe('⑥ 파일로 넣기 도우미', () => {
  it('parseBankFile은 배열과 {items} 모두 받고 다른 모양은 거부한다', () => {
    // given/when/then
    expect(parseBankFile('[{"bank_key":"a"}]')).toHaveLength(1)
    expect(parseBankFile('{"items":[{"bank_key":"a"},{"bank_key":"b"}]}')).toHaveLength(2)
    expect(() => parseBankFile('{"x":1}')).toThrow()
  })

  it('chunk는 500개씩 나눈다', () => {
    // given: 1,201개
    const items = Array.from({ length: 1201 }, (_, i) => i)
    // when
    const parts = chunk(items)
    // then: 500·500·201
    expect(parts.map(p => p.length)).toEqual([500, 500, 201])
  })

  it('audioKey는 zip 안 mp3 이름에서 key를 꺼내고 mp3가 아니면 null', () => {
    // given/when/then
    expect(audioKey('audio/서바이벌 12쪽 1번.mp3')).toBe('서바이벌 12쪽 1번')
    expect(audioKey('audio/__MACOSX/._a.mp3')).toBeNull()
    expect(audioKey('audio/readme.txt')).toBeNull()
    expect(audioKey('audio/')).toBeNull()
  })
})

describe('⑥ 변형·정답해설 보기', () => {
  it('plainMarks는 근거·신호·밑줄 표시를 지운다', () => {
    // given/when/then
    expect(plainMarks('[[근거]] {{But}} ① <u>word</u>')).toBe('근거 But ① word')
  })

  it('VariantView는 정답·전략·문장별 번역·선택지 이유를 보여 준다', () => {
    // given: 변형 하나
    const variant = { answer: '②', confidence: 'check', topic: '결론 먼저', strategy: ['[[Instead]]를 찾는다'],
      sentences: [{ label: '(A)', en: '{{Instead}}, announce it.', ko: '대신 밝혀라.' }],
      choices: [{ no: '②', text: '(B)-(A)-(C)', correct: true, reason: '지시어 연결' }] }
    // when
    render(<VariantView variant={variant} />)
    // then
    expect(screen.getByText('정답 ②')).toBeInTheDocument()
    expect(screen.getByText('확인 필요')).toBeInTheDocument()
    expect(screen.getByText('Instead를 찾는다')).toBeInTheDocument()
    expect(screen.getByText('대신 밝혀라.')).toBeInTheDocument()
    expect(screen.getByText('② (B)-(A)-(C) — 지시어 연결')).toBeInTheDocument()
  })

  it('chartMax는 가장 큰 값 위의 보기 좋은 눈금을 고른다', () => {
    // given: 최댓값 17인 막대 도표와 값이 없는 도표
    const chart = { kind: 'bar' as const, categories: ['18-34', '35-49'], series: [{ name: 'Men', values: [17, 10.5] }] }
    const empty = { kind: 'bar' as const, categories: [], series: [] }
    // when / then: 17 → 20, 빈 도표는 1
    expect(chartMax(chart)).toBe(20)
    expect(chartMax(empty)).toBe(1)
  })

  it('ChartView는 막대 도표를 SVG로, 표 도표를 표로 그린다', () => {
    // given: 막대 도표와 표 도표
    const bar = { kind: 'bar' as const, title: 'Fast Food Calories', unit: '%', categories: ['18-34', '35-49'],
      series: [{ name: 'Men', values: [17, 10.5] }, { name: 'Women', values: [16, 9.7] }] }
    const table = { kind: 'table' as const, title: 'Spending', categories: ['France'], series: [{ name: '2006', values: [52.6] }] }
    // when
    const { container } = render(<><ChartView chart={bar} /><ChartView chart={table} /></>)
    // then: 제목·막대 4개·범례·표 칸이 보인다
    expect(screen.getByRole('img', { name: 'Fast Food Calories' })).toBeInTheDocument()
    expect(container.querySelectorAll('svg rect')).toHaveLength(4 + 2)
    expect(screen.getByText('Women')).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: '52.6' })).toBeInTheDocument()
  })

  it('ChartView는 값이 없는(null) 칸의 막대를 그리지 않는다', () => {
    // given: 한 칸이 비어 있는 막대 도표
    const bar = { kind: 'bar' as const, title: 'Sports', categories: ['Golf', 'Yoga'], series: [{ name: 'Men', values: [12, null] }] }
    // when
    const { container } = render(<ChartView chart={bar} />)
    // then: 막대 1개 + 범례 1개만 그린다
    expect(container.querySelectorAll('svg rect')).toHaveLength(1 + 1)
  })

  it('VariantView는 도표 데이터가 있으면 도표를 함께 그린다', () => {
    // given: 도표가 붙은 변형
    const variant = { answer: '⑤', chart: { kind: 'bar' as const, title: 'Album Sales', categories: ['A'], series: [{ name: 'Sales', values: [5] }] } }
    // when
    render(<VariantView variant={variant} />)
    // then
    expect(screen.getByRole('img', { name: 'Album Sales' })).toBeInTheDocument()
  })
})
