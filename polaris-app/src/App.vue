<script setup lang="ts">
import { onLaunch, onShow, onHide } from '@dcloudio/uni-app'
import { emit, EV_OAUTH_CALLBACK, EV_DEEPLINK } from '@/shared/bus'
import { handleDeepLink } from '@/core/deeplink/router'
import { authenticate } from '@/core/security/biometrics'
import { readBiometricEnabled } from '@/services/security-prefs'
import { tryAutoPunch } from '@/services/auto-punch'
import { initPush, refreshPushBinding } from '@/services/push'
import { initTheme, applyPageChrome } from '@/services/theme'
import { initElementAccess } from '@/core/authz/element-access'

/** setNavigationBarColor 只对当前页生效：每次路由切换后重新同步导航栏/窗口背景。
 *  App 与 H5 均注册；H5 上这些原生 API 为 no-op，不影响页面内部 CSS 变量方案。 */
function installRouteThemeSync() {
  const routes = ['navigateTo', 'redirectTo', 'switchTab', 'navigateBack', 'reLaunch'] as const
  routes.forEach((name) => {
    try {
      ;(uni as unknown as Record<string, (name: string, hooks: Record<string, () => void>) => void>)
        .addInterceptor?.(name, { complete: () => applyPageChrome() })
    } catch { /* 平台不支持拦截器时忽略 */ }
  })
}

// 冷启动/热启动：App 端通过 plus.globalEvent 接收 polaris:// 回跳与业务深链
// #ifdef APP-PLUS
function handleScheme(url: string) {
  if (!url) return
  if (url.startsWith('polaris://oauth/')) {
    // OAuth 回调：交给登录页换令牌
    emit(EV_OAUTH_CALLBACK, url)
    return
  }
  // 业务深链
  emit(EV_DEEPLINK, url)
  handleDeepLink(url)
}

onLaunch(() => {
  initTheme()
  initElementAccess()
  installRouteThemeSync()
  // 系统通知：初始化 uni-push（取 clientId 上报绑定 + 监听通知点击深链）
  initPush()
  const p = plus as unknown as {
    globalEvent?: { addEventListener?: (name: string, cb: (e: { url?: string }) => void) => void }
    runtime?: { arguments?: unknown }
  }
  // 冷启动：从启动参数取 scheme
  if (p?.globalEvent && p.runtime?.arguments) {
    const args = p.runtime.arguments
    const url = typeof args === 'string' ? args : (args as { url?: string })?.url
    if (url) setTimeout(() => handleScheme(url), 300)
  }
  // 热启动：监听 scheme 事件
  p?.globalEvent?.addEventListener?.('scheme', (e: { url?: string }) => {
    if (e?.url) handleScheme(e.url)
  })
})

let wasBackground = false

/** 生物锁失败时阻断交互：反复校验直到通过；无硬件/未开启按配置放行。 */
function requestUnlock() {
  authenticate('已从后台恢复，请验证身份以继续访问北极星').then((outcome) => {
    if (outcome === 'passed' || outcome === 'unavailable') return
    uni.showModal({
      title: '身份验证未通过',
      content: '请验证指纹或面容后继续使用北极星',
      confirmText: '重试验证',
      showCancel: false,
      success: () => requestUnlock(),
    })
  })
}

onShow(() => {
  // App 从后台恢复到前台时重新同步当前页导航栏（该 API 仅对当前页生效）
  applyPageChrome()
  // 从后台恢复且已登录时，触发生物锁二次校验
  if (wasBackground && readBiometricEnabled()) requestUnlock()
  wasBackground = false
  // 自动打卡：冷启动/从后台恢复时静默检测一次（服务内部判断开关、登录态并节流）
  setTimeout(() => { void tryAutoPunch() }, 1500)
  // 系统通知：登录态就绪后补齐 clientId 绑定（登录前取不到 cid 时在此重试）
  setTimeout(() => { refreshPushBinding() }, 1800)
})
onHide(() => { wasBackground = true })
// #endif

// #ifndef APP-PLUS
/** 腾讯地图 Key 只从本地环境变量读取，源码不写入任何可用 Key。
 *  H5 端 uni-app 内置 <map> 在组件初始化时读取 window.__uniConfig.qqMapKey，
 *  因此需在 onLaunch 阶段注入；未配置时打卡页显示地图配置提示，不影响其他功能。 */
const TMAP_KEY_PLACEHOLDER = 'Please apply for your own key at Tencent LBS Open Platform and replace this placeholder'
onLaunch(() => {
  initTheme()
  installRouteThemeSync()
  // #ifdef H5
  try {
    const raw = String((import.meta as any).env?.VITE_TMAP_KEY || '')
    if (raw && raw !== TMAP_KEY_PLACEHOLDER) {
      const runtime = window as unknown as { __uniConfig?: { qqMapKey?: string } }
      if (runtime.__uniConfig) runtime.__uniConfig.qqMapKey = raw
    }
  } catch { /* 非浏览器环境忽略 */ }
  // #endif
})
// #endif
</script>

<style>
/* H5（浏览器/HBuilderX 预览）隐藏滚动条：原生 App 从不显示滚动条，
   浏览器预览时那条竖条会破坏 App 观感。仅隐藏视觉，不影响滚动能力。
   用条件编译限制在 H5，打包 App 端不需要。 */
/* #ifdef H5 */
html, body, uni-page-body, uni-page-wrapper {
  scrollbar-width: none; /* Firefox */
}
html::-webkit-scrollbar,
body::-webkit-scrollbar,
uni-page-body::-webkit-scrollbar,
uni-page-wrapper::-webkit-scrollbar {
  display: none; /* Chrome / Safari / webview */
  width: 0 !important;
  height: 0 !important;
}
/* #endif */

/* 主题变量：浅色值严格等于改造前的原始色值，确保浅色模式外观不变。
   页面根节点绑定 .theme-dark 后，整棵子树的变量自动切换为暗色值。 */
page, uni-page-body {
  background:var(--bg-page);
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;

  /* 自定义导航栏总高 = 状态栏 + 44px 标题栏；供页面内容顶部留白，避免被 fixed 导航栏遮挡 */
  --nav-total-height: calc(var(--status-bar-height, 20px) + 44px);

  /* 背景层 */
  --bg-page: #f5f6f8;
  --bg-card: #ffffff;
  --bg-soft: #f8f9fb;
  --bg-fill: #f3f4f6;
  --tint-brand: #eef2ff;
  --tint-warn: #fff7e6;
  --tint-danger: #fff1f0;
  --tint-success: #e8f7ee;
  --tint-purple: #f9f0ff;
  --slot-past: #f0f0f0;
  --slot-past-alt: #dedede;
  --slot-disabled: #bfbfbf;
  --line-soft: #e5e6eb;

  /* 文字层 */
  --text-1: #111827;
  --text-1b: #1f2937;
  --text-2: #374151;
  --text-3: #4b5563;
  --text-4: #6b7280;
  --text-5: #9ca3af;
  --text-6: #c0c4cc;

  /* 线条层 */
  --line: #e5e7eb;
  --line-brand: #dbe2ff;

  /* 品牌语义色（社区/论坛等场景统一取用，浅色与深色同值保持品牌识别） */
  --primary: #2f54eb;
  --primary-deep: #1b3fa8;
  --danger: #f5222d;
  --success: #13a8a8;
  --warning: #fa8c16;
  --card-shadow: 0 4rpx 20rpx rgba(17,24,39,.04);

  /* 自定义导航栏：与 services/theme.ts 的 NAV_BG_* 保持一致 */
  --nav-bg: #F8F8F8;
  --nav-fg: #000000;
}

/* App 端底部白边修复：
   1) 让每个页面根节点 .page 铺满 webview 可视区，直接盖住底部露出的白色原生底。
      App 的 webview 高度已扣除原生 tabBar，铺满不会多出滚动条。
      H5 的 tabBar 是文档流内的占位，撑满会多出 50px 滚动条，故仅 App 端生效。
   2) 根容器透明作为兜底：即使个别页面未铺满，也露出已同步为当前主题的原生背景。 */
/* #ifdef APP-PLUS */
page, uni-page-body { background: transparent; }
.page { min-height: 100vh; box-sizing: border-box; }
/* #endif */

/* 深色：背景由浅到深，文字由深到浅，品牌/状态色保持语义不反色 */
.theme-dark,
page.theme-dark,
uni-page-body .theme-dark {
  background:var(--bg-page);
  color:var(--text-2);

  --bg-page: #0e1015;
  --bg-card: #191c23;
  --bg-soft: #151820;
  --bg-fill: #222631;
  --tint-brand: #1b2444;
  --tint-warn: #3b2c18;
  --tint-danger: #391c22;
  --tint-success: #16302b;
  --tint-purple: #2c2140;
  --slot-past: #2a2f39;
  --slot-past-alt: #343a46;
  --slot-disabled: #3a404c;
  --line-soft: #2b3040;

  --text-1: #eef0f4;
  --text-1b: #e2e6ee;
  --text-2: #ccd2dd;
  --text-3: #aab2c0;
  --text-4: #9098a8;
  --text-5: #717a8a;
  --text-6: #545d6e;

  --line: #2b3040;
  --line-brand: #35406b;

  /* 品牌语义色：深色下略提亮以保证对比度 */
  --primary: #5b7cfa;
  --primary-deep: #2f54eb;
  --danger: #ff4d4f;
  --success: #2ac4c4;
  --warning: #ffa940;
  --card-shadow: 0 4rpx 20rpx rgba(0,0,0,.2);

  --nav-bg: #151821;
  --nav-fg: #ffffff;
}
</style>
