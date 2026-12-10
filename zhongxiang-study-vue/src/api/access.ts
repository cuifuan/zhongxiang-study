import { apiFetch } from '@/shared/api/http'
import { API_SUCCESS_CODE } from '@/shared/constants/api'
import type { ResultBean } from '@/shared/types/api'

export async function fetchStudyPermissions(): Promise<string[]> {
  const response = await apiFetch('/api/access/me')
  const result: ResultBean<{ permissions: string[] }> = await response.json()
  if (!response.ok || result.code !== API_SUCCESS_CODE) {
    throw new Error(result.msg || '无法读取账号权限')
  }
  if (!Array.isArray(result.data?.permissions)) {
    throw new Error('权限响应不正确，请重试')
  }
  return result.data.permissions
}