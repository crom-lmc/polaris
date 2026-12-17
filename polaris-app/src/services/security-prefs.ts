/**
 * 生物锁用户偏好：本地存储 + 内存兜底。
 * - 默认值沿用编译期 config.biometricEnabled，保持未设置时行为与旧版一致（默认关闭）。
 * - 用户在「我的 → 设置」里开关后写入本地，覆盖编译期默认值。
 * - H5 / 不支持生物硬件的设备上开关不可用，但偏好读写本身与平台无关。
 */
import { config } from '@/config'

const STORAGE_KEY = 'polaris.biometric.enabled'

/** 存储不可用时的进程内兜底 */
let memoryEnabled: boolean | null = null

/** 读取用户是否开启生物锁；未设置时返回编译期默认值。 */
export function readBiometricEnabled(): boolean {
  try {
    if (memoryEnabled !== null) return memoryEnabled
    const raw = typeof uni !== 'undefined' ? uni.getStorageSync(STORAGE_KEY) : ''
    if (raw === true || raw === '1') return true
    if (raw === false || raw === '0') return false
  } catch {
    // 存储不可用时回落到内存态
  }
  return config.biometricEnabled
}

/** 保存用户选择并持久化；存储不可用时保留进程内状态。 */
export function saveBiometricEnabled(enabled: boolean): void {
  memoryEnabled = enabled
  try {
    if (typeof uni !== 'undefined') uni.setStorageSync(STORAGE_KEY, enabled)
  } catch {
    // 存储不可用时已保留内存态
  }
}
