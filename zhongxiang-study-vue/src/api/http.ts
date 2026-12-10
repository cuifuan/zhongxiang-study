import { clearSession, getToken } from '@/api/session'
import { API_BASE, AUTH_TOKEN_HEADER, AUTH_UNAUTHORIZED_CODE } from '@/shared/constants/auth'

export async function apiFetch(path: string, init: RequestInit = {}): Promise<Response> {
  const token = getToken()
  const headers = new Headers(init.headers)
  if (token) {
    headers.set(AUTH_TOKEN_HEADER, token)
  }
  const response = await fetch(`${API_BASE}${path}`, { ...init, headers, credentials: 'omit' })
  // x-boot 登录失效可能使用 HTTP 200 + code=401；二进制下载不能当 JSON 读取。
  let unauthorized = response.status === AUTH_UNAUTHORIZED_CODE
  if (!unauthorized && response.headers.get('content-type')?.includes('application/json')) {
    try {
      const result = await response.clone().json()
      unauthorized = result?.code === AUTH_UNAUTHORIZED_CODE
    } catch {
      // 响应格式问题由各业务请求给出提示。
    }
  }
  // 旧请求的401不能清除随后建立的新会话。
  if (unauthorized && token && token === getToken()) {
    clearSession()
  }
  return response
}
