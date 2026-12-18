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

    <!-- 强制更新：无取消入口，遮罩与返回键均不可退出 -->
    <view v-if="updateInfo" class="update-mask" @touchmove.stop.prevent>
      <view class="update-card" @tap.stop>
        <text class="update-title">发现新版本</text>
        <text class="update-version">{{ updateInfo.versionName }}（{{ updateInfo.versionCode }}）</text>
        <text v-if="updateInfo.apkSize" class="update-size">安装包 {{ formatApkSize(updateInfo.apkSize) }}</text>
        <scroll-view class="update-log" scroll-y>
          <text class="update-log-text">{{ updateInfo.changeLog || '修复若干问题，优化使用体验' }}</text>
        </scroll-view>
        <text v-if="downloading" class="update-progress">下载中 {{ progress }}%</text>
        <text v-else-if="updateError" class="update-error">{{ updateError }}</text>
        <button class="update-btn" :disabled="downloading" @tap="doInstall">
          {{ downloading ? '正在下载…' : updateError ? '重试更新' : '立即更新' }}
        </button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">import { onBackPress } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'

import { onMounted, onUnmounted, ref } from 'vue'
import { isLoggedIn } from '@/auth/auth'
import { checkAppUpdate, downloadAndInstall, formatApkSize, type AppUpdateInfo } from '@/services/app-update'

/** 开屏停留时长：给品牌一个短暂过渡，同时完成登录态分流。 */
const SPLASH_DELAY = 900
let timer: ReturnType<typeof setTimeout> | null = null

const updateInfo = ref<AppUpdateInfo | null>(null)
const downloading = ref(false)
const progress = ref(0)
const updateError = ref('')

/** 注册后不执行默认返回行为，强制更新期间按返回键不会退出。 */
function enableBackGuard() {
  // #ifdef APP-PLUS
  plus.key.addEventListener('backbutton', blockBack)
  // #endif
}
function disableBackGuard() {
  // #ifdef APP-PLUS
  plus.key.removeEventListener('backbutton', blockBack)
  // #endif
}
// #ifdef APP-PLUS
function blockBack() { /* 强制更新期间忽略返回键 */ }
// #endif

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
    enableBackGuard()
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
  disableBackGuard()
})

onBackPress((options) => handlePageBackPress(options.from))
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
.update-mask {
  position: fixed; left: 0; top: 0; right: 0; bottom: 0;
  display: flex; align-items: center; justify-content: center;
  background: rgba(10, 18, 45, 0.72); z-index: 9999;
}
.update-card {
  width: 600rpx; box-sizing: border-box; padding: 44rpx 40rpx 36rpx;
  display: flex; flex-direction: column;
  background: #fff; border-radius: 24rpx;
  box-shadow: 0 24rpx 80rpx rgba(0, 0, 0, 0.24);
}
.update-title { color: #1d2129; font-size: 36rpx; font-weight: 600; }
.update-version { margin-top: 14rpx; color: #4e5969; font-size: 26rpx; }
.update-size { margin-top: 8rpx; color: #86909c; font-size: 22rpx; }
.update-log {
  margin-top: 28rpx; max-height: 340rpx; padding: 20rpx;
  box-sizing: border-box; background: #f7f8fa; border-radius: 12rpx;
}
.update-log-text { color: #4e5969; font-size: 24rpx; line-height: 1.6; white-space: pre-wrap; }
.update-progress { margin-top: 20rpx; color: #2f54eb; font-size: 24rpx; }
.update-error { margin-top: 20rpx; color: #f53f3f; font-size: 24rpx; }
.update-btn {
  margin-top: 32rpx; height: 80rpx; line-height: 80rpx;
  color: #fff; font-size: 28rpx; background: #2f54eb; border-radius: 12rpx;
}
.update-btn[disabled] { opacity: 0.6; }
@keyframes spin { to { transform: rotate(360deg); } }
</style>
