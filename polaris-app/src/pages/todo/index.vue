<template>
  <view class="page">
    <view class="tabs">
      <view
        v-for="t in tabs"
        :key="t.value"
        class="tab"
        :class="{ active: current === t.value }"
        @tap="current = t.value"
      >{{ t.label }}</view>
    </view>
    <WorkListPanel ref="panel" :kind="current" mark="待" sticky-top="92rpx" />
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onReachBottom } from '@dcloudio/uni-app'
import WorkListPanel from '@/components/WorkListPanel.vue'
import type { WorkKind } from '@/services/worklist'

const tabs: Array<{ value: WorkKind; label: string }> = [
  { value: 'message', label: '消息' },
  { value: 'todo', label: '待办' },
]
const current = ref<WorkKind>('message')
const panel = ref<{ loadMore: () => void } | null>(null)

onReachBottom(() => { panel.value?.loadMore() })
</script>

<style scoped>
.page { min-height: 100vh; background: #f5f6f8; padding-bottom: 28rpx; }
.tabs {
  position: -webkit-sticky;
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex; height: 92rpx; box-sizing: border-box;
  background: #fff; border-bottom: 2rpx solid #eef0f4;
}
.tab {
  flex: 1; text-align: center; line-height: 90rpx;
  font-size: 30rpx; color: #6b7280; position: relative;
}
.tab.active { color: #2f54eb; font-weight: 600; }
.tab.active::after {
  content: ''; position: absolute; left: 28%; right: 28%; bottom: -2rpx;
  height: 4rpx; border-radius: 4rpx; background: #2f54eb;
}
</style>
