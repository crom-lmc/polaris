/**
 * 生物锁二次校验（App 端 uni Soter 认证：指纹/面容）。
 * H5 无生物硬件，按配置放行。
 *
 * uni-app App 端 API 名称：
 *   uni.checkIsSupportSoterAuthentication  → { supportMode: ['fingerPrint' | 'facial'] }
 *   uni.checkIsSoterEnrolledInDevice       → { isEnrolled: boolean }
 *   uni.startSoterAuthentication           → requestAuthModes: ['fingerPrint', 'facial'], challenge
 * 注意：不是微信小程序的 checkSoterAuth / facID / challengeCode。
 */
import { readBiometricEnabled } from '@/services/security-prefs'

export type BiometricOutcome = 'passed' | 'failed' | 'unavailable'
export type BiometricStatus = 'available' | 'unsupported' | 'not-enrolled'

type AuthMode = 'fingerPrint' | 'facial'

/** 生物锁解锁流程状态：部分 Android 机型拉起系统指纹/面容弹窗时会触发 App onHide/onShow，
 *  解锁过程中若据此再次拦截，会出现「验证通过后又被拉回开屏页重验一次」。 */
let unlockFlowActive = false
let unlockFlowDoneAt = 0
const UNLOCK_GRACE_MS = 2000

/** 进入生物锁流程（拦截至开屏页 / 开屏页开始认证） */
export function beginUnlockFlow() {
  unlockFlowActive = true
}

/** 解锁成功并跳转业务页后调用，附带短暂宽限期吸收页面切换抖动 */
export function endUnlockFlow() {
  unlockFlowActive = false
  unlockFlowDoneAt = Date.now()
}

/** 是否处于解锁流程或刚解锁的宽限期内 */
export function isUnlockFlowActive(): boolean {
  return unlockFlowActive || Date.now() - unlockFlowDoneAt < UNLOCK_GRACE_MS
}

/** 最近一次解锁完成时间，用于区分「解锁前抖动」与「解锁后真正退到后台」 */
export function getUnlockFlowDoneAt(): number {
  return unlockFlowDoneAt
}

interface SoterApi {
  checkIsSupportSoterAuthentication?: (o: {
    success: (r: { supportMode?: string[] }) => void
    fail?: (e?: unknown) => void
  }) => void
  checkIsSoterEnrolledInDevice?: (o: {
    checkAuthMode: AuthMode
    success: (r: { isEnrolled?: boolean }) => void
    fail?: (e?: unknown) => void
  }) => void
  startSoterAuthentication?: (o: {
    requestAuthModes: AuthMode[]
    challenge: string
    authContent: string
    success: (r: { errCode?: number }) => void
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

function supportedModes(api: SoterApi): Promise<AuthMode[]> {
  if (!api.checkIsSupportSoterAuthentication) return Promise.resolve([])
  return new Promise((resolve) => {
    try {
      api.checkIsSupportSoterAuthentication!({
        success: (r) => resolve((r.supportMode || []).filter((m): m is AuthMode => m === 'fingerPrint' || m === 'facial')),
        fail: () => resolve([]),
      })
    } catch {
      resolve([])
    }
  })
}

function isEnrolled(api: SoterApi, mode: AuthMode): Promise<boolean> {
  if (!api.checkIsSoterEnrolledInDevice) return Promise.resolve(false)
  return new Promise((resolve) => {
    try {
      api.checkIsSoterEnrolledInDevice!({
        checkAuthMode: mode,
        success: (r) => resolve(!!r.isEnrolled),
        fail: () => resolve(false),
      })
    } catch {
      resolve(false)
    }
  })
}

/** 检测设备生物识别状态：支持且已录入 / 仅支持未录入 / 不支持 */
export async function checkBiometricStatus(): Promise<BiometricStatus> {
  const api = soter()
  if (!api) return 'unsupported'
  const modes = await supportedModes(api)
  if (!modes.length) return 'unsupported'
  for (const mode of modes) {
    if (await isEnrolled(api, mode)) return 'available'
  }
  return 'not-enrolled'
}

/** 是否支持并开始使用生物认证（支持且已录入） */
export function isBiometricAvailable(): Promise<boolean> {
  return checkBiometricStatus().then((s) => s === 'available')
}

/** 触发一次认证；未配置/不支持按 passed 放行（避免锁死用户）。 */
export function authenticate(reason = '请验证身份以继续访问北极星'): Promise<BiometricOutcome> {
  if (!readBiometricEnabled()) return Promise.resolve('passed')
  const api = soter()
  if (!api?.startSoterAuthentication) return Promise.resolve('unavailable')
  return new Promise((resolve) => {
    try {
      api.startSoterAuthentication!({
        requestAuthModes: ['fingerPrint', 'facial'],
        challenge: String(Date.now()),
        authContent: reason,
        success: (r) => resolve(r.errCode === 0 ? 'passed' : 'failed'),
        fail: (e) => {
          // 90001 不支持 SOTER / 90011 未录入所选识别方式 → 按不可用放行，避免反复弹窗锁死
          resolve(e?.errCode === 90001 || e?.errCode === 90011 ? 'unavailable' : 'failed')
        },
      })
    } catch {
      resolve('unavailable')
    }
  })
}
