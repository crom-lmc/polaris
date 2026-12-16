<template>
  <view class="page">
    <view class="hero" :style="{ paddingTop: statusBarHeight + 'px' }">
      <view class="nav">
        <text class="back" @tap="goBack">‹</text>
        <text class="nav-title">关于</text>
      </view>
      <view class="brand">
        <image class="logo" src="/static/logo-180.png" mode="aspectFit" />
        <text class="version">版本号 {{ version }}</text>
      </view>
    </view>

    <view class="card">
      <view v-for="row in rows" :key="row.key" class="row" @tap="onAction(row.key)">
        <text class="row-label">{{ row.label }}</text>
        <text v-if="row.badge" class="badge">{{ row.badge }}</text>
        <text v-if="row.value" class="row-value">{{ row.value }}</text>
        <text class="row-arrow">›</text>
      </view>
    </view>

    <view class="footer">北极星科技 · 保留所有权利</view>
  </view>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ABOUT_DOC_TYPES } from '@/services/about-docs'

const ENV = import.meta.env as Record<string, string | undefined>
const version = ((ENV.VITE_APP_VERSION || '1.0.0').trim())

// 是否有新版本。当前未接入版本检测，默认无新版本，不展示 new 角标。
const hasNewVersion = false

const statusBarHeight = ref(0)
const rows = [
  { key: 'update', label: '检测更新', badge: hasNewVersion ? 'new' : '', value: '' },
  { key: 'release', label: '版本说明', badge: '', value: '' },
  { key: 'feedback', label: '帮助与反馈', badge: '', value: '' },
  { key: 'terms', label: '服务协议', badge: '', value: '' },
  { key: 'privacy', label: '隐私政策', badge: '', value: '' },
  { key: 'copyright', label: '版权信息', badge: '', value: '' },
]

onMounted(() => {
  try {
    statusBarHeight.value = uni.getSystemInfoSync().statusBarHeight || 0
  } catch {
    statusBarHeight.value = 0
  }
})

function goBack() {
  uni.navigateBack({
    delta: 1,
    fail: () => uni.reLaunch({ url: '/pages/mine/index' }),
  })
}

function onAction(key: string) {
  if (key === 'update') {
    uni.showToast({ title: '当前已是最新版本', icon: 'none', duration: 1500 })
    return
  }
  if (key === 'feedback') {
    uni.navigateTo({ url: '/pages/feature/index?code=faq' })
    return
  }
  // 版本说明 / 服务协议 / 隐私政策 / 版权信息：跳转统一文档页，长文本分段呈现。
  if (ABOUT_DOC_TYPES.includes(key as (typeof ABOUT_DOC_TYPES)[number])) {
    uni.navigateTo({ url: `/pages/doc/index?type=${key}` })
  }
}
</script>

<style scoped>
.page {
  min-height: 100vh; box-sizing: border-box;
  display: flex; flex-direction: column;
  background: #f5f6f8;
}
.hero {
  background: linear-gradient(180deg, #7ea6f8 0%, #4a73e8 45%, #2f54eb 100%);
  color: #fff;
}
.nav {
  position: relative; height: 88rpx;
  display: flex; align-items: center; justify-content: center;
}
.back { position: absolute; left: 24rpx; font-size: 52rpx; line-height: 52rpx; }
.nav-title { font-size: 32rpx; font-weight: 500; }
.brand {
  display: flex; flex-direction: column; align-items: center;
  padding: 36rpx 0 92rpx;
}
.logo { width: 120rpx; height: 120rpx; border-radius: 28rpx; }
.version { margin-top: 18rpx; font-size: 24rpx; color: rgba(255, 255, 255, 0.86); }

.card {
  position: relative; margin: -48rpx 28rpx 0;
  background: #fff; border-radius: 20rpx; overflow: hidden;
  box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.05);
}
.row {
  display: flex; align-items: center; min-height: 100rpx;
  padding: 0 28rpx; border-bottom: 2rpx solid #f3f4f6;
}
.row:last-child { border-bottom: none; }
.row-label { font-size: 28rpx; color: #1f2937; }
.badge {
  margin-left: 12rpx; padding: 4rpx 10rpx; border-radius: 16rpx;
  background: #fa541c; color: #fff; font-size: 18rpx; line-height: 24rpx;
}
.row-value { margin-left: auto; font-size: 24rpx; color: #9ca3af; }
.row-arrow { margin-left: 12rpx; font-size: 36rpx; color: #c0c4cc; }

.footer {
  margin-top: auto; padding: 72rpx 0 56rpx;
  text-align: center; font-size: 22rpx; color: #b0b4bd;
}
</style>
