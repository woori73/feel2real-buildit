import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import '@testing-library/jest-dom/vitest'
import topics from '../data/inquiry.json'
import InquiryWiki, { figureType, findTopics, splitKeywords, type Topic } from './InquiryWiki'

const stub = (items: unknown[] = []) => vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ items }), { status: 200, headers: { 'Content-Type': 'application/json' } })))
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

describe('통합사회·통합과학 Wiki', () => {
  it('핵심어 표시로 글을 나누고 낱말로 찾는다', () => {
    // given / when / then
    expect(splitKeywords('물은 [[삼투]]로 간다')).toEqual(['물은 ', '삼투', '로 간다'])
    expect(findTopics(topics as Topic[], '엘니뇨').map(t => t.title)).toContain('기후 변화와 지구 환경')
    expect(figureType('social')).toBe('통합사회 그림')
  })

  it('자료는 주제마다 정리·확인 문제·까닭을 모두 갖춘다', () => {
    // given
    const list = topics as Topic[]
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
})
