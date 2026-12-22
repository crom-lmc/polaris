<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="选择人员" :show-back="true" />
    <view class="search-bar">
      <input
        class="search-input"
        v-model="keyword"
        placeholder="搜索姓名 / 工号"
        confirm-type="search"
        @confirm="reload"
      />
      <text class="search-btn" @tap="reload">搜索</text>
    </view>
    <scroll-view
      scroll-y class="list" @scrolltolower="loadMore"
      refresher-enabled :refresher-triggered="refreshing" @refresherrefresh="onRefresh"
    >
      <view v-if="loading && !list.length" class="state">正在查询…</view>
      <view v-else-if="!loading && !list.length" class="state">没有找到匹配的人员</view>
      <view v-else>
        <view v-for="u in list" :key="u.id" class="person" @tap="pick(u)">
          <view class="person-avatar">{{ (u.title || '?').slice(0, 1) }}</view>
          <view class="person-main">
            <text class="person-name">{{ u.title }}</text>
            <text class="person-sub">{{ [u.empNo, u.subtitle].filter(Boolean).join(' · ') || '员工' }}</text>
          </view>
          <text class="person-arrow">›</text>
        </view>
        <view v-if="loadingMore" class="state">加载中…</view>
        <view v-else-if="!hasMore" class="state end">没有更多了</view>
      </view>
    </scroll-view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onUnload } from '@dcloudio/uni-app'
import { fetchContacts } from '@/services/business-api'
import type { InfoRow } from '@/services/demo-features'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

const keyword = ref('')
const list = ref<InfoRow[]>([])
const page = ref(1)
const size = 20
const total = ref(0)
const loading = ref(false)
const loadingMore = ref(false)
const refreshing = ref(false)
const hasMore = ref(false)
/** 回传事件名：调用方 onLoad 时 uni.$on 监听，选完 emit */
let emitEvent = 'personPicked'

onLoad((options) => {
  emitEvent = (options?.event as string) || 'personPicked'
  reload()
})

onUnload(() => { /* 调用方自行 uni.$off */ })

async function reload() {
  page.value = 1
  loading.value = true
  try {
    await fetchPage()
  } finally {
    loading.value = false
  }
}

async function onRefresh() {
  refreshing.value = true
  try {
    await reload()
  } finally {
    refreshing.value = false
  }
}

async function loadMore() {
  if (!hasMore.value || loading.value || loadingMore.value) return
  page.value += 1
  loadingMore.value = true
  try {
    await fetchPage()
  } catch {
    page.value -= 1
  } finally {
    loadingMore.value = false
  }
}

async function fetchPage() {
  const data = await fetchContacts({ page: page.value, size, keyword: keyword.value.trim(), type: '' })
  const rows = data.list || []
  list.value = page.value === 1 ? rows : list.value.concat(rows)
  total.value = data.total
  hasMore.value = list.value.length < data.total
}

function pick(u: InfoRow) {
  uni.$emit(emitEvent, { id: u.id, name: u.title, empNo: u.empNo || '' })
  uni.navigateBack()
}
</script>

<style scoped>
.page { display: flex; flex-direction: column; height: calc(100vh - var(--nav-total-height, 64px)); background: var(--bg-page); }
.search-bar { display: flex; align-items: center; gap: 16rpx; padding: 16rpx 24rpx; background: var(--bg-card); }
.search-input { flex: 1; height: 72rpx; background: var(--bg-soft); border-radius: 12rpx; padding: 0 24rpx; font-size: 28rpx; color: var(--text-1); }
.search-btn { font-size: 28rpx; color: var(--primary); padding: 0 8rpx; }
.list { flex: 1; padding: 16rpx 24rpx; }
.state { text-align: center; color: var(--text-5); font-size: 24rpx; padding: 40rpx 0; }
.state.end { padding: 24rpx 0; }
.person { display: flex; align-items: center; gap: 20rpx; background: var(--bg-card); border-radius: 24rpx; padding: 20rpx 24rpx; margin-bottom: 12rpx; }
.person-avatar { width: 72rpx; height: 72rpx; border-radius: 50%; background: var(--tint-brand); color: var(--primary); display: flex; align-items: center; justify-content: center; font-size: 28rpx; font-weight: 600; flex-shrink: 0; }
.person-main { flex: 1; display: flex; flex-direction: column; }
.person-name { font-size: 28rpx; color: var(--text-1); }
.person-sub { font-size: 24rpx; color: var(--text-5); margin-top: 6rpx; }
.person-arrow { font-size: 34rpx; color: var(--text-6); }
</style>
