import type { ResultBean } from '@/shared/types/api'
import { API_SUCCESS_CODE } from '@/shared/constants/api'
import { apiFetch } from '@/api/http'
import { clearSession, getToken, saveSession } from '@/api/session'
export { currentAccount } from '@/api/session'

const HTTP_UNAUTHORIZED = 401
const CONNECTION_ERROR = '无法连接后台服务，请检查网络或确认后台已启动后重试'

interface LoginInfo {
  token: string
  userId: string
  username: string
}
interface SessionUser {
  userId: string
  username: string
}
interface InitStatus {
  initialized: boolean
}

async function requestAuth(path: string, init?: RequestInit): Promise<Response> {
  try {
    return await apiFetch(path, init)
  } catch {
    throw new Error(CONNECTION_ERROR)
  }
}

async function readResult<T>(response: Response): Promise<T> {
  let body: string
  try {
    body = await response.text()
  } catch {
    throw new Error(CONNECTION_ERROR)
  }

  // 后台不可达时，代理可能返回空内容或 HTML，不能直接按 JSON 解析。
  if (!body.trim()) {
    throw new Error('后台未返回有效数据，请确认后台服务可用后重试')
  }

  let result: ResultBean<T>
  try {
    result = JSON.parse(body)
  } catch {
    throw new Error('后台响应格式异常，请确认后台服务可用后重试')
  }
  if (!result || typeof result !== 'object' || typeof result.code !== 'number') {
    throw new Error('后台响应格式异常，请确认后台服务可用后重试')
  }
  if (!response.ok || result.code !== API_SUCCESS_CODE) {
    const message = typeof result.msg === 'string' ? result.msg.trim() : ''
    throw new Error(message || '请求失败，请稍后重试')
  }
  return result.data
}

export async function signIn(username: string, password: string): Promise<void> {
  const response = await requestAuth('/api/user/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  })
  const info = await readResult<LoginInfo>(response)
  if (!info || !info.token || !info.userId || !info.username) {
    throw new Error('登录响应不正确')
  }
  saveSession(info.token, info.username)
}

/** 本机是否还没有账号；无账号时登录页改为「创建账号」。 */
export async function firstRunPending(): Promise<boolean> {
  const response = await requestAuth('/api/user/init-status')
  const status = await readResult<InitStatus>(response)
  return !status?.initialized
}

/** 创建首个账号，成功后后台直接返回令牌，等同已登录。 */
export async function createAccount(username: string, password: string): Promise<void> {
  const response = await requestAuth('/api/user/init', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  })
  const info = await readResult<LoginInfo>(response)
  if (!info || !info.token || !info.userId || !info.username) {
    throw new Error('创建账号响应不正确')
  }
  saveSession(info.token, info.username)
}

export async function restoreSession(): Promise<void> {
  if (!getToken()) {
    return
  }
  const token = getToken()
  const response = await requestAuth('/api/user/get-userinfo', { method: 'POST' })
  if (response.status === HTTP_UNAUTHORIZED || token !== getToken()) {
    return
  }
  const user = await readResult<SessionUser>(response)
  if (token === getToken()) {
    saveSession(token, user.username)
  }
}

export async function signOut(): Promise<void> {
  const token = getToken()
  const response = await requestAuth('/api/user/logout', { method: 'POST' })
  if (response.status !== HTTP_UNAUTHORIZED && token === getToken()) {
    await readResult<boolean>(response)
  }
  if (token === getToken()) {
    clearSession()
  }
}
