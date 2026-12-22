<template>
  <view class="splash">
    <view class="glow glow-a"></view>
    <view class="glow glow-b"></view>
    <view class="brand">
      <image class="logo" src="/static/logo.png" mode="aspectFit" />
      <text class="brand-name">北极星</text>
      <text class="brand-sub">一个账号，通行所有应用</text>
    </view>
    <view class="footer">
      <view class="spinner"></view>
      <text class="footer-text">{{ locked ? '请验证身份以解锁' : '正在进入…' }}</text>
    </view>

    <!-- 更新弹窗：无「稍后」入口，按返回键＝放弃更新并退出应用 -->
    <AppUpdateModal
      :visible="!!updateInfo"
      :info="updateInfo"
      force
      @install="doUpdate"
      @quit="quitApp"
    />
  </view>
</template>

<script setup lang="ts">
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import AppUpdateModal from '@/components/AppUpdateModal.vue'

import { onMounted, onUnmounted, ref } from 'vue'
import { isLoggedIn } from '@/auth/auth'
import { authenticate, beginUnlockFlow, endUnlockFlow } from '@/core/security/biometrics'
import { readBiometricEnabled } from '@/services/security-prefs'
import { consumeLaunchIntent } from '@/services/notification-actions'
import { checkAppUpdate, openDownloadInBrowser, type AppUpdateInfo } from '@/services/app-update'

/** 开屏停留时长：给品牌一个短暂过渡，同时完成登录态分流。 */
const SPLASH_DELAY = 900
const TAB_PAGES = ['/pages/index/index', '/pages/todo/index', '/pages/mine/index']
let timer: ReturnType<typeof setTimeout> | null = null

const updateInfo = ref<AppUpdateInfo | null>(null)
const locked = ref(false)
const from = ref('/pages/index/index')
let verifying = false

onLoad((options?: Record<string, string | undefined>) => {
  // 仅「已登录 + 生物锁开启」时拦截至开屏页解锁；未登录透传，不拦截
  locked.value = isLoggedIn() && readBiometricEnabled()
  if (locked.value) beginUnlockFlow()
  const raw = options?.from
  if (raw) {
    try {
      // uni 已对外层 query 解码一次；仅当仍是编码串时补一次解码，避免二次解码破坏参数值
      const target = raw.startsWith('/pages/') ? raw : decodeURIComponent(raw)
      if (target.startsWith('/pages/') && !target.startsWith('/pages/splash/') && !target.startsWith('/pages/login/')) {
        from.value = target
      }
    } catch { /* 非法参数忽略，回落工作台 */ }
  }
})

/** 放弃更新：退出应用。意图明确，直接退出不走双击确认。 */
function quitApp() {
  // #ifdef APP-PLUS
  plus.runtime.quit()
  // #endif
}

function navigate() {
  if (!isLoggedIn()) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  const target = from.value
  if (TAB_PAGES.includes(target)) {
    // tabBar 页面必须用 switchTab（reLaunch / redirectTo 无法跳转 tabBar 页）
    uni.switchTab({ url: target })
  } else {
    uni.redirectTo({ url: target })
  }
}

/** 生物锁校验：通过后直接回到拦截前的页面；失败停留在开屏页反复校验。 */
async function verify() {
  if (verifying) return
  verifying = true
  const outcome = await authenticate('请验证身份以继续访问北极星')
  verifying = false
  if (outcome === 'passed' || outcome === 'unavailable') {
    locked.value = false
    // 先结束解锁流程（吸收页面切换抖动），再跳转业务页，避免被 App.vue 再次拦截
    endUnlockFlow()
    navigate()
    // 解锁后补消费拦截前暂缓的通知栏跳转 Intent
    setTimeout(() => { consumeLaunchIntent() }, 300)
    return
  }
  uni.showModal({
    title: '身份验证未通过',
    content: '请验证指纹或面容后继续使用北极星',
    confirmText: '重试验证',
    showCancel: false,
    success: () => { void verify() },
  })
}

async function start() {
  if (locked.value) {
    await verify()
    return
  }
  const info = await checkAppUpdate()
  if (info) {
    updateInfo.value = info
    return
  }
  timer = setTimeout(navigate, SPLASH_DELAY)
}

/** 立即更新：拉系统浏览器下载 APK 完成安装。 */
function doUpdate() {
  if (!updateInfo.value) return
  openDownloadInBrowser(updateInfo.value)
}

onMounted(start)
onUnmounted(() => {
  if (timer) clearTimeout(timer)
})

onBackPress((options) => {
  // 更新弹窗期间按返回＝用户放弃更新，直接退出应用；不再吞键卡死。
  if (updateInfo.value) {
    quitApp()
    return true
  }
  // 锁屏态不允许返回到业务页，重新拉起生物认证
  if (locked.value) {
    void verify()
    return true
  }
  // 无更新弹窗时走通用逻辑（普通页栈底回工作台，不会误退）。
  return handlePageBackPress(options.from)
})
</script>

<style scoped>
.splash {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 100vh;
  overflow: hidden;
  background: linear-gradient(160deg, #2b3a67 0%, #1c2747 45%, #111a30 100%);
}
/* 启动页按设计稿：深蓝渐变底 + 圆角品牌 logo，不叠加柔光 */
.glow { display: none; }
.brand { position: relative; display: flex; flex-direction: column; align-items: center; }
.logo {
  width: 124rpx; height: 124rpx; border-radius: 32rpx;
  box-shadow: 0 16rpx 48rpx rgba(0, 0, 0, 0.25);
}
.brand-name { margin-top: 28rpx; color:var(--on-accent); font-size: 44rpx; font-weight: 600; letter-spacing: 0; }
.brand-sub { margin-top: 8rpx; color:rgba(255, 255, 255, 0.72); font-size: 24rpx; letter-spacing: 0; }
.footer {
  position: absolute; bottom: 68rpx;
  display: flex; flex-direction: column; align-items: center;
}
.spinner {
  width: 44rpx; height: 44rpx; border-radius:50%;
  border:4rpx solid rgba(255, 255, 255, 0.3);
  border-top-color:var(--on-accent);
  animation: spin 0.9s linear infinite;
}
.footer-text { margin-top: 20rpx; color:rgba(255, 255, 255, 0.65); font-size: 22rpx; }
@keyframes spin { to { transform: rotate(360deg); } }
</style>
