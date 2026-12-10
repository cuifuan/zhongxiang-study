import { apiFetch } from '@/shared/api/http'
import { API_SUCCESS_CODE } from '@/shared/constants/api'
import type { ResultBean } from '@/shared/types/api'
import type { QuestionBank, BankQuestionInput, QuizStudyStats } from '@/modules/quiz/types/banks'
import type { QuizQuestion, QuizWorkspace } from '@/api/quiz'
import type { QuizAdminQuestionPage } from '@/modules/quiz/types/admin'
import { BANK_API, BANK_PAGE_SIZE, QUIZ_DAILY_MODE } from '@/modules/quiz/constants/banks'
async function request<T>(path: string, body?: unknown): Promise<T> {
  const response = await apiFetch(`${BANK_API}${path}`, body === undefined ? {} : {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body),
  })
  const result: ResultBean<T> = await response.json()
  if (!response.ok || result.code !== API_SUCCESS_CODE) {
    throw new Error(result.msg || '题库请求失败，请重试')
  }
  return result.data
}
export const fetchBanks = () => request<QuestionBank[]>('')
export const createBank = (name: string) => request<QuestionBank>('', { name })
export const fetchBankQuestions = (bank: number, keyword: string, page: number) => {
  const params = new URLSearchParams({ keyword, page: String(page), size: String(BANK_PAGE_SIZE) })
  return request<QuizAdminQuestionPage>(`/${bank}/questions?${params}`)
}
export const saveBankQuestion = (bank: number, id: number | null, body: BankQuestionInput | Pick<BankQuestionInput, 'category' | 'explanation'>) => request<number>(`/${bank}/questions${id === null ? '' : `/${id}`}`, body)
export const fetchPracticeQuestions = (bank: number) => request<QuizQuestion[]>(`/${bank}/practice/questions`)
export const fetchBankWorkspace = (bank: number) => request<QuizWorkspace>(`/${bank}/workspace`)
export const startBankPractice = (bank: number) => request<QuizWorkspace>(`/${bank}/sessions`, { mode: QUIZ_DAILY_MODE })
export const answerBankQuestion = (bank: number, session: number, questionCode: string, optionKey: string) => request<QuizWorkspace>(`/${bank}/sessions/${session}/answers`, { questionCode, optionKey })
export const moveBankQuestion = (bank: number, session: number, cursor: number) => request<QuizWorkspace>(`/${bank}/sessions/${session}/cursor`, { cursor })
export const finishBankPractice = (bank: number, session: number) => request<QuizWorkspace>(`/${bank}/sessions/${session}/finish`, {})
export const fetchPracticeOverview = () => request<QuizWorkspace>('/overview')

export const fetchStudyStats = () => request<QuizStudyStats>('/stats')
