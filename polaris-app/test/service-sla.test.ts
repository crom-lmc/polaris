import { describe, it, expect } from 'vitest'
import {
  URGENCY_WORK_HOURS, addWorkingHours, calcExpectDateTime, calcExpectDate,
  expectDateOnly, formatDateTime,
} from '@/services/service-sla'

/** 固定基准：2026-12-17 周四 10:00 本地时间（工作时段内） */
function at(hour = 10, minute = 0, day = 17): Date {
  return new Date(2026, 11, day, hour, minute, 0, 0)
}

describe('服务台 SLA 期望完成时间', () => {
  it('紧急程度工作小时与 PC 口径一致', () => {
    expect(URGENCY_WORK_HOURS).toMatchObject({ HIGH: 1, NORMAL: 4, LOW: 8 })
  })

  it('formatDateTime 补零到 YYYY-MM-DD HH:mm', () => {
    expect(formatDateTime(at(9, 5))).toBe('2026-12-17 09:05')
  })

  it('工作时段内直接累加小时（不跨午休/下班）', () => {
    expect(formatDateTime(addWorkingHours(at(10, 0), 1))).toBe('2026-12-17 11:00')
    expect(formatDateTime(addWorkingHours(at(10, 0), 2))).toBe('2026-12-17 12:00')
  })

  it('跨午休：12:00 累加 1 小时落到 13:30 之后', () => {
    // 11:30 + 1h；12:00-13:30 不计，结果为 14:00
    expect(formatDateTime(addWorkingHours(at(11, 30), 1))).toBe('2026-12-17 14:00')
  })

  it('跨下班：17:00 累加 2 小时落到次日 10:00', () => {
    expect(formatDateTime(addWorkingHours(at(17, 0), 2))).toBe('2026-12-18 10:00')
  })

  it('周末不计工作小时：周五 17:30 + 1h → 下周一 09:30', () => {
    // 2026-12-18 为周五；17:30-18:00 用掉 0.5h，剩余 0.5h 越过周末到周一(12-21) 09:30
    expect(formatDateTime(addWorkingHours(at(17, 30, 18), 1))).toBe('2026-12-21 09:30')
  })

  it('最早不早于 now+2h：紧急(1h)取 now+2h 下限', () => {
    // 10:00 + 1h = 11:00，但下限 12:00，取 12:00
    expect(calcExpectDateTime('HIGH', at(10, 0))).toBe('2026-12-17 12:00')
  })

  it('优先级越高期望完成越早（同一基准）', () => {
    const high = calcExpectDateTime('HIGH', at(10, 0))
    const normal = calcExpectDateTime('NORMAL', at(10, 0))
    const low = calcExpectDateTime('LOW', at(10, 0))
    expect(high <= normal).toBe(true)
    expect(normal <= low).toBe(true)
  })

  it('calcExpectDate 返回精确到分钟的完整时间，后端 LocalDateTime 口径', () => {
    expect(expectDateOnly('2026-12-17 14:00')).toBe('2026-12-17')
    // 带分钟，与 PC value-format 'YYYY-MM-DD HH:mm' 一致
    expect(calcExpectDate('HIGH', at(10, 0))).toBe('2026-12-17 12:00')
    expect(calcExpectDate('NORMAL', at(10, 0))).toMatch(/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/)
  })

  it('未知紧急程度回退到最低优先级(8h)', () => {
    expect(calcExpectDateTime('UNKNOWN', at(10, 0))).toBe(calcExpectDateTime('LOW', at(10, 0)))
  })
})
