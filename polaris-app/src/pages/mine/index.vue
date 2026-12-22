<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="我的" :show-back="false" />
    <!-- 用户信息（取自令牌声明，未写死）；统一设计稿浅底卡片风格 -->
    <view class="hero">
      <view class="hero-inner">
        <view class="avatar-wrap">
          <AppAvatar class="avatar" :avatar-url="avatarUrl" :seed="accountId || profile.name || '北'" :size="112" />
        </view>
        <view class="hero-meta">
          <text class="hero-title">{{ displayName }}</text>
          <text class="hero-sub">{{ accountText }}</text>
        </view>
        <text class="hero-arrow">›</text>
      </view>
    </view>

    <!-- 功能列表 -->
    <view class="card">
      <view
        v-for="row in featureRows"
        :key="row.key"
        class="row"
        @tap="onAction(row.key)"
      >
        <view class="row-left">
          <view class="row-icon" :style="{ background: TONES[row.tone].tint }">
            <image class="row-icon-img" :src="tintedIconUri(row.key, iconFg(row.tone))" mode="aspectFit" />
          </view>
          <view class="row-text">
            <text class="row-label">{{ row.label }}</text>
            <text class="row-sub">{{ row.sub }}</text>
          </view>
        </view>
        <text class="row-arrow">›</text>
      </view>
    </view>

    <view class="card logout-card">
      <view class="row" @tap="onAction('logout')">
        <view class="row-left">
          <view class="row-icon" :style="{ background: TONES.danger.tint }">
            <image class="row-icon-img" :src="tintedIconUri('logout', iconFg('danger'))" mode="aspectFit" />
          </view>
          <view class="row-text">
            <text class="row-label danger">退出登录</text>
            <text class="row-sub">退出当前账号登录状态</text>
          </view>
        </view>
        <text class="row-arrow">›</text>
      </view>
    </view>

    <ExitHint />
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onShow } from '@dcloudio/uni-app'
import { handleTabBarBackPress } from '@/core/back-exit'
import ExitHint from '@/components/ExitHint.vue'
import { getTokenClaims, logout } from '@/auth/auth'
import { unbindPush } from '@/services/push'
import { fetchCurrentAccount } from '@/services/business-api'
import { readCachedProfile, saveCachedProfile } from '@/services/account-profile'
import { tintedIconUri } from '@/services/icons'
import AppNavbar from '@/components/AppNavbar.vue'
import AppAvatar from '@/components/AppAvatar.vue'
import { themeClass, isDark, applyPageChrome } from '@/services/theme'
import { refreshMessageBadge } from '@/services/tab-badge'

type ActionKey = 'profile' | 'password' | 'scan' | 'contacts' | 'settings' | 'about' | 'logout'

type Tone = 'brand' | 'cyan' | 'purple' | 'warn' | 'neutral' | 'danger'
interface FeatureRow {
  key: ActionKey
  label: string
  sub: string
  tone: Tone
}

/** 浅底图标块与描边色随明暗主题切换，深色下自动提亮前景色保证对比度 */
const TONES: Record<Tone, { tint: string; light: string; dark: string }> = {
  brand: { tint: 'var(--tint-brand)', light: '#2f54eb', dark: '#7a95ff' },
  cyan: { tint: 'var(--tint-cyan)', light: '#08979c', dark: '#4ad9d9' },
  purple: { tint: 'var(--tint-purple)', light: '#722ed1', dark: '#b37feb' },
  warn: { tint: 'var(--tint-warn)', light: '#d48806', dark: '#ffc069' },
  neutral: { tint: 'var(--bg-fill)', light: '#6b7280', dark: '#aab2c0' },
  danger: { tint: 'var(--tint-danger)', light: '#f53f3f', dark: '#ff7875' },
}
const iconFg = (tone: Tone) => TONES[tone][isDark.value ? 'dark' : 'light']

const featureRows: FeatureRow[] = [
  { key: 'scan', label: '扫一扫', sub: '扫码快速访问', tone: 'brand' },
  { key: 'profile', label: '个人信息', sub: '头像、昵称与账号资料', tone: 'cyan' },
  { key: 'password', label: '修改密码', sub: '定期更新登录密码', tone: 'purple' },
  { key: 'contacts', label: '组织通讯录', sub: '查询同事与组织架构', tone: 'warn' },
  { key: 'settings', label: '设置', sub: '消息通知、主题与偏好', tone: 'brand' },
  { key: 'about', label: '关于北极星', sub: '版本信息与服务说明', tone: 'neutral' },
]

/** 令牌声明：sub 为账号 ID，app 为应用编码，ct 为来源，均为服务端签发字段。 */
const claims = ref<Record<string, unknown>>((getTokenClaims() as Record<string, unknown>) || {})
const accountId = computed(() => {
  const sub = claims.value.sub
  return typeof sub === 'string' && sub ? sub : ''
})

/**
 * 首屏同步取资料，杜绝首进「我的」时先闪一下 seed 卡通头像和「用户 xxxx/账号 xxxx」假文案。
 * 数据源优先级：本地缓存（改过资料后的最新值） > 令牌 claim（nick/uname/avatar，登录即签发） > 空。
 * 令牌 claim 是同步可解码的，首次进入无缓存也能拿到真实昵称/账号/头像，零闪烁。
 */
const cached = readCachedProfile(accountId.value)
const claimName = typeof claims.value.nick === 'string' ? claims.value.nick : ''
const claimAccount = typeof claims.value.uname === 'string' ? claims.value.uname : ''
const claimAvatar = typeof claims.value.avatar === 'string' ? claims.value.avatar : ''
const profile = ref<{ name: string; username: string; avatarUrl: string }>({
  name: cached?.name || claimName,
  username: cached?.username || claimAccount,
  avatarUrl: cached?.avatarUrl || claimAvatar,
})
/** 是否已拿到真实资料：缓存命中或令牌含昵称即视为就绪，未就绪时留空文案不展示假账号 */
const profileReady = ref(!!cached || !!claimName)
const avatarUrl = computed(() => profile.value.avatarUrl)

// tabBar 栈底页：物理返回键首次提示、再按退出，避免直接退到桌面
onBackPress((options) => handleTabBarBackPress(options.from))

onShow(() => {
  // 切回本页时重新应用导航栏配色（setNavigationBarColor 只作用于当前页）
  applyPageChrome()
  void refreshMessageBadge()
  claims.value = (getTokenClaims() as Record<string, unknown>) || {}
  void fetchCurrentAccount()
    .then((me) => {
      const next = {
        name: me.nickname || '',
        username: me.username || '',
        avatarUrl: me.avatarUrl || '',
      }
      profile.value = next
      profileReady.value = true
      saveCachedProfile(accountId.value, next)
    })
    .catch(() => { profileReady.value = true })
})

const displayName = computed(() => profile.value.name || (profileReady.value ? '北极星用户' : ''))
const accountText = computed(() => profile.value.username || (profileReady.value ? '已登录' : ''))

function onAction(key: ActionKey) {
  if (key === 'settings') {
    uni.navigateTo({ url: '/pages/settings/index' })
    return
  }
  if (key === 'logout') {
    uni.showModal({
      title: '退出登录',
      content: '确定要退出当前账号吗？',
      success: (res) => {
        if (!res.confirm) return
        unbindPush()
        logout()
        uni.reLaunch({ url: '/pages/login/index' })
      },
    })
    return
  }
  if (key === 'scan' || key === 'contacts') {
    const menuName = featureRows.find((row) => row.key === key)?.label || ''
    uni.navigateTo({
      url: `/pages/feature/index?code=${key}&title=${encodeURIComponent(menuName)}`,
    })
    return
  }
  if (key === 'profile') {
    uni.navigateTo({ url: '/pages/profile/index' })
    return
  }
  if (key === 'password') {
    uni.navigateTo({ url: '/pages/change-password/index' })
    return
  }
  if (key === 'about') {
    uni.navigateTo({ url: '/pages/about/index' })
  }
}
</script>

<style scoped>
/* tabBar 页 uni-app 会在文档流末尾追加 50px 占位，不撑满一屏，避免默认溢出；
   背景由全局 page/uni-page-body 铺满即可。 */
.page { min-height: 0 !important; box-sizing: border-box; background:var(--bg-page); padding-bottom: 28rpx; }
.hero {
  margin: 24rpx 28rpx 0;
  background: var(--tint-brand);
  border: 2rpx solid var(--line-brand);
  border-radius: var(--radius-lg);
  padding: 32rpx 28rpx;
}
.hero-inner { display: flex; align-items: center; }
.avatar-wrap { flex-shrink: 0; }
.avatar {
  width: 112rpx; height: 112rpx; border-radius: 50%;
  background: var(--bg-card); border: 3rpx solid var(--line-brand);
  display: flex; align-items: center; justify-content: center;
  font-size: 44rpx; font-weight: 600; color: var(--primary);
}
.hero-meta { display: flex; flex-direction: column; margin-left: 24rpx; flex: 1; min-width: 0; }
.hero-title { font-size: 34rpx; font-weight: 600; color: var(--text-1); }
.hero-sub { font-size: 24rpx; color: var(--text-4); margin-top: 8rpx; }
.hero-arrow { font-size: 34rpx; color: var(--text-6); }

.card {
  margin: 24rpx 28rpx 0;
  background: var(--bg-card); border-radius: var(--radius-card);
  overflow: hidden; box-shadow: var(--card-shadow);
}
.logout-card { margin-top: 20rpx; }
.row {
  display: flex; align-items: center; justify-content: space-between;
  padding: 24rpx 28rpx; border-bottom: 2rpx solid var(--line-soft);
}
.row:last-child { border-bottom: none; }
.row-left { display: flex; align-items: center; gap: 20rpx; min-width: 0; }
.row-icon {
  width: 72rpx; height: 72rpx; border-radius: var(--radius-icon);
  flex: 0 0 72rpx; display: flex; align-items: center; justify-content: center;
}
.row-icon-img { width: 40rpx; height: 40rpx; }
.row-text { display: flex; flex-direction: column; min-width: 0; }
.row-label { font-size: 28rpx; color: var(--text-1); font-weight: 500; }
.row-label.danger { color: var(--fg-danger); }
.row-sub { font-size: 22rpx; color: var(--text-5); margin-top: 6rpx; }
.row-value { font-size: 26rpx; color: var(--text-5); margin-left: auto; margin-right: 12rpx; }
.row-arrow { font-size: 34rpx; color: var(--text-6); }

</style>
