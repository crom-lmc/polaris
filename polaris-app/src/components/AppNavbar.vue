<template>
  <!-- 自定义导航栏：颜色由 CSS 变量控制，首帧即当前主题色，无原生导航栏的白→深过渡。
       配合 pages.json 的 navigationStyle:custom 使用。
       结构：fixed 导航栏 + 文档流占位（撑开高度，不破坏各页原有 padding）。 -->
  <view class="navbar-wrap" :class="themeClass">
    <view class="app-navbar">
      <view class="nav-bar">
        <view v-if="showBack" class="nav-back" @tap="onBack">
          <text class="back-arrow">‹</text>
          <text v-if="backText" class="back-text">{{ backText }}</text>
        </view>
        <view v-else class="nav-back-placeholder" />
        <text class="nav-title">{{ title }}</text>
        <view class="nav-right"><slot name="right" /></view>
      </view>
    </view>
    <view class="navbar-placeholder" />
  </view>
</template>

<script setup lang="ts">
import { themeClass } from '@/services/theme'

const props = withDefaults(defineProps<{
  title: string
  showBack?: boolean
  backText?: string
  /** 无上级页面时回退的目标（默认回工作台） */
  fallbackUrl?: string
}>(), {
  showBack: true,
  backText: '',
  fallbackUrl: '/pages/index/index',
})

function onBack() {
  const pages = getCurrentPages()
  if (pages.length > 1) {
    uni.navigateBack({ delta: 1 })
  } else {
    uni.switchTab({ url: props.fallbackUrl })
  }
}
</script>

<style scoped>
/* 不要设低 z-index 建立低层堆叠上下文：会把内部 fixed 导航栏(z-index:50)困在低层，
   滚动时页面内 z-index:1 的内容(如论坛 hero 标题)会盖到导航栏上造成穿模。
   这里与导航栏同级(50)，高于普通内容，低于弹层遮罩(100+)。 */
.navbar-wrap { position: relative; z-index: 50; }
.app-navbar {
  position: fixed;
  top: 0; left: 0; right: 0;
  /* 高于普通 sticky 头部(20/30)，低于弹层遮罩(100+)，避免盖住搜索/人员选择等弹层 */
  z-index: 50;
  padding-top: var(--status-bar-height, 20px);
  background: var(--nav-bg);
  color: var(--nav-fg);
  border-bottom: 2rpx solid var(--line);
}
/* 文档流占位：高度 = 状态栏 + 44px，保证内容不被 fixed 导航栏遮挡 */
.navbar-placeholder {
  height: calc(var(--status-bar-height, 20px) + 44px);
}
.nav-bar {
  position: relative;
  height: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  padding: 0 24rpx;
}
.nav-back {
  position: absolute;
  left: 12rpx; top: 0; bottom: 0;
  display: flex; align-items: center;
  z-index: 2;
}
.nav-back-placeholder { position: absolute; left: 0; width: 1rpx; }
.back-arrow { font-size: 44rpx; line-height: 1; color: var(--nav-fg); margin-top: -6rpx; }
.back-text { font-size: 28rpx; color: var(--nav-fg); margin-left: 2rpx; }
.nav-title {
  max-width: 60%;
  font-size: 34rpx; font-weight: 600;
  color: var(--nav-fg);
  overflow: hidden; white-space: nowrap; text-overflow: ellipsis;
}
.nav-right {
  position: absolute; right: 24rpx; top: 0; bottom: 0;
  display: flex; align-items: center;
}
</style>
