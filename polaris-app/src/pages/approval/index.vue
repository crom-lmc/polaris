<template>
  <view class="page">
    <WorkListPanel ref="panel" kind="approval" mark="审" />
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onReachBottom } from '@dcloudio/uni-app'
import WorkListPanel from '@/components/WorkListPanel.vue'

const panel = ref<{ loadMore: () => void } | null>(null)
onReachBottom(() => { panel.value?.loadMore() })
</script>

<style scoped>
.page { min-height: 100vh; background: #f5f6f8; padding-bottom: 28rpx; }
</style>
