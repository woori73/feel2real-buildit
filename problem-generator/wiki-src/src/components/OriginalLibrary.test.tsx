import { afterEach, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import '@testing-library/jest-dom/vitest'
import OriginalLibrary from './OriginalLibrary'
import { api } from '../lib/api'

vi.mock('../lib/api', () => ({ api: vi.fn() }))

afterEach(() => {
  cleanup()
  window.history.replaceState({}, '', '/')
})

it('given 출처가 포함된 예전 링크 when 고1 수학 단원별 문제를 열면 then 공통수학1 아래 자료를 모두 표시한다', async () => {
  const query = new URLSearchParams({
    subject: '수학',
    grade: '고1',
    kind: '단원별 문제',
    book: '공통수학1 · EXAM4YOU',
  })
  window.history.replaceState({}, '', `/?${query}`)
  const unit = { grade: '고1', lesson: '여러 가지 방정식과 부등식', tags: '내신위키:수학:단원별 문제' }
  vi.mocked(api).mockResolvedValueOnce(new Response(JSON.stringify([
    { ...unit, id: 1, publisher: '공통수학1 · EXAM4YOU', title: '학생용', original_name: '학생용.pdf' },
    { ...unit, id: 2, publisher: '공통수학1', title: '교사용', original_name: '교사용.pdf' },
  ])))

  render(<OriginalLibrary />)

  expect(await screen.findByRole('heading', { name: '고1 수학 · 공통수학1' })).toBeInTheDocument()
  expect(await screen.findByRole('button', { name: '학생용.pdf 다운로드' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: '교사용.pdf 다운로드' })).toBeInTheDocument()
  expect(screen.queryByText(/EXAM4YOU/)).not.toBeInTheDocument()

  fireEvent.click(screen.getByRole('button', { name: /교과서 목록/ }))
  fireEvent.click(screen.getByRole('button', { name: '공통수학1 파일 2개' }))
  expect(new URLSearchParams(window.location.search).get('book')).toBe('공통수학1')
})
