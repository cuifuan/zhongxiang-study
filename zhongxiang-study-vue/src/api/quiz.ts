import { apiFetch } from '@/api/http'
import type { ResultBean } from '@/shared/types/api'
import type { QuizFigure } from '@/modules/quiz/types/figures'

export interface QuizOption { optionKey: string; content: string; isCorrect: boolean; analysis?: string | null }
export interface QuizQuestion {
  id: number; code: string; stem: string; explanation: string; category: string
  subcategory: string | null; textbookEdition: number; sourceRef: string; options: QuizOption[]
  figures?: QuizFigure[]
}
export interface QuizItem {
  questionId: number; code: string; position: number; selectedOption: string | null
  correctOption: string; isCorrect: boolean | null; answeredAt?: string | null
}
export type QuizMode = 'quick' | 'daily' | 'domain' | 'wrong' | 'chapter' | 'section' | 'chapter_test' | 'module_test' | 'mock' | 'chapter_wrong' | 'ai_dialogue'
export interface QuizSession {
  id: number; mode: QuizMode; title: string; category: string | null
  practiceDate: string; cursor: number; status: 'active' | 'finished' | 'abandoned'
  legacyImported: boolean; finishedAt: string | null; items: QuizItem[]
}
export interface QuizWrong { code: string; count: number; last: string | null; pick: string | null }
export interface QuizWorkspace { today: string; sessions: QuizSession[]; wrong: QuizWrong[]; hasData: boolean }
const BASE = '/api/quiz/zhongxiang'
async function request<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
  const response = await apiFetch(BASE + path, {
    method, headers: { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const result: ResultBean<T> = await response.json()
  if (!response.ok || result.code !== 0) throw new Error(result.msg || '请求失败')
  return result.data
}
export const getQuizQuestions = () => request<QuizQuestion[]>('/questions')
export const getQuizWorkspace = () => request<QuizWorkspace>('/workspace')
export const startQuiz = (mode: QuizMode, category?: string) => request<QuizWorkspace>('/sessions', 'POST', { mode, category })
export const answerQuiz = (id: number, questionCode: string, optionKey: string) => request<QuizWorkspace>(`/sessions/${id}/answers`, 'POST', { questionCode, optionKey })
export const moveQuiz = (id: number, cursor: number) => request<QuizWorkspace>(`/sessions/${id}/cursor`, 'PUT', { cursor })
export const finishQuiz = (id: number) => request<QuizWorkspace>(`/sessions/${id}/finish`, 'POST')
export const restartQuiz = (id: number) => request<QuizWorkspace>(`/sessions/${id}/restart`, 'POST')
export const clearQuizWrong = () => request<QuizWorkspace>('/wrong', 'DELETE')
export const importQuizLegacy = (state: unknown) => request<QuizWorkspace>('/legacy-import', 'POST', state)

export interface CaseQuestionRef {
  id: number; code: string; sectionCode: string; paperCode: string
  kind: 'exercise' | 'paper'; stem: string; score: number | null
}
export interface CaseToday {
  date: string; answerCount: number; questionCount: number; sectionCount: number; done: boolean
}
export interface SaveCaseAnswer {
  questionCode: string; sectionCode: string; answerText: string
  score?: number | null; checkedPoints?: number[]; clientDate?: string
}
export const getCaseQuestions = () => request<CaseQuestionRef[]>('/cases/questions')
export const getCaseToday = () => request<CaseToday>('/cases/today')
/** 按日期倒序的历史案例作答，供任务记录页统计。 */
export const getCaseHistory = () => request<CaseToday[]>('/cases/history')
export const saveCaseAnswer = (body: SaveCaseAnswer) => request<CaseToday>('/cases/answers', 'POST', body)
