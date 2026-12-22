<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="消息详情" />
    <scroll-view class="scroll" scroll-y>
      <view v-if="!item" class="wk-state">消息内容已失效</view>
      <template v-else>
        <view class="card">
          <view class="meta">
            <text class="tag" :class="tagClass">{{ item.categoryName || '消息' }}</text>
            <text class="time">{{ item.time }}</text>
          </view>
          <text class="title">{{ item.title }}</text>
          <text class="text">{{ item.summary }}</text>

          <!-- 关联审批单：设计稿的单据卡片 -->
          <view v-if="item.instanceId" class="link-card" @tap="goApproval">
            <view class="link-head">
              <text class="avatar">{{ avatarText }}</text>
              <view class="link-head-main">
                <text class="link-name">{{ linkName }}</text>
                <text class="link-sub">单号 {{ item.instanceId }}</text>
              </view>
            </view>
            <view class="link-row"><text>当前状态</text><text class="link-status">{{ item.status }}</text></view>
            <view class="link-go">查看审批单 <text>›</text></view>
          </view>
        </view>
        <view class="bottom-space" />
      </template>
    </scroll-view>

    <view v-if="item" class="foot">
      <view class="btn ghost" @tap="markRead">标记已读</view>
      <view v-if="item.instanceId" class="btn primary" @tap="goApproval">去审批</view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import { markMessageRead, type WorkItem } from '@/services/worklist'
import { emit, EV_MESSAGE_READ } from '@/shared/bus'
import { refreshMessageBadge } from '@/services/tab-badge'

const item = ref<WorkItem | null>(null)

onLoad((options) => {
  try {
    const raw = String(options?.d || '')
    item.value = raw ? JSON.parse(decodeURIComponent(raw)) as WorkItem : null
  } catch {
    item.value = null
  }
})

const tagClass = computed(() => 'tag-' + (item.value?.category || 'other'))

/** 单据卡片头：优先取标题里「XXX提交了」的发起人，否则用分类名 */
const linkName = computed(() => {
  const it = item.value
  if (!it) return '审批单'
  const m = it.title.match(/^(.{1,8})提交了/)
  const who = m ? m[1] : ''
  return who ? `${who} · ${it.categoryName || '审批'}` : (it.categoryName || '审批单')
})
const avatarText = computed(() => {
  const name = linkName.value
  return name.slice(0, 1) || '审'
})

function markRead() {
  if (!item.value) return
  markMessageRead(item.value.id)
  item.value.unread = false
  item.value.status = '已读'
  emit(EV_MESSAGE_READ, item.value.id)
  void refreshMessageBadge()
  uni.showToast({ title: '已标记为已读', icon: 'none' })
  setTimeout(() => uni.navigateBack(), 400)
}

function goApproval() {
  if (!item.value?.instanceId) return
  uni.navigateTo({ url: `/pages/approval-detail/index?id=${encodeURIComponent(item.value.instanceId)}` })
}
</script>

<style scoped>
.page { display: flex; flex-direction: column; height: calc(100vh - var(--nav-total-height, 64px)); background:var(--bg-page); }
.scroll { flex: 1; height: 0; }
.wk-state { padding: 80rpx 40rpx; text-align: center; color:var(--text-5); font-size: 28rpx; }
.card { margin: 24rpx; padding: 28rpx; background:var(--bg-card); border-radius:var(--radius-lg); box-shadow: var(--card-shadow); }
.meta { display: flex; align-items: center; justify-content: space-between; }
.tag { font-size: 22rpx; padding: 6rpx 18rpx; border-radius:8rpx; color:var(--fg-brand); background:var(--tint-brand); }
.tag-system { color:var(--fg-purple); background:var(--tint-purple); }
.tag-approval, .tag-leave, .tag-overtime, .tag-expense, .tag-pending { color:var(--fg-brand); background:var(--tint-brand); }
.tag-remind { color:var(--fg-warn); background:var(--tint-warn); }
.tag-done, .tag-result { color:var(--fg-success); background:var(--tint-success); }
.time { font-size: 22rpx; color:var(--text-5); }
.title { display: block; font-size: 34rpx; font-weight: 700; color:var(--text-1); margin-top: 26rpx; line-height: 1.4; }
.text { display: block; font-size: 28rpx; color:var(--text-3); line-height: 1.75; margin-top: 20rpx; }

.link-card { margin-top: 28rpx; padding: 24rpx; background:var(--bg-soft); border:2rpx solid var(--line-brand); border-radius:var(--radius-card); }
.link-head { display: flex; align-items: center; gap: 18rpx; padding-bottom: 18rpx; border-bottom: 1rpx solid var(--line); }
.avatar { width: 72rpx; height: 72rpx; border-radius: 50%; background:var(--primary); color:var(--on-accent); font-size: 28rpx; font-weight: 600; display: flex; align-items: center; justify-content: center; flex: 0 0 72rpx; }
.link-head-main { flex: 1; min-width: 0; }
.link-name { display: block; font-size: 28rpx; font-weight: 600; color:var(--text-1); }
.link-sub { display: block; font-size: 22rpx; color:var(--text-5); margin-top: 6rpx; }
.link-row { display: flex; align-items: center; justify-content: space-between; font-size: 26rpx; color:var(--text-3); padding: 18rpx 0; }
.link-status { color:var(--fg-warn); }
.link-go { display: flex; align-items: center; justify-content: space-between; font-size: 26rpx; color:var(--primary); padding-top: 18rpx; border-top: 1rpx solid var(--line); }

.bottom-space { height: 40rpx; }
.foot { display: flex; gap: 20rpx; padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom)); background:var(--bg-card); border-top: 1rpx solid var(--line); }
.btn { flex: 1; text-align: center; padding: 22rpx 0; border-radius: 20rpx; font-size: 28rpx; }
.btn.ghost { color:var(--text-2); background:var(--bg-page); }
.btn.primary { color:var(--on-accent); background:var(--primary); font-weight: 600; }
</style>
