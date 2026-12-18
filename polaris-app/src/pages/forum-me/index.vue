<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="我的社区" />
    <view class="fme-body">
      <!-- 资料卡 -->
      <view class="fme-profile" @tap="goProfileEdit">
        <AppAvatar class="fme-avatar" :avatar-url="avatarUrl" :seed="member?.accountId || displayName || 'me'" :size="100" />
        <view class="fme-profile-meta">
          <text class="fme-name">{{ displayName || '社区成员' }}</text>
          <text v-if="member?.levelName" class="fme-level">{{ member.levelName }}</text>
          <text class="fme-bio">{{ member?.bio || '点击编辑个人资料' }}</text>
        </view>
        <text class="fme-edit">编辑 ›</text>
      </view>

      <!-- 经验 / 点赞 / 获赞 / 签到，点击看明细 -->
      <view class="fme-stats">
        <view class="fme-stat" @tap="goMore('experience')">
          <text class="fme-stat-num">{{ levelRoute?.totalExperience ?? member?.experience ?? 0 }}</text>
          <text class="fme-stat-label">经验</text>
        </view>
        <view class="fme-stat" @tap="goMore('likedByMe')">
          <text class="fme-stat-num">{{ likedCount }}</text>
          <text class="fme-stat-label">点赞</text>
        </view>
        <view class="fme-stat" @tap="goMore('likedMe')">
          <text class="fme-stat-num">{{ member?.likesReceived || 0 }}</text>
          <text class="fme-stat-label">获赞</text>
        </view>
        <view class="fme-stat" @tap="goMore('checkins')">
          <text class="fme-stat-num">{{ checkinDays }}</text>
          <text class="fme-stat-label">签到天</text>
        </view>
      </view>

      <view class="fme-checkin">
        <text class="fme-level-text">{{ levelRoute?.currentLevelName || '社区成员' }} · 累计经验 {{ levelRoute?.totalExperience || member?.experience || 0 }}</text>
        <text class="fme-btn" :class="{ done: checkedIn }" @tap="doCheckin">
          {{ checkedIn ? '今日已签到' : '每日签到 +积分' }}
        </text>
      </view>

      <!-- 更多服务：列表平铺，图标 + 名称 + 箭头，与「我的」页一致 -->
      <view class="fme-more-card">
        <view v-for="row in moreRows" :key="row.key" class="fme-more-row" @tap="goMore(row.key)">
          <view class="fme-more-left">
            <view class="fme-more-icon" :style="{ background: row.color }">
              <image class="fme-more-icon-img" :src="iconUri(row.icon)" mode="aspectFit" />
            </view>
            <text class="fme-more-label">{{ row.label }}</text>
          </view>
          <text class="fme-more-arrow">›</text>
        </view>
      </view>

      <!-- 功能宫格 -->
      <view class="fme-grid">
        <view v-for="item in grids" :key="item.key" class="fme-grid-item" @tap="goMore(item.key)">
          <text class="fme-grid-icon">{{ item.icon }}</text>
          <text class="fme-grid-label">{{ item.label }}</text>
        </view>
      </view>

      <!-- 资料编辑弹层 -->
      <view v-if="editOpen" class="fme-mask" @tap.self="editOpen = false">
        <view class="fme-dialog">
          <view class="fme-dialog-head">编辑资料</view>
          <view class="fme-dialog-body">
            <view class="fme-field-label">昵称</view>
            <input v-model="editForm.nickname" class="fme-field-input" maxlength="30" placeholder="你的昵称" />
            <view class="fme-field-label">个人简介</view>
            <textarea v-model="editForm.bio" class="fme-field-textarea" maxlength="200" placeholder="介绍一下自己" />
            <view class="fme-field-label">所在地</view>
            <input v-model="editForm.location" class="fme-field-input" maxlength="30" placeholder="城市" />
            <view class="fme-field-label">个人主页</view>
            <input v-model="editForm.website" class="fme-field-input" placeholder="https://" />
            <text class="fme-btn primary block" @tap="saveProfile">{{ savingProfile ? '保存中…' : '保存' }}</text>
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onShow } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import AppAvatar from '@/components/AppAvatar.vue'
import { iconUri } from '@/services/icons'
import { fetchCurrentAccount } from '@/services/business-api'
import {
  fetchForumMe, fetchForumPointsSummary, forumCheckin, fetchForumLevelRoute,
  updateForumProfile, fetchForumProfile, forumAssetUrl,
  type MemberVO, type LevelRouteVO,
} from '@/services/forum-api'

type MoreKey = 'points' | 'ranking' | 'levels' | 'rewards' | 'threads' | 'favorites' | 'drafts' | 'badges'
  | 'experience' | 'likedByMe' | 'likedMe' | 'checkins'
const member = ref<MemberVO | null>(null)
const levelRoute = ref<LevelRouteVO | null>(null)
const checkedIn = ref(false)
const checkinDays = ref(0)
const likedCount = ref(0)

const displayName = computed(() => member.value?.nickname || member.value?.displayName || member.value?.name || '')
const accountAvatar = ref('')
const avatarUrl = computed(() => accountAvatar.value || forumAssetUrl(member.value?.avatarUrl))
const moreRows = [
  { key: 'points' as const, label: '积分明细', icon: 'forum-points', color: '#2f54eb' },
  { key: 'ranking' as const, label: '积分排行', icon: 'forum-ranking', color: '#fa8c16' },
  { key: 'levels' as const, label: '等级', icon: 'forum-levels', color: '#722ed1' },
  { key: 'rewards' as const, label: '抽奖兑换', icon: 'forum-rewards', color: '#13a8a8' },
]
const grids = [
  { key: 'threads' as const, icon: '📝', label: '我的帖子' },
  { key: 'favorites' as const, icon: '⭐', label: '我的收藏' },
  { key: 'drafts' as const, icon: '📄', label: '草稿箱' },
  { key: 'badges' as const, icon: '🏅', label: '我的徽章' },
]

async function loadProfile() {
  try {
    const me = await fetchForumMe()
    member.value = me.member
  } catch { /* 未登录等由业务接口报错 */ }
  try {
    const account = await fetchCurrentAccount()
    accountAvatar.value = account.avatarUrl || ''
  } catch { /* 账号头像拿不到时回退论坛头像 */ }
  try {
    const [summary, route] = await Promise.all([fetchForumPointsSummary(), fetchForumLevelRoute()])
    checkedIn.value = !!summary.checkedIn
    checkinDays.value = Number(summary.checkinDays || 0)
    likedCount.value = Number(summary.member?.likedCount || 0)
    if (member.value) member.value.points = summary.member?.points ?? member.value.points
    levelRoute.value = route
  } catch { /* 忽略 */ }
}

function goMore(key: MoreKey) {
  uni.navigateTo({ url: `/pages/forum-more/index?type=${key}` })
}

async function doCheckin() {
  if (checkedIn.value) return
  try {
    const res = await forumCheckin()
    checkedIn.value = true
    checkinDays.value = Number(res.checkinDays || checkinDays.value + 1)
    if (member.value) member.value.points = res.member?.points ?? member.value.points
    uni.showToast({ title: '签到成功', icon: 'success' })
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '签到失败', icon: 'none' })
  }
}

const editOpen = ref(false)
const savingProfile = ref(false)
const editForm = ref({ nickname: '', bio: '', location: '', website: '' })

async function goProfileEdit() {
  try {
    const p = await fetchForumProfile()
    editForm.value = {
      nickname: p.nickname || p.displayName || p.name || '',
      bio: p.bio || '', location: p.location || '', website: p.website || '',
    }
    editOpen.value = true
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '资料加载失败', icon: 'none' })
  }
}

async function saveProfile() {
  if (savingProfile.value) return
  savingProfile.value = true
  try {
    const updated = await updateForumProfile({ ...editForm.value })
    member.value = { ...(member.value || {} as MemberVO), ...updated }
    editOpen.value = false
    uni.showToast({ title: '已保存', icon: 'success' })
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '保存失败', icon: 'none' })
  } finally {
    savingProfile.value = false
  }
}

onShow(() => { void loadProfile() })

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { min-height:100vh; background:var(--bg-page); }
.fme-body { padding:16rpx 24rpx 60rpx; }
.fme-profile { display:flex; align-items:center; gap:20rpx; background:var(--bg-card); border:1rpx solid var(--line); border-radius:20rpx; padding:28rpx; box-shadow:var(--card-shadow); }
.fme-avatar { width:100rpx; height:100rpx; border-radius:50%; background:linear-gradient(135deg,var(--primary),#7a8cff); color:#fff; font-size:42rpx; display:flex; align-items:center; justify-content:center; overflow:hidden; flex:0 0 auto; box-shadow:0 6rpx 16rpx rgba(47,84,235,.25); }
.fme-avatar image { width:100%; height:100%; }
.fme-profile-meta { flex:1; display:flex; flex-direction:column; gap:6rpx; }
.fme-name { font-size:32rpx; font-weight:700; color:var(--text-1); }
.fme-level { font-size:21rpx; color:var(--warning); font-weight:600; }
.fme-bio { font-size:22rpx; color:var(--text-3); }
.fme-edit { font-size:22rpx; color:var(--text-5); }
.fme-stats { display:flex; background:var(--bg-card); border:1rpx solid var(--line); border-radius:20rpx; margin-top:20rpx; padding:28rpx 0; box-shadow:var(--card-shadow); }
.fme-stat { flex:1; display:flex; flex-direction:column; align-items:center; position:relative; }
.fme-stat:not(:last-child)::after { content:''; position:absolute; right:0; top:10%; height:80%; width:1rpx; background:var(--line); }
.fme-stat-num { font-size:38rpx; font-weight:700; color:var(--text-1); }
.fme-stat-label { font-size:21rpx; color:var(--text-5); margin-top:8rpx; }
.fme-checkin { display:flex; align-items:center; justify-content:space-between; background:linear-gradient(100deg,var(--tint-brand),var(--bg-card)); border:1rpx solid var(--line-brand); border-radius:20rpx; margin-top:20rpx; padding:24rpx 28rpx; }
.fme-level-text { font-size:24rpx; color:var(--text-1); font-weight:500; }
.fme-btn { display:inline-block; text-align:center; font-size:23rpx; line-height:48rpx; padding:0 26rpx; height:48rpx; border-radius:24rpx; background:var(--primary); color:#fff; font-weight:600; }
.fme-btn.done { background:var(--bg-fill); color:var(--text-5); }
.fme-more-card { background:var(--bg-card); border:1rpx solid var(--line); border-radius:20rpx; margin-top:20rpx; overflow:hidden; box-shadow:var(--card-shadow); }
.fme-more-row { display:flex; align-items:center; justify-content:space-between; padding:22rpx 28rpx; border-bottom:2rpx solid var(--line); }
.fme-more-row:last-child { border-bottom:none; }
.fme-more-left { display:flex; align-items:center; }
.fme-more-icon { width:56rpx; height:56rpx; border-radius:14rpx; display:flex; align-items:center; justify-content:center; flex:0 0 auto; }
.fme-more-icon-img { width:36rpx; height:36rpx; }
.fme-more-label { font-size:28rpx; color:var(--text-2); margin-left:20rpx; }
.fme-more-arrow { font-size:36rpx; color:var(--text-6); }
.fme-grid { display:flex; flex-wrap:wrap; background:var(--bg-card); border:1rpx solid var(--line); border-radius:20rpx; margin-top:20rpx; padding:18rpx 0; box-shadow:var(--card-shadow); }
.fme-grid-item { width:25%; display:flex; flex-direction:column; align-items:center; gap:12rpx; padding:18rpx 0; position:relative; }
.fme-grid-icon { font-size:46rpx; }
.fme-grid-label { font-size:22rpx; color:var(--text-2); }
.fme-grid-badge { position:absolute; top:10rpx; right:36rpx; font-size:18rpx; color:#fff; background:var(--danger); border-radius:12rpx; padding:2rpx 8rpx; }
.fme-mask { position:fixed; inset:0; background:rgba(0,0,0,.5); z-index:200; display:flex; align-items:center; justify-content:center; }
.fme-dialog { width:620rpx; background:var(--bg-card); border-radius:24rpx; overflow:hidden; }
.fme-dialog-head { font-size:30rpx; font-weight:600; padding:28rpx; text-align:center; border-bottom:1rpx solid var(--line); }
.fme-dialog-body { padding:24rpx; }
.fme-field-label { font-size:23rpx; color:var(--text-3); margin:16rpx 0 8rpx; }
.fme-field-input { width:100%; box-sizing:border-box; height:76rpx; padding:0 20rpx; background:var(--bg-soft); border:1rpx solid var(--line); border-radius:12rpx; font-size:25rpx; color:var(--text-1); }
.fme-field-textarea { width:100%; box-sizing:border-box; height:140rpx; padding:18rpx 20rpx; background:var(--bg-soft); border:1rpx solid var(--line); border-radius:12rpx; font-size:25rpx; color:var(--text-1); }
.fme-btn.primary.block { display:block; text-align:center; margin-top:24rpx; }
</style>
