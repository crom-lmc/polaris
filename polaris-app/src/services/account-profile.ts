/**
 * 当前账号资料本地缓存（App）。
 * 用途：「我的」页首屏同步拿到头像/昵称/账号，避免异步拉取期间
 * 闪现 seed 生成的默认卡通头像与「用户 xxxx…/账号 xxxx」兜底文案。
 * 缓存按账号 ID 隔离，换号后不会串数据；退出登录时清除。
 */

export interface CachedAccountProfile {
  name: string
  username: string
  avatarUrl: string
}

interface CachedPayload extends CachedAccountProfile {
  accountId: string
}

const STORAGE_KEY = 'polaris:account-profile'

function isPayload(v: unknown): v is CachedPayload {
  if (!v || typeof v !== 'object') return false
  const p = v as Partial<CachedPayload>
  return typeof p.accountId === 'string'
    && typeof p.name === 'string'
    && typeof p.username === 'string'
    && typeof p.avatarUrl === 'string'
}

/** 同步读取；仅当缓存账号与当前登录账号一致时返回，防止串号 */
export function readCachedProfile(accountId: string): CachedAccountProfile | null {
  if (!accountId) return null
  try {
    const raw = uni.getStorageSync(STORAGE_KEY)
    if (!raw) return null
    const parsed: unknown = typeof raw === 'string' ? JSON.parse(raw) : raw
    if (!isPayload(parsed) || parsed.accountId !== accountId) return null
    return { name: parsed.name, username: parsed.username, avatarUrl: parsed.avatarUrl }
  } catch {
    return null
  }
}

export function saveCachedProfile(accountId: string, profile: CachedAccountProfile): void {
  if (!accountId) return
  try {
    const payload: CachedPayload = { accountId, ...profile }
    uni.setStorageSync(STORAGE_KEY, JSON.stringify(payload))
  } catch {
    // 存储不可用时只影响下次启动的首屏体验，不影响功能
  }
}

export function clearCachedProfile(): void {
  try {
    uni.removeStorageSync(STORAGE_KEY)
  } catch {
    // ignore
  }
}
