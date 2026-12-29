/**
 * 业务应用共用 AI 助手的令牌读取。
 * 各业务应用用各自的 localStorage 键（如 ehr_access_token / finance_access_token）
 * 保存 Bearer token，同源 /api/ai/** 请求必须显式带 Authorization，
 * 否则网关按未登录 401 处理，导致历史对话、模型列表与提问全部失败。
 */
function claimsOf(token: string): Record<string, unknown> {
  try {
    const part = token.split('.')[1]
    if (!part) return {}
    const base64 = part.replace(/-/g, '+').replace(/_/g, '/')
    const padded = base64 + '='.repeat((4 - base64.length % 4) % 4)
    const bytes = Uint8Array.from(atob(padded), c => c.charCodeAt(0))
    return JSON.parse(new TextDecoder().decode(bytes)) as Record<string, unknown>
  } catch {
    return {}
  }
}

function appPrefix(): string {
  const host = typeof window === 'undefined' ? '' : window.location.hostname.split('.')[0] || ''
  return host.replace(/^polaris-/, '').replace(/^poraris-/, '').replace(/-/g, '_')
}

/** 优先取当前应用对应的令牌；找不到时回退到未过期且 exp 最晚的令牌。 */
export function currentAccessToken(): string {
  if (typeof localStorage === 'undefined') return ''
  const tokens = Object.keys(localStorage)
    .filter(k => /_access_token$/i.test(k))
    .map(k => ({ key: k, value: localStorage.getItem(k) || '' }))
    .filter(x => x.value.split('.').length === 3)
  if (!tokens.length) return ''

  const prefix = appPrefix()
  if (prefix) {
    const hit = tokens.find(x => {
      const name = x.key.toLowerCase()
      return name === `${prefix}_access_token` || name.startsWith(`${prefix}_`)
    })
    if (hit) return hit.value
  }
  const now = Math.floor(Date.now() / 1000)
  const valid = tokens
    .map(x => ({ ...x, exp: Number(claimsOf(x.value).exp || 0) }))
    .filter(x => x.exp > now)
    .sort((a, b) => b.exp - a.exp)
  return (valid[0] || tokens[0]).value
}

/** 按提交接口路径前缀选用对应业务应用的令牌（如 /api/ehr/... → ehr_access_token）。 */
export function tokenForApiPath(path: string): string {
  if (typeof localStorage === 'undefined') return ''
  const m = /^\/api\/([a-z0-9_-]+)\//i.exec(path || '')
  if (!m) return currentAccessToken()
  const prefix = m[1].toLowerCase()
  const key = Object.keys(localStorage).find(k => k.toLowerCase() === `${prefix}_access_token`)
  const hit = key ? localStorage.getItem(key) || '' : ''
  return hit.split('.').length === 3 ? hit : currentAccessToken()
}
