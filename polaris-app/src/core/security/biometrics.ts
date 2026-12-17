/**
 * 生物锁二次校验（App 端 uni Soter 认证：指纹/面容/设备密码）。
 * H5 无生物硬件，按配置放行。本期只提供能力封装，UI 接线在 App.vue/onShow。
 */
import { readBiometricEnabled } from '@/services/security-prefs'

export type BiometricOutcome = 'passed' | 'failed' | 'unavailable'

interface SoterApi {
  checkSoterAuth?: (o: {
    success: (r: { support: string[] }) => void
    fail: () => void
  }) => void
  startSoterAuthentication?: (o: {
    requestAuthModes: string[]
    challengeCode: string
    authContent: string
    success: (r: { errCode: number }) => void
    fail: (e: { errCode?: number; errMsg?: string }) => void
  }) => void
}

function soter(): SoterApi | null {
  // #ifdef APP-PLUS
  return (uni as unknown as SoterApi)
  // #endif
  // #ifndef APP-PLUS
  return null
  // #endif
}

/** 是否支持生物认证 */
export function isBiometricAvailable(): Promise<boolean> {
  const api = soter()
  if (!api?.checkSoterAuth) return Promise.resolve(false)
  return new Promise((resolve) => {
    try {
      api.checkSoterAuth!({
        success: (r) => resolve((r.support || []).length > 0),
        fail: () => resolve(false),
      })
    } catch {
      resolve(false)
    }
  })
}

/** 触发一次认证；未配置/不支持按 passed 放行（避免锁死用户）。 */
export function authenticate(reason = '请验证身份以继续访问北极星'): Promise<BiometricOutcome> {
  if (!readBiometricEnabled()) return Promise.resolve('passed')
  const api = soter()
  if (!api?.startSoterAuthentication) return Promise.resolve('unavailable')
  return new Promise((resolve) => {
    try {
      api.startSoterAuthentication!({
        requestAuthModes: ['fingerPrint', 'facID'],
        challengeCode: String(Date.now()),
        authContent: reason,
        success: (r) => resolve(r.errCode === 0 ? 'passed' : 'failed'),
        fail: () => resolve('failed'),
      })
    } catch {
      resolve('unavailable')
    }
  })
}
