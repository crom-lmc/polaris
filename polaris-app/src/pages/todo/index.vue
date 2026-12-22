<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="消息中心" :show-back="false">
      <template #right>
        <text class="nav-read-all" @tap="onReadAll">全部已读</text>
      </template>
    </AppNavbar>
    <view class="tabs">
      <view
        v-for="t in tabs"
        :key="t.value"
        class="tab"
        :class="{ active: current === t.value }"
        @tap="switchTab(t.value)"
      >
        <text class="tab-label">{{ t.label }}</text>
        <text v-if="t.value === 'all' && noticeBadges.all" class="tab-badge">{{ noticeBadges.all }}</text>
        <text v-else-if="t.value === 'todo' && noticeBadges.todo" class="tab-badge">{{ noticeBadges.todo }}</text>
      </view>
    </view>
    <WorkListPanel ref="panel" :kind="current" mark="息" sticky-top="var(--sticky-search-top)" />
    <ExitHint />
  </view>
</template>

<script setup lang="ts">import { themeClass, applyPageChrome } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import ExitHint from '@/components/ExitHint.vue'

import { ref } from 'vue'
import { onBackPress, onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { handleTabBarBackPress } from '@/core/back-exit'
import WorkListPanel from '@/components/WorkListPanel.vue'
import type { WorkKind } from '@/services/worklist'
import { noticeBadges, refreshMessageBadge as refreshBadge } from '@/services/tab-badge'

// 严格按设计稿：5 个页签 全部 / 待办 / 消息 / 审批 / 通知，前两个带未读角标。
const tabs: Array<{ value: WorkKind; label: string }> = [
  { value: 'all', label: '全部' },
  { value: 'todo', label: '待办' },
  { value: 'message', label: '消息' },
  { value: 'approval', label: '审批' },
  { value: 'notice', label: '通知' },
]
const current = ref<WorkKind>('all')
const panel = ref<{ loadMore: () => void; reload: () => Promise<void>; readAll: () => void } | null>(null)

function switchTab(next: WorkKind) {
  if (current.value === next) return
  current.value = next
}

function onReadAll() {
  panel.value?.readAll()
}

// tabBar 栈底页：物理返回键首次提示、再按退出，避免直接退到桌面
onBackPress((options) => handleTabBarBackPress(options.from))

onShow(() => {
  applyPageChrome()
  refreshBadge()
})

onReachBottom(() => { panel.value?.loadMore() })

// 下拉刷新：重置到第一页重新拉取，同时刷新未读角标
onPullDownRefresh(async () => {
  try {
    await panel.value?.reload()
    await refreshBadge()
  } finally {
    uni.stopPullDownRefresh()
  }
})
</script>

<style scoped>
/* tabBar 页末尾还有 50px tabBar 占位，不撑满一屏，避免默认溢出 */
.page { min-height: 0 !important; background:var(--bg-page); padding-bottom: 28rpx; }
.nav-read-all { font-size: 26rpx; color:var(--primary); padding: 8rpx 0; }
.tabs {
  position: -webkit-sticky;
  position: sticky;
  top: var(--nav-total-height);
  z-index: 20;
  display: flex; align-items: center; gap: 16rpx;
  box-sizing: border-box; height: var(--tabs-h); padding: 16rpx 28rpx;
  background: var(--bg-card); border-bottom: 2rpx solid var(--line);
}
.tab {
  flex: 1; display: flex; align-items: center; justify-content: center; gap: 6rpx;
  height: 60rpx; border-radius: 16rpx;
  font-size: 28rpx; color: var(--text-4); font-weight: 500;
}
.tab.active { background: var(--tint-brand); color: var(--primary); font-weight: 600; }
.tab-badge {
  min-width: 28rpx; height: 28rpx; line-height: 28rpx; text-align: center;
  padding: 0 6rpx; border-radius: 20rpx; background:var(--dot-unread); color:var(--on-accent);
  font-size: 20rpx; font-weight: 600;
}
</style>
