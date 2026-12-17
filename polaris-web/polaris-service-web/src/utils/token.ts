/** 令牌存取：accessToken 放 localStorage，长期凭据由中心会话 cookie 承载。 */
const ACCESS_KEY = 'service_access_token'
const REFRESH_KEY = 'service_refresh_token'

function readClaims(): Record<string, unknown> {
  const token = getAccessToken()
  try {
    const part = token.split('.')[1]
    if (!part) return {}
    const base64 = part.replace(/-/g, '+').replace(/_/g, '/')
    const padded = base64 + '='.repeat((4 - base64.length % 4) % 4)
    const bytes = Uint8Array.from(atob(padded), (c) => c.charCodeAt(0))
    return JSON.parse(new TextDecoder().decode(bytes)) as Record<string, unknown>
  } catch {
    return {}
  }
}

export function getNickname(): string { return (readClaims().nick as string) || '' }
export function getAppCode(): string { return String(readClaims().app || '') }
export function getAccountId(): string {
  const sub = readClaims().sub
  return sub == null ? '' : String(sub)
}
export function getAccessToken(): string { return localStorage.getItem(ACCESS_KEY) || '' }
export function getRefreshToken(): string { return localStorage.getItem(REFRESH_KEY) || '' }
export function setTokens(accessToken?: string, refreshToken?: string) {
  if (accessToken) localStorage.setItem(ACCESS_KEY, accessToken)
  if (refreshToken) localStorage.setItem(REFRESH_KEY, refreshToken)
}
export function clearTokens() {
  localStorage.removeItem(ACCESS_KEY)
  localStorage.removeItem(REFRESH_KEY)
}


/** 从 accessToken 的 JWT payload 读取头像（builtin:N 或直链），仅用于展示。 */
export function getAvatar(): string {
  return (readClaims().avatar as string) || ''
}
