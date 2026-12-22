<script setup lang="ts">
import { onLaunch, onShow, onHide } from '@dcloudio/uni-app'
import { emit, EV_OAUTH_CALLBACK, EV_DEEPLINK } from '@/shared/bus'
import { handleDeepLink } from '@/core/deeplink/router'
import { isLoggedIn } from '@/auth/auth'
import { beginUnlockFlow, getUnlockFlowDoneAt, isUnlockFlowActive } from '@/core/security/biometrics'
import { readBiometricEnabled } from '@/services/security-prefs'
import { tryAutoPunch } from '@/services/auto-punch'
import { initPush, refreshPushBinding } from '@/services/push'
import { initTheme, applyPageChrome } from '@/services/theme'
import { initElementAccess } from '@/core/authz/element-access'
import { refreshMessageBadge } from '@/services/tab-badge'
import { consumeLaunchIntent } from '@/services/notification-actions'
/** setNavigationBarColor 只对当前页生效：每次路由切换后重新同步导航栏/窗口背景。
 *  App 与 H5 均注册；H5 上这些原生 API 为 no-op，不影响页面内部 CSS 变量方案。
 *  注意：这里不再清除双击退出提示条——物理返回键在部分机型上会触发 navigateBack
 *  拦截器的 complete，导致提示刚显示就被立刻清掉；提示改由 back-exit 内部 2 秒定时器收起。 */
function installRouteThemeSync() {
  const routes = ['navigateTo', 'redirectTo', 'switchTab', 'navigateBack', 'reLaunch'] as const
  routes.forEach((name) => {
    try {
      ;(uni as unknown as Record<string, (name: string, hooks: Record<string, () => void>) => void>)
        .addInterceptor?.(name, {
          complete: () => {
            applyPageChrome()
            // 新页面 WebView / DOM 创建可能晚于拦截器 complete，补一次同步防止深色漏白
            setTimeout(() => applyPageChrome(), 120)
          },
        })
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
  // 通知栏「去审批/稍后处理」按钮冷启动拉起时，读取启动 Intent 跳转（生物锁未解锁时延后到开屏页解锁后）
  setTimeout(() => { runLaunchIntent() }, 400)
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
let lastHideAt = 0

/** 生物锁未解锁前不消费通知栏跳转 Intent，避免绕过锁屏；解锁后由开屏页补消费。 */
function runLaunchIntent() {
  if (isLoggedIn() && readBiometricEnabled()) return
  consumeLaunchIntent()
}

/** 生物锁：从后台恢复且「已登录 + 已开启生物锁」时拦截至开屏页解锁；未登录不拦截。 */
function lockToSplash() {
  const pages = getCurrentPages() as Array<{ route?: string; options?: Record<string, string> }>
  const current = pages[pages.length - 1]
  const route = current?.route || ''
  // 已经在开屏页不再重复 reLaunch，避免二次拉起认证
  if (route === 'pages/splash/index') return
  beginUnlockFlow()
  const query = Object.entries(current?.options || {}).map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join('&')
  const from = route && route !== 'pages/splash/index' && route !== 'pages/login/index'
    ? `/${route}${query ? `?${query}` : ''}`
    : '/pages/index/index'
  uni.reLaunch({ url: `/pages/splash/index?from=${encodeURIComponent(from)}` })
}

onShow(() => {
  // App 从后台恢复到前台时重新同步当前页导航栏（该 API 仅对当前页生效）
  applyPageChrome()
  // 解锁流程中/刚解锁时的 onHide/onShow 抖动不视为「从后台恢复」；
  // 只有「本次退到后台发生在上次解锁完成之后」才拦截，避免刚解锁后马上切后台漏锁
  const needUnlock = !!(
    wasBackground
    && lastHideAt > getUnlockFlowDoneAt()
    && !isUnlockFlowActive()
    && readBiometricEnabled()
    && isLoggedIn()
  )
  wasBackground = false
  if (needUnlock) {
    lockToSplash()
  } else {
    // 通知栏「去审批/稍后处理」按钮在 App 处于后台时点击，补读 Intent 跳转（token 去重防重复）
    setTimeout(() => { runLaunchIntent() }, 400)
  }
  // 自动打卡：冷启动/从后台恢复时静默检测一次（服务内部判断开关、登录态并节流）
  setTimeout(() => { void tryAutoPunch() }, 1500)
  // 系统通知：登录态就绪后补齐 clientId 绑定（登录前取不到 cid 时在此重试）
  setTimeout(() => { refreshPushBinding() }, 1800)
  // 进入应用即加载底部消息未读角标（不等用户点进消息中心）
  void refreshMessageBadge()
})
onHide(() => {
  wasBackground = true
  lastHideAt = Date.now()
})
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
/* 全端隐藏滚动条视觉（App / H5）：内容不满一屏时右侧那条竖条会破坏 App 观感。
   用通配覆盖所有滚动容器（含 uni-app 内部容器与各 scroll-view），仅隐藏视觉，不影响滚动能力。 */
* {
  scrollbar-width: none !important; /* Firefox */
}
*::-webkit-scrollbar {
  display: none !important; /* Chrome / Safari / Android WebView */
  width: 0 !important;
  height: 0 !important;
}

/* 自定义导航栏的占位（状态栏 + 44px）在 .page 内部，因此 .page 自身按 100vh 铺满即可；
   若再减一次 --nav-total-height，内容不满一屏时整页会少一个导航栏高度，
   底部露出白色 WebView 底色（扫一扫、修改密码等短页面尤其明显）。
   全局滚动条已隐藏，铺满不会带来可见滚动条。 */
.page {
  min-height: 100vh !important;
  box-sizing: border-box;
}

/* 主题变量：浅色值严格等于改造前的原始色值，确保浅色模式外观不变。
   页面根节点绑定 .theme-dark 后，整棵子树的变量自动切换为暗色值。 */
page, uni-page-body {
  background:var(--bg-page);
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
  font-size: var(--fs-b1);
  color: var(--text-1);

  /* 自定义导航栏总高 = 状态栏 + 44px 标题栏；供页面内容顶部留白，避免被 fixed 导航栏遮挡 */
  --nav-total-height: calc(var(--status-bar-height, 20px) + 44px);
  /* 吸顶页签高度 = 上下 16rpx + 胶囊 60rpx + 2rpx 分隔线；搜索栏紧贴其下，2rpx 压边消除亚像素缝隙 */
  --tabs-h: 94rpx;
  --sticky-search-top: calc(var(--nav-total-height) + var(--tabs-h) - 2rpx);

  /* 背景层：与全页面设计稿严格同值 */
  --bg-page: #f5f6f8;
  --bg-card: #ffffff;
  --bg-soft: #f7f9ff;
  --bg-fill: #f2f3f5;
  --tint-brand: #eef2ff;
  --tint-warn: #fff7e6;
  --tint-danger: #fff1f0;
  --tint-success: #e8f8f0;
  --tint-purple: #f3f0ff;
  --tint-cyan: #e6fffb;
  --tint-lime: #f6ffed;
  /* 分类彩色图标/标签前景色（深浅两套配套，避免深色下对比度不足） */
  --fg-brand: #2f54eb;
  --fg-purple: #722ed1;
  --fg-success: #12a06a;
  --fg-warn: #d48806;
  --fg-danger: #f53f3f;
  --fg-cyan: #08979c;
  --fg-lime: #389e0d;
  --dot-unread: #f54a45;
  --slot-past: #f0f0f0;
  --slot-past-alt: #dedede;
  --slot-disabled: #bfbfbf;
  --line-soft: #f2f3f5;

  /* 文字层 */
  --text-1: #1f2329;
  --text-1b: #1f2329;
  --text-2: #4e5969;
  --text-3: #4e5969;
  --text-4: #6b7280;
  --text-5: #9ca3af;
  --text-6: #c0c4cc;

  /* 线条层 */
  --line: #eef0f4;
  --line-brand: #e3eaff;

  /* 品牌语义色（社区/论坛等场景统一取用，浅色与深色同值保持品牌识别） */
  --on-accent: #ffffff; /* 品牌蓝/危险色底上的前景色，深浅主题恒为白（设计稿 --d-on-accent） */
  --primary: #2f54eb;
  --primary-deep: #1b3fa8;
  --danger: #f54a45;
  --success: #12a06a;
  --warning: #e8860c;
  --purple: #722ed1;
  --cyan: #08979c;
  --card-shadow: 0 4rpx 16rpx rgba(0,0,0,.03);

  /* ---- 设计规范 v1.0（Design Tokens）：与 notification-center-design.html 严格同值 ----
     字体阶梯（设计稿 px × 2 = rpx）：T1 22 / T2 17 / T3 14 / B1 13 / B2 12 / C1 11 / C2 10 */
  --fs-t1: 44rpx;   /* 22px 仅大标题 / 展示数字 */
  --fs-t2: 34rpx;   /* 17px 导航栏标题、资料卡姓名、板块主标题 */
  --fs-t3: 28rpx;   /* 14px 卡片标题、主按钮 */
  --fs-b1: 26rpx;   /* 13px 正文、表单值、设置项 */
  --fs-b2: 24rpx;   /* 12px 摘要、副标题、分组头 */
  --fs-c1: 22rpx;   /* 11px 时间、角标、状态描述 */
  --fs-c2: 20rpx;   /* 10px 状态标签、置顶、微标注 */
  --fw-regular: 400;
  --fw-medium: 500;
  --fw-semibold: 600;
  --lh-title: 1.4;
  --lh-body: 1.5;

  /* 间距阶梯（4px 基准 / 8px 网格）与关键布局常量 */
  --sp-1: 8rpx;     /* 4px */
  --sp-2: 16rpx;    /* 8px */
  --sp-3: 24rpx;    /* 12px 卡片间距 / 内容块间距 */
  --sp-4: 32rpx;    /* 16px 按钮左右内边距 */
  --sp-5: 40rpx;    /* 20px 分组留白 */
  --sp-6: 48rpx;    /* 24px 空态留白 */
  --space-page: 28rpx;  /* 14px 页面左右边距（唯一值） */
  --space-gap: 24rpx;   /* 12px 卡片垂直间距 */
  --card-pad: 28rpx;    /* 14px 卡片内边距 */
  --row-pad-y: 28rpx;   /* 14px 列表行上下内边距 */
  --row-pad-x: 28rpx;   /* 14px 列表行左右内边距 */
  --btn-pad-x: 32rpx;   /* 16px 标准按钮左右内边距 */
  --btn-gap: 20rpx;     /* 10px 按钮组间距 */
  --btn-h-lg: 88rpx;    /* 44px 主按钮 / 底部栏按钮 */
  --btn-h-md: 72rpx;    /* 36px 卡片内操作 */
  --btn-h-sm: 60rpx;    /* 30px 小按钮 */
  --input-h: 76rpx;     /* 38px 输入框 / 搜索框 */
  --tab-h: 92rpx;       /* 46px 页签栏 */
  --foot-h: 132rpx;     /* 66px 底部操作栏 */
  --icon-size: 88rpx;   /* 44px 图标块 */
  --icon-inner: 42rpx;  /* 21px 图标 */

  /* 圆角阶梯：卡片 14px / 列表卡 12px / 图标块 11px / 按钮 10px / 页签 8px / 标签 6px */
  --radius-card: 28rpx;
  --radius-card-sm: 24rpx;
  --radius-lg: 28rpx;
  --radius-icon: 22rpx;
  --radius-btn: 20rpx;
  --radius-seg: 16rpx;
  --radius-tag: 12rpx;

  /* 自定义导航栏：与 services/theme.ts 的 NAV_BG_* 保持一致 */
  --nav-bg: #ffffff;
  --nav-fg: #1f2329;
}

/* App 端底部/两侧白边修复：
   1) 让每个页面根节点 .page 铺满 webview 可视区，直接盖住底部露出的白色原生底。
      App 的 webview 高度已扣除原生 tabBar，铺满不会多出滚动条。
      H5 的 tabBar 是文档流内的占位，撑满会多出 50px 滚动条，故仅 App 端生效。
   2) page / uni-page-body 显式跟随主题变量（theme.ts 会同步 theme-dark class 到文档根），
      避免路由切换时原生 webview 背景尚未同步、从底部安全区与两侧滚动条露出白色。 */
/* #ifdef APP-PLUS */
page, uni-page-body { background: var(--bg-page); }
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
  --tint-cyan: #153136;
  --tint-lime: #1d3320;
  --fg-brand: #7a95ff;
  --fg-purple: #b37feb;
  --fg-success: #3ad29f;
  --fg-warn: #ffc069;
  --fg-danger: #ff7875;
  --fg-cyan: #4ad9d9;
  --fg-lime: #95de64;
  --dot-unread: #ff7875;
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
  --on-accent: #ffffff;
  --primary: #5b7cfa;
  --primary-deep: #2f54eb;
  --danger: #ff4d4f;
  --success: #2ac4c4;
  --warning: #ffa940;
  --card-shadow: 0 4rpx 20rpx rgba(0,0,0,.2);

  --nav-bg: #151821;
  --nav-fg: #ffffff;
}

/* ---- 全 App 统一设计系统基础类（规范 v1.0，新页面必须复用，禁止另起一套字号/边距） ---- */
/* 卡片：14px 圆角 + 14px 内边距 + 轻投影；左右距屏 14px、卡片间距 12px */
.ds-card {
  background: var(--bg-card);
  border-radius: var(--radius-card);
  padding: var(--card-pad);
  box-shadow: var(--card-shadow);
  box-sizing: border-box;
}
.ds-card.sm { border-radius: var(--radius-card-sm); padding: var(--sp-3) var(--card-pad); }
.ds-group-title {
  display: block;
  font-size: var(--fs-b2);
  font-weight: var(--fw-semibold);
  color: var(--text-5);
  line-height: var(--lh-title);
  padding: var(--card-pad) var(--space-page) var(--sp-2);
}
/* 浅底图标块：44×44px / 11px 圆角，配 21×21px 彩色描边图标 */
.ds-icon {
  width: var(--icon-size);
  height: var(--icon-size);
  border-radius: var(--radius-icon);
  flex: 0 0 var(--icon-size);
  display: flex;
  align-items: center;
  justify-content: center;
}
.ds-icon-img { width: var(--icon-inner); height: var(--icon-inner); }
.ds-icon.approve { background: var(--tint-brand); color: var(--fg-brand); }
.ds-icon.system  { background: var(--tint-purple); color: var(--fg-purple); }
.ds-icon.result  { background: var(--tint-success); color: var(--fg-success); }
.ds-icon.remind  { background: var(--tint-warn); color: var(--fg-warn); }
.ds-icon.holiday { background: var(--tint-danger); color: var(--fg-danger); }
.ds-icon.dept    { background: var(--tint-cyan); color: var(--fg-cyan); }
.ds-icon.neutral { background: var(--bg-fill); color: var(--text-3); }
/* 分类标签：10px / 600 / 6px 圆角 */
.ds-tag {
  display: inline-block;
  font-size: var(--fs-c2);
  font-weight: var(--fw-semibold);
  padding: 4rpx 14rpx;
  border-radius: var(--radius-tag);
  background: var(--tint-brand);
  color: var(--fg-brand);
  line-height: 1.3;
}
/* 按钮：大 44px / 中 36px / 小 30px，圆角统一 10px，左右边距 16 / 14 / 12px */
.ds-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  height: var(--btn-h-lg);
  padding: 0 var(--btn-pad-x);
  border-radius: var(--radius-btn);
  font-size: var(--fs-t3);
  font-weight: var(--fw-semibold);
  line-height: 1;
  white-space: nowrap;
  box-sizing: border-box;
}
.ds-btn.md { height: var(--btn-h-md); padding: 0 28rpx; font-size: var(--fs-b1); }
.ds-btn.sm { height: var(--btn-h-sm); padding: 0 24rpx; font-size: var(--fs-b2); }
.ds-btn.primary { background: var(--primary); color: var(--on-accent); }
.ds-btn.ghost   { background: var(--bg-fill); color: var(--text-2); }
.ds-btn.soft    { background: var(--tint-brand); color: var(--fg-brand); }
.ds-btn.outline { background: transparent; color: var(--fg-brand); border: 2rpx solid var(--line-brand); }
.ds-btn.danger  { background: var(--fg-danger); color: var(--on-accent); }
.ds-btn.disabled { opacity: .5; }
/* 分段/页签栏：四周留白 8px/14px（上下一致），胶囊选中态 5px 0 / 8px 圆角 */
.ds-seg {
  display: flex;
  gap: var(--sp-2);
  padding: 16rpx 28rpx;
  background: var(--bg-card);
  border-bottom: 2rpx solid var(--line);
  align-items: center;
}
.ds-seg-item {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  text-align: center;
  font-size: var(--fs-t3);
  font-weight: var(--fw-medium);
  padding: 10rpx 0;
  border-radius: var(--radius-seg);
  color: var(--text-4);
}
.ds-seg-item.active {
  background: var(--tint-brand);
  color: var(--primary);
  font-weight: var(--fw-semibold);
}
/* 输入框 / 搜索栏：38px 高，10px 圆角，浅底描边，左右 12px 内边距 */
.ds-search {
  display: flex;
  align-items: center;
  height: var(--input-h);
  background: var(--bg-soft);
  border: 2rpx solid var(--line);
  border-radius: var(--radius-btn);
  padding: 0 24rpx;
  gap: var(--sp-2);
  color: var(--text-5);
  font-size: var(--fs-b1);
}
/* 设置 / 列表行 */
.ds-set-row {
  display: flex;
  align-items: center;
  gap: 22rpx;
  padding: var(--row-pad-y) var(--row-pad-x);
  font-size: var(--fs-b1);
  border-bottom: 2rpx solid var(--line-soft);
}
.ds-set-row:last-child { border-bottom: none; }
/* 空态 */
.ds-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 96rpx 40rpx;
  color: var(--text-5);
  font-size: var(--fs-b1);
  text-align: center;
}
.ds-empty-title { font-size: var(--fs-t3); font-weight: var(--fw-semibold); color: var(--text-1); margin-top: 20rpx; }
.ds-empty-desc { font-size: var(--fs-b2); color: var(--text-5); margin-top: 8rpx; line-height: var(--lh-body); }
</style>
