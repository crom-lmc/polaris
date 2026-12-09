import request from './request'

/** 响应口径 A：request 拦截器已解包 R.data。 */
export interface PageShell<T> { records: T[]; total: number; page: number; size: number }
export interface DictOption { value: string; label: string; remark?: string | null }

export const fetchPublicDict = (typeCode: string) =>
  request.get<never, DictOption[]>(`/api/settings/public/dicts/${typeCode}`)

export const fetchMyApps = () => request.get<never, Array<{ code: string; name: string }>>('/api/accounts/me/apps')

export const SSO_AUTHORIZE_URL = import.meta.env.VITE_SSO_ORIGIN ||
  (import.meta.env.DEV ? 'http://localhost:5173' : 'https://polaris-sso.laimengchao.site')

export function callbackUrl(): string { return window.location.origin + '/callback' }

export function gotoAuthorize(redirect: string) {
  const state = Math.random().toString(36).slice(2) + Date.now().toString(36)
  try {
    sessionStorage.setItem('service_oauth_state', state)
    sessionStorage.setItem('service_oauth_redirect', redirect)
  } catch { /* ignore */ }
  const url = `${SSO_AUTHORIZE_URL}/authorize?response_type=code` +
    `&client_id=service&redirect_uri=${encodeURIComponent(callbackUrl())}` +
    `&state=${encodeURIComponent(state)}`
  window.location.replace(url)
}

export function consumeState(): string | null {
  try {
    const state = sessionStorage.getItem('service_oauth_state')
    sessionStorage.removeItem('service_oauth_state')
    return state
  } catch { return null }
}

export function takeRedirect(): string {
  try {
    const redirect = sessionStorage.getItem('service_oauth_redirect') || '/'
    sessionStorage.removeItem('service_oauth_redirect')
    return redirect.startsWith('/callback') ? '/' : redirect
  } catch { return '/' }
}

export function exchangeCode(code: string, redirectUri: string) {
  return request.post<never, { accessToken: string; refreshToken: string }>(
    '/api/service/sso/oauth/exchange', { code, redirectUri })
}

export function sessionToken(appCode?: string) {
  const suffix = appCode ? `?appCode=${encodeURIComponent(appCode)}` : ''
  return request.post<never, { accessToken: string; refreshToken: string }>(
    `/api/auth/session/token${suffix}`, {}, { skipAuthRedirect: true })
}

export function logoutSso(refreshToken?: string) {
  return request.post<never, void>('/api/auth/logout', { refreshToken })
}

export interface MenuMeta { code: string; name: string; sort: number; parentCode?: string | null }
export interface MeInfo {
  accountId?: string | number
  username: string
  name?: string
  nickname?: string
  superAdmin: boolean
  appCode?: string
  permissions: string[]
  /** 权限码→展示名称（来自 sso_permission.name） */
  permissionNames?: Record<string, string>
  menus: MenuMeta[]
}
export const fetchMe = () => request.get<never, MeInfo>('/api/auth/me', { params: { app: 'service' } })

export const get = <T>(path: string, params?: Record<string, unknown>) =>
  request.get<never, T>(path, { params })
export const post = <T>(path: string, body?: unknown) => request.post<never, T>(path, body)
export const put = <T>(path: string, body?: unknown) => request.put<never, T>(path, body)
export const del = <T>(path: string) => request.delete<never, T>(path)
