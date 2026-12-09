import request from './request'
import type { AuthUser, SessionInfo, TicketResponse, TokenResponse } from '@/types'

/**
 * 认证接口。
 *
 * 说明：request 的响应拦截器已把 {code,message,data} 外壳脱掉，
 * 第二个泛型统一写成 { data: T } —— 调用方用 res.data 取到的就是 T 本体。
 */
export function login(data: { username: string; password: string }) {
  return request.post<never, { data: TokenResponse }>('/api/auth/login', data)
}

export function sendEmailCode(data: { email: string }) {
  return request.post<never, { data: void }>('/api/auth/email/code', data)
}

export function loginByEmail(data: { email: string; code: string }) {
  return request.post<never, { data: TokenResponse }>('/api/auth/email/login', data)
}

/** 当前令牌对应的身份（含 permissions / apps） */
export function me() {
  return request.get<never, { data: AuthUser }>('/api/auth/me', { params: { app: 'audit' } })
}

/**
 * 登出：同时吊销令牌与销毁中心会话 cookie。
 * 不传 refreshToken 也能退（后端幂等），传上则把 refresh 一并拉黑。
 */
export function logout(refreshToken?: string) {
  return request.post<never, { data: void }>('/api/auth/logout',
    refreshToken ? { refreshToken } : {})
}

/**
 * 中心会话：凭 cookie 判断「是否已在别处登录过」（单点的关键一步）。
 * silent=true 时 401 不触发登出/跳转——没有会话是常态，不是登录失效。
 */
export function fetchSession(silent = false) {
  return request.get<never, { data: SessionInfo }>('/api/auth/session', { skipAuthRedirect: silent })
}

/**
 * 凭中心会话静默换一对令牌。
 * 从其他应用单点跳到管理台时，本地没有 token 但带着 SSO_SID cookie，
 * 用它直接换令牌，用户不需要再输一次密码。
 */
export function sessionToken(silent = false) {
  return request.post<never, { data: TokenResponse }>(
    '/api/auth/session/token',
    {},
    { skipAuthRedirect: silent }
  )
}

/** 申请一次性票据，用于跳转到另一个应用并免登录 */
export function applyTicket(data: { appCode: string; redirect?: string }) {
  return request.post<never, { data: TicketResponse }>('/api/auth/ticket', data)
}

/** 统一账号中心 sso-web 的 /authorize 页（授权码签发入口） */
export const SSO_AUTHORIZE_URL = import.meta.env.VITE_SSO_ORIGIN || 'https://polaris-sso.laimengchao.site'

/** 本应用回调地址（须与统一账号中心 audit 应用的 redirect_uri 一致） */
export function callbackUrl(): string {
  return window.location.origin + '/callback'
}

/**
 * 跳转统一账号中心签授权码（client_id=audit）。
 * 未登录时由路由守卫调用；SSO 侧凭中心会话静默签码后回跳本应用 /callback。
 */
export function gotoAuthorize(redirect: string) {
  const state = Math.random().toString(36).slice(2) + Date.now().toString(36)
  try {
    sessionStorage.setItem('audit_oauth_state', state)
    sessionStorage.setItem('audit_oauth_redirect', redirect)
  } catch { /* ignore */ }
  const url =
    `${SSO_AUTHORIZE_URL}/authorize?response_type=code` +
    `&client_id=audit&redirect_uri=${encodeURIComponent(callbackUrl())}` +
    `&state=${encodeURIComponent(state)}`
  window.location.replace(url)
}

export function consumeState(): string | null {
  try {
    const s = sessionStorage.getItem('audit_oauth_state')
    sessionStorage.removeItem('audit_oauth_state')
    return s
  } catch { return null }
}

export function takeRedirect(): string {
  try {
    const r = sessionStorage.getItem('audit_oauth_redirect') || '/overview'
    sessionStorage.removeItem('audit_oauth_redirect')
    return r
  } catch { return '/overview' }
}

/** OAuth2 授权码换 audit 用户令牌（appSecret 在 audit 后端） */
export function exchangeCode(code: string, redirectUri: string) {
  return request.post<never, { data: { accessToken: string; refreshToken: string } }>(
    '/api/audit/sso/oauth/exchange', { code, redirectUri }
  )
}
