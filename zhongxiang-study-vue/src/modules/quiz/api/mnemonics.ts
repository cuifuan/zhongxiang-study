import { apiFetch } from '@/api/http'
import type { ResultBean } from '@/shared/types/api'
import type { MnemonicAnswerDraft, MnemonicItem, MnemonicStatus } from '@/modules/quiz/types/mnemonic'

const BASE = '/api/quiz/zhongxiang/mnemonics'

async function request<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
  const response = await apiFetch(BASE + path, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await response.text()
  let result: ResultBean<T> | null = null
  if (text) {
    try {
      result = JSON.parse(text) as ResultBean<T>
    } catch {
      throw new Error(`服务返回格式异常（HTTP ${response.status}）`)
    }
  }
  if (!response.ok || result === null || result.code !== 0) {
    throw new Error(result?.msg || `请求失败（HTTP ${response.status}）`)
  }
  return result.data
}

/** 拉取全部助记词，附带当前账号的掌握状态。 */
export const fetchMnemonics = () => request<MnemonicItem[]>('')

/** 提交一次自评，返回更新后的条目。 */
export const rateMnemonic = (id: number, status: MnemonicStatus) =>
  request<MnemonicItem>(`/${id}/rate`, 'POST', { status })

/** 清空本人全部助记词进度，返回删除行数。 */
export const resetMnemonics = () => request<number>('/reset', 'POST')

/** 改写某条的标准答案，返回更新后的条目。 */
export const updateMnemonicAnswer = (id: number, draft: MnemonicAnswerDraft) =>
  request<MnemonicItem>(`/${id}/answer`, 'POST', draft)
