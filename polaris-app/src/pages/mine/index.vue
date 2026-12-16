<template>
  <view class="page">
    <!-- 用户信息（取自令牌声明，未写死） -->
    <view class="hero">
      <view class="glow glow-a"></view>
      <view class="glow glow-b"></view>
      <view class="hero-inner">
        <view class="avatar-wrap">
          <view class="avatar">{{ avatarText }}</view>
          <view class="avatar-dot"></view>
        </view>
        <view class="hero-meta">
          <text class="hero-title">{{ displayName }}</text>
          <text class="hero-sub">{{ accountText }}</text>
        </view>
      </view>
    </view>

    <!-- 功能列表 -->
    <view class="card main-card">
      <view v-for="row in featureRows" :key="row.key" class="row" @tap="onAction(row.key)">
        <view class="row-left">
          <view class="row-icon" :style="{ background: row.color }">
            <image class="row-icon-img" :src="iconUri(row.key)" mode="aspectFit" />
          </view>
          <text class="row-label">{{ row.label }}</text>
        </view>
        <text class="row-arrow">›</text>
      </view>
    </view>

    <view class="card logout-card">
      <view class="row" @tap="onAction('logout')">
        <view class="row-left">
          <view class="row-icon" style="background:#cf1322">
            <image class="row-icon-img" :src="iconUri('logout')" mode="aspectFit" />
          </view>
          <text class="row-label danger">退出登录</text>
        </view>
        <text class="row-arrow">›</text>
      </view>
    </view>

    <view v-if="cacheToastVisible" class="cache-toast">
      <text class="cache-toast-check">✓</text>
      <text class="cache-toast-text">缓存已清除</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { getTokenClaims, logout } from '@/auth/auth'
import { invalidateCache } from '@/core/network/api-client'
import { fetchCurrentAccount } from '@/services/business-api'
import { iconUri } from '@/services/icons'

type ActionKey = 'profile' | 'scan' | 'contacts' | 'cache' | 'about' | 'logout'

interface FeatureRow {
  key: ActionKey
  label: string
  mark: string
  color: string
}

const featureRows: FeatureRow[] = [
  { key: 'scan', label: '扫一扫', mark: '扫', color: '#2f54eb' },
  { key: 'profile', label: '个人信息', mark: '档', color: '#2f54eb' },
  { key: 'contacts', label: '组织通讯录', mark: '讯', color: '#0958d9' },
  { key: 'cache', label: '清除缓存', mark: '清', color: '#13a8a8' },
  { key: 'about', label: '关于北极星', mark: '关', color: '#6b7280' },
]

/** 令牌声明：sub 为账号 ID，app 为应用编码，ct 为来源，均为服务端签发字段。 */
const claims = ref<Record<string, unknown>>({})
/** 账号中心返回的姓名 / 登录账号，失败时回退到令牌 sub */
const profile = ref<{ name: string; username: string }>({ name: '', username: '' })

/** 自绘缓存提示：避免部分真机 uni.showToast 不自动消失的问题 */
const cacheToastVisible = ref(false)
let cacheToastTimer: ReturnType<typeof setTimeout> | null = null

onUnmounted(() => {
  if (cacheToastTimer) clearTimeout(cacheToastTimer)
})

onShow(() => {
  claims.value = (getTokenClaims() as Record<string, unknown>) || {}
  void fetchCurrentAccount()
    .then((me) => {
      profile.value = {
        name: me.nickname || '',
        username: me.username || '',
      }
    })
    .catch(() => { /* 账号信息拿不到时保留令牌兜底展示 */ })
})

const accountId = computed(() => {
  const sub = claims.value.sub
  return typeof sub === 'string' && sub ? sub : ''
})
const displayName = computed(() => profile.value.name || (accountId.value ? `用户 ${shortId(accountId.value)}` : '北极星用户'))
const accountText = computed(() => profile.value.username || (accountId.value ? `账号 ${accountId.value}` : '已登录'))
const avatarText = computed(() => (profile.value.name || accountId.value || '北').slice(-1).toUpperCase())

function shortId(id: string): string {
  return id.length > 8 ? `${id.slice(0, 4)}…${id.slice(-4)}` : id
}

function onAction(key: ActionKey) {
  if (key === 'logout') {
    uni.showModal({
      title: '退出登录',
      content: '确定要退出当前账号吗？',
      success: (res) => {
        if (!res.confirm) return
        logout()
        uni.reLaunch({ url: '/pages/login/index' })
      },
    })
    return
  }
  if (key === 'cache') {
    invalidateCache()
    uni.hideToast()
    cacheToastVisible.value = true
    if (cacheToastTimer) clearTimeout(cacheToastTimer)
    cacheToastTimer = setTimeout(() => {
      cacheToastVisible.value = false
      cacheToastTimer = null
    }, 1500)
    return
  }
  if (key === 'scan' || key === 'contacts') {
    uni.navigateTo({ url: `/pages/feature/index?code=${key}` })
    return
  }
  if (key === 'profile') {
    uni.navigateTo({ url: '/pages/profile/index' })
    return
  }
  if (key === 'about') {
    uni.navigateTo({ url: '/pages/about/index' })
  }
}
</script>

<style scoped>
.page { background: #f5f6f8; padding-bottom: 28rpx; }
.hero {
  position: relative; overflow: hidden;
  background: linear-gradient(120deg, #2f54eb 0%, #1d39c4 55%, #16309e 100%);
  padding: 64rpx 40rpx 96rpx; color: #fff;
}
.glow { position: absolute; border-radius: 50%; pointer-events: none; }
.glow-a {
  width: 420rpx; height: 420rpx; right: -120rpx; top: -180rpx;
  background: radial-gradient(circle, rgba(255, 255, 255, 0.18) 0%, rgba(255, 255, 255, 0) 70%);
}
.glow-b {
  width: 320rpx; height: 320rpx; left: -100rpx; bottom: -180rpx;
  background: radial-gradient(circle, rgba(99, 179, 237, 0.35) 0%, rgba(99, 179, 237, 0) 70%);
}
.hero-inner { position: relative; display: flex; align-items: center; }
.avatar-wrap { position: relative; flex-shrink: 0; }
.avatar {
  width: 112rpx; height: 112rpx; border-radius: 50%;
  background: rgba(255, 255, 255, 0.16); border: 3rpx solid rgba(255, 255, 255, 0.6);
  box-shadow: 0 0 0 8rpx rgba(255, 255, 255, 0.08);
  display: flex; align-items: center; justify-content: center;
  font-size: 42rpx; font-weight: 700;
}
.avatar-dot {
  position: absolute; right: 2rpx; bottom: 2rpx;
  width: 22rpx; height: 22rpx; border-radius: 50%;
  background: #52c41a; border: 3rpx solid #1d39c4;
}
.hero-meta { display: flex; flex-direction: column; margin-left: 30rpx; flex: 1; }
.hero-title { font-size: 36rpx; font-weight: 600; letter-spacing: 1rpx; }
.hero-sub { font-size: 22rpx; opacity: 0.8; margin-top: 10rpx; }

.card {
  margin: 24rpx 28rpx; background: #fff; border-radius: 20rpx;
  overflow: hidden; box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.main-card { position: relative; margin-top: -48rpx; }
.logout-card { margin-top: 20rpx; }
.row {
  display: flex; align-items: center; justify-content: space-between;
  padding: 22rpx 28rpx; border-bottom: 2rpx solid #f5f6f8;
}
.row:last-child { border-bottom: none; }
.row-left { display: flex; align-items: center; }
.row-icon {
  width: 56rpx; height: 56rpx; border-radius: 14rpx;
  display: flex; align-items: center; justify-content: center;
}
.row-icon-img { width: 32rpx; height: 32rpx; }
.row-label { font-size: 28rpx; color: #374151; margin-left: 20rpx; }
.row-label.danger { color: #cf1322; }
.row-arrow { font-size: 36rpx; color: #c0c4cc; }

.cache-toast {
  position: fixed; left: 50%; top: 44%; z-index: 200;
  transform: translate(-50%, -50%);
  min-width: 220rpx; box-sizing: border-box;
  display: flex; flex-direction: column; align-items: center;
  padding: 32rpx 36rpx; border-radius: 20rpx;
  background: rgba(17, 24, 39, 0.88);
}
.cache-toast-check { color: #fff; font-size: 56rpx; line-height: 56rpx; font-weight: 600; }
.cache-toast-text { color: #fff; font-size: 28rpx; margin-top: 16rpx; }
</style>
