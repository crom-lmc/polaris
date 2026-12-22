<template>
  <view class="page" :class="themeClass">
    <AppNavbar :title="titleOf(type)" />
    <view class="fmr-body">
      <view v-if="loading" class="fmr-state">加载中…</view>

      <!-- 我的帖子 / 我的收藏 -->
      <template v-else-if="type === 'threads' || type === 'favorites'">
        <view v-if="!(type === 'threads' ? myThreads : myFavorites).length" class="fmr-state">
          {{ type === 'threads' ? '还没有发过帖子' : '还没有收藏帖子' }}
        </view>
        <view v-else class="fmr-list">
          <view
            v-for="t in (type === 'threads' ? myThreads : myFavorites)"
            :key="t.id"
            class="fmr-row"
            @tap="openThread(t.id)"
          >
            <view class="fmr-row-main">
              <text class="fmr-row-title">{{ t.title }}</text>
              <text class="fmr-row-sub">
                {{ type === 'threads' ? forumTime(t.createdAt) : (t.author?.name || '') }} · {{ t.replies || 0 }} 回复
              </text>
            </view>
            <text class="fmr-delta">›</text>
          </view>
        </view>
      </template>

      <!-- 草稿箱 -->
      <template v-else-if="type === 'drafts'">
        <view v-if="!myDrafts.length" class="fmr-state">草稿箱是空的</view>
        <view v-else class="fmr-list">
          <view v-for="d in myDrafts" :key="d.id" class="fmr-row" @tap="openDraft(d.id)">
            <view class="fmr-row-main">
              <text class="fmr-row-title">{{ d.title || '（无标题草稿）' }}</text>
              <text class="fmr-row-sub">{{ forumTime(d.updatedAt) }} · {{ forumPlainText(d.content).slice(0, 30) }}</text>
            </view>
            <text class="fmr-row-action" @tap.stop="publishDraft(d)">发布</text>
          </view>
        </view>
      </template>

      <!-- 我的徽章 -->
      <template v-else-if="type === 'badges'">
        <view v-if="!myBadges.length" class="fmr-state">还没有获得徽章</view>
        <view v-else class="fmr-list">
          <view v-for="b in myBadges" :key="b.id" class="fmr-row">
            <view class="fmr-row-main">
              <text class="fmr-row-title">{{ b.name }}</text>
              <text class="fmr-row-sub">{{ b.awarded ? `已获得 · ${forumTime(b.awardedAt)}` : `进度 ${b.currentValue || 0}/${b.threshold}` }}</text>
            </view>
          </view>
        </view>
      </template>

      <!-- 积分明细 -->
      <template v-else-if="type === 'points'">
        <view v-if="!logs.length" class="fmr-state">暂无积分明细</view>
        <view v-else class="fmr-list">
          <view v-for="l in logs" :key="l.id" class="fmr-row">
            <view class="fmr-row-main">
              <text class="fmr-row-title">{{ l.remark || l.bizType }}</text>
              <text class="fmr-row-sub">{{ forumTime(l.createdAt) }} · 余额 {{ l.balance }}</text>
            </view>
            <text class="fmr-delta" :class="{ plus: l.changePoints > 0 }">{{ l.changePoints > 0 ? '+' : '' }}{{ l.changePoints }}</text>
          </view>
        </view>
      </template>

      <!-- 积分排行 -->
      <template v-else-if="type === 'ranking'">
        <view v-if="!ranking.length" class="fmr-state">暂无排行数据</view>
        <view v-else class="fmr-list">
          <view v-for="(m, i) in ranking" :key="m.accountId" class="fmr-row" @tap="openMember(m.accountId)">
            <text class="fmr-rank" :class="{ top: i < 3 }">{{ i + 1 }}</text>
            <view class="fmr-row-main">
              <text class="fmr-row-title">{{ m.nickname || m.displayName || m.name || m.username }}</text>
              <text class="fmr-row-sub">{{ m.levelName || '社区成员' }}</text>
            </view>
            <text class="fmr-delta plus">{{ m.points }}</text>
          </view>
        </view>
      </template>

      <!-- 等级 -->
      <template v-else-if="type === 'levels'">
        <view v-if="route" class="fmr-level-card">
          <text class="fmr-level-name">{{ route.currentLevelName }} · Lv.{{ route.currentLevel }}</text>
          <text class="fmr-level-sub">累计经验 {{ route.totalExperience }}<template v-if="route.nextLevel"> · 距{{ route.nextLevelName }}还差 {{ route.experienceToNext }}</template></text>
          <view class="fmr-progress"><view class="fmr-progress-in" :style="{ width: route.progress + '%' }" /></view>
        </view>
        <view v-if="route?.levels?.length" class="fmr-list">
          <view v-for="lv in route.levels" :key="lv.levelNo" class="fmr-row">
            <text class="fmr-rank">Lv{{ lv.levelNo }}</text>
            <view class="fmr-row-main">
              <text class="fmr-row-title">{{ lv.name }}</text>
              <text class="fmr-row-sub">{{ lv.description || lv.privileges }}</text>
            </view>
            <text class="fmr-row-sub">{{ lv.minExperience }} 经验</text>
          </view>
        </view>
      </template>

      <!-- 抽奖兑换 -->
      <template v-else-if="type === 'rewards'">
        <view v-if="!featureEnabled" class="fmr-state">抽奖与兑换功能暂未开放</view>
        <template v-else>
          <view class="fmr-reward-card">
            <text class="fmr-reward-title">积分抽奖</text>
            <text class="fmr-reward-sub">每次消耗 {{ config?.lotteryCost || 0 }} 积分，今日剩余 {{ remaining }} 次</text>
            <text class="fmr-btn primary" @tap="openLottery">立即抽奖</text>
          </view>
          <view class="fmr-head">积分兑换</view>
          <view v-if="!config?.gifts?.length" class="fmr-state">暂无可兑换礼品</view>
          <view v-else class="fmr-list">
            <view v-for="g in config.gifts" :key="g.id" class="fmr-row">
              <view class="fmr-row-main">
                <text class="fmr-row-title">{{ g.name }}</text>
                <text class="fmr-row-sub">{{ g.points }} 积分 · 库存 {{ g.stock }}<template v-if="g.minLevel && g.minLevel > 1"> · Lv.{{ g.minLevel }} 可兑换</template></text>
              </view>
              <text
                class="fmr-btn"
                :class="{ 'is-locked': (!!g.minLevel && myLevel < g.minLevel) || myPoints < g.points }"
                @tap="doExchange(g)"
              >{{ g.minLevel && myLevel < g.minLevel ? `Lv.${g.minLevel} 解锁` : (myPoints < g.points ? '积分不足' : '兑换') }}</text>
            </view>
          </view>
          <view class="fmr-head">我的兑换</view>
          <view v-if="!exchanges.length" class="fmr-state">暂无兑换记录</view>
          <view v-else class="fmr-list">
            <view v-for="e in exchanges" :key="e.id" class="fmr-row">
              <view class="fmr-row-main">
                <text class="fmr-row-title">{{ e.giftName }}</text>
                <text class="fmr-row-sub">{{ forumFullTime(e.createdAt) || forumFullTime(e.issuedAt) }} · {{ statusText(e.status) }}</text>
              </view>
              <text class="fmr-row-sub">-{{ e.points }}</text>
            </view>
          </view>
        </template>
      </template>

      <!-- 经验 / 点赞 / 获赞 / 签到 明细 -->
      <template v-else-if="type === 'experience' || type === 'likedByMe' || type === 'likedMe' || type === 'checkins'">
        <view v-if="!activityItems.length" class="fmr-state">暂无记录</view>
        <view v-else class="fmr-list">
          <view
            v-for="(a, i) in activityItems"
            :key="`${a.kind}-${a.targetId || a.time || i}`"
            class="fmr-row"
            :class="{ 'is-clickable': a.kind === 'likedByMe' || a.kind === 'likedMe' }"
            @tap="openActivity(a)"
          >
            <view class="fmr-row-main">
              <text class="fmr-row-title">{{ a.title }}</text>
              <text class="fmr-row-sub">{{ a.sub || '' }}{{ a.sub && a.time ? ' · ' : '' }}{{ a.time || '' }}</text>
            </view>
            <text v-if="a.value" class="fmr-delta" :class="{ plus: a.value.startsWith('+') }">{{ a.value }}</text>
            <text v-else class="fmr-more-arrow">›</text>
          </view>
        </view>
      </template>
    </view>

    <LotteryModal
      :visible="lotteryOpen"
      :mode="config?.mode || 'SQUARE'"
      :prizes="config?.prizes || []"
      :cost="config?.lotteryCost || 0"
      :remaining="remaining"
      @close="lotteryOpen = false"
      @drawn="onLotteryDrawn"
    />
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import LotteryModal from '@/components/LotteryModal.vue'
import {
  fetchForumMe, fetchForumMemberThreads, fetchForumFavorites, fetchForumDrafts, fetchForumBadges,
  publishForumDraft, fetchForumPointsSummary, fetchForumPointsRanking, fetchForumLevelRoute,
  fetchForumFeatureFlags, fetchForumRewardConfig, forumExchangeGift,
  fetchForumMyExchanges, forumTime, forumFullTime, forumPlainText,
  fetchExperienceLogs, fetchLikedByMe, fetchLikedMe, fetchCheckinLogs,
  type PointLogVO, type MemberVO, type LevelRouteVO, type ForumRewardConfig,
  type PrizeVO, type GiftVO, type ForumExchangeRecord, type ActivityItemVO,
  type ThreadVO, type ForumDraftVO, type ForumBadgeVO,
} from '@/services/forum-api'
import { emit, EV_FORUM_CHANGED } from '@/shared/bus'

const type = ref('points')
const loading = ref(true)
const logs = ref<PointLogVO[]>([])
const ranking = ref<MemberVO[]>([])
const route = ref<LevelRouteVO | null>(null)
const featureEnabled = ref(false)
const config = ref<ForumRewardConfig | null>(null)
const myLevel = ref(0)
const myPoints = ref(0)
const remaining = ref(0)
const exchanging = ref(false)
const exchanges = ref<ForumExchangeRecord[]>([])
const lotteryOpen = ref(false)
const myThreads = ref<ThreadVO[]>([])
const myFavorites = ref<ThreadVO[]>([])
const myDrafts = ref<ForumDraftVO[]>([])
const myBadges = ref<ForumBadgeVO[]>([])
const activityItems = ref<ActivityItemVO[]>([])

const titleOf = (t: string) => ({
  threads: '我的帖子', favorites: '我的收藏', drafts: '草稿箱', badges: '我的徽章',
  points: '积分明细', ranking: '积分排行', levels: '我的等级', rewards: '抽奖兑换',
  experience: '经验明细', likedByMe: '我的点赞', likedMe: '谁给我点赞', checkins: '签到记录',
}[t] || '社区')
const statusText = (s: string) => ({ PENDING_ISSUE: '待发放', SHIPPING: '发放中', ISSUED: '已发放' }[s] || s)

async function load() {
  loading.value = true
  try {
    if (type.value === 'threads') {
      const me = await fetchForumMe()
      myThreads.value = me.member?.accountId
        ? await fetchForumMemberThreads(String(me.member.accountId))
        : []
    } else if (type.value === 'favorites') {
      myFavorites.value = await fetchForumFavorites()
    } else if (type.value === 'drafts') {
      myDrafts.value = await fetchForumDrafts()
    } else if (type.value === 'badges') {
      myBadges.value = await fetchForumBadges()
    } else if (type.value === 'points') {
      const s = await fetchForumPointsSummary()
      logs.value = s.logs || []
    } else if (type.value === 'ranking') {
      ranking.value = await fetchForumPointsRanking(20)
    } else if (type.value === 'levels') {
      route.value = await fetchForumLevelRoute()
    } else if (type.value === 'rewards') {
      const flags = await fetchForumFeatureFlags()
      featureEnabled.value = !!(flags?.lotteryEnabled || flags?.exchangeEnabled)
      if (featureEnabled.value) {
        // points/summary 返回的是 ForumMember 实体，只有 experience 没有 level；
        // 等级必须从 /forum/me 的 MemberVO 取，否则 myLevel 恒为 0、全部礼品误显示解锁门槛。
        const [cfg, summary, ex, me] = await Promise.all([
          fetchForumRewardConfig(), fetchForumPointsSummary(), fetchForumMyExchanges(), fetchForumMe(),
        ])
        config.value = cfg
        myLevel.value = Number(me?.member?.level || 0)
        myPoints.value = Number(summary.member?.points || 0)
        remaining.value = Number(summary.lotteryRemaining || 0)
        exchanges.value = ex || []
      }
    } else if (type.value === 'experience') {
      activityItems.value = await fetchExperienceLogs()
    } else if (type.value === 'likedByMe') {
      activityItems.value = await fetchLikedByMe()
    } else if (type.value === 'likedMe') {
      activityItems.value = await fetchLikedMe()
    } else if (type.value === 'checkins') {
      activityItems.value = await fetchCheckinLogs()
    }
  } catch { /* 空态 */ } finally { loading.value = false }
}

function openLottery() {
  if (!config.value?.prizes?.length) {
    uni.showToast({ title: '抽奖奖项尚未配置', icon: 'none' })
    return
  }
  if (remaining.value <= 0) {
    uni.showToast({ title: '今日抽奖次数已用完', icon: 'none' })
    return
  }
  lotteryOpen.value = true
}

/** 弹层抽完后刷新积分/次数/兑换记录（弹层已自行用 index 定位中奖格并展示）。 */
async function onLotteryDrawn(res: { index: number; prize: PrizeVO; remaining: number }) {
  remaining.value = res.remaining ?? Math.max(0, remaining.value - 1)
  try {
    const [summary, ex] = await Promise.all([fetchForumPointsSummary(), fetchForumMyExchanges()])
    remaining.value = Number(summary.lotteryRemaining || 0)
    exchanges.value = ex || []
  } catch { /* 刷新失败不影响中奖结果展示 */ }
}

async function doExchange(g: GiftVO) {
  if (exchanging.value) return
  if (g.minLevel && myLevel.value < g.minLevel) {
    uni.showToast({ title: `需 Lv.${g.minLevel} 及以上才能兑换`, icon: 'none' })
    return
  }
  if (myPoints.value < g.points) {
    uni.showToast({ title: '积分不足', icon: 'none' })
    return
  }
  exchanging.value = true
  try {
    await forumExchangeGift(g.id)
    // 文案保持简短：icon:'success' 下长文案会在 App 端折行重叠
    uni.showToast({ title: '兑换成功', icon: 'success' })
    const [ex, summary] = await Promise.all([fetchForumMyExchanges(), fetchForumPointsSummary()])
    exchanges.value = ex || []
    myPoints.value = Number(summary.member?.points || 0)
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '兑换失败', icon: 'none' })
  } finally {
    exchanging.value = false
  }
}

function openActivity(a: ActivityItemVO) {
  if (a.kind === 'likedByMe' || a.kind === 'likedMe') {
    if (a.targetId) openThread(String(a.targetId))
    return
  }
  // 经验/签到行不支持跳转
}

function openMember(accountId: string) {
  uni.navigateTo({ url: `/pages/forum-member/index?accountId=${encodeURIComponent(accountId)}` })
}
function openThread(id: string) {
  uni.navigateTo({ url: `/pages/forum-detail/index?id=${encodeURIComponent(id)}` })
}
function openDraft(id: string) {
  uni.navigateTo({ url: `/pages/forum-post/index?draftId=${encodeURIComponent(id)}` })
}
async function publishDraft(d: ForumDraftVO) {
  try {
    await publishForumDraft(d.id)
    uni.showToast({ title: '发布成功', icon: 'success' })
    emit(EV_FORUM_CHANGED, '')
    myDrafts.value = await fetchForumDrafts()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '发布失败', icon: 'none' })
  }
}

onLoad((options) => {
  type.value = String(options?.type || 'points')
  void load()
})

onPullDownRefresh(async () => {
  try { await load() } finally { uni.stopPullDownRefresh() }
})

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { min-height:100vh; background:var(--bg-page); }
.fmr-body { padding:16rpx 24rpx 60rpx; }
.fmr-state { text-align:center; padding:80rpx 0; color:var(--text-3); font-size:26rpx; }
.fmr-list { background:var(--bg-card); border:1rpx solid var(--line); border-radius:var(--radius-card); box-shadow:var(--card-shadow); overflow:hidden; }
.fmr-row { display:flex; align-items:center; gap:16rpx; padding:24rpx; border-bottom:1rpx solid var(--line); }
.fmr-row.is-clickable:active { background:var(--bg-soft); }
.fmr-row:last-child { border-bottom:none; }
.fmr-row-main { flex:1; display:flex; flex-direction:column; gap:8rpx; }
.fmr-row-title { font-size:26rpx; color:var(--text-1); font-weight:500; }
.fmr-row-sub { font-size:22rpx; color:var(--text-5); }
.fmr-delta { font-size:26rpx; color:var(--text-2); }
.fmr-delta.plus { color:var(--success); font-weight:600; }
.fmr-row-action { font-size:24rpx; color:var(--primary); }
.fmr-rank { width:56rpx; font-size:26rpx; color:var(--text-3); text-align:center; }
.fmr-rank.top { color:var(--warning); font-weight:700; }
.fmr-level-card { background:var(--bg-card); border:1rpx solid var(--line); border-radius:var(--radius-card); padding:30rpx; margin-bottom:20rpx; box-shadow:var(--card-shadow); }
.fmr-level-name { font-size:34rpx; font-weight:700; color:var(--text-1); }
.fmr-level-sub { display:block; font-size:24rpx; color:var(--text-3); margin-top:10rpx; }
.fmr-progress { height:14rpx; background:var(--bg-fill); border-radius:7rpx; margin-top:20rpx; overflow:hidden; }
.fmr-progress-in { height:100%; background:linear-gradient(90deg,var(--primary),#7a8cff); border-radius:7rpx; }
.fmr-reward-card { background:var(--bg-card); border:1rpx solid var(--line); border-radius:var(--radius-card); padding:30rpx; box-shadow:var(--card-shadow); }
.fmr-reward-title { font-size:34rpx; font-weight:700; color:var(--text-1); }
.fmr-reward-sub { display:block; font-size:24rpx; color:var(--text-3); margin:10rpx 0 22rpx; }
.fmr-btn { display:inline-block; text-align:center; font-size:24rpx; padding:14rpx 26rpx; border-radius:20rpx; background:var(--bg-soft); color:var(--text-2); border:1rpx solid var(--line); }
.fmr-btn.is-locked { opacity:.5; color:var(--text-5); }
.fmr-btn.primary { background:var(--primary); color:#fff; display:block; border-color:var(--primary); font-weight:600; }
.fmr-draw-result { margin-top:18rpx; font-size:26rpx; color:var(--warning); font-weight:600; }
.fmr-head { font-size:28rpx; font-weight:700; color:var(--text-1); margin:28rpx 0 14rpx; padding-left:16rpx; position:relative; }
.fmr-head::before { content:''; position:absolute; left:0; top:6rpx; bottom:6rpx; width:6rpx; border-radius:3rpx; background:var(--primary); }
</style>
