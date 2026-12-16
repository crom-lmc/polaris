<template>
  <view class="page">
    <!-- 一级菜单：应用分组；二级菜单：分组内的功能宫格 -->
    <view class="groups">
      <view v-for="group in visibleGroups" :key="group.name" class="group">
        <view class="group-head">
          <view class="group-bar"></view>
          <text class="group-title">{{ group.name }}</text>
          <text class="group-count">{{ group.apps.length }} 个功能</text>
        </view>
        <view class="grid">
          <view
            v-for="app in group.apps"
            :key="app.code"
            class="app-item"
            @tap="onOpen(app)"
          >
            <view class="app-icon" :style="{ background: app.color }">
              <image class="icon-img" :src="iconUri(app.code)" mode="aspectFit" />
            </view>
            <text class="app-name">{{ app.name }}</text>
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { filterVisibleGroups, initAppAccess } from '@/core/authz/app-access'
import { groupFeatures, type FeatureDef } from '@/services/features'
import { iconUri } from '@/services/icons'

/** 一级/二级菜单统一由功能注册表派生，新增功能只改 services/features.ts。 */
const groups = groupFeatures()

/** 可见应用分组：默认全放行，接入权限后按 code 过滤（仅应用 tab 受影响）。 */
const visibleGroups = ref(groups)

onShow(() => {
  initAppAccess()
  visibleGroups.value = filterVisibleGroups(groups)
})

function onOpen(app: FeatureDef) {
  uni.navigateTo({ url: `/pages/feature/index?code=${app.code}` })
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f6f8;
  padding-bottom: 28rpx;
}

.groups { padding: 28rpx 28rpx 0; }
.group {
  background: #fff;
  border-radius: 20rpx;
  padding: 28rpx 28rpx 16rpx;
  margin-bottom: 24rpx;
  box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.group:last-child { margin-bottom: 0; }
.group-head { display: flex; align-items: center; margin-bottom: 28rpx; }
.group-bar {
  width: 8rpx;
  height: 32rpx;
  border-radius: 8rpx;
  background: #2f54eb;
  margin-right: 16rpx;
}
.group-title { font-size: 30rpx; font-weight: 600; color: #111827; }
.group-count { margin-left: auto; font-size: 22rpx; color: #9ca3af; }

.grid { display: flex; flex-wrap: wrap; }
.app-item {
  width: 25%;
  display: flex;
  flex-direction: column;
  align-items: center;
  margin-bottom: 28rpx;
}
.app-icon {
  width: 96rpx;
  height: 96rpx;
  border-radius: 26rpx;
  display: flex;
  align-items: center;
  justify-content: center;
}
.icon-img { width: 52rpx; height: 52rpx; }
.app-name { font-size: 24rpx; color: #374151; margin-top: 14rpx; }
</style>
