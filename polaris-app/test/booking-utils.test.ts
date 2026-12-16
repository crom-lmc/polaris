import { describe, it, expect } from 'vitest'
import { workSlots, slotLabel, isPicked, formatDate, addDays } from '@/services/booking-utils'
import { EV_BOOKING_CHANGED } from '@/shared/bus'
import type { Slot } from '@/services/meeting-api'

const slots: Slot[] = [
  { start: '07:30', end: '08:00', state: 'FREE' },
  { start: '08:00', end: '08:30', state: 'FREE' },
  { start: '09:00', end: '09:30', state: 'MINE', title: '周会' },
  { start: '10:00', end: '10:30', state: 'OTHERS', creatorName: '李四（研发）', title: '评审' },
  { start: '21:30', end: '22:00', state: 'FREE' },
  { start: '22:00', end: '22:30', state: 'FREE' },
]

describe('会议室展示工具（列表与选时页共用）', () => {
  it('workSlots 只保留 08:00–22:00 的格子', () => {
    const kept = workSlots(slots).map((s) => s.start)
    expect(kept).toEqual(['08:00', '09:00', '10:00', '21:30'])
  })

  it('slotLabel 按状态给出中文说明，占用人去掉括号后缀', () => {
    expect(slotLabel(slots[0])).toBe('空闲')
    expect(slotLabel(slots[2])).toBe('我的预约 · 周会')
    expect(slotLabel(slots[3])).toBe('李四预约的评审')
  })

  it('isPicked 左闭右开判断区间', () => {
    const range = { start: '08:00', end: '09:00' }
    expect(isPicked({ start: '08:00', end: '08:30', state: 'FREE' }, range)).toBe(true)
    expect(isPicked({ start: '08:30', end: '09:00', state: 'FREE' }, range)).toBe(true)
    expect(isPicked({ start: '09:00', end: '09:30', state: 'FREE' }, range)).toBe(false)
    expect(isPicked({ start: '08:00', end: '08:30', state: 'FREE' }, null)).toBe(false)
  })

  it('日期工具不依赖 dayjs，跨月正确', () => {
    expect(formatDate(new Date(2026, 11, 16))).toBe('2026-12-16')
    expect(formatDate(addDays(new Date(2026, 11, 31), 1))).toBe('2027-01-01')
  })

  it('预定成功事件常量独立，不与审批刷新混淆', () => {
    expect(EV_BOOKING_CHANGED).toBe('booking-changed')
  })
})
