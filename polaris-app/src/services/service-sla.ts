/**
 * 服务台 SLA 期望完成时间计算。
 *
 * 与 PC 端 ServiceDesignLike.vue 的口径严格一致：
 * - 按紧急程度累计「工作小时」：跳过午休(12:00-13:30)、下班(18:00-次日 09:00)、周末；
 * - 最早不得早于「当前时间 + 2 小时」，不允许选过去或过近；
 * - 结果向上取整到分钟。
 *
 * 后端 ServiceRequests.TicketSaveRequest.expectDate 为 LocalDateTime
 * （数据库 svc_ticket.expect_date 为 datetime），前后端统一用
 * 'yyyy-MM-dd HH:mm' 精确到分钟，与 PC 端 a-date-picker value-format 一致。
 */

/** 紧急程度 → 工作小时。App 三档对齐 PC：紧急=1h、普通=4h（PC“中”）、低=8h */
export const URGENCY_WORK_HOURS: Record<string, number> = {
  HIGH: 1,
  NORMAL: 4,
  LOW: 8,
}

const WORK_START_MIN = 9 * 60
const WORK_END_MIN = 18 * 60
const LUNCH_START_MIN = 12 * 60
const LUNCH_END_MIN = 13 * 60 + 30
/** 最早可选：当前时间之后至少 2 小时 */
const MIN_EXPECT_LEAD_MS = 2 * 60 * 60 * 1000

function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

/** 格式化为 YYYY-MM-DD HH:mm（本地时区） */
export function formatDateTime(d: Date): string {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

/** 从 start 起累计 hours 个工作小时，返回到达的时刻 */
export function addWorkingHours(start: Date, hours: number): Date {
  let remain = Math.max(0, Number(hours) || 0) * 60
  const cur = new Date(start.getTime())
  // 防御：无限循环兜底（最多跨越 30 天）
  const deadline = start.getTime() + 30 * 24 * 60 * 60 * 1000
  while (remain > 0 && cur.getTime() < deadline) {
    const day = cur.getDay()
    if (day === 0 || day === 6) {
      cur.setDate(cur.getDate() + 1); cur.setHours(9, 0, 0, 0); continue
    }
    const mins = cur.getHours() * 60 + cur.getMinutes()
    if (mins < WORK_START_MIN) { cur.setHours(9, 0, 0, 0); continue }
    if (mins >= WORK_END_MIN) { cur.setDate(cur.getDate() + 1); cur.setHours(9, 0, 0, 0); continue }
    if (mins >= LUNCH_START_MIN && mins < LUNCH_END_MIN) { cur.setHours(13, 30, 0, 0); continue }
    const segmentEnd = mins < LUNCH_START_MIN ? LUNCH_START_MIN : WORK_END_MIN
    const available = segmentEnd - mins
    if (remain <= available) { cur.setMinutes(cur.getMinutes() + remain); return cur }
    remain -= available
    if (segmentEnd === LUNCH_START_MIN) cur.setHours(13, 30, 0, 0)
    else { cur.setDate(cur.getDate() + 1); cur.setHours(9, 0, 0, 0) }
  }
  return cur
}

/**
 * 按紧急程度计算期望完成时间，返回 YYYY-MM-DD HH:mm。
 * @param urgency 紧急程度编码 HIGH/NORMAL/LOW
 * @param now 基准时刻，默认当前；传入固定值便于测试
 */
export function calcExpectDateTime(urgency: string, now: Date = new Date()): string {
  const hours = URGENCY_WORK_HOURS[String(urgency || '').toUpperCase()] ?? URGENCY_WORK_HOURS.LOW
  const auto = addWorkingHours(now, hours)
  const min = new Date(now.getTime() + MIN_EXPECT_LEAD_MS)
  // 基准取 max(按优先级算出, now+2h)，再向上取整到分钟，避免落在 min 前几秒。
  const base = Math.max(auto.getTime(), min.getTime())
  return formatDateTime(new Date(Math.ceil(base / 60000) * 60000))
}

/**
 * 兼容旧调用：截取日期部分（YYYY-MM-DD）。
 * 现在后端expectDate为LocalDateTime，正常提交请用 calcExpectDateTime 的完整时间。
 */
export function expectDateOnly(dateTime: string): string {
  return String(dateTime || '').slice(0, 10)
}

/** 一步到位：按紧急程度算出可提交的时间（YYYY-MM-DD HH:mm，精确到分钟） */
export function calcExpectDate(urgency: string, now: Date = new Date()): string {
  return calcExpectDateTime(urgency, now)
}
