/**
 * Android 物理返回键统一处理。
 *
 * 必须由「页面级」onBackPress 调用（app.mixin 注入的对物理返回键不生效，
 * 官方只识别页面自身声明的钩子）。两类页面两种行为：
 *
 * - tabBar 页（工作台/消息/我的）：标准双击退出——首次按键拦下弹提示，
 *   2 秒内再按才真正退出；提示 2 秒后自动消失；防止误触直接退到桌面。
 * - 其余所有页面：绝不退出 App——有上级页面时正常返回，页面栈底时回工作台。
 *   避免 redirectTo/reLaunch 进入的功能页成栈底后，按物理键直接退出。
 *
 * 时间戳放模块顶层，跨页共享、切页不重置。
 */

import { ref } from 'vue'

const DOUBLE_EXIT_MS = 2000
let lastBackAt = 0
let hintTimer: ReturnType<typeof setTimeout> | null = null

/** 双击退出提示条的显隐状态：由 tabBar 页的浮层组件读取，显示 2 秒后自动消失。 */
export const exitHintVisible = ref(false)

function clearHintTimer() {
  if (hintTimer !== null) {
    clearTimeout(hintTimer)
    hintTimer = null
  }
}

function hideHint() {
  clearHintTimer()
  exitHintVisible.value = false
}

function showHint() {
  clearHintTimer()
  exitHintVisible.value = true
  // 提示条 2 秒后自动消失，与双击退出窗口一致；到期只收提示，不退出。
  hintTimer = setTimeout(() => {
    hintTimer = null
    exitHintVisible.value = false
  }, DOUBLE_EXIT_MS)
}

/** tabBar 页：双击退出。返回 true 表示已拦截。 */
export function handleTabBarBackPress(from?: string): boolean {
  // #ifdef APP-PLUS
  if (from !== 'backbutton') return false
  const now = Date.now()
  if (now - lastBackAt < DOUBLE_EXIT_MS) {
    lastBackAt = 0
    hideHint()
    plus.runtime.quit()
    return true
  }
  lastBackAt = now
  showHint()
  return true
  // #endif
  return false
}

/** 非 tabBar 页：不退出。有上级正常返回；栈底回工作台。返回 true 表示已拦截。 */
export function handlePageBackPress(from?: string): boolean {
  // #ifdef APP-PLUS
  if (from !== 'backbutton') return false
  if (getCurrentPages().length > 1) return false // 交给框架正常返回上一页
  lastBackAt = 0 // 离开 tabBar 体系，清掉双击计时，避免回到 tabBar 时误退
  hideHint()
  uni.switchTab({ url: '/pages/index/index' })
  return true
  // #endif
  return false
}

/** 离开 tabBar 页（如点进功能页/切 tab）时隐藏提示条，避免残留。 */
export function hideExitHint(): void {
  hideHint()
}
