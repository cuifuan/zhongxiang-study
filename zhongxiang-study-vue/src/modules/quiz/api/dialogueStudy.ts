import { apiFetch } from '@/api/http'
import type { ResultBean } from '@/shared/types/api'

export interface DialogueStudyRecord {
  recordId: string
  practiceDate: string
  kind: 'choice' | 'variation' | 'case' | 'essay'
  title: string
  prompt: string
  answer: string
  assessment: string
  nextStep: string
  questionCode?: string | null
  selectedOption?: string | null
}

export interface DialogueStudyEntry {
  id: number
  record: DialogueStudyRecord
  sessionId: number | null
}

interface DialogueStudyResult {
  recordId: string
  created: boolean
  sessionId: number | null
}

const ENDPOINT = '/api/quiz/zhongxiang/dialogue-study'

async function request<T>(suffix: string, init?: RequestInit): Promise<T> {
  const response = await apiFetch(ENDPOINT + suffix, init)
  if (!response.headers.get('content-type')?.includes('application/json')) {
    throw new Error('学习同步接口暂不可用')
  }
  const result: ResultBean<T> = await response.json()
  if (!response.ok || result.code !== 0) {
    throw new Error(result.msg || '学习同步请求失败')
  }
  return result.data
}

export function listDialogueStudy(before?: number) {
  return request<DialogueStudyEntry[]>(before === undefined ? '' : `?before=${before}`)
}

export function saveDialogueStudy(record: unknown) {
  return request<DialogueStudyResult>('', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(record),
  })
}
