<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="待办" :show-back="false" />
    <view class="tabs">
      <view
        v-for="t in tabs"
        :key="t.value"
        class="tab"
        :class="{ active: current === t.value }"
        @tap="current = t.value"
      >{{ t.label }}</view>
    </view>
    <WorkListPanel ref="panel" :kind="current" mark="待" sticky-top="calc(var(--nav-total-height) + 92rpx)" />
  </view>
</template>

<script setup lang="ts">import { themeClass, applyPageChrome } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { ref } from 'vue'
import { onBackPress, onReachBottom, onShow } from '@dcloudio/uni-app'
import { handleTabBarBackPress } from '@/core/back-exit'
import WorkListPanel from '@/components/WorkListPanel.vue'
import type { WorkKind } from '@/services/worklist'

const tabs: Array<{ value: WorkKind; label: string }> = [
  { value: 'message', label: '消息' },
  { value: 'todo', label: '待办' },
]
const current = ref<WorkKind>('message')
const panel = ref<{ loadMore: () => void } | null>(null)

// tabBar 栈底页：物理返回键首次提示、再按退出，避免直接退到桌面
onBackPress((options) => handleTabBarBackPress(options.from))

onShow(() => { applyPageChrome() })
onReachBottom(() => { panel.value?.loadMore() })
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
.tabs {
  position: -webkit-sticky;
  position: sticky;
  top: var(--nav-total-height);
  z-index: 20;
  display: flex; height: 92rpx; box-sizing: border-box;
  background:var(--bg-card); border-bottom:2rpx solid var(--line);
}
.tab {
  flex: 1; text-align: center; line-height: 90rpx;
  font-size: 30rpx; color:var(--text-4); position: relative;
}
.tab.active { color:#2f54eb; font-weight: 600; }
.tab.active::after {
  content: ''; position: absolute; left: 28%; right: 28%; bottom: -2rpx;
  height: 4rpx; border-radius:4rpx; background:#2f54eb;
}
</style>
