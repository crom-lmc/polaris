<template>
  <view class="splash">
    <view class="glow glow-a"></view>
    <view class="glow glow-b"></view>
    <view class="brand">
      <view class="logo">北</view>
      <text class="brand-name">北极星</text>
      <text class="brand-sub">一个账号，通行所有应用</text>
    </view>
    <view class="footer">
      <view class="spinner"></view>
      <text class="footer-text">正在进入…</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted } from 'vue'
import { isLoggedIn } from '@/auth/auth'

/** 开屏停留时长：给品牌一个短暂过渡，同时完成登录态分流。 */
const SPLASH_DELAY = 900
let timer: ReturnType<typeof setTimeout> | null = null

function navigate() {
  if (isLoggedIn()) {
    // 首页是 tabBar 页面，必须用 switchTab（reLaunch 无法跳转 tabBar 页）
    uni.switchTab({ url: '/pages/index/index' })
  } else {
    uni.reLaunch({ url: '/pages/login/index' })
  }
}

onMounted(() => { timer = setTimeout(navigate, SPLASH_DELAY) })
onUnmounted(() => { if (timer) clearTimeout(timer) })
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
  background: linear-gradient(135deg, #2f54eb 0%, #1d39c4 55%, #16309e 100%);
}
.glow { position: absolute; border-radius: 50%; pointer-events: none; }
.glow-a {
  width: 600rpx; height: 600rpx; right: -180rpx; top: -220rpx;
  background: radial-gradient(circle, rgba(255, 255, 255, 0.16) 0%, rgba(255, 255, 255, 0) 70%);
}
.glow-b {
  width: 520rpx; height: 520rpx; left: -200rpx; bottom: -240rpx;
  background: radial-gradient(circle, rgba(99, 179, 237, 0.32) 0%, rgba(99, 179, 237, 0) 70%);
}
.brand { position: relative; display: flex; flex-direction: column; align-items: center; }
.logo {
  width: 160rpx; height: 160rpx; border-radius: 40rpx;
  background: rgba(255, 255, 255, 0.16); border: 3rpx solid rgba(255, 255, 255, 0.5);
  box-shadow: 0 0 0 12rpx rgba(255, 255, 255, 0.08);
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 76rpx; font-weight: 700;
}
.brand-name { margin-top: 44rpx; color: #fff; font-size: 48rpx; font-weight: 600; letter-spacing: 4rpx; }
.brand-sub { margin-top: 16rpx; color: rgba(255, 255, 255, 0.8); font-size: 26rpx; letter-spacing: 2rpx; }
.footer {
  position: absolute; bottom: 120rpx;
  display: flex; flex-direction: column; align-items: center;
}
.spinner {
  width: 44rpx; height: 44rpx; border-radius: 50%;
  border: 4rpx solid rgba(255, 255, 255, 0.3);
  border-top-color: #fff;
  animation: spin 0.9s linear infinite;
}
.footer-text { margin-top: 20rpx; color: rgba(255, 255, 255, 0.7); font-size: 22rpx; }
@keyframes spin { to { transform: rotate(360deg); } }
</style>
