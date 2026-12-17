<template>
  <view class="page" :class="themeClass">
    <AppNavbar :title="detail?.title || '详情'" />
    <view v-if="!detail" class="state">
      <text>详情已失效，请返回列表重新打开</text>
    </view>
    <template v-else>
      <view class="hero">
        <text class="hero-title">{{ detail.title }}</text>
      </view>
      <view class="card">
        <view v-for="row in detail.rows" :key="row.label" class="kv">
          <text class="k">{{ row.label }}</text>
          <text class="v">{{ row.value || '—' }}</text>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { getInfoDetail, type InfoDetail } from '@/services/info-store'

const detail = ref<InfoDetail | null>(null)

onLoad((options) => {
  const id = (options?.id as string) || ''
  detail.value = getInfoDetail(id) || null
  if (detail.value?.title) uni.setNavigationBarTitle({ title: detail.value.title })
})
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 70vh; text-align: center; padding: 40rpx;
  font-size: 26rpx; color:var(--text-5);
}
.hero { background:var(--bg-card); padding: 32rpx 28rpx; margin-bottom: 20rpx; }
.hero-title { font-size: 32rpx; font-weight: 600; color:var(--text-1); line-height: 1.4; }
.card { background:var(--bg-card); padding: 8rpx 28rpx 20rpx; }
.kv { display: flex; align-items: center; gap: 20rpx; padding: 20rpx 0; border-bottom:2rpx solid var(--line); }
.kv:last-child { border-bottom:none; }
.k { width: 210rpx; flex-shrink: 0; font-size: 26rpx; color:var(--text-5); line-height: 1.5; }
.v { flex: 1; min-width: 0; font-size: 26rpx; color:var(--text-2); line-height: 1.5; word-break: break-all; text-align: right; }
</style>
