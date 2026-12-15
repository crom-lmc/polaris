<template>
  <view class="page">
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
    <AttendancePanel v-else-if="feature && feature.mode === 'attendance'" />
    <BookingWorkspace v-else-if="feature && feature.mode === 'booking'" />
    <ComingSoonPanel v-else-if="feature && feature.mode === 'coming'" :feature="feature" />
    <view v-else class="missing">
      <text class="missing-icon">?</text>
      <text class="missing-title">未找到该功能</text>
      <text class="missing-sub">请从「应用」页重新进入</text>
      <text class="missing-btn" @tap="back">返回应用页</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onReachBottom } from '@dcloudio/uni-app'
import FeatureWorkspace from '@/components/FeatureWorkspace.vue'
import InfoBrowser from '@/components/InfoBrowser.vue'
import AttendancePanel from '@/components/AttendancePanel.vue'
import BookingWorkspace from '@/components/BookingWorkspace.vue'
import ComingSoonPanel from '@/components/ComingSoonPanel.vue'
import { findFeature } from '@/services/features'

const code = ref('')
const feature = computed(() => findFeature(code.value))
const workspace = ref<{ loadMore: () => void } | null>(null)
const browser = ref<{ loadMore: () => void } | null>(null)

onLoad((options?: Record<string, string | undefined>) => {
  code.value = String(options?.code ?? '')
  if (feature.value) uni.setNavigationBarTitle({ title: feature.value.name })
})

onReachBottom(() => {
  if (feature.value?.mode === 'form') workspace.value?.loadMore()
  else if (feature.value?.mode === 'info') browser.value?.loadMore()
})

function back() {
  uni.switchTab({ url: '/pages/index/index' })
}
</script>

<style scoped>
.page { min-height: 100vh; background: #f5f6f8; }
.missing {
  display: flex; flex-direction: column; align-items: center;
  padding: 180rpx 40rpx 0;
}
.missing-icon {
  width: 112rpx; height: 112rpx; border-radius: 28rpx; background: #eef2ff;
  color: #2f54eb; font-size: 44rpx; font-weight: 700;
  display: flex; align-items: center; justify-content: center;
}
.missing-title { margin-top: 28rpx; font-size: 30rpx; color: #374151; }
.missing-sub { margin-top: 10rpx; font-size: 24rpx; color: #9ca3af; }
.missing-btn {
  margin-top: 40rpx; padding: 16rpx 48rpx; border-radius: 36rpx;
  background: #2f54eb; color: #fff; font-size: 26rpx;
}
</style>
