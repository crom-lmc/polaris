<template>
  <view class="page" :class="themeClass">
    <view class="hero" :style="{ paddingTop: statusBarHeight + 'px' }">
      <view class="nav">
        <text class="back" @tap="goBack">‹</text>
        <text class="nav-title">{{ title }}</text>
      </view>
    </view>

    <scroll-view scroll-y class="content">
      <view v-if="doc" class="article">
        <view v-for="(para, i) in doc.paragraphs" :key="i" class="para">
          <text v-if="para.heading" class="para-heading">{{ para.heading }}</text>
          <text v-if="para.text" class="para-text">{{ para.text }}</text>
        </view>
        <view class="article-end">— 全文完 —</view>
      </view>
      <view v-else class="empty">内容暂不可用</view>
    </scroll-view>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'

import { ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { getAboutDoc, type AboutDoc, type AboutDocType } from '@/services/about-docs'
import { currentAppVersion } from '@/services/app-update'

const version = currentAppVersion()

const statusBarHeight = ref(0)
const title = ref('说明')
const doc = ref<AboutDoc | null>(null)

onLoad((options) => {
  try {
    statusBarHeight.value = uni.getSystemInfoSync().statusBarHeight || 0
  } catch {
    statusBarHeight.value = 0
  }
  const type = String(options?.type || '')
  const found = getAboutDoc(type, version)
  doc.value = found
  title.value = found?.title || '说明'
})

function goBack() {
  uni.navigateBack({
    delta: 1,
    fail: () => uni.reLaunch({ url: '/pages/about/index' }),
  })
}

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page {
  height: 100vh; box-sizing: border-box;
  display: flex; flex-direction: column;
  background:var(--bg-page);
}
.hero {
  flex: none;
  background:linear-gradient(180deg, #7ea6f8 0%, #4a73e8 45%, #2f54eb 100%);
  color:#fff;
}
.nav {
  position: relative; height: 88rpx;
  display: flex; align-items: center; justify-content: center;
}
.back { position: absolute; left: 24rpx; font-size: 52rpx; line-height: 52rpx; }
.nav-title { font-size: 32rpx; font-weight: 500; }

.content { flex: 1; box-sizing: border-box; padding: 28rpx; }
.article {
  background:var(--bg-card); border-radius:20rpx;
  padding: 12rpx 32rpx 40rpx;
  box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.para { margin-top: 28rpx; }
.para-heading {
  display: block; font-size: 30rpx; font-weight: 600;
  color:var(--text-1b); line-height: 1.6; margin-bottom: 10rpx;
}
.para-text {
  display: block; font-size: 27rpx; color:var(--text-3);
  line-height: 1.9; text-align: justify;
}
.article-end {
  margin-top: 48rpx; text-align: center;
  font-size: 22rpx; color:var(--text-6);
}
.empty { padding: 80rpx 0; text-align: center; font-size: 26rpx; color:var(--text-5); }
</style>
