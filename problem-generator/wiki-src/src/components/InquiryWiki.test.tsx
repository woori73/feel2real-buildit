import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import '@testing-library/jest-dom/vitest'
import topics from '../data/inquiry.json'
import math from '../data/inquiry-math.json'
import coach from '../data/math-coach.json'
import InquiryWiki, { TopicCard, figureType, findTopics, splitKeywords, splitMath, type Topic } from './InquiryWiki'

const stub = (items: unknown[] = []) => vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ items }), { status: 200, headers: { 'Content-Type': 'application/json' } })))
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

describe('국어·수학·통합사회·통합과학 Wiki', () => {
  it('핵심어 표시로 글을 나누고 낱말로 찾는다', () => {
    // given / when / then
    expect(splitKeywords('물은 [[삼투]]로 간다')).toEqual(['물은 ', '삼투', '로 간다'])
    expect(findTopics(topics as Topic[], '엘니뇨').map(t => t.title)).toContain('기후 변화와 지구 환경')
    expect(figureType('social')).toBe('통합사회 그림')
  })

  it('자료는 주제마다 정리·확인 문제·까닭을 모두 갖춘다', () => {
    // given
    const list = [...topics, ...math.topics] as Topic[]
    // when / then
    expect(new Set(list.map(t => t.id)).size).toBe(list.length)
    list.forEach(t => {
      expect(t.points.length).toBeGreaterThan(2)
      expect(t.points.some(p => splitKeywords(p).length > 1)).toBe(true)
      expect(t.ox.every(o => o.why.length > 5)).toBe(true)
      expect(new Set(t.table.map(r => r.length)).size).toBeLessThanOrEqual(1)
    })
  })

  it('핵심어를 가렸다가 누르면 보이고, O·X를 고르면 까닭이 나온다', () => {
    // given
    stub(); render(<InquiryWiki onNavigate={() => undefined} />)
    // when: 가리기
    fireEvent.click(screen.getByText('핵심어 가리고 외우기'))
    // then: 가려졌다가 누른 말만 보인다
    expect(screen.queryByText('유도량', { selector: 'mark' })).toBeNull()
    const before = screen.getAllByLabelText('가린 말 보기').length
    fireEvent.click(screen.getAllByLabelText('가린 말 보기')[0])
    expect(screen.getAllByLabelText('가린 말 보기').length).toBe(before - 1)
    // when: 첫 문제에 틀린 답
    fireEvent.click(screen.getAllByText('X', { selector: 'button' })[0])
    // then
    expect(screen.getByRole('status')).toHaveTextContent('정답은 O')
  })

  it('원장 작업 공간에 그림이 있으면 해당 주제에 출처와 함께 보인다', async () => {
    // given
    stub([{ bank_key: 'f1', source_label: '교재 6쪽', variant: { topic: 'science-01', caption: '기본량', image: 'data:image/webp;base64,AA' } }, { bank_key: 'f2', source_label: 'x', variant: { topic: 'science-01', image: 'https://evil.test/a.png' } }])
    // when
    render(<InquiryWiki onNavigate={() => undefined} />)
    // then
    await waitFor(() => expect(screen.getByAltText('기본량')).toBeInTheDocument())
    expect(screen.getByText(/교재 6쪽/)).toBeInTheDocument()
    expect(document.querySelectorAll('figure').length).toBe(1)
  })

  it('수학 자료의 수식은 빠짐없이 MathML로 만들어져 있고 보기 문제에 답이 있다', () => {
    // given
    const table = math.mathml as Record<string, string>
    const words = (v: unknown): string[] => typeof v === 'string' ? [v] : v && typeof v === 'object' ? Object.values(v).flatMap(words) : []
    // when
    const missing = math.topics.flatMap(t => words(t)).flatMap(w => splitMath(w).filter((_, i) => i % 2)).filter(f => !table[f])
    // then
    expect(missing).toEqual([])
    expect(math.topics.every(t => t.example.q && t.example.answer)).toBe(true)
  })

  it('수학을 고르면 수식이 그려지고, 풀이와 답은 눌러야 보인다', async () => {
    // given
    stub(); render(<InquiryWiki onNavigate={() => undefined} />)
    // when
    fireEvent.click(screen.getByText('수학', { selector: 'button' }))
    // then
    await waitFor(() => expect(screen.getByText('다항식의 연산과 곱셈 공식')).toBeInTheDocument())
    expect(document.querySelectorAll('math').length).toBeGreaterThan(10)
    expect(screen.queryByRole('note')).toBeNull()
    fireEvent.click(screen.getAllByText('풀이와 답')[0])
    expect(screen.getByRole('note')).toHaveTextContent('답')
  })

  it('국어를 고르면 국어 단원이 보인다', () => {
    // given
    stub(); render(<InquiryWiki onNavigate={() => undefined} />)
    // when
    fireEvent.click(screen.getByText('국어', { selector: 'button' }))
    // then
    expect(screen.getByText('독서론')).toBeInTheDocument()
  })

  it('given 과학 선택 과목, when 과목을 고르면, then 성취기준과 시험에 나오는 꼴을 갖춘 정리가 보인다', () => {
    // given
    const added = (topics as (Topic & { code?: string })[]).filter(t => ['physics', 'chemistry', 'biology', 'earth'].includes(t.subject))
    stub(); render(<InquiryWiki onNavigate={() => undefined} />)
    // when
    fireEvent.click(screen.getByText('생명과학', { selector: 'button' }))
    // then
    expect(added.every(t => /^12(물리|화학|생과|지구)0\d-0\d$/.test(t.code || '') && t.exam)).toBe(true)
    expect(new Set(added.map(t => t.code)).size).toBe(68)
    expect(screen.getByText('바이러스와 생물')).toBeInTheDocument()
    expect(screen.getAllByText('시험에 나오는 꼴').length).toBeGreaterThan(3)
  })
})

describe('코디와 연습 문항', () => {
  it('given 연습 문항, when 수식을 모으면, then 모두 그려진 수식이 있고 단원도 실제로 있다', () => {
    // given
    const ids = new Set((math.topics as { id: string }[]).map(t => t.id))
    const table = coach.mathml as Record<string, string>
    // when
    const texts = coach.items.flatMap(i => [i.clue, i.first, i.conceptHint, ...i.concepts, ...[i.main, i.again].flatMap(t => [t.ask, t.solution, ...t.slips.map(s => s.say)])])
    const missing = texts.flatMap(t => splitMath(t).filter((_, i) => i % 2)).filter(m => !table[m])
    // then
    expect(missing).toEqual([])
    expect(coach.items.filter(i => !ids.has(i.topic))).toEqual([])
  })

  it('given 연습 문항이 있는 단원, when 풀이를 누르면, then 단서와 다시 풀 문제가 보인다', () => {
    // given
    const topic = (math.topics as unknown as Topic[])[5]
    const drill = coach.items.filter(i => i.topic === topic.id).slice(0, 1)
    render(<TopicCard topic={topic} hide={false} figures={[]} drills={drill} />)
    // when
    fireEvent.click(screen.getByText('단서와 풀이'))
    // then
    expect(screen.getByText('다시 풀기')).toBeInTheDocument()
  })
})
