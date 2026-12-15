/**
 * 会议室预约接口层（appCode=meeting，/api/meetingroom/**）。
 *
 * 与 PC 端 polaris-meeting-web 共用后端接口，字段严格按 MeetingVOs / MeetingRequests：
 * - schedule/dicts/config/booking/rooms/employees/search 全部 GET，createBooking POST。
 * - 雪花 ID 一律 String 下发，前端不转数字。
 * - 时间格 start/end 为 HH:mm，末格 end=24:00 按次日 00:00 提交（ISO 的 T 分隔）。
 */
import { apiRequest } from '@/core/network/api-client'
import { APP_CODE } from './business-api'

export interface DictItem {
  value: string
  label: string
  sort?: number
}

export interface BookingConfig {
  maxDays: number
  graceMinutes: number
  maxMinutes: number
  noShowThreshold: number
  noShowCount: number
  bannedUntil?: string | null
}

export interface MeInfo {
  accountId: string
  username: string
  name: string
  city: string
  permissions: string[]
}

export interface Slot {
  start: string
  end: string
  state: 'FREE' | 'MINE' | 'OTHERS' | 'PAST' | 'DISABLED' | 'UNSELECTABLE'
  title?: string
  creatorName?: string
  bookingId?: string
}

export interface RoomSchedule {
  roomId: string
  name: string
  status: string
  date: string
  maxCapacity: number
  comfortCapacity: number
  devices?: string[]
  slots: Slot[]
}

export interface Schedule {
  date: string
  rooms: RoomSchedule[]
}

export interface RoomMeta {
  id: string
  name: string
  roomNo?: string
  roomType?: string
  capacityTier?: string
  maxCapacity: number
  comfortCapacity?: number
  floorNo?: string
  buildingName?: string
  needApproval?: boolean
  devices?: Array<{ deviceCode: string; qty: number; remark?: string }>
  remark?: string
}

export interface EmployeeOption {
  accountId: string
  name: string
  empNo: string
}

/** 当前登录人信息（城市用于档期过滤，权限用于按钮可见性）。 */
export function fetchMeetingMe(): Promise<MeVO> {
  return apiRequest<MeVO>({ appCode: APP_CODE.meeting, url: '/api/meetingroom/me' })
}

interface MeVO {
  accountId: string
  username: string
  name: string
  city: string
  superAdmin?: boolean
  appCode?: string
  permissions: string[]
}

export function fetchBookingConfig(): Promise<BookingConfig> {
  return apiRequest<BookingConfig>({ appCode: APP_CODE.meeting, url: '/api/meetingroom/config/booking' })
}

export function fetchMeetingDicts(): Promise<Record<string, DictOptionVO[]>> {
  return apiRequest<Record<string, DictOptionVO[]>>({
    appCode: APP_CODE.meeting, url: '/api/meetingroom/dicts',
  })
}

interface DictOptionVO { value: string; label: string; sort?: number }

export function fetchSchedule(params: { date: string; city?: string; roomId?: string }): Promise<Schedule> {
  return apiRequest<Schedule>({
    appCode: APP_CODE.meeting,
    url: '/api/meetingroom/schedule',
    data: { date: params.date, city: params.city || undefined, roomId: params.roomId || undefined },
  })
}

export function fetchRooms(city?: string): Promise<RoomMeta[]> {
  return apiRequest<RoomMeta[]>({
    appCode: APP_CODE.meeting, url: '/api/meetingroom/rooms',
    data: { city: city || undefined },
  })
}

export function searchMeetingEmployees(keyword: string): Promise<EmployeeOption[]> {
  return apiRequest<EmployeeOption[]>({
    appCode: APP_CODE.meeting, url: '/api/meetingroom/employees/search',
    data: { keyword: keyword || '', limit: 50 },
  })
}

export interface BookingSave {
  roomId: string
  title: string
  startTime: string
  endTime: string
  attendeeCount: number
  attendeeIds: string[]
  remark?: string
}

/** 创建预定：时间用 ISO 的 T 分隔（LocalDateTime），24:00 按次日 00:00 提交。 */
export function createBooking(data: BookingSave): Promise<unknown> {
  return apiRequest<unknown>({
    appCode: APP_CODE.meeting, url: '/api/meetingroom/bookings',
    method: 'POST', data: { ...data }, offline: false,
  })
}

/** 结束格 24:00 → 次日 00:00；LocalDateTime 必须走 ISO 的 T 分隔。 */
export function bookingEndDateTime(date: string, end: string): string {
  const [y, m, d] = date.split('-').map(Number)
  if (end !== '24:00') return `${date}T${end}:00`
  const next = new Date(y, m - 1, d + 1)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${next.getFullYear()}-${pad(next.getMonth() + 1)}-${pad(next.getDate())}T00:00:00`
}

/** 已选格数 ×30 分钟；用格子位置算时长，避免解析跨日的 24:00。 */
export function selectedMinutes(slots: Slot[], start: string, end: string): number {
  const from = slots.findIndex((s) => s.start === start)
  const to = slots.findIndex((s) => s.end === end)
  return from >= 0 && to >= from ? (to - from + 1) * 30 : 0
}

/** 工具：把两个时间点之间的空闲格连成区间；中途有占用返回 null（调用方重置起点）。 */
export function pickRange(slots: Slot[], current: { start: string; end: string } | undefined, cell: Slot):
  { start: string; end: string } | null {
  if (cell.state !== 'FREE') return null
  if (!current || cell.start <= current.start) return { start: cell.start, end: cell.end }
  const from = slots.findIndex((s) => s.start === current.start)
  const to = slots.findIndex((s) => s.start === cell.start)
  if (slots.slice(from < 0 ? 0 : from, to + 1).some((s) => s.state !== 'FREE')) return null
  return { start: current.start, end: cell.end }
}
