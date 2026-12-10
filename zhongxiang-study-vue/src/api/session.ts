import { ref } from 'vue'

const TOKEN_KEY = 'zhongxiang.token'
let token = ''
try { token = sessionStorage.getItem(TOKEN_KEY) ?? '' } catch { /* 当前页仍可使用内存会话 */ }

// 账号只在后端登录或 /me 确认成功后赋值，不信任旧的前端演示登录状态。
export const currentAccount = ref('')
export const getToken = () => token

export function saveSession(value: string, username: string) {
  token = value
  currentAccount.value = username
  try {
    sessionStorage.setItem(TOKEN_KEY, value)
    sessionStorage.removeItem('zhongxiang.account')
  } catch { /* 无法持久化时保持当前页内存会话 */ }
}

export function clearSession() {
  token = ''
  currentAccount.value = ''
  try {
    sessionStorage.removeItem(TOKEN_KEY)
    sessionStorage.removeItem('zhongxiang.account')
  } catch { /* 内存状态已经清除 */ }
}
