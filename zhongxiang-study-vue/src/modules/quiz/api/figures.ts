import { apiFetch } from '@/shared/api/http'
import { API_SUCCESS_CODE } from '@/shared/constants/api'
import type { ResultBean } from '@/shared/types/api'
import { IMAGE_CONTENT_TYPE_PREFIX, QUIZ_QUESTION_API_PATH } from '@/modules/quiz/constants/figures'
import type { QuizFigure } from '@/modules/quiz/types/figures'

export async function readQuizFigure(figure: QuizFigure, signal: AbortSignal): Promise<Blob> {
  const response = await apiFetch(
    `${QUIZ_QUESTION_API_PATH}/${figure.questionId}/figures/${figure.fileId}/content`, { signal },
  )
  if (!response.ok) {
    const result: ResultBean<unknown> = await response.json()
    throw new Error(result.msg || '题图读取失败')
  }
  const blob = await response.blob()
  if (!blob.type.startsWith(IMAGE_CONTENT_TYPE_PREFIX)) throw new Error('题图内容不是支持的图片格式')
  return blob
}

export async function attachQuizFigure(questionId: number, fileId: number, caption: string): Promise<void> {
  const response = await apiFetch(`${QUIZ_QUESTION_API_PATH}/${questionId}/figures`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ fileId, caption }),
  })
  const result: ResultBean<boolean> = await response.json()
  if (!response.ok || result.code !== API_SUCCESS_CODE) throw new Error(result.msg || '关联题图失败')
}
