<template>
  <view class="page" :class="themeClass">
    <view class="hero" :style="{ paddingTop: statusBarHeight + 'px' }">
      <view class="nav">
        <text class="back" @tap="goBack">‹</text>
        <text class="nav-title">{{ title }}</text>
      </view>
    </view>
    <view class="hero-placeholder" :style="{ height: (statusBarHeight + 44) + 'px' }" />

    <scroll-view scroll-y class="content">
      <!-- 版本说明：读 settings 后台已发布版本，倒叙展示 -->
      <view v-if="isRelease && releases.length" class="release-list">
        <view v-for="(item, i) in releases" :key="i" class="release-card">
          <view class="release-head">
            <text class="release-ver">V{{ item.versionName }}</text>
            <text class="release-date">{{ item.publishedAt }}</text>
          </view>
          <text class="release-log">{{ item.changeLog || '暂无更新说明' }}</text>
        </view>
        <view class="article-end">— 全文完 —</view>
      </view>
      <!-- 其他文档 / 版本说明无后台数据时回退静态内容 -->
      <view v-else-if="doc" class="article">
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
import { getAboutDoc, type AboutDoc } from '@/services/about-docs'
import { currentAppVersion, fetchReleaseNotes, type AppReleaseNote } from '@/services/app-update'

const version = currentAppVersion()

const statusBarHeight = ref(0)
const title = ref('说明')
const doc = ref<AboutDoc | null>(null)
const isRelease = ref(false)
const releases = ref<AppReleaseNote[]>([])

onLoad(async (options) => {
  try {
    statusBarHeight.value = uni.getSystemInfoSync().statusBarHeight || 0
  } catch {
    statusBarHeight.value = 0
  }
  const type = String(options?.type || '')
  isRelease.value = type === 'release'
  title.value = isRelease.value ? '版本说明' : '说明'

  if (isRelease.value) {
    // 版本说明优先读 settings 后台已发布版本（后端已按时间倒叙）
    const notes = await fetchReleaseNotes()
    if (notes && notes.length) {
      releases.value = notes
      return
    }
    // 无后台数据回退静态说明
    releases.value = []
  }
  const found = getAboutDoc(type, version)
  doc.value = found
  if (!isRelease.value) title.value = found?.title || '说明'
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
/* 头部固定吸顶：与 AppNavbar 同结构（fixed 导航栏 + 文档流占位），
   长文档滚动时标题栏始终可见，内容区滚动不带动头部。 */
.hero {
  position: fixed;
  top: 0; left: 0; right: 0;
  z-index: 50;
  background: var(--nav-bg);
  color: var(--nav-fg);
  border-bottom: 2rpx solid var(--line);
}
.hero-placeholder { flex: none; }
.nav {
  position: relative; height: 44px;
  display: flex; align-items: center; justify-content: center;
}
.back { position: absolute; left: 24rpx; font-size: 44rpx; line-height: 52rpx; color: var(--nav-fg); }
.nav-title { font-size: 34rpx; font-weight: 600; color: var(--nav-fg); }

.content { flex: 1; min-height: 0; box-sizing: border-box; padding: 28rpx; background: var(--bg-page); }
.article {
  background:var(--bg-card); border-radius:var(--radius-card);
  padding: 12rpx 32rpx 40rpx;
  box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.para { margin-top: 28rpx; }
.para-heading {
  display: block; font-size: 28rpx; font-weight: 600;
  color:var(--text-1b); line-height: 1.6; margin-bottom: 10rpx;
}
.para-text {
  display: block; font-size: 28rpx; color:var(--text-3);
  line-height: 1.9; text-align: justify;
}
.article-end {
  margin-top: 48rpx; text-align: center;
  font-size: 22rpx; color:var(--text-6);
}
.empty { padding: 80rpx 0; text-align: center; font-size: 26rpx; color:var(--text-5); }

/* 版本说明：倒叙的版本卡片 */
.release-list { display: flex; flex-direction: column; }
.release-card {
  background:var(--bg-card); border-radius:var(--radius-card);
  padding: 28rpx 32rpx; margin-bottom: 20rpx;
  box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.release-head { display: flex; align-items: baseline; justify-content: space-between; }
.release-ver { font-size: 34rpx; font-weight: 600; color:var(--text-1b); }
.release-date { font-size: 22rpx; color:var(--text-6); }
.release-log {
  display: block; margin-top: 16rpx;
  font-size: 28rpx; color:var(--text-3); line-height: 1.8; white-space: pre-wrap;
}
</style>
