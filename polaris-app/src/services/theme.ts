/** 深色模式主题服务：三种模式（浅色 / 深色 / 跟随系统）+ 持久化 + 原生导航栏/tabBar 联动。
 *
 * 设计要点：
 * - 浅色=原值、深色=暗色对应值，全部收敛到 App.vue 的 CSS 变量，页面只绑一个 root class。
 * - 存储不可用时降级为进程内内存态，保证同一次启动期间切换仍然生效。
 * - 所有 uni 原生 API 均做守卫，便于纯 Node 单测直接 import。
 * - setNavigationBarColor 仅对「当前页面」生效，页面切换后必须重新调用，
 *   因此把导航栏/窗口背景同步拆成独立函数，由路由拦截器在每个页面 onShow 后触发。
 * - 跟随系统：读取系统主题并在其变化时更新响应式状态，页面配色与原生 chrome 一起联动。
 */

import { computed, ref, watch } from 'vue'

/** 用户可选主题模式 */
export type ThemeMode = 'light' | 'dark' | 'system'
/** 系统实际呈现的主题 */
type SystemTheme = 'light' | 'dark'

const STORAGE_KEY = 'polaris.theme.mode'
const DARK_CLASS = 'theme-dark'

const NAV_BG_DARK = '#151821'
const NAV_BG_LIGHT = '#ffffff'
const WINDOW_BG_DARK = '#0e1015'
const WINDOW_BG_LIGHT = '#f5f6f8'
const TABBAR_BG_DARK = '#151821'
const TABBAR_BG_LIGHT = '#ffffff'

/** 存储不可用时的进程内兜底 */
let memoryMode: ThemeMode | null = null

/** 读取系统当前主题（App / H5 / 小程序） */
function readSystemTheme(): SystemTheme {
  try {
    if (typeof uni !== 'undefined') {
      const info = uni.getSystemInfoSync?.() as { theme?: string } | undefined
      if (info?.theme === 'dark' || info?.theme === 'light') return info.theme
    }
  } catch { /* 平台不支持时忽略 */ }
  try {
    const win = globalThis as unknown as {
      matchMedia?: (q: string) => { matches: boolean }
    }
    if (win.matchMedia?.('(prefers-color-scheme: dark)')?.matches) return 'dark'
  } catch { /* 非浏览器环境忽略 */ }
  return 'light'
}

/** 系统主题响应式状态 */
const systemTheme = ref<SystemTheme>(readSystemTheme())

function readMode(): ThemeMode {
  try {
    const stored = memoryMode ?? (typeof uni !== 'undefined' ? uni.getStorageSync(STORAGE_KEY) : '')
    return stored === 'dark' || stored === 'light' || stored === 'system' ? stored : 'light'
  } catch {
    return memoryMode ?? 'light'
  }
}

/** 用户选择的模式 */
const mode = ref<ThemeMode>(readMode())

/** 当前实际生效的明暗（跟随系统时取系统主题） */
export const isDark = computed(() =>
  mode.value === 'dark' || (mode.value === 'system' && systemTheme.value === 'dark'))

/** 绑定到每个页面根节点的 class，CSS 变量随它在整棵子树内切换 */
export const themeClass = computed(() => (isDark.value ? DARK_CLASS : ''))
/** 当前用户选择的模式，供设置项展示 */
export const themeMode = computed(() => mode.value)

/** 同步当前页导航栏配色。注意：该 API 只对当前页面生效，页面切换后需重新调用。
 *  animation.duration=0 关闭默认 300ms 渐变：否则每进一个页面都会看到导航栏
 *  从 pages.json 的白色慢慢过渡到目标色，深色模式下尤其明显。 */
export function applyNavigationBar(): void {
  if (typeof uni === 'undefined') return
  const dark = isDark.value
  try {
    uni.setNavigationBarColor({
      backgroundColor: dark ? NAV_BG_DARK : NAV_BG_LIGHT,
      frontColor: dark ? '#ffffff' : '#000000',
      // animation 显式传 0：文档虽称 duration 默认 0，但 App 端实测仍有渐变，
      // 必须显式声明才能稳定关掉「白→深色」的过渡过程。
      animation: { duration: 0, timingFunc: 'linear' },
    })
  } catch { /* 平台不支持时忽略 */ }
}

/** 同步 tabBar 配色（全局生效，一次设置覆盖所有 tab 页） */
export function applyTabBar(): void {
  if (typeof uni === 'undefined') return
  const dark = isDark.value
  try {
    uni.setTabBarStyle({
      backgroundColor: dark ? TABBAR_BG_DARK : TABBAR_BG_LIGHT,
      color: dark ? '#8b93a1' : '#9aa0ab',
      selectedColor: '#2f54eb',
      borderStyle: dark ? 'white' : 'black',
    })
  } catch { /* 平台不支持时忽略 */ }
}

/** 同步文档根节点的主题 class：让 page / uni-page-body 上的 CSS 变量与背景直接跟随当前主题，
 *  不再依赖原生 setBackgroundColor 的调用时机（路由切换时新 WebView 可能尚未就绪，
 *  仅靠原生 API 会漏出浅色/白色底色，形成深色模式下的底部与两侧白边）。 */
function syncDocumentTheme(dark: boolean): void {
  if (typeof document === 'undefined') return
  try {
    const targets = [
      document.documentElement,
      document.body,
      ...Array.from(document.querySelectorAll('uni-page-body, page')),
    ].filter(Boolean) as Element[]
    targets.forEach((el) => el.classList.toggle(DARK_CLASS, dark))
  } catch { /* 非 DOM 环境忽略 */ }
}

/** 同步窗口背景色：避免页面内容未铺满时露出白色 webview 底色（底部白条）。 */
export function applyWindowBackground(): void {
  const dark = isDark.value
  const bg = dark ? WINDOW_BG_DARK : WINDOW_BG_LIGHT
  syncDocumentTheme(dark)
  if (typeof uni === 'undefined') return
  try {
    // App 端支持 setBackgroundColor；H5/小程序不支持时静默忽略
    ;(uni as unknown as { setBackgroundColor?: (o: { backgroundColor: string }) => void })
      .setBackgroundColor?.({ backgroundColor: bg })
  } catch { /* 平台不支持时忽略 */ }
  try {
    // App-Plus 直接改 webview 背景，作为 setBackgroundColor 的兜底
    const plusObj = (globalThis as unknown as {
      plus?: { webview?: { currentWebview?: () => { setStyle?: (s: { background: string }) => void } } }
    }).plus
    plusObj?.webview?.currentWebview?.()?.setStyle?.({ background: bg })
  } catch { /* 非 App 端忽略 */ }
}

/** 把导航栏、tabBar、窗口背景同步为当前主题。
 *  页面切换后调用 applyPageChrome()；主题切换/启动时调用本函数做全量同步。 */
export function applySystemChrome(): void {
  applyNavigationBar()
  applyTabBar()
  applyWindowBackground()
}

/** 页面切换后调用：导航栏色只对当前页生效，必须逐个页面重新应用；
 *  tabBar 在 App 端需等页面渲染后才能设置成功（onLaunch 阶段设置会被忽略），
 *  因此同样在每个页面 onShow 时重复应用；窗口背景保持兜底。 */
export function applyPageChrome(): void {
  applyNavigationBar()
  applyTabBar()
  applyWindowBackground()
}

/** 监听系统主题变化（跟随系统模式下实时联动） */
let systemListenerInstalled = false
function installSystemThemeListener(): void {
  if (systemListenerInstalled || typeof uni === 'undefined') return
  systemListenerInstalled = true
  try {
    ;(uni as unknown as {
      onThemeChange?: (cb: (res: { theme?: string }) => void) => void
    }).onThemeChange?.((res) => {
      if (res?.theme === 'dark' || res?.theme === 'light') systemTheme.value = res.theme
    })
  } catch { /* 平台不支持时忽略 */ }
  try {
    const win = globalThis as unknown as {
      matchMedia?: (q: string) => {
        matches: boolean
        addEventListener?: (t: string, cb: (e: { matches: boolean }) => void) => void
      }
    }
    const mq = win.matchMedia?.('(prefers-color-scheme: dark)')
    mq?.addEventListener?.('change', (e) => {
      systemTheme.value = e.matches ? 'dark' : 'light'
    })
  } catch { /* 非浏览器环境忽略 */ }
}

/** 启动时调用：应用已保存的主题到原生区域，并安装系统主题监听 */
export function initTheme(): void {
  installSystemThemeListener()
  applySystemChrome()
}

/** 设置主题并持久化；相同值不重复触发 */
export function setTheme(next: ThemeMode): void {
  if (mode.value === next) return
  mode.value = next
  memoryMode = next
  try {
    if (typeof uni !== 'undefined') uni.setStorageSync(STORAGE_KEY, next)
  } catch { /* 存储不可用时已降级为内存态 */ }
  applySystemChrome()
}

/** 明暗实际值变化时（含跟随系统），同步原生 chrome */
watch(isDark, () => { applySystemChrome() })

/** 浅色/深色互相切换（保留兼容）；跟随系统请用 setTheme('system') */
export function toggleTheme(): void {
  setTheme(isDark.value ? 'light' : 'dark')
}
