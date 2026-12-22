<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="个人主页" />
    <view class="fmb-body">
      <view v-if="loading" class="fmb-state">加载中…</view>
      <template v-else-if="member">
        <view class="fmb-profile">
          <AppAvatar class="fmb-avatar" :avatar-url="avatarUrl" :seed="member?.accountId || displayName || ''" :size="104" />
          <view class="fmb-info">
            <text class="fmb-name">{{ displayName }}</text>
            <text v-if="member.levelName" class="fmb-level">{{ member.levelName }}</text>
            <text class="fmb-meta">{{ member.threadsCount || 0 }} 帖子 · {{ member.followersCount || 0 }} 粉丝 · {{ member.followingCount || 0 }} 关注</text>
          </view>
          <text v-if="!isSelf" class="fmb-follow" :class="{ on: member.following }" @tap="toggleFollow">
            {{ member.following ? '已关注' : '+ 关注' }}
          </text>
        </view>
        <view v-if="member.bio" class="fmb-bio">{{ member.bio }}</view>
        <view class="fmb-extra">
          <text v-if="member.location">📍 {{ member.location }}</text>
          <text v-if="member.points !== undefined">⭐ {{ member.points }} 积分</text>
        </view>

        <view class="fmb-head">TA 的帖子</view>
        <view v-if="!threads.length" class="fmb-state">暂无帖子</view>
        <view v-else class="fmb-list">
          <view v-for="t in threads" :key="t.id" class="fmb-row" @tap="openThread(t.id)">
            <text class="fmb-row-title">{{ t.title }}</text>
            <text class="fmb-row-sub">{{ forumTime(t.createdAt) }} · {{ t.replies || 0 }} 回复</text>
          </view>
        </view>
      </template>
      <view v-else class="fmb-state">加载失败</view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import AppAvatar from '@/components/AppAvatar.vue'
import {
  fetchForumMember, fetchForumMemberThreads, followForumMember, unfollowForumMember,
  forumAssetUrl, forumTime, type MemberVO, type ThreadVO,
} from '@/services/forum-api'
import { getTokenClaims } from '@/auth/auth'

const loading = ref(true)
const member = ref<MemberVO | null>(null)
const threads = ref<ThreadVO[]>([])
const accountId = ref('')
const isSelf = ref(false)

const displayName = computed(() => member.value?.nickname || member.value?.displayName || member.value?.name || '')
const avatarUrl = computed(() => forumAssetUrl(member.value?.avatarUrl))

async function load() {
  loading.value = true
  try {
    member.value = await fetchForumMember(accountId.value)
    const selfId = String(getTokenClaims()?.sub || '')
    isSelf.value = !!selfId && String(member.value.accountId) === selfId
  } catch { member.value = null } finally { loading.value = false }
  try { threads.value = await fetchForumMemberThreads(accountId.value) } catch { threads.value = [] }
}

async function toggleFollow() {
  if (!member.value) return
  try {
    const r = member.value.following
      ? await unfollowForumMember(String(member.value.accountId))
      : await followForumMember(String(member.value.accountId))
    member.value.following = r.following
    uni.showToast({ title: r.following ? '已关注' : '已取消', icon: 'none' })
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '操作失败', icon: 'none' })
  }
}

function openThread(id: string) {
  uni.navigateTo({ url: `/pages/forum-detail/index?id=${encodeURIComponent(id)}` })
}

onLoad((options) => {
  accountId.value = String(options?.accountId || '')
  if (!accountId.value) { loading.value = false; return }
  void load()
})

onPullDownRefresh(async () => {
  try { await load() } finally { uni.stopPullDownRefresh() }
})

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { min-height:100vh; background:var(--bg-page); }
.fmb-body { padding:16rpx 24rpx 60rpx; }
.fmb-state { text-align:center; padding:80rpx 0; color:var(--text-3); font-size:26rpx; }
.fmb-profile { display:flex; align-items:center; gap:20rpx; background:var(--bg-card); border:1rpx solid var(--line); border-radius:var(--radius-card); padding:28rpx; box-shadow:var(--card-shadow); }
.fmb-avatar { border-radius:50%; overflow:hidden; box-shadow:0 6rpx 16rpx rgba(47,84,235,.25); }
.fmb-info { flex:1; display:flex; flex-direction:column; gap:8rpx; }
.fmb-name { font-size:34rpx; font-weight:700; color:var(--text-1); }
.fmb-level { font-size:22rpx; color:var(--warning); font-weight:600; }
.fmb-meta { font-size:22rpx; color:var(--text-5); }
.fmb-follow { display:inline-block; text-align:center; font-size:24rpx; line-height:56rpx; height:56rpx; padding:0 30rpx; border-radius:28rpx; background:var(--primary); color:var(--on-accent); font-weight:600; box-shadow:0 4rpx 12rpx rgba(47,84,235,.25); }
.fmb-follow.on { background:var(--bg-fill); color:var(--text-3); box-shadow:none; }
.fmb-bio { font-size:26rpx; color:var(--text-2); line-height:1.65; padding:24rpx 28rpx; background:var(--bg-card); border:1rpx solid var(--line); border-radius:20rpx; margin-top:20rpx; box-shadow:var(--card-shadow); }
.fmb-extra { display:flex; gap:24rpx; font-size:22rpx; color:var(--text-5); padding:18rpx 12rpx; }
.fmb-head { font-size:28rpx; font-weight:700; color:var(--text-1); margin:28rpx 0 14rpx; padding-left:16rpx; position:relative; }
.fmb-head::before { content:''; position:absolute; left:0; top:6rpx; bottom:6rpx; width:6rpx; border-radius:3rpx; background:var(--primary); }
.fmb-list { background:var(--bg-card); border:1rpx solid var(--line); border-radius:20rpx; box-shadow:var(--card-shadow); overflow:hidden; }
.fmb-row { display:flex; flex-direction:column; gap:10rpx; padding:24rpx; border-bottom:1rpx solid var(--line); }
.fmb-row:last-child { border-bottom:none; }
.fmb-row-title { font-size:26rpx; color:var(--text-1); font-weight:500; }
.fmb-row-sub { font-size:22rpx; color:var(--text-5); }
</style>
