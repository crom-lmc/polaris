<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="消息通知" />
    <view class="fn-body">
      <view class="fn-tabs">
        <text v-for="t in tabs" :key="t.value" :class="{ on: type === t.value }" @tap="setType(t.value)">{{ t.label }}</text>
      </view>
      <view class="fn-toolbar">
        <text class="fn-mark" @tap="markAll">全部标为已读</text>
      </view>

      <view v-if="loading" class="fn-state">加载中…</view>
      <view v-else-if="!rows.length" class="fn-state">暂无消息</view>
      <view v-else class="fn-list">
        <view v-for="n in rows" :key="n.id" class="fn-row" :class="{ unread: !n.readAt }" @tap="open(n)">
          <view class="fn-icon">{{ iconOf(n.type) }}</view>
          <view class="fn-main">
            <text class="fn-title">{{ n.title }}</text>
            <text class="fn-summary">{{ n.summary }}</text>
            <text class="fn-time">{{ forumTime(n.createdAt) }}</text>
          </view>
          <view v-if="!n.readAt" class="fn-dot" />
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onBackPress, onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import {
  fetchForumNotifications, markForumNotificationRead, markAllForumNotificationsRead,
  forumTime, type ForumNotificationVO, type ForumNotificationType,
} from '@/services/forum-api'

const loading = ref(false)
const rows = ref<ForumNotificationVO[]>([])
const type = ref('')
const tabs = [
  { value: '', label: '全部' },
  { value: 'THREAD_COMMENT', label: '评论' },
  { value: 'COMMENT_REPLY', label: '回复' },
  { value: 'THREAD_LIKE', label: '点赞' },
  { value: 'BADGE_AWARDED', label: '徽章' },
]

function iconOf(t: ForumNotificationType): string {
  return ({ THREAD_COMMENT: '💬', COMMENT_REPLY: '↩', THREAD_LIKE: '👍', BADGE_AWARDED: '🏅', REPORT_RESULT: '📢' } as Record<string, string>)[t] || '📩'
}

async function load() {
  loading.value = true
  try {
    rows.value = await fetchForumNotifications(type.value ? { type: type.value as ForumNotificationType } : {})
  } catch { rows.value = [] } finally { loading.value = false }
}
function setType(next: string) {
  if (type.value === next) return
  type.value = next
  void load()
}
async function open(n: ForumNotificationVO) {
  if (!n.readAt) {
    try { await markForumNotificationRead(n.id); n.readAt = new Date().toISOString() } catch { /* 忽略 */ }
  }
  if (n.threadId) {
    uni.navigateTo({ url: `/pages/forum-detail/index?id=${encodeURIComponent(n.threadId)}` })
  }
}
async function markAll() {
  try {
    await markAllForumNotificationsRead()
    rows.value.forEach((n) => { n.readAt = n.readAt || new Date().toISOString() })
    uni.showToast({ title: '已全部标为已读', icon: 'success' })
  } catch { /* 忽略 */ }
}

onLoad(() => { void load() })
onPullDownRefresh(async () => {
  try { await load() } finally { uni.stopPullDownRefresh() }
})

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { min-height:100vh; background:var(--bg-page); }
.fn-body { padding:16rpx 24rpx 0; }
.fn-tabs { display:flex; gap:16rpx; background:var(--bg-card); padding:16rpx 28rpx; border-bottom:2rpx solid var(--line); border-radius:0; box-shadow:var(--card-shadow); }
.fn-tabs text { flex:1; display:flex; align-items:center; justify-content:center; text-align:center; font-size:28rpx; color:var(--text-4); padding:10rpx 0; border-radius:16rpx; }
.fn-tabs text.on { color:var(--primary); background:var(--tint-brand); font-weight:600; }
.fn-toolbar { display:flex; justify-content:flex-end; padding:20rpx 4rpx; }
.fn-mark { font-size:24rpx; color:var(--primary); }
.fn-state { display:flex; align-items:center; justify-content:center; min-height:calc(100vh - 560rpx); color:var(--text-3); font-size:26rpx; }
.fn-list { background:var(--bg-card); border:1rpx solid var(--line); border-radius:var(--radius-card); box-shadow:var(--card-shadow); overflow:hidden; }
.fn-row { display:flex; align-items:flex-start; gap:18rpx; padding:26rpx 24rpx; border-bottom:1rpx solid var(--line); }
.fn-row:last-child { border-bottom:none; }
.fn-row.unread { background:var(--tint-brand); }
.fn-icon { width:64rpx; height:64rpx; line-height:64rpx; text-align:center; border-radius:50%; background:var(--bg-soft); font-size:34rpx; flex:0 0 auto; }
.fn-main { flex:1; display:flex; flex-direction:column; gap:8rpx; }
.fn-title { font-size:28rpx; color:var(--text-1); font-weight:600; }
.fn-summary { font-size:24rpx; color:var(--text-2); line-height:1.5; }
.fn-time { font-size:22rpx; color:var(--text-5); }
.fn-dot { width:14rpx; height:14rpx; border-radius:50%; background:var(--danger); margin-top:14rpx; flex:0 0 auto; }
</style>
