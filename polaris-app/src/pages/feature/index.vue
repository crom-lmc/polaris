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
    <AttendancePanel v-else-if="feature && feature.mode === 'attendance'" ref="attendancePanel" />
    <BookingWorkspace v-else-if="feature && feature.mode === 'booking'" ref="bookingWorkspace" />
    <MyBookingsPanel v-else-if="feature && feature.mode === 'my-booking'" ref="myBookingsPanel" />
    <FaqPanel v-else-if="feature && feature.mode === 'faq'" ref="faqPanel" />
    <AssetUsePanel v-else-if="feature && feature.mode === 'asset-use'" :feature="feature" ref="assetUsePanel" />
    <AssetTransferPanel v-else-if="feature && feature.mode === 'asset-transfer'" ref="assetTransferPanel" />
    <ResignPanel v-else-if="feature && feature.mode === 'resign'" :feature="feature" ref="resignPanel" />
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

import { computed, onUnmounted, ref } from 'vue'
import { onBackPress, onLoad, onPullDownRefresh, onReady, onReachBottom } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { setPullToRefreshEnabled } from '@/core/pull-refresh'
import { on, EV_PULL_REFRESH_CHANGED } from '@/shared/bus'
import FeatureWorkspace from '@/components/FeatureWorkspace.vue'
import InfoBrowser from '@/components/InfoBrowser.vue'
import AttendancePunchPanel from '@/components/AttendancePunchPanel.vue'
import AttendancePanel from '@/components/AttendancePanel.vue'
import BookingWorkspace from '@/components/BookingWorkspace.vue'
import MyBookingsPanel from '@/components/MyBookingsPanel.vue'
import FaqPanel from '@/components/FaqPanel.vue'
import AssetUsePanel from '@/components/AssetUsePanel.vue'
import AssetTransferPanel from '@/components/AssetTransferPanel.vue'
import ResignPanel from '@/components/ResignPanel.vue'
import WikiPanel from '@/components/WikiPanel.vue'
import QrScanPanel from '@/components/QrScanPanel.vue'
import ComingSoonPanel from '@/components/ComingSoonPanel.vue'
import { findFeature } from '@/services/features'

const code = ref('')
/** 进入时外面菜单的显示名，优先用它作为页头标题（如「组织通讯录」「帮助与反馈」）。 */
const incomingTitle = ref('')
/** 离职编辑回填：记录详情「编辑」跳转时带 record id */
const incomingEditId = ref('')
const feature = computed(() => findFeature(code.value))
const pageTitle = computed(() => incomingTitle.value || feature.value?.name || '业务功能')
interface ReloadablePanel {
  loadMore?: () => void
  reload: () => void | Promise<void>
}
const workspace = ref<ReloadablePanel | null>(null)
const browser = ref<ReloadablePanel | null>(null)
const myBookingsPanel = ref<ReloadablePanel | null>(null)
const faqPanel = ref<ReloadablePanel | null>(null)
const assetUsePanel = ref<ReloadablePanel | null>(null)
const assetTransferPanel = ref<ReloadablePanel | null>(null)
const resignPanel = ref<(ReloadablePanel & { loadEdit: (id: string) => void }) | null>(null)
const wikiPanel = ref<ReloadablePanel | null>(null)
const attendancePanel = ref<ReloadablePanel | null>(null)
const bookingWorkspace = ref<ReloadablePanel | null>(null)

/** 当前页签是否允许下拉刷新：默认开启，表单/发起申请页签由子面板通知关闭 */
const pullRefreshAllowed = ref(true)
const offPullRefreshChanged = on(EV_PULL_REFRESH_CHANGED, (payload) => {
  pullRefreshAllowed.value = payload !== '0'
  // 页签切换与 onReady 都同步一次，避免 webview 尚未就绪时丢失设置
  setPullToRefreshEnabled(pullRefreshAllowed.value)
})
onUnmounted(offPullRefreshChanged)

onLoad((options?: Record<string, string | undefined>) => {
  code.value = String(options?.code ?? '')
  // 社区论坛是独立页面组（首页/详情/发帖/个人中心），从 feature 入口进入时直接转发，避免多一层空壳页。
  if (code.value === 'forum') {
    uni.redirectTo({ url: '/pages/forum/index' })
    return
  }
  incomingTitle.value = decodeTitle(options?.title)
  incomingEditId.value = String(options?.editId ?? '')
  applyTitle()
})

// App 真机原生导航栏在 onReady 才就绪：onLoad 里 setNavigationBarTitle 常被默认值覆盖，
// 因此在 onReady 再设一次，确保标题跟随进入时的菜单名，而不是 pages.json 的静态标题。
onReady(() => {
  applyTitle()
  setPullToRefreshEnabled(pullRefreshAllowed.value)
  // 离职编辑：从记录详情带 editId 进入，回填表单（草稿续提 / 驳回重提）
  const editId = String(incomingEditId.value || '')
  if (editId && feature.value?.mode === 'resign') resignPanel.value?.loadEdit(editId)
})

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

/** 当前功能页的列表面板（用于触底加载与下拉刷新共用分发） */
function currentPanel(): ReloadablePanel | null {
  switch (feature.value?.mode) {
    case 'form': return workspace.value
    case 'info': return browser.value
    case 'my-booking': return myBookingsPanel.value
    case 'faq': return faqPanel.value
    case 'asset-use': return assetUsePanel.value
    case 'asset-transfer': return assetTransferPanel.value
    case 'resign': return resignPanel.value
    case 'wiki': return wikiPanel.value
    case 'attendance': return attendancePanel.value
    case 'booking': return bookingWorkspace.value
    default: return null
  }
}

onReachBottom(() => { currentPanel()?.loadMore?.() })

onPullDownRefresh(async () => {
  // 发起申请等表单页签不刷新：H5 端无原生开关，此处兜底立即收起，避免误触刷新表单
  if (!pullRefreshAllowed.value) {
    uni.stopPullDownRefresh()
    return
  }
  try {
    await currentPanel()?.reload()
  } finally {
    uni.stopPullDownRefresh()
  }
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
  color:var(--primary); font-size: 44rpx; font-weight: 700;
  display: flex; align-items: center; justify-content: center;
}
.missing-title { margin-top: 28rpx; font-size: 28rpx; color:var(--text-2); }
.missing-sub { margin-top: 10rpx; font-size: 24rpx; color:var(--text-5); }
.missing-btn {
  margin-top: 40rpx; padding: 16rpx 48rpx; border-radius:20rpx;
  background:var(--primary); color:var(--on-accent); font-size: 26rpx;
}
</style>
