<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="常用应用" :show-back="true" />

    <view class="intro">
      <text class="intro-title">选择常用应用</text>
      <text class="intro-desc">勾选后需点击底部「保存」才会生效，工作台常用区按此顺序展示，最多 {{ max }} 项。</text>
    </view>

    <view class="app-card">
      <view v-for="group in visibleGroups" :key="group.name" class="app-group">
        <text class="group-title">{{ groupShort(group.name) }}</text>
        <view class="app-grid">
          <view
            v-for="app in group.apps"
            :key="app.code"
            class="app-item"
            :class="{ on: isSelected(app.code) }"
            @tap="toggleApp(app.code)"
          >
            <view class="app-icon" :style="{ background: app.color }">
              <image class="app-img" :src="iconUri(app.code)" mode="aspectFit" />
            </view>
            <text class="app-name">{{ app.name }}</text>
            <view v-if="isSelected(app.code)" class="app-check">✓</view>
          </view>
        </view>
      </view>
    </view>

    <view class="footer">
      <text class="count">已选 {{ selectedCount }} / {{ max }}</text>
      <view class="save-btn" @tap="onSave">保存</view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onShow } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass, applyPageChrome } from '@/services/theme'
import { MAX_COMMON_APPS, readCommonApps, saveCommonApps } from '@/services/home-prefs'
import { filterVisibleGroups, initAppAccess } from '@/core/authz/app-access'
import { groupFeatures } from '@/services/features'
import { iconUri } from '@/services/icons'
import AppNavbar from '@/components/AppNavbar.vue'

const GROUP_SHORT: Record<string, string> = {
  '北极星宿·人事中心': '人事',
  '北极星账·财务中心': '财务',
  '北极星会·会议管理': '会议',
  '北极星仓·资产中心': '资产',
  '北极星驿·服务台': '服务',
  '北极星卷·知识库': '知识',
  '北极星空·员工社区': '社区',
  '常用工具': '工具',
}
const groupShort = (name: string) => GROUP_SHORT[name] || name.replace(/^.*·/, '')

const max = MAX_COMMON_APPS
const groups = groupFeatures()
const visibleGroups = ref(groups)
/** 草稿态：进入页面时读取已保存偏好，勾选只改草稿，点保存才写入 */
const draft = ref<string[]>(readCommonApps())
const selectedCount = computed(() => draft.value.length)
const isSelected = (code: string) => draft.value.includes(code)

function toggleApp(code: string) {
  if (isSelected(code)) {
    draft.value = draft.value.filter((c) => c !== code)
    return
  }
  if (draft.value.length >= max) {
    uni.showToast({ title: `最多选择 ${max} 项`, icon: 'none' })
    return
  }
  draft.value = [...draft.value, code]
}

function onSave() {
  saveCommonApps(draft.value)
  uni.navigateBack()
}

onShow(() => {
  applyPageChrome()
  initAppAccess()
  visibleGroups.value = filterVisibleGroups(groups)
})

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background: var(--bg-page); padding-bottom: 180rpx; }
.intro { padding: 28rpx 32rpx 8rpx; }
.intro-title { display: block; font-size: 28rpx; font-weight: 600; color: var(--text-1); }
.intro-desc { display: block; font-size: 24rpx; color: var(--text-5); margin-top: 10rpx; line-height: 1.5; }

.app-card { margin: 20rpx 28rpx; background: var(--bg-card); border-radius: 20rpx; padding: 8rpx 28rpx 24rpx; box-shadow: var(--card-shadow); }
.app-group { padding: 20rpx 0 8rpx; }
.app-group + .app-group { border-top: 2rpx solid var(--line); }
.group-title { display: block; font-size: 24rpx; color: var(--text-5); margin-bottom: 16rpx; }
.app-grid { display: flex; flex-wrap: wrap; }
.app-item { width: calc(25% - 12rpx); margin: 0 6rpx 28rpx; display: flex; flex-direction: column; align-items: center; position: relative; }
.app-icon { width: 88rpx; height: 88rpx; border-radius: 24rpx; display: flex; align-items: center; justify-content: center; opacity: 0.35; transition: opacity 160ms ease-out; }
.app-item.on .app-icon { opacity: 1; }
.app-img { width: 44rpx; height: 44rpx; }
.app-name { font-size: 22rpx; color: var(--text-4); margin-top: 12rpx; text-align: center; }
.app-item.on .app-name { color: var(--text-2); }
.app-check { position: absolute; top: -8rpx; right: 10rpx; width: 32rpx; height: 32rpx; border-radius: 50%; background: var(--primary); color: var(--on-accent); display: flex; align-items: center; justify-content: center; font-size: 20rpx; line-height: 1; }

.footer {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 100;
  display: flex; align-items: center; gap: 24rpx;
  padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
  background: var(--bg-card); border-top: 2rpx solid var(--line);
}
.count { font-size: 24rpx; color: var(--text-5); flex-shrink: 0; }
.save-btn {
  flex: 1; height: var(--input-h); border-radius: 20rpx;
  display: flex; align-items: center; justify-content: center;
  background: var(--primary); color: var(--on-accent); font-size: 28rpx; font-weight: 600;
}
</style>
