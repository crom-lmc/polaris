<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="审批" />
    <WorkListPanel ref="panel" kind="approval" mark="审" />
  </view>
</template>

<script setup lang="ts">import { themeClass, applyPageChrome } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { ref } from 'vue'
import { onBackPress, onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import WorkListPanel from '@/components/WorkListPanel.vue'

const panel = ref<{ loadMore: () => void; reload: () => Promise<void> } | null>(null)
// 已并入消息中心「审批」页签，本页仅作深链兜底；非 tabBar 页回退不退出 App
onBackPress((options) => handlePageBackPress(options.from))

onShow(() => { applyPageChrome() })
onReachBottom(() => { panel.value?.loadMore() })
onPullDownRefresh(async () => {
  try {
    await panel.value?.reload()
  } finally {
    uni.stopPullDownRefresh()
  }
})
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
</style>
