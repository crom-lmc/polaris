/**
 * 会议室预约的纯展示逻辑：列表卡片、选时页共用，便于单测。
 * 不依赖 uni / vue，只处理数据。
 */
import type { Slot } from './meeting-api'

/** 08:00–22:00 的可选时间格（全天档期去掉夜间） */
export function workSlots(slots: Slot[]): Slot[] {
  return slots.filter((s) => s.start >= '08:00' && s.start < '22:00')
}

/** 时间格右侧说明：状态 + 占用人/主题 */
export function slotLabel(s: Slot): string {
  if (s.state === 'FREE') return '空闲'
  if (s.state === 'MINE') return `我的预约${s.title ? ' · ' + s.title : ''}`
  if (s.state === 'OTHERS') {
    const who = (s.creatorName || '他人').replace(/（[^）]*）$/, '')
    return `${who}预约的${s.title || '会议'}`
  }
  if (s.state === 'PAST') return '已过去'
  if (s.state === 'DISABLED') return '房间不可用'
  return '不可选'
}

/** 区间内的格子（左闭右开）是否被选中 */
export function isPicked(s: Slot, range: { start: string; end: string } | null): boolean {
  return !!range && s.start >= range.start && s.start < range.end
}

/** 不依赖 dayjs 的日期工具，App 端避免多余依赖 */
export function formatDate(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

export function addDays(base: Date, n: number): Date {
  const d = new Date(base.getFullYear(), base.getMonth(), base.getDate())
  d.setDate(d.getDate() + n)
  return d
}
