/**
 * 系统通知（方案B：uni-push 2.0 在线通道）。
 *
 * 职责：
 * 1. 登录后在 APP-PLUS 端取 clientId 上报后端绑定（/api/settings/push/bind）；
 * 2. 监听推送消息与通知点击，按 payload 深链跳转到待办/审批详情；
 * 3. 登出时解绑。
 *
 * 兼容性：H5 / 小程序端全部空实现（无 Push 能力），条件编译保证打包时不带原生代码。
 * 所有失败静默降级——推送是锦上添花，绝不影响登录与业务。
 */
import { apiRequest } from '@/core/network/api-client'
import { APP_CODE, isMobileApprovalBiz } from './business-api'
import { shouldShowNotice } from './notice-prefs'
import { createActionNotification, decodePayload, type NotifActionPayload } from './notification-actions'
import { on, EV_PUSH_ACTION } from '@/shared/bus'
import { tokenStore } from '@/auth/token-store'

interface PushPayload {
  bizType?: string
  bizId?: string
  bizNo?: string
  kind?: number
  link?: string
}

let inited = false
let boundCid = ''

/** 是否已登录（有根令牌）。 */
function hasLogin(): boolean {
  const root = tokenStore.getRoot()
  return !!root && !!root.accessToken && !tokenStore.isExpired(root)
}

/**
 * Android 13+ 主动申请通知权限（POST_NOTIFICATIONS）。
 * HBuilderX 5.25+ 不再在启动时自动申请；不授权时个推能下发（code:0）但系统通知栏不弹，
 * 表现为「消息列表能看到、通知栏没有」。仅 Android 13（API 33）以上需要，低版本静默返回。
 * 用原生 plus.android.requestPermissions 而非 uni.requestSystemPermission，兼容所有基座版本。
 */
function requestNotificationPermission(): void {
  // #ifdef APP-PLUS
  try {
    const os = plus.os as { name?: string }
    if (os?.name !== 'Android') return
    const Build = plus.android.importClass('android.os.Build') as { VERSION?: { SDK_INT?: number } }
    const sdk = Build?.VERSION?.SDK_INT ?? 0
    if (sdk < 33) return
    plus.android.requestPermissions(
      ['android.permission.POST_NOTIFICATIONS'],
      () => { /* 已授权或此前已授权，无需处理 */ },
      () => { /* 拒绝：不打扰用户，站内消息仍可用 */ },
    )
  } catch {
    // 旧基座无原生权限 API：静默降级
  }
  // #endif
}

/** 上报 clientId 到后端绑定。 */
async function bindClientId(cid: string): Promise<void> {
  if (!cid || !hasLogin()) return
  try {
    await apiRequest<boolean>({
      appCode: APP_CODE.settings,
      url: '/api/settings/push/bind',
      method: 'POST',
      data: {
        clientId: cid,
        platform: 'android',
      },
    })
    boundCid = cid
  } catch {
    // 绑定失败静默：不影响使用，下次 onLaunch/onShow 会重试
  }
}

/**
 * 解析通知 payload 并跳转。
 * - 审批待办（有 bizId 且是移动端审批业务）：跳审批详情全屏页
 * - 其余：跳消息中心（todo tab）
 */
function routePayload(payload: PushPayload): void {
  const { bizId, bizType } = payload || {}
  // 审批通知的 bizId 即审批实例 ID，可直达详情；其余业务（考勤/薪资等）bizId 是单据 ID，
  // 移动端详情未接入，统一回消息中心列表，避免跳到查不到的详情页。
  const url = bizId && isMobileApprovalBiz(bizType)
    ? `/pages/approval-detail/index?id=${encodeURIComponent(bizId)}`
    : '/pages/todo/index'
  // 延时等待页面栈就绪（冷启动时 App.vue onLaunch 早于首页渲染）
  setTimeout(() => {
    try {
      uni.navigateTo({ url })
    } catch {
      try {
        uni.switchTab({ url: '/pages/todo/index' })
      } catch { /* 忽略：通知点击跳转失败不应崩溃 */ }
    }
  }, 300)
}

/**
 * 通知栏按钮跳转：
 * - approve → 审批详情（仅审批业务有 bizId 时）；无 bizId 回消息中心
 * - later → 消息中心
 */
function routeNotifAction(action: string, payload: NotifActionPayload): void {
  const url = action === 'approve' && payload.bizId && isMobileApprovalBiz(payload.bizType)
    ? `/pages/approval-detail/index?id=${encodeURIComponent(payload.bizId)}`
    : '/pages/todo/index'
  // 按钮用 getActivity 拉起时可能重建 MainActivity，放宽延时并重试一次，避免首页栈未就绪
  setTimeout(() => {
    if (url === '/pages/todo/index') {
      try { uni.switchTab({ url }) } catch { /* 忽略 */ }
      return
    }
    try {
      uni.navigateTo({ url })
    } catch {
      setTimeout(() => {
        try {
          uni.navigateTo({ url })
        } catch {
          try { uni.switchTab({ url: '/pages/todo/index' }) } catch { /* 忽略 */ }
        }
      }, 500)
    }
  }, 600)
}

/** 从推送透传消息里取 payload：可能是 JSON 字符串或对象。 */
function parsePayload(raw: unknown): PushPayload {
  if (!raw) return {}
  if (typeof raw === 'object') return raw as PushPayload
  try {
    return JSON.parse(String(raw)) as PushPayload
  } catch {
    return {}
  }
}

/** 初始化推送：取 clientId 上报 + 注册监听。重复调用安全。 */
export function initPush(): void {
  // #ifdef APP-PLUS
  if (inited) return
  inited = true
  // 通知栏按钮点击回调：replay=true 覆盖冷启动（点击早于监听注册）
  on(EV_PUSH_ACTION, (json) => {
    try {
      const parsed = JSON.parse(json) as { action?: string; payload?: NotifActionPayload }
      if (parsed?.action) routeNotifAction(parsed.action, parsed.payload || {})
    } catch { /* 忽略格式异常的按钮事件 */ }
  }, true)
  // 先申请通知权限，再取 cid：确保通知到达时系统允许展示通知栏
  requestNotificationPermission()
  try {
    // 点击通知栏：从 payload 取深链参数跳转
    uni.onPushMessage((res) => {
      // #ifdef APP-PLUS
      // UniPush 2.0 的 notification 在线时只走 receive 回调、不会自动弹系统通知栏，
      // 这里主动创建本地通知，保证前台/后台保活时通知栏可见（App 被彻底杀死仍需厂商通道）。
      if (res?.type === 'receive') {
        try {
          const raw = res.data as unknown
          let title = '北极星'
          let content = ''
          let payload = ''
          if (typeof raw === 'string') {
            content = raw
            try {
              const parsed = JSON.parse(raw) as Record<string, unknown>
              title = String(parsed.title || title)
              content = String(parsed.content || parsed.body || content)
              payload = String(parsed.payload || raw)
            } catch { /* 非 JSON 字符串直接用原文作为内容 */ }
          } else if (raw && typeof raw === 'object') {
            const obj = raw as Record<string, unknown>
            title = String(obj.title || title)
            content = String(obj.content || obj.body || '')
            payload = String(obj.payload || '')
          }
          // 用户级开关：分类偏好 + 夜间免打扰决定是否弹本机通知栏；消息中心列表不受影响
          const p = parsePayload(payload)
          if (content && shouldShowNotice({ title, content, bizType: p.bizType })) {
            // 优先构建带「去审批/稍后处理」按钮的系统通知；失败退回普通通知
            const ok = createActionNotification(title, content, p as NotifActionPayload)
            if (!ok) plus.push.createMessage(content, payload || content, { title })
          }
        } catch { /* 本地通知创建失败不影响主流程 */ }
        return
      }
      // #endif
      if (res?.type === 'click') {
        routePayload(parsePayload(res.data?.payload ?? res.data))
      }
    })

    uni.getPushClientId({
      success: (res) => {
        const cid = (res as { cid?: string })?.cid || ''
        if (cid) void bindClientId(cid)
      },
      fail: () => { /* 取不到 cid：自定义基座未打 Push 模块或未联网，静默 */ },
    })
  } catch {
    // 旧基座无 Push API：静默降级
  }
  // #endif
}

/** 登录成功后调用：补齐绑定（登录前 initPush 可能拿不到 cid）。 */
export function refreshPushBinding(): void {
  // #ifdef APP-PLUS
  if (!hasLogin()) return
  try {
    uni.getPushClientId({
      success: (res) => {
        const cid = (res as { cid?: string })?.cid || ''
        if (cid && cid !== boundCid) void bindClientId(cid)
      },
      fail: () => {},
    })
  } catch { /* 忽略 */ }
  // #endif
}

/** 登出解绑：在退出登录时调用（best effort，失败静默）。 */
export function unbindPush(): void {
  // #ifdef APP-PLUS
  boundCid = ''
  if (!hasLogin()) return
  try {
    void apiRequest<number>({
      appCode: APP_CODE.settings,
      url: '/api/settings/push/unbind',
      method: 'POST',
      data: {},
    }).catch(() => {})
  } catch { /* 忽略 */ }
  // #endif
}
