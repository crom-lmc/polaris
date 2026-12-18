<template>
  <view class="page" :class="themeClass">
    <AppNavbar :title="pageTitle" />
    <FeatureWorkspace
      v-if="feature && feature.mode === 'form'"
      :key="feature.code"
      :feature="feature"
      ref="workspace"
    />
    <InfoBrowser
      v-else-if="feature && feature.mode === 'info'"
      :key="feature.code"
      :feature="feature"
      ref="browser"
    />
    <AttendancePunchPanel v-else-if="feature && feature.mode === 'punch'" />
    <AttendancePanel v-else-if="feature && feature.mode === 'attendance'" />
    <BookingWorkspace v-else-if="feature && feature.mode === 'booking'" />
    <MyBookingsPanel v-else-if="feature && feature.mode === 'my-booking'" ref="myBookingsPanel" />
    <FaqPanel v-else-if="feature && feature.mode === 'faq'" ref="faqPanel" />
    <AssetUsePanel v-else-if="feature && feature.mode === 'asset-use'" :feature="feature" ref="assetUsePanel" />
    <AssetTransferPanel v-else-if="feature && feature.mode === 'asset-transfer'" ref="assetTransferPanel" />
    <WikiPanel
      v-else-if="feature && feature.mode === 'wiki'"
      :key="feature.code"
      :mode="feature.wikiMode || 'browse'"
      ref="wikiPanel"
    />
    <QrScanPanel v-else-if="feature && feature.mode === 'qr-scan'" :feature="feature" />
    <ComingSoonPanel v-else-if="feature && feature.mode === 'coming'" :feature="feature" />
    <!-- forum 在 onLoad 已重定向到独立页面组，这里不渲染兜底，避免跳转前闪一帧「未找到该功能」 -->
    <view v-else-if="code !== 'forum'" class="missing">
      <text class="missing-icon">?</text>
      <text class="missing-title">未找到该功能</text>
      <text class="missing-sub">请从「应用」页重新进入</text>
      <text class="missing-btn" @tap="back">返回应用页</text>
    </view>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { computed, ref } from 'vue'
import { onBackPress, onLoad, onReady, onReachBottom } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import FeatureWorkspace from '@/components/FeatureWorkspace.vue'
import InfoBrowser from '@/components/InfoBrowser.vue'
import AttendancePunchPanel from '@/components/AttendancePunchPanel.vue'
import AttendancePanel from '@/components/AttendancePanel.vue'
import BookingWorkspace from '@/components/BookingWorkspace.vue'
import MyBookingsPanel from '@/components/MyBookingsPanel.vue'
import FaqPanel from '@/components/FaqPanel.vue'
import AssetUsePanel from '@/components/AssetUsePanel.vue'
import AssetTransferPanel from '@/components/AssetTransferPanel.vue'
import WikiPanel from '@/components/WikiPanel.vue'
import QrScanPanel from '@/components/QrScanPanel.vue'
import ComingSoonPanel from '@/components/ComingSoonPanel.vue'
import { findFeature } from '@/services/features'

const code = ref('')
/** 进入时外面菜单的显示名，优先用它作为页头标题（如「组织通讯录」「帮助与反馈」）。 */
const incomingTitle = ref('')
const feature = computed(() => findFeature(code.value))
const pageTitle = computed(() => incomingTitle.value || feature.value?.name || '业务功能')
const workspace = ref<{ loadMore: () => void } | null>(null)
const browser = ref<{ loadMore: () => void } | null>(null)
const myBookingsPanel = ref<{ loadMore: () => void } | null>(null)
const faqPanel = ref<{ loadMore: () => void } | null>(null)
const assetUsePanel = ref<{ loadMore: () => void } | null>(null)
const assetTransferPanel = ref<{ loadMore: () => void } | null>(null)
const wikiPanel = ref<{ loadMore: () => void } | null>(null)

onLoad((options?: Record<string, string | undefined>) => {
  code.value = String(options?.code ?? '')
  // 社区论坛是独立页面组（首页/详情/发帖/个人中心），从 feature 入口进入时直接转发，避免多一层空壳页。
  if (code.value === 'forum') {
    uni.redirectTo({ url: '/pages/forum/index' })
    return
  }
  incomingTitle.value = decodeTitle(options?.title)
  applyTitle()
})

// App 真机原生导航栏在 onReady 才就绪：onLoad 里 setNavigationBarTitle 常被默认值覆盖，
// 因此在 onReady 再设一次，确保标题跟随进入时的菜单名，而不是 pages.json 的静态标题。
onReady(() => { applyTitle() })

function decodeTitle(value?: string): string {
  if (!value) return ''
  try {
    return decodeURIComponent(value)
  } catch {
    return value
  }
}

function applyTitle() {
  const title = pageTitle.value
  if (title) uni.setNavigationBarTitle({ title })
}

onReachBottom(() => {
  if (feature.value?.mode === 'form') workspace.value?.loadMore()
  else if (feature.value?.mode === 'info') browser.value?.loadMore()
  else if (feature.value?.mode === 'my-booking') myBookingsPanel.value?.loadMore()
  else if (feature.value?.mode === 'faq') faqPanel.value?.loadMore()
  else if (feature.value?.mode === 'asset-use') assetUsePanel.value?.loadMore()
  else if (feature.value?.mode === 'asset-transfer') assetTransferPanel.value?.loadMore()
  else if (feature.value?.mode === 'wiki') wikiPanel.value?.loadMore()
})

function back() {
  uni.switchTab({ url: '/pages/index/index' })
}

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); }
.missing {
  display: flex; flex-direction: column; align-items: center;
  padding: 180rpx 40rpx 0;
}
.missing-icon {
  width: 112rpx; height: 112rpx; border-radius:28rpx; background:var(--tint-brand);
  color:#2f54eb; font-size: 44rpx; font-weight: 700;
  display: flex; align-items: center; justify-content: center;
}
.missing-title { margin-top: 28rpx; font-size: 30rpx; color:var(--text-2); }
.missing-sub { margin-top: 10rpx; font-size: 24rpx; color:var(--text-5); }
.missing-btn {
  margin-top: 40rpx; padding: 16rpx 48rpx; border-radius:36rpx;
  background:#2f54eb; color:#fff; font-size: 26rpx;
}
</style>
