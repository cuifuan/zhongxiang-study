// 与 x-boot 的 Sa-Token 配置一致；两个前端分别保存自己的登录令牌。
export const AUTH_TOKEN_HEADER = 'authtoken'
export const AUTH_UNAUTHORIZED_CODE = 401
export const API_BASE = import.meta.env.VITE_API_BASE ?? '/manage'
