/**
 * 系统通知栏「去审批 / 稍后处理」快捷按钮（Android）。
 *
 * uni-push 的 plus.push.createMessage 不支持通知 Action 按钮，这里用 plus.android
 * 直接调原生 Notification.Builder.addAction() 构建带按钮通知。无需原生插件/自定义基座。
 *
 * 按钮与正文的 PendingIntent 统一用 getActivity 拉起 MainActivity，并在 Intent extra
 * 中携带动作与 payload：进程被彻底杀死后点按钮也能拉起 App，由 App.vue 的
 * consumeLaunchIntent() → EV_PUSH_ACTION → push.ts 的 routeNotifAction() 完成跳转；
 * App 在后台时点按钮则由 onShow 补读 Intent 跳转（按 token 去重避免重复跳）。
 *
 * 只在 APP-PLUS 且 Android 生效；所有原生调用 try/catch 静默降级，
 * 失败时不弹按钮，退回普通通知，绝不影响主流程。
 */
import { emit, EV_PUSH_ACTION } from '@/shared/bus'
import { isMobileApprovalBiz } from '@/services/business-api'

/** 按钮动作 */
export type NotifAction = 'approve' | 'later'
/** 通知携带的跳转上下文 */
export interface NotifActionPayload {
  bizType?: string
  bizId?: string
  title?: string
  content?: string
}

const EXTRA_ACTION = 'polaris_notif_action'
const EXTRA_PAYLOAD = 'polaris_notif_payload'
const EXTRA_TOKEN = 'polaris_notif_token'
const CHANNEL_ID = 'polaris_notify_action'
const PKG = 'com.laimengchao.polaris'

/** Android Intent 常量：NEW_TASK | CLEAR_TOP，确保后台点击时重建 MainActivity 并拿到最新 Intent */
const FLAG_ACTIVITY_NEW_TASK = 0x10000000
const FLAG_ACTIVITY_CLEAR_TOP = 0x04000000

/** plus.android 类型定义过严，用宽松代理承载原生调用 */
type AndroidProxy = {
  importClass: (name: string | object) => any
  runtimeMainActivity: () => any
}
// eslint-disable-next-line @typescript-eslint/no-explicit-any
declare const plus: { android: AndroidProxy; os: { name?: string } }

/** 已消费的通知动作 token：onLaunch 与 onShow 都会读 Intent，避免同一按钮重复跳转 */
let lastConsumedToken = ''

function encodePayload(payload: NotifActionPayload): string {
  try { return JSON.stringify(payload || {}) } catch { return '{}' }
}

/** 从 Intent extra 取回 payload */
export function decodePayload(raw: string | undefined): NotifActionPayload {
  if (!raw) return {}
  try { return JSON.parse(raw) as NotifActionPayload } catch { return {} }
}

/**
 * 解析按钮/正文点击：从 Intent 里取 action 与 payload，emit 给 push.ts 跳转。
 */
export function handleNotifActionIntent(intent: unknown): boolean {
  // #ifdef APP-PLUS
  try {
    plus.android.importClass('android.content.Intent')
    const getExtra = (name: string): string => {
      try {
        const obj = plus.android.importClass(intent as object)
        return (obj?.getStringExtra?.(name)) || ''
      } catch { return '' }
    }
    const action = getExtra(EXTRA_ACTION)
    if (action !== 'approve' && action !== 'later') return false
    const token = getExtra(EXTRA_TOKEN)
    if (token && token === lastConsumedToken) return false
    if (token) lastConsumedToken = token
    const payload = decodePayload(getExtra(EXTRA_PAYLOAD))
    emit(EV_PUSH_ACTION, JSON.stringify({ action: action as NotifAction, payload }))
    return true
  } catch {
    return false
  }
  // #endif
  return false
}

/** 构造点击后拉起 MainActivity 的 Intent，动作与 payload 随 extra 透传 */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
function buildOpenIntent(Intent: any, action: NotifAction, serialized: string, token: string): any {
  const intent = new Intent('android.intent.action.VIEW')
  intent.putExtra(EXTRA_ACTION, action)
  intent.putExtra(EXTRA_PAYLOAD, serialized)
  intent.putExtra(EXTRA_TOKEN, token)
  intent.setPackage(PKG)
  intent.addFlags(FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TOP)
  return intent
}

/**
 * 创建带「去审批 / 稍后处理」按钮的系统通知。
 * @returns 是否成功创建；失败返回 false，调用方应退回 plus.push.createMessage 普通通知
 */
export function createActionNotification(title: string, content: string, payload: NotifActionPayload): boolean {
  // #ifdef APP-PLUS
  try {
    if (plus.os?.name !== 'Android') return false

    const main = plus.android.runtimeMainActivity()
    const ctx = main.getApplicationContext ? main.getApplicationContext() : main
    const Build = plus.android.importClass('android.os.Build')
    const sdk = Number(Build?.VERSION?.SDK_INT ?? 0)

    const Intent = plus.android.importClass('android.content.Intent')
    const PendingIntent = plus.android.importClass('android.app.PendingIntent')
    const NotificationManager = plus.android.importClass('android.app.NotificationManager')
    const nm = NotificationManager.from(ctx)

    // Android 8+ 需建渠道
    if (sdk >= 26) {
      const Channel = plus.android.importClass('android.app.NotificationChannel')
      const ch = new Channel(CHANNEL_ID, '北极星通知', 4) // IMPORTANCE_HIGH
      nm.createNotificationChannel(ch)
    }

    const serialized = encodePayload(payload)
    const token = `${Date.now()}-${Math.floor(Math.random() * 1e6)}`
    const canApprove = !!(payload.bizId && isMobileApprovalBiz(payload.bizType))

    // 小图标：用系统内置 drawable，避免依赖 App 内资源 id
    const R = plus.android.importClass('android.R$drawable')
    const smallIcon = Number(R?.stat_notify_more ?? R?.ic_dialog_email ?? 0)

    // Android 12+ 要求 PendingIntent 显式指定可变性标志
    const FLAG_IMMUTABLE = Number(PendingIntent?.FLAG_IMMUTABLE ?? 0x04000000)
    const FLAG_UPDATE_CURRENT = Number(PendingIntent?.FLAG_UPDATE_CURRENT ?? 0x08000000)
    const flags = FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT

    const Builder = sdk >= 26
      ? plus.android.importClass('android.app.Notification$Builder')
      : plus.android.importClass('android.support.v4.app.NotificationCompat$Builder')
    const b = sdk >= 26 ? new Builder(ctx, CHANNEL_ID) : new Builder(ctx)
    b.setSmallIcon(smallIcon)
    b.setContentTitle(title || '北极星')
    b.setContentText(content || '')
    b.setAutoCancel(true)
    b.setOngoing(true)

    // 正文：拉起 App 进消息中心
    const contentIntent = buildOpenIntent(Intent, 'later', serialized, `${token}-body`)
    b.setContentIntent(PendingIntent.getActivity(ctx, 100, contentIntent, flags))

    // 「去审批」：仅审批业务显示，直达审批详情
    if (canApprove) {
      const approveIntent = buildOpenIntent(Intent, 'approve', serialized, `${token}-approve`)
      b.addAction(smallIcon, '去审批', PendingIntent.getActivity(ctx, 101, approveIntent, flags))
    }

    // 「稍后处理」：进消息中心
    const laterIntent = buildOpenIntent(Intent, 'later', serialized, `${token}-later`)
    b.addAction(smallIcon, '稍后处理', PendingIntent.getActivity(ctx, 102, laterIntent, flags))

    nm.notify(2000 + Math.floor(Math.random() * 1000), b.build())
    return true
  } catch {
    return false
  }
  // #endif
  return false
}

/**
 * 冷/热启动读取启动 Intent：App 被通知正文或按钮拉起时，读 extra 跳转。
 * 由 App.vue onLaunch 与 onShow 调用，token 去重保证只跳一次。
 */
export function consumeLaunchIntent(): void {
  // #ifdef APP-PLUS
  try {
    if (plus.os?.name !== 'Android') return
    const main = plus.android.runtimeMainActivity()
    const intent = main.getIntent ? main.getIntent() : null
    if (intent) handleNotifActionIntent(intent)
  } catch { /* 忽略 */ }
  // #endif
}

/** 暴露给 push.ts 判断当前平台是否支持 */
export function supportsActionNotification(): boolean {
  // #ifdef APP-PLUS
  return plus.os?.name === 'Android'
  // #endif
  return false
}
