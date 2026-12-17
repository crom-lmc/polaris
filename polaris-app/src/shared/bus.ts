/** 轻量事件总线：用于把 App.vue 捕获的 OAuth 回跳/深链事件传给当前页面。 */
type Handler = (payload: string) => void
const listeners = new Map<string, Set<Handler>>()
/** 冷启动时事件可能早于页面挂载，保存最后一次事件供页面重放。 */
const latest = new Map<string, string>()

/**
 * 注册监听。replay=true 时，若已有未消费的事件，会立即回放一次。
 */
export function on(event: string, handler: Handler, replay = false): () => void {
  if (!listeners.has(event)) listeners.set(event, new Set())
  listeners.get(event)!.add(handler)
  if (replay) {
    const pending = latest.get(event)
    if (pending !== undefined) {
      latest.delete(event)
      try { handler(pending) } catch { /* 单个监听异常不影响其他 */ }
    }
  }
  return () => listeners.get(event)?.delete(handler)
}

export function emit(event: string, payload: string): void {
  latest.set(event, payload)
  listeners.get(event)?.forEach((h) => {
    try { h(payload) } catch { /* 单个监听异常不影响其他 */ }
  })
}

export function clearLatest(event: string): void {
  latest.delete(event)
}

export const EV_OAUTH_CALLBACK = 'oauth-callback'
export const EV_DEEPLINK = 'deeplink'
/** 审批撤回/处理后通知业务列表刷新（载荷为审批实例 ID） */
export const EV_APPROVAL_CHANGED = 'approval-changed'
/** 会议室预定成功后通知档期列表刷新（载荷为会议室 ID） */
export const EV_BOOKING_CHANGED = 'booking-changed'
/** 知识详情收藏/点赞后通知浏览/收藏列表刷新（载荷为知识 ID） */
export const EV_WIKI_CHANGED = 'wiki-changed'
/** 社区发帖/草稿变更后通知列表刷新 */
export const EV_FORUM_CHANGED = 'forum-changed'
