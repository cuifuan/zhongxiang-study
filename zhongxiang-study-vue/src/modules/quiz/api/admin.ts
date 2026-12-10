import { apiFetch } from '@/shared/api/http'
import { API_SUCCESS_CODE } from '@/shared/constants/api'
import type { ResultBean } from '@/shared/types/api'
import type { QuizQuestion } from '@/api/quiz'
import { QUIZ_ADMIN_API_PATH } from '@/modules/quiz/constants/admin'
import type { QuizAdminQuery, QuizAdminQuestionPage } from '@/modules/quiz/types/admin'

/** 读取一页题目，keyword 与 category 为空时不参与筛选。 */
export async function fetchAdminQuestions(query: QuizAdminQuery): Promise<QuizAdminQuestionPage> {
  const params = new URLSearchParams()
  params.set('page', String(query.page))
  params.set('size', String(query.size))
  const keyword = query.keyword.trim()
  if (keyword) {
    params.set('keyword', keyword)
  }
  if (query.category) {
    params.set('category', query.category)
  }
  const response = await apiFetch(`${QUIZ_ADMIN_API_PATH}/questions?${params.toString()}`)
  const result: ResultBean<QuizAdminQuestionPage> = await response.json()
  if (!response.ok || result.code !== API_SUCCESS_CODE) {
    throw new Error(result.msg || '题库读取失败')
  }
  return result.data
}

/** 读取题库中全部领域名称，用于筛选下拉。 */
export async function fetchAdminCategories(): Promise<string[]> {
  const response = await apiFetch(`${QUIZ_ADMIN_API_PATH}/categories`)
  const result: ResultBean<string[]> = await response.json()
  if (!response.ok || result.code !== API_SUCCESS_CODE) {
    throw new Error(result.msg || '领域读取失败')
  }
  return result.data
}

/** 保存单题解析，返回服务端落库后的题目。用 POST：后端为 CVE-2025-55752 全局禁用了 PUT。 */
export async function saveQuestionExplanation(questionId: number, explanation: string): Promise<QuizQuestion> {
  const response = await apiFetch(`${QUIZ_ADMIN_API_PATH}/questions/${questionId}/explanation`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ explanation }),
  })
  const result: ResultBean<QuizQuestion> = await response.json()
  if (!response.ok || result.code !== API_SUCCESS_CODE) {
    throw new Error(result.msg || '解析保存失败')
  }
  return result.data
}
