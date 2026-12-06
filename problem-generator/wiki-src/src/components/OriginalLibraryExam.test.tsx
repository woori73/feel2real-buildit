import { afterEach, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import '@testing-library/jest-dom/vitest'
import OriginalLibrary from './OriginalLibrary'
import { api } from '../lib/api'

vi.mock('../lib/api', () => ({ api: vi.fn() }))

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
  window.history.replaceState({}, '', '/')
})

const openArchive = () => {
  const query = new URLSearchParams({ subject: '영어', grade: '고3', kind: '모의고사 원본' })
  window.history.replaceState({}, '', `/?${query}`)
  render(<OriginalLibrary />)
}

it('given 2018년과 2026년 파일 when 시행연도를 고르면 then 해당 회차의 문제지와 듣기가 분리된다', async () => {
  const common = { grade: '고3', publisher: '수능 모의평가', tags: '내신위키:영어:모의고사 원본' }
  vi.mocked(api).mockResolvedValueOnce(new Response(JSON.stringify([
    { ...common, id: 1, lesson: '2018년 6월', title: '문제지', original_name: '영어 문제지.pdf' },
    { ...common, id: 2, lesson: '2018년 6월', title: '듣기', original_name: '영어 듣기.MP3' },
    { ...common, id: 3, lesson: '2026년 9월', title: '문제지', original_name: '2026년 문제지.pdf' },
  ])))
  openArchive()
  expect(await screen.findByRole('button', { name: '수능 모의평가 문제지 1개 · 듣기 0개' })).toBeInTheDocument()
  const filter = screen.getByRole('combobox', { name: '시행연도' })
  expect(within(filter).getAllByRole('option').map(option => option.textContent)).toEqual([
    '2026년', '2025년', '2024년', '2023년', '2022년', '2021년', '2020년', '2019년', '2018년', '전체',
  ])
  fireEvent.change(filter, { target: { value: '2018' } })
  fireEvent.click(screen.getByRole('button', { name: '수능 모의평가 문제지 1개 · 듣기 1개' }))
  expect(screen.getByRole('heading', { name: '2018년 6월' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: '문제지 원문' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: '듣기 음원' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: '영어 듣기.MP3 다운로드' })).toBeInTheDocument()
  expect(screen.queryByText('2026년 문제지.pdf')).not.toBeInTheDocument()
  expect(new URLSearchParams(window.location.search).get('year')).toBe('2018')
})

it('given 자료가 없는 고1과 고2 when 고등 영어 모의고사를 열면 then 학년별 등록 칸을 표시한다', async () => {
  vi.mocked(api).mockResolvedValueOnce(new Response('[]'))
  openArchive()
  await screen.findByRole('button', { name: '수능 모의평가 문제지 0개 · 듣기 0개' })
  for (const grade of ['고1', '고2']) {
    fireEvent.click(screen.getByRole('button', { name: grade, exact: true }))
    expect(screen.getByRole('heading', { name: `${grade} 영어 · 모의고사 원본` })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '전국연합학력평가 문제지 0개 · 듣기 0개' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /수능 모의평가/ })).not.toBeInTheDocument()
  }
  fireEvent.click(screen.getByRole('button', { name: '전국연합학력평가 문제지 0개 · 듣기 0개' }))
  fireEvent.click(screen.getByText('원문 파일 등록'))
  expect(screen.getByLabelText('문제지·듣기 파일')).toHaveAttribute('accept', expect.stringContaining('.mp3'))
  expect(screen.getByLabelText('등록 시행연도')).toHaveValue('2026')
  expect(screen.getByLabelText('시행 월')).toBeRequired()
})
