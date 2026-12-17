/**
 * 自动打卡：用户在「我的 → 设置」开启后，App 启动 / 从后台回到前台时静默检测：
 * 已登录 + 处于打卡范围内 + 对应班次未打 → 自动提交一次打卡。
 * - 严格只在打卡范围内触发；范围外（外勤）不自动打，避免替用户做业务判断。
 * - 当天同一班次（IN/OUT）仅自动打一次，防止重复打卡。
 * - 全程静默：定位失败、未配置、范围外等均不打扰；仅成功时给一次轻提示。
 */
import { isLoggedIn } from '@/auth/auth'
import {
  fetchAttendancePunchConfig,
  fetchAttendanceSnapshot,
  resolvePunchAction,
  submitAttendancePunch,
  type PunchCoordinate,
} from '@/services/business-api'

const ENABLED_KEY = 'polaris.autoPunch.enabled'
const STAMP_KEY = 'polaris.autoPunch.stamp' // { date, in, out }：当天自动打卡记录
const LAST_TRY_KEY = 'polaris.autoPunch.lastTry' // 检测节流时间戳，避免启动/回前台连续触发
const MIN_INTERVAL_MS = 60_000

/** 存储不可用时的进程内兜底 */
let memoryEnabled: boolean | null = null

export function readAutoPunchEnabled(): boolean {
  try {
    if (memoryEnabled !== null) return memoryEnabled
    const raw = typeof uni !== 'undefined' ? uni.getStorageSync(ENABLED_KEY) : ''
    if (raw === true || raw === '1') return true
    if (raw === false || raw === '0') return false
  } catch {
    // 存储不可用时回落到内存态
  }
  return false
}

export function saveAutoPunchEnabled(enabled: boolean): void {
  memoryEnabled = enabled
  try {
    if (typeof uni !== 'undefined') uni.setStorageSync(ENABLED_KEY, enabled)
  } catch {
    // 存储不可用时已保留内存态
  }
}

function todayStr(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

type PunchStamp = { date: string; in: boolean; out: boolean }

function readStamp(): PunchStamp {
  try {
    const raw = typeof uni !== 'undefined' ? uni.getStorageSync(STAMP_KEY) : ''
    const obj = typeof raw === 'string' ? JSON.parse(raw) : raw
    if (obj && typeof obj === 'object') {
      return { date: String(obj.date || ''), in: !!obj.in, out: !!obj.out }
    }
  } catch {
    // 忽略损坏的本地记录
  }
  return { date: '', in: false, out: false }
}

function markPunch(type: 'IN' | 'OUT'): void {
  const date = todayStr()
  const prev = readStamp()
  const next: PunchStamp = prev.date === date
    ? { date, in: prev.in || type === 'IN', out: prev.out || type === 'OUT' }
    : { date, in: type === 'IN', out: type === 'OUT' }
  try {
    if (typeof uni !== 'undefined') uni.setStorageSync(STAMP_KEY, JSON.stringify(next))
  } catch {
    // 存储不可用时仅本次进程内防重（readStamp 下次读不到会重新打，交由服务端兜底）
  }
}

function currentPosition(): Promise<PunchCoordinate> {
  return new Promise((resolve, reject) => {
    uni.getLocation({
      type: 'gcj02',
      success: (res: any) => {
        const latitude = Number(res.latitude)
        const longitude = Number(res.longitude)
        if (Number.isFinite(latitude) && Number.isFinite(longitude)) {
          resolve({ latitude, longitude })
        } else {
          reject(new Error('定位返回了无效坐标'))
        }
      },
      fail: (err: any) => reject(err),
    })
  })
}

export interface AutoPunchResult {
  punched: boolean
  type?: 'IN' | 'OUT'
  reason?: string
}

/** 静默尝试一次自动打卡；任何异常都被吞掉，不影响 App 启动/恢复流程。 */
export async function tryAutoPunch(): Promise<AutoPunchResult> {
  if (!readAutoPunchEnabled()) return { punched: false, reason: 'disabled' }
  if (!isLoggedIn()) return { punched: false, reason: 'not-login' }
  try {
    const now = Date.now()
    const last = Number(uni.getStorageSync(LAST_TRY_KEY) || 0)
    if (now - last < MIN_INTERVAL_MS) return { punched: false, reason: 'throttled' }
    try { uni.setStorageSync(LAST_TRY_KEY, now) } catch { /* ignore */ }

    const coord = await currentPosition()
    const config = await fetchAttendancePunchConfig(coord)
    if (!config.configured) return { punched: false, reason: 'no-config' }
    // 范围外（含允许外勤）一律不自动打，外勤须用户手动确认
    if (!config.withinRange) return { punched: false, reason: 'out-of-range' }

    const snap = await fetchAttendanceSnapshot()
    const hasIn = !!snap.clockIn && snap.clockIn !== '--'
    const hasOut = !!snap.clockOut && snap.clockOut !== '--'
    if (hasIn && hasOut) return { punched: false, reason: 'done' }

    const action = resolvePunchAction(config, snap.clockIn)
    if (action.disabled || (action.type !== 'IN' && action.type !== 'OUT')) {
      return { punched: false, reason: 'no-action' }
    }
    // 上午未打卡、下午首次进入范围时，服务端会把这次记成 OUT 导致上午缺卡；自动打卡跳过该场景
    if (action.type === 'OUT' && !hasIn) return { punched: false, reason: 'no-clockin' }

    const stamp = readStamp()
    if (stamp.date === todayStr() && (action.type === 'IN' ? stamp.in : stamp.out)) {
      return { punched: false, reason: 'already-auto' }
    }

    await submitAttendancePunch(coord, '自动打卡')
    markPunch(action.type)
    uni.showToast({ title: `已自动完成${action.type === 'IN' ? '上班' : '下班'}打卡`, icon: 'success' })
    return { punched: true, type: action.type }
  } catch {
    return { punched: false, reason: 'error' }
  }
}
