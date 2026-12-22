/**
 * 通知偏好（本机）：四类提醒开关 + 夜间免打扰。
 *
 * 说明：后端 NoticeRule 仅管理员配置，无用户级开关端点；这里控制的是
 * 「App 收到推送后是否在系统通知栏弹本地提醒」，不拦截厂商通道下发。
 * 站内消息列表不受影响——关掉提醒只是不弹通知栏，消息仍可在消息中心查看。
 */
export type NoticeCategory = 'approve' | 'result' | 'system' | 'remind'

export interface NoticePrefs {
  approve: boolean
  result: boolean
  system: boolean
  remind: boolean
  dnd: boolean
}

const STORAGE_KEY = 'polaris.notice.prefs'

export const DEFAULT_NOTICE_PREFS: NoticePrefs = {
  approve: true,
  result: true,
  system: true,
  remind: true,
  dnd: false,
}

export function readNoticePrefs(): NoticePrefs {
  try {
    const raw = uni.getStorageSync(STORAGE_KEY)
    if (raw && typeof raw === 'object') return { ...DEFAULT_NOTICE_PREFS, ...(raw as Partial<NoticePrefs>) }
  } catch { /* 无本地存储能力时忽略 */ }
  return { ...DEFAULT_NOTICE_PREFS }
}

export function saveNoticePrefs(prefs: NoticePrefs): void {
  try { uni.setStorageSync(STORAGE_KEY, { ...prefs }) } catch { /* ignore */ }
}

/** 关键词 + 业务类型推断推送类别，与四类开关一一对应。 */
export function classifyNotice(input: { title?: string; content?: string; bizType?: string }): NoticeCategory {
  const text = `${input.title || ''} ${input.content || ''}`
  if (/通过|驳回|已审批|已完成|审批结果|处理完成/.test(text)) return 'result'
  if (/待办|等待您|待您审批|待审批|需要我审批|提交.*申请/.test(text)) return 'approve'
  if (/系统|维护|报警|调度|账号|登录|安全|升级|账号异常/.test(text)) return 'system'
  if (/提醒|截止|届满|即将|待处理|转正|考勤/.test(text)) return 'remind'
  // 业务单据兜底：审批类推送默认按待办提醒
  if (input.bizType) return 'approve'
  return 'system'
}

/** 夜间免打扰时段：22:00 – 08:00（跨零点）。 */
function isQuietHours(now = new Date()): boolean {
  const h = now.getHours()
  return h >= 22 || h < 8
}

/**
 * 是否允许弹本机通知栏提醒。
 * 夜间免打扰只压低优先级类别；审批待办视为紧急，夜间仍弹，避免误事。
 */
export function shouldShowNotice(input: { title?: string; content?: string; bizType?: string }): boolean {
  const prefs = readNoticePrefs()
  const category = classifyNotice(input)
  if (!prefs[category]) return false
  if (prefs.dnd && isQuietHours() && category !== 'approve') return false
  return true
}
