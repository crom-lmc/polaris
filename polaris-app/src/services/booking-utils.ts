/**
 * 会议室预约的纯展示逻辑：列表卡片、选时页共用，便于单测。
 * 不依赖 uni / vue，只处理数据。
 */
import type { Booking, Slot } from './meeting-api'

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

/** 我的预定 tab（与后端 tabStatuses / 页签角标一致）。 */
export const MY_BOOKING_TABS = [
  { key: 'booked', label: '已预约' },
  { key: 'started', label: '已开始' },
  { key: 'ended', label: '已结束' },
  { key: 'cancelled', label: '已取消' },
] as const

/** 状态中文：优先取 meeting.booking_status 字典，RELEASED 固定显示「已取消（释放）」。 */
export function bookingStatusText(status: string, dictLabel?: string): string {
  if (status === 'RELEASED') return '已取消（释放）'
  return dictLabel || status || '-'
}

/** 状态角标配色（对齐 PC statusColor）。 */
export function bookingStatusColor(status: string): string {
  if (status === 'PENDING') return 'blue'
  if (status === 'CHECKED_IN') return 'green'
  if (status === 'COMPLETED') return 'default'
  return status === 'RELEASED' ? 'orange' : 'red'
}

/** 结束于次日 00:00 按业务口径展示为当天 24:00，不算跨天。 */
export function isMidnightEnd(record: Pick<Booking, 'startTime' | 'endTime'>): boolean {
  const s = record.startTime || '', e = record.endTime || ''
  return !!s && !!e && e.slice(11, 16) === '00:00' && e.slice(0, 10) !== s.slice(0, 10)
}

/** 时段文案：结束于次日 00:00 显示 24:00。 */
export function bookingTimeRange(record: Pick<Booking, 'startTime' | 'endTime'>): string {
  const start = (record.startTime || '').slice(11, 16)
  const end = isMidnightEnd(record) ? '24:00' : (record.endTime || '').slice(11, 16)
  return `${start} – ${end}`
}

/** 详情时间：ISO T 分隔转空格，24:00 口径同上。 */
export function bookingFullTime(record: Pick<Booking, 'startTime' | 'endTime'>): string {
  const start = (record.startTime || '').slice(0, 16).replace('T', ' ')
  const end = isMidnightEnd(record)
    ? `${(record.startTime || '').slice(0, 10)} 24:00`
    : (record.endTime || '').slice(0, 16).replace('T', ' ')
  return `${start} – ${end}`
}
