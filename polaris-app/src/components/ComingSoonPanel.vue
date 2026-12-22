<template>
  <view class="page">
    <view class="hero">
      <view class="scan-frame">
        <view class="corner tl"></view>
        <view class="corner tr"></view>
        <view class="corner bl"></view>
        <view class="corner br"></view>
        <text class="scan-mark">扫</text>
      </view>
      <text class="hero-title">{{ feature.name }}</text>
      <text class="hero-sub">扫码登录 PC 端 · 功能开发中</text>
    </view>

    <view class="card">
      <view class="card-head">后续使用方式</view>
      <view class="step"><text class="step-no">1</text><text class="step-text">在 PC 端登录页展示二维码</text></view>
      <view class="step"><text class="step-no">2</text><text class="step-text">用本 App 扫描二维码并确认登录</text></view>
      <view class="step"><text class="step-no">3</text><text class="step-text">PC 端自动完成登录，无需重复输入账号密码</text></view>
    </view>

    <view class="notice">当前仅预留入口：不会调用相机，也不会发起登录请求。</view>
  </view>
</template>

<script setup lang="ts">
import type { FeatureDef } from '@/services/features'

defineProps<{ feature: FeatureDef }>()
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
.hero {
  display: flex; flex-direction: column; align-items: center;
  background:linear-gradient(135deg, var(--primary) 0%, #1d39c4 100%);
  padding: 90rpx 40rpx 80rpx; color:#fff;
}
.scan-frame {
  position: relative; width: 200rpx; height: 200rpx;
  display: flex; align-items: center; justify-content: center;
}
.corner { position: absolute; width: 44rpx; height: 44rpx; border:6rpx solid rgba(255,255,255,0.9); }
.tl { top: 0; left: 0; border-right:none; border-bottom:none; border-top-left-radius:12rpx; }
.tr { top: 0; right: 0; border-left:none; border-bottom:none; border-top-right-radius:12rpx; }
.bl { bottom: 0; left: 0; border-right:none; border-top:none; border-bottom-left-radius:12rpx; }
.br { bottom: 0; right: 0; border-left:none; border-top:none; border-bottom-right-radius:12rpx; }
.scan-mark { font-size: 76rpx; font-weight: 700; opacity: 0.92; }
.hero-title { margin-top: 32rpx; font-size: 44rpx; font-weight: 600; }
.hero-sub { margin-top: 12rpx; font-size: 24rpx; opacity: 0.82; }

.card {
  margin: 24rpx 28rpx; background:var(--bg-card); border-radius:var(--radius-card); padding: 28rpx;
  box-shadow: 0 6rpx 24rpx rgba(0,0,0,0.04);
}
.card-head { font-size: 28rpx; font-weight: 600; color:var(--text-1); margin-bottom: 20rpx; }
.step { display: flex; align-items: center; padding: 18rpx 0; border-bottom:2rpx solid var(--line); }
.step:last-child { border-bottom:none; }
.step-no {
  width: 40rpx; height: 40rpx; border-radius:50%; background:var(--tint-brand); color:var(--primary);
  font-size: 22rpx; font-weight: 600; text-align: center; line-height: 40rpx; margin-right: 20rpx;
}
.step-text { flex: 1; font-size: 26rpx; color:var(--text-3); line-height: 1.5; }
.notice {
  text-align: center; font-size: 22rpx; color:var(--text-5);
  padding: 8rpx 40rpx 32rpx; line-height: 1.6;
}
</style>
