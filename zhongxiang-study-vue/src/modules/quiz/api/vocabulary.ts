import { apiFetch } from '@/shared/api/http'
import { API_SUCCESS_CODE } from '@/shared/constants/api'
import type { ResultBean } from '@/shared/types/api'
import { VOCABULARY_API, VOCABULARY_PAGE_SIZE } from '@/modules/quiz/constants/vocabulary'
import type { VocabularyDirection, VocabularyWorkspace, VocabularyAnswer, VocabularyWordInput, VocabularyWord, VocabularyWordPage, VocabularyImportResult } from '@/modules/quiz/types/vocabulary'

async function request<T>(path: string, body?: unknown): Promise<T> {
  const response = await apiFetch(`${VOCABULARY_API}${path}`, body === undefined ? {} : {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body),
  })
  const result: ResultBean<T> = await response.json()
  if (!response.ok || result.code !== API_SUCCESS_CODE) {
    throw new Error(result.msg || '单词训练请求失败，请重试')
  }
  return result.data
}
export const fetchVocabularyWorkspace = (direction: VocabularyDirection) => request<VocabularyWorkspace>(`/workspace?direction=${direction}`)
export const nextVocabularyQuestion = (direction: VocabularyDirection) => request<VocabularyWorkspace>(`/next?direction=${direction}`, {})
export const answerVocabularyQuestion = (id: string, optionKey: string) => request<VocabularyAnswer>(`/attempts/${id}/answer`, { optionKey })
export const fetchVocabularyWords = (page: number, keyword: string) => {
  const params = new URLSearchParams({ page: String(page), size: String(VOCABULARY_PAGE_SIZE), keyword })
  return request<VocabularyWordPage>(`/admin/words?${params.toString()}`)
}
export const saveVocabularyWord = (id: number | null, input: VocabularyWordInput) => request<VocabularyWord>(id === null ? '/admin/words' : `/admin/words/${id}`, input)
export const importVocabularyWords = (text: string) => request<VocabularyImportResult>('/admin/import', { text })
