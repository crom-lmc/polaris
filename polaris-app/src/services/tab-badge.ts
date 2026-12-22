/**
 * 底部「消息」tab 未读角标。
 *
 * 进入应用（tabBar 首页/我的页 onShow、App 从后台恢复）时就应加载角标，
 * 而不是等用户点进消息中心才显示。这里统一取数并设置 tabBar 角标，
 * 同时把页签口径的未读数存到 reactive 状态，供消息中心页读取。
 *
 * - 底部「消息」tab = 站内未读（settings feed kind=1+2），与页签「全部」同口径
 * - 页签「全部」= 站内未读；页签「待办」= 站内待办未读（kind=1）
 * 公告未读不叠加进底部角标：EHR 公告含大量历史数据，叠加会把未读角标撑成 99+，
 * 与页签「全部」显示的数字不一致，用户看到会困惑。
 */
import { reactive } from 'vue'
import { fetchNoticeUnreadCount } from '@/services/business-api'

/** 消息中心页签角标口径（供 pages/todo 读取展示） */
export const noticeBadges = reactive<{ all: number; todo: number }>({ all: 0, todo: 0 })

const MESSAGE_TAB_INDEX = 1
let refreshing = false
let pending = false

/** 刷新底部消息 tab 角标与页签未读数；失败静默，不影响进入应用。
 *  并发调用（如已读后立刻刷新 + 页面 onShow 同时触发）用 pending 补刷一次，避免丢掉最新未读数。 */
export async function refreshMessageBadge(): Promise<void> {
  if (refreshing) { pending = true; return }
  refreshing = true
  try {
    const [allCount, todoCount] = await Promise.all([
      fetchNoticeUnreadCount(), fetchNoticeUnreadCount(1),
    ])
    noticeBadges.all = allCount
    noticeBadges.todo = todoCount
    if (allCount > 0) {
      uni.setTabBarBadge({ index: MESSAGE_TAB_INDEX, text: allCount > 99 ? '99+' : String(allCount) })
    } else {
      uni.removeTabBarBadge({ index: MESSAGE_TAB_INDEX })
    }
  } catch { /* 角标失败不影响主流程 */ } finally {
    refreshing = false
    if (pending) {
      pending = false
      void refreshMessageBadge()
    }
  }
}
