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
      <text class="footer-text">正在进入…</text>
    </view>

    <!-- 更新弹窗：无「稍后」入口，按返回键＝放弃更新并退出应用 -->
    <AppUpdateModal
      :visible="!!updateInfo"
      :info="updateInfo"
      :downloading="downloading"
      :progress="progress"
      :error="updateError"
      force
      @install="doInstall"
      @quit="quitApp"
    />
  </view>
</template>

<script setup lang="ts">import { onBackPress } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import AppUpdateModal from '@/components/AppUpdateModal.vue'

import { onMounted, onUnmounted, ref } from 'vue'
import { isLoggedIn } from '@/auth/auth'
import { checkAppUpdate, downloadAndInstall, type AppUpdateInfo } from '@/services/app-update'

/** 开屏停留时长：给品牌一个短暂过渡，同时完成登录态分流。 */
const SPLASH_DELAY = 900
let timer: ReturnType<typeof setTimeout> | null = null

const updateInfo = ref<AppUpdateInfo | null>(null)
const downloading = ref(false)
const progress = ref(0)
const updateError = ref('')

/** 放弃更新：退出应用。意图明确，直接退出不走双击确认。 */
function quitApp() {
  // #ifdef APP-PLUS
  plus.runtime.quit()
  // #endif
}

function navigate() {
  if (isLoggedIn()) {
    // 首页是 tabBar 页面，必须用 switchTab（reLaunch 无法跳转 tabBar 页）
    uni.switchTab({ url: '/pages/index/index' })
  } else {
    uni.reLaunch({ url: '/pages/login/index' })
  }
}

async function start() {
  const info = await checkAppUpdate()
  if (info) {
    updateInfo.value = info
    return
  }
  timer = setTimeout(navigate, SPLASH_DELAY)
}

async function doInstall() {
  if (!updateInfo.value || downloading.value) return
  downloading.value = true
  progress.value = 0
  updateError.value = ''
  try {
    await downloadAndInstall(updateInfo.value, (p) => { progress.value = p })
  } catch (error) {
    updateError.value = error instanceof Error ? error.message : '更新失败，请重试'
  } finally {
    downloading.value = false
  }
}

onMounted(start)
onUnmounted(() => {
  if (timer) clearTimeout(timer)
})

onBackPress((options) => {
  // 更新弹窗期间按返回＝用户放弃更新，直接退出应用；不再吞键卡死。
  // 无更新弹窗时走通用逻辑（普通页栈底回工作台，不会误退）。
  if (updateInfo.value) {
    quitApp()
    return true
  }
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
  background:linear-gradient(135deg, #2f54eb 0%, #1d39c4 55%, #16309e 100%);
}
.glow { position: absolute; border-radius:50%; pointer-events: none; }
.glow-a {
  width: 600rpx; height: 600rpx; right: -180rpx; top: -220rpx;
  background:radial-gradient(circle, rgba(255, 255, 255, 0.16) 0%, rgba(255, 255, 255, 0) 70%);
}
.glow-b {
  width: 520rpx; height: 520rpx; left: -200rpx; bottom: -240rpx;
  background:radial-gradient(circle, rgba(99, 179, 237, 0.32) 0%, rgba(99, 179, 237, 0) 70%);
}
.brand { position: relative; display: flex; flex-direction: column; align-items: center; }
.logo {
  width: 176rpx; height: 176rpx;
  box-shadow: 0 0 0 12rpx rgba(255, 255, 255, 0.08), 0 20rpx 48rpx rgba(0, 0, 0, 0.18);
}
.brand-name { margin-top: 44rpx; color:#fff; font-size: 48rpx; font-weight: 600; letter-spacing: 4rpx; }
.brand-sub { margin-top: 16rpx; color:rgba(255, 255, 255, 0.8); font-size: 26rpx; letter-spacing: 2rpx; }
.footer {
  position: absolute; bottom: 120rpx;
  display: flex; flex-direction: column; align-items: center;
}
.spinner {
  width: 44rpx; height: 44rpx; border-radius:50%;
  border:4rpx solid rgba(255, 255, 255, 0.3);
  border-top-color:#fff;
  animation: spin 0.9s linear infinite;
}
.footer-text { margin-top: 20rpx; color:rgba(255, 255, 255, 0.7); font-size: 22rpx; }
@keyframes spin { to { transform: rotate(360deg); } }
</style>
