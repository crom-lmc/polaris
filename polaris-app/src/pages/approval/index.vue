<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="审批" :show-back="false" />
    <WorkListPanel ref="panel" kind="approval" mark="审" />
  </view>
</template>

<script setup lang="ts">import { themeClass, applyPageChrome } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { ref } from 'vue'
import { onBackPress, onReachBottom, onShow } from '@dcloudio/uni-app'
import { handleTabBarBackPress } from '@/core/back-exit'
import WorkListPanel from '@/components/WorkListPanel.vue'

const panel = ref<{ loadMore: () => void } | null>(null)
// tabBar 栈底页：物理返回键首次提示、再按退出，避免直接退到桌面
onBackPress((options) => handleTabBarBackPress(options.from))

onShow(() => { applyPageChrome() })
onReachBottom(() => { panel.value?.loadMore() })
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
</style>
