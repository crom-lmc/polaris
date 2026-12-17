/**
 * 令牌存取。
 * accessToken 放 localStorage 是为了跨标签页保持登录且刷新页面不丢；
 * 长期凭据是 HttpOnly 的中心会话 cookie，这里只存短时效的 access token。
 */
const ACCESS_KEY = 'wiki_access_token'
const REFRESH_KEY = 'wiki_refresh_token'

/** 解析 accessToken 的 JWT payload；解析失败返回空对象。 */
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

/** 从 accessToken 的 JWT payload 读取头像（builtin:N 或直链），仅用于展示。 */
export function getAvatar(): string {
  return (readClaims().avatar as string) || ''
}

/** 从 accessToken 的 JWT payload 读取中文昵称（nick），仅用于顶栏展示，不参与鉴权。 */
export function getNickname(): string {
  return (readClaims().nick as string) || ''
}

/** 从 accessToken 的 JWT payload 读取令牌应用域；业务接口要求 app=wiki。 */
export function getAppCode(): string {
  return String(readClaims().app || '')
}

/**
 * 从 JWT 的 sub claim 读取精确账号 ID（登录令牌签发时为 String.valueOf(accountId)）。
 * /api/auth/me 的 accountId 以数字下发会丢精度（19 位雪花 ID > 2^53），
 * 故作者身份比对应以 sub 字符串为准，避免“历史版本/回滚”入口对作者不可见。
 */
export function getAccountId(): string {
  const sub = readClaims().sub
  return sub == null ? '' : String(sub)
}

export function getAccessToken(): string {
  return localStorage.getItem(ACCESS_KEY) || ''
}

export function getRefreshToken(): string {
  return localStorage.getItem(REFRESH_KEY) || ''
}

export function setTokens(accessToken?: string, refreshToken?: string) {
  if (accessToken) localStorage.setItem(ACCESS_KEY, accessToken)
  if (refreshToken) localStorage.setItem(REFRESH_KEY, refreshToken)
}

export function clearTokens() {
  localStorage.removeItem(ACCESS_KEY)
  localStorage.removeItem(REFRESH_KEY)
}
