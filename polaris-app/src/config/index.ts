/**
 * 运行配置。
 * - App（APP-PLUS）：网关为生产域名，OAuth 走系统浏览器 + polaris:// 回跳。
 * - H5：便于本地调试，允许通过 VITE_ 环境变量覆盖网关/SSO 地址。
 * 后端契约与 Flutter 版一致：client_id=polaris-app、client_type=app、scope-exchange。
 */

export interface AppConfig {
  apiBase: string
  ssoWebBase: string
  clientId: string
  redirectUri: string
  callbackScheme: string
  clientType: 'app'
  /** 认证域应用编码，根令牌只用于 /api/auth/**，不含业务权限 */
  authAppCode: string
  /** 证书锁定：host -> SPKI SHA-256(Base64) 列表，留空走系统信任链 */
  certPins: Record<string, string[]>
  /** 生物锁开关（App 端，需原生能力；H5 无效） */
  biometricEnabled: boolean
  /** 应用可见性权限开关，默认关闭（本期不配置权限，全部应用可见） */
  appAccessEnabled: boolean
  /** GET 幂等请求最大重试次数 */
  maxRetries: number
  /** 离线缓存默认 TTL（毫秒） */
  offlineCacheTtl: number
}

const ENV = import.meta.env as Record<string, string | undefined>

// 默认值对 App/H5 一致；H5 调试可用 VITE_ 环境变量覆盖。
// App 端如需改网关，重新云打包时注入环境变量即可，不依赖运行时条件编译。
const DEFAULT_API_BASE = 'https://polaris-sso.laimengchao.site'
const DEFAULT_SSO_WEB = 'https://polaris-sso.laimengchao.site'

function trim(v: string | undefined, fallback: string): string {
  return (v ?? '').trim() || fallback
}

/** 数值配置做范围约束，避免 NaN / 负数导致重试或缓存策略异常。 */
function intInRange(raw: string | undefined, fallback: number, min: number, max: number): number {
  const n = Number(raw)
  if (!Number.isFinite(n)) return fallback
  return Math.min(max, Math.max(min, Math.floor(n)))
}

/** 解析 `host=fp1,fp2;host2=fp3` 为 map */
export function parseCertPins(raw: string | undefined): Record<string, string[]> {
  const result: Record<string, string[]> = {}
  for (const part of (raw ?? '').split(';')) {
    const idx = part.indexOf('=')
    if (idx <= 0) continue
    const host = part.slice(0, idx).trim().toLowerCase()
    const pins = part
      .slice(idx + 1)
      .split(',')
      .map((p) => p.trim())
      .filter(Boolean)
    if (host && pins.length) result[host] = pins
  }
  return result
}

export const config: AppConfig = {
  apiBase: trim(ENV.VITE_API_BASE, DEFAULT_API_BASE).replace(/\/$/, ''),
  ssoWebBase: trim(ENV.VITE_SSO_WEB, DEFAULT_SSO_WEB).replace(/\/$/, ''),
  clientId: trim(ENV.VITE_CLIENT_ID, 'polaris-app'),
  redirectUri: trim(ENV.VITE_REDIRECT_URI, 'polaris://oauth/callback'),
  callbackScheme: trim(ENV.VITE_CALLBACK_SCHEME, 'polaris'),
  clientType: 'app',
  authAppCode: 'polaris-app',
  certPins: parseCertPins(ENV.VITE_CERT_PINS),
  biometricEnabled: (ENV.VITE_BIOMETRIC_ENABLED ?? 'false') === 'true',
  appAccessEnabled: (ENV.VITE_APP_ACCESS_ENABLED ?? 'false') === 'true',
  maxRetries: intInRange(ENV.VITE_MAX_RETRIES, 2, 0, 5),
  offlineCacheTtl: intInRange(ENV.VITE_OFFLINE_TTL, 5 * 60 * 1000, 1000, 24 * 60 * 60 * 1000),
}

export const isApp = (): boolean =>
  typeof plus !== 'undefined' && typeof (plus as { runtime?: unknown }).runtime !== 'undefined'

/**
 * 站内相对资源地址在 App 端必须补网关域名，否则 <image>/<rich-text> 会当成本地文件而空白。
 * 本地静态资源、data URI、绝对地址保持原样。
 */
export function resolveAssetUrl(url?: string | null): string {
  const raw = String(url || '').trim()
  if (!raw) return ''
  if (/^https?:\/\//i.test(raw) || /^data:/i.test(raw) || raw.startsWith('/static/')) return raw
  if (raw.startsWith('//')) return `https:${raw}`
  return `${config.apiBase}${raw.startsWith('/') ? '' : '/'}${raw}`
}
