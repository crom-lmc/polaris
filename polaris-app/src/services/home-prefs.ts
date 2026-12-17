/** 工作台常用应用偏好：本地存储，默认四项，可由用户在「我的 → 设置」调整。 */
const COMMON_APPS_KEY = 'polaris_common_apps'

/** 默认常用：请假、加班、补卡、报销 */
export const DEFAULT_COMMON_APPS = ['leave', 'overtime', 'correction', 'expense']

/** 常用应用数量上限，避免把整页都塞满常用区 */
export const MAX_COMMON_APPS = 8

export function readCommonApps(): string[] {
  try {
    const raw = uni.getStorageSync(COMMON_APPS_KEY)
    if (!raw) return [...DEFAULT_COMMON_APPS]
    const codes = typeof raw === 'string' ? JSON.parse(raw) : raw
    if (!Array.isArray(codes)) return [...DEFAULT_COMMON_APPS]
    return codes.filter((c): c is string => typeof c === 'string' && !!c).slice(0, MAX_COMMON_APPS)
  } catch {
    return [...DEFAULT_COMMON_APPS]
  }
}

export function saveCommonApps(codes: string[]): void {
  const next = codes.filter((c) => typeof c === 'string' && !!c).slice(0, DEFAULT_COMMON_APPS.length * 2)
  try {
    uni.setStorageSync(COMMON_APPS_KEY, JSON.stringify(next))
  } catch {
    // 本地存储不可用时仅保留内存态
  }
}
