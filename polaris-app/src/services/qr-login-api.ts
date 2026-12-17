/** 扫码登录：App 端调用认证域接口，全部使用根令牌（不做 scope-exchange）。 */
import { refreshRoot } from '@/auth/auth'
import { tokenStore } from '@/auth/token-store'
import { ApiError, request, withQuery } from '@/core/network/http'

export interface QrScanResult {
  targetName: string
  accountLabel: string
  expiresIn: number
}

/** 取有效根令牌；扫码确认属于认证域动作，必须带 App 登录态。 */
async function rootAuthorization(): Promise<string> {
  let pair = tokenStore.getRoot()
  if (!pair?.accessToken) {
    throw new ApiError('请先在 App 内登录，再扫码确认')
  }
  if (tokenStore.isExpired(pair)) {
    pair = await refreshRoot()
  }
  return `${pair.tokenType} ${pair.accessToken}`
}

/** App 扫到二维码：先标记已扫，PC 端会立刻显示「待手机确认」。 */
export async function scanQrLogin(token: string): Promise<QrScanResult> {
  const authorization = await rootAuthorization()
  const res = await request<QrScanResult>({
    url: withQuery('/api/auth/qr/scan', { token }),
    method: 'POST',
    header: { Authorization: authorization },
  })
  return res.data
}

/** App 确认或取消；确认后 PC 轮询会拿到令牌并完成登录。 */
export async function confirmQrLogin(token: string, action: 'CONFIRM' | 'CANCEL'): Promise<void> {
  const authorization = await rootAuthorization()
  await request<void>({
    url: '/api/auth/qr/confirm',
    method: 'POST',
    data: { token, action },
    header: { Authorization: authorization },
  })
}

/**
 * 解析二维码内容：优先取 polaris://qrlogin?token=...，兼容带 token 参数的 URL
 * 与直接放随机串的场景（便于 H5 调试手动输入）。
 *
 * 纯 TS 实现，不依赖 new URL / URLSearchParams —— 这些 Web API 在部分 App 端
 * WebView 引擎里缺失或抛错（见 core/deeplink/router.ts 的说明），会导致扫码静默失败。
 */
export function parseQrToken(raw: string): string {
  const text = String(raw || '').trim()
  if (!text) return ''

  // 从 ?query 中取 token，纯字符串解析，兼容 scheme://host?token= 与 https URL
  const qm = text.indexOf('?')
  if (qm >= 0) {
    const hash = text.indexOf('#', qm)
    const query = text.slice(qm + 1, hash >= 0 ? hash : undefined)
    for (const pair of query.split('&')) {
      if (!pair) continue
      const eq = pair.indexOf('=')
      const key = eq < 0 ? pair : pair.slice(0, eq)
      if (key === 'token') {
        let value = eq < 0 ? '' : pair.slice(eq + 1)
        try { value = decodeURIComponent(value.replace(/\+/g, ' ')) } catch { /* 坏编码原样 */ }
        const token = value.trim()
        if (token) return token
      }
    }
  }

  // 无 '?' 的裸 query（如 token=xxx）也算 query 片段
  if (qm < 0 && /^token=/.test(text)) {
    let value = text.slice(6)
    try { value = decodeURIComponent(value.replace(/\+/g, ' ')) } catch { /* 坏编码原样 */ }
    const token = value.trim()
    if (token) return token
  }

  // 裸 token（H5 调试手动输入）：Base64URL 随机串
  return /^[A-Za-z0-9_-]{20,}$/.test(text) ? text : ''
}
