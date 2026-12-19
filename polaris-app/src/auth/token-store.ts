/** 令牌持久化。App/H5 统一用 uni 存储，key 带命名空间，避免与业务缓存冲突。 */

export interface TokenPair {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  /** 访问令牌的过期时间戳（毫秒），本地计算 */
  expiresAt: number
}

export interface JwtClaims {
  iss?: string
  sub?: string
  exp?: number
  iat?: number
  /** 业务应用作用域（根令牌为 polaris-app） */
  app?: string
  /** 客户端来源：web / app */
  ct?: string
  /** 登录账号（服务端签发） */
  uname?: string
  /** 昵称 / 姓名（服务端签发） */
  nick?: string
  sid?: string
  jti?: string
  apps?: string[]
  perms?: string[]
  /** 头像：builtin:N 或公开直链 URL */
  avatar?: string
  [key: string]: unknown
}

const NS = 'polaris.auth.'
const K_ROOT = `${NS}root`
const K_SCOPE_PREFIX = `${NS}scope.`
const K_STATE = `${NS}pending`

/** 存储不可用时的进程内兜底，保证同一次启动期间仍可用 */
const memory = new Map<string, string>()

function read<T>(key: string): T | null {
  try {
    const v = memory.get(key) ?? (uni.getStorageSync(key) as string | undefined)
    return v ? (JSON.parse(v) as T) : null
  } catch {
    return null
  }
}

function write(key: string, value: unknown): void {
  const raw = JSON.stringify(value)
  memory.set(key, raw)
  try {
    uni.setStorageSync(key, raw)
  } catch {
    // 存储不可用时已降级为内存态
  }
}

function remove(key: string): void {
  memory.delete(key)
  try {
    uni.removeStorageSync(key)
  } catch {
    // ignore
  }
}

const B64_CHARS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/'

/** 纯 TS Base64URL 解码，兼容 App / H5 / Node，不依赖 atob / Buffer。 */
function base64UrlToString(input: string): string {
  const normalized = input.replace(/-/g, '+').replace(/_/g, '/')
  const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4)
  let binary = ''
  for (let i = 0; i < padded.length; i += 4) {
    const chunk = padded.slice(i, i + 4)
    const c1 = B64_CHARS.indexOf(chunk[0])
    const c2 = B64_CHARS.indexOf(chunk[1])
    if (c1 < 0 || c2 < 0) break
    const hasThird = chunk[2] !== '='
    const hasFourth = chunk[3] !== '='
    const c3 = hasThird ? B64_CHARS.indexOf(chunk[2]) : 0
    const c4 = hasFourth ? B64_CHARS.indexOf(chunk[3]) : 0
    const n = (c1 << 18) | (c2 << 12) | (c3 << 6) | c4
    binary += String.fromCharCode((n >> 16) & 0xff)
    if (hasThird) binary += String.fromCharCode((n >> 8) & 0xff)
    if (hasFourth) binary += String.fromCharCode(n & 0xff)
  }
  try {
    return decodeURIComponent(
      Array.from(binary).map((c) => `%${c.charCodeAt(0).toString(16).padStart(2, '0')}`).join(''),
    )
  } catch {
    return binary
  }
}

/** 解析 JWT payload（不验签，仅用于自检展示；验签由网关负责）。 */
export function decodeJwtClaims(token: string): JwtClaims | null {
  const parts = token.split('.')
  if (parts.length < 2 || !parts[1]) return null
  try {
    const parsed = JSON.parse(base64UrlToString(parts[1])) as JwtClaims
    return parsed && typeof parsed === 'object' ? parsed : null
  } catch {
    return null
  }
}

export const tokenStore = {
  getRoot(): TokenPair | null {
    return read<TokenPair>(K_ROOT)
  },
  setRoot(pair: TokenPair): void {
    write(K_ROOT, pair)
  },
  getScope(appCode: string): TokenPair | null {
    return read<TokenPair>(K_SCOPE_PREFIX + appCode)
  },
  setScope(appCode: string, pair: TokenPair): void {
    write(K_SCOPE_PREFIX + appCode, pair)
  },
  clearScope(appCode: string): void {
    remove(K_SCOPE_PREFIX + appCode)
  },
  isExpired(pair: TokenPair | null): boolean {
    if (!pair) return true
    // 提前 30 秒视为过期；缺失/非法 expiresAt 一律按过期处理，避免脏数据长期有效
    if (typeof pair.expiresAt !== 'number' || !Number.isFinite(pair.expiresAt)) return true
    return Date.now() >= pair.expiresAt - 30_000
  },
  setPending(v: unknown): void {
    write(K_STATE, v)
  },
  getPending<T>(): T | null {
    return read<T>(K_STATE)
  },
  clearPending(): void {
    remove(K_STATE)
  },
  clearAll(): void {
    memory.clear()
    try {
      const info = uni.getStorageInfoSync()
      for (const k of info.keys || []) {
        if (k.startsWith(NS)) uni.removeStorageSync(k)
      }
    } catch {
      // ignore
    }
  },
}

export function makePair(raw: {
  access_token?: string
  accessToken?: string
  refresh_token?: string
  refreshToken?: string
  token_type?: string
  tokenType?: string
  expires_in?: number | string
  expiresIn?: number | string
}): TokenPair {
  const access = raw.access_token ?? raw.accessToken ?? ''
  const refresh = raw.refresh_token ?? raw.refreshToken ?? ''
  const type = raw.token_type ?? raw.tokenType ?? 'Bearer'
  const expires = Number(raw.expires_in ?? raw.expiresIn ?? 0)
  const validExpires = Number.isFinite(expires) && expires > 0 ? expires : 0
  return {
    accessToken: access,
    refreshToken: refresh,
    tokenType: type,
    expiresIn: validExpires,
    expiresAt: validExpires ? Date.now() + validExpires * 1000 : 0,
  }
}
