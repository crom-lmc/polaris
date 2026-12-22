<template>
  <view class="page" :class="themeClass">
    <AppNavbar :title="tabTitle" />
    <view v-if="activeTab === 'community'" class="fm-body">
      <!-- 顶部品牌头 -->
      <view class="fm-hero">
        <view class="fm-hero-glow glow-a" />
        <view class="fm-hero-glow glow-b" />
        <view class="fm-hero-content">
          <view class="fm-hero-brand">POLARIS · COMMUNITY</view>
          <view class="fm-hero-title">北极星空 · 员工社区</view>
          <view class="fm-hero-sub">交流 · 分享 · 成长，让每个想法都被看见</view>
        </view>
      </view>

      <!-- 一级版块横向导航 -->
      <scroll-view v-if="boards.length" class="fm-boards" scroll-x>
        <view class="fm-boards-inner">
          <view
            class="fm-board"
            :class="{ active: board === '' }"
            @tap="setBoard('')"
          >全部</view>
          <view
            v-for="b in boards"
            :key="b.key"
            class="fm-board"
            :class="{ active: board === b.key && !activeChild }"
            @tap="setBoard(b.key)"
          >{{ b.name }}</view>
        </view>
      </scroll-view>

      <!-- 二级版块横向导航：全部时汇总所有一级下的栏目，选中一级后只显示该一级的栏目 -->
      <scroll-view v-if="activeChildren.length" class="fm-boards fm-sub-boards" scroll-x>
        <view class="fm-boards-inner">
          <view
            class="fm-board fm-sub-board"
            :class="{ active: !activeChild }"
            @tap="setChild('')"
          >全部</view>
          <view
            v-for="c in activeChildren"
            :key="`${c.parentKey}:${c.key || c.name}`"
            class="fm-board fm-sub-board"
            :class="{ active: activeChild === c.name && board === c.parentKey }"
            @tap="setChild(c.name, c.parentKey)"
          >{{ c.name }}</view>
        </view>
      </scroll-view>

      <!-- 搜索 + 排序 -->
      <view class="fm-bar">
        <input
          v-model="keywordInput"
          class="fm-search"
          placeholder="搜索帖子 / 标签"
          confirm-type="search"
          @confirm="applyKeyword"
        />
        <view class="fm-sorts">
          <text :class="{ on: sort === 'latest' }" @tap="setSort('latest')">最新</text>
          <text :class="{ on: sort === 'hot' }" @tap="setSort('hot')">热门</text>
        </view>
      </view>

      <view v-if="keyword" class="fm-hint">搜索「{{ keyword }}」的结果 · <text @tap="clearKeyword">清除</text></view>

      <view v-if="loading && !items.length" class="fm-state">正在加载社区内容…</view>
      <view v-else-if="error && !items.length" class="fm-state error">
        <text>{{ error }}</text>
        <text class="fm-retry" @tap="reload">点击重试</text>
      </view>
      <view v-else-if="!items.length" class="fm-state">暂无内容，来发第一条帖子吧</view>

      <view v-else class="fm-list">
        <view v-for="row in items" :key="row.id" class="fm-card" @tap="openDetail(row.id)">
          <view class="fm-card-head">
            <text v-if="row.pinned" class="fm-flag pin">置顶</text>
            <text v-if="row.solved" class="fm-flag solved">已解决</text>
            <text v-if="row.reward" class="fm-flag reward">悬赏 {{ row.reward }}</text>
            <text v-if="boardName(row.board)" class="fm-card-board">{{ boardName(row.board) }}</text>
          </view>
          <view class="fm-card-title">{{ row.title }}</view>
          <view v-if="briefOf(row)" class="fm-card-brief">{{ briefOf(row) }}</view>
          <view v-if="row.coverUrl" class="fm-card-cover">
            <image :src="forumAssetUrl(row.coverUrl)" mode="widthFix" />
          </view>
          <view v-if="row.tags?.length" class="fm-card-tags">
            <text v-for="t in row.tags.slice(0, 3)" :key="t" class="fm-tag">#{{ t }}</text>
          </view>
          <view class="fm-card-foot">
            <view class="fm-card-author">
              <AppAvatar class="fm-avatar" :avatar-url="forumAvatar(row)" :seed="row.author?.accountId || authorName(row)" :size="44" />
              <text class="fm-author">{{ authorName(row) }}</text>
            </view>
            <view class="fm-card-stats">
              <text class="fm-stat">💬 {{ row.replies || 0 }}</text>
              <text class="fm-stat">👍 {{ row.likes || 0 }}</text>
              <text class="fm-time">{{ forumTime(row.createdAt) }}</text>
            </view>
          </view>
        </view>
      </view>

      <view v-if="loadingMore" class="fm-state small">加载更多中…</view>
      <view v-else-if="finished && items.length" class="fm-state small">已加载全部</view>
    </view>

    <!-- 消息 / 我的：同一页面内 tab 切换，底导常驻 -->
    <ForumMessagesPanel v-else-if="activeTab === 'message'" ref="messagesRef" />
    <ForumMinePanel v-else ref="mineRef" />

    <!-- 悬浮发帖（仅社区 tab） -->
    <view v-if="activeTab === 'community'" class="fm-fab" @tap="openPost">＋</view>

    <!-- 底部导航 -->
    <view class="fm-tabbar">
      <view class="fm-tab" :class="{ active: activeTab === 'community' }" @tap="switchTab('community')">
        <view class="fm-tab-ico" :style="tabMask('tab-community')" />
        <text>社区</text>
        <view v-if="activeTab === 'community'" class="fm-tab-indicator" />
      </view>
      <view class="fm-tab" :class="{ active: activeTab === 'message' }" @tap="switchTab('message')">
        <view class="fm-tab-ico" :style="tabMask('tab-message')" />
        <text>消息</text>
        <view v-if="activeTab === 'message'" class="fm-tab-indicator" />
      </view>
      <view class="fm-tab" :class="{ active: activeTab === 'mine' }" @tap="switchTab('mine')">
        <view class="fm-tab-ico" :style="tabMask('tab-mine')" />
        <text>我的</text>
        <view v-if="activeTab === 'mine'" class="fm-tab-indicator" />
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onLoad, onPullDownRefresh, onReachBottom, onShow } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import AppAvatar from '@/components/AppAvatar.vue'
import ForumMessagesPanel from '@/components/ForumMessagesPanel.vue'
import ForumMinePanel from '@/components/ForumMinePanel.vue'
import { iconUri } from '@/services/icons'
import {
  fetchForumBoards, fetchForumThreadsPage,
  forumAssetUrl, forumAvatar, forumChildOptions, forumPlainText, forumTime,
  type BoardVO, type ThreadVO,
} from '@/services/forum-api'

/** 底导图标：线性 SVG 作为 mask，颜色由 currentColor 跟随选中态与明暗主题 */
const tabMask = (name: string) => ({
  '-webkit-mask-image': `url("${iconUri(name)}")`,
  'mask-image': `url("${iconUri(name)}")`,
})

type ForumTab = 'community' | 'message' | 'mine'
const activeTab = ref<ForumTab>('community')
const messagesRef = ref<InstanceType<typeof ForumMessagesPanel> | null>(null)
const mineRef = ref<InstanceType<typeof ForumMinePanel> | null>(null)
const tabTitle = computed(() => ({ community: '员工社区', message: '消息通知', mine: '我的社区' }[activeTab.value]))

const loading = ref(false)
const loadingMore = ref(false)
const error = ref('')
const finished = ref(false)
const items = ref<ThreadVO[]>([])
const boards = ref<BoardVO[]>([])
const board = ref('')
const activeChild = ref('')
/** 二级版块：选中一级时只显示其栏目；选「全部」时汇总所有一级版块的二级栏目 */
const activeChildren = computed(() => forumChildOptions(boards.value, board.value || undefined))
const sort = ref('latest')
const keyword = ref('')
const keywordInput = ref('')
const page = ref(1)
const size = 12

/** 只展示能匹配到版块字典的名称；旧数据的二级栏目 ID（如 p2123...）不直接暴露给用户 */
const boardName = (key: string) => boards.value.find((b) => b.key === key)?.name || ''
const authorName = (row: ThreadVO) => row.author?.name || '匿名'
const briefOf = (row: ThreadVO) => {
  const text = forumPlainText(row.excerpt || row.content)
  return text.length > 90 ? `${text.slice(0, 90)}…` : text
}

async function load(reset = true) {
  if (reset) {
    page.value = 1
    finished.value = false
    loading.value = true
  } else {
    loadingMore.value = true
  }
  error.value = ''
  try {
    const res = await fetchForumThreadsPage({
      board: board.value || undefined,
      // 二级版块名与搜索词都走后端 q（tags LIKE）；搜索词优先，与 PC 口径一致
      q: keyword.value || activeChild.value || undefined,
      sort: sort.value,
      page: page.value,
      size,
    })
    const rows = res?.records || []
    items.value = reset ? rows : items.value.concat(rows)
    finished.value = rows.length < size || items.value.length >= Number(res?.total || 0)
  } catch (e) {
    error.value = (e as Error)?.message || '内容加载失败'
  } finally {
    loading.value = false
    loadingMore.value = false
  }
}

function reload() { void load(true) }
function setBoard(next: string) {
  if (board.value === next && !activeChild.value) return
  board.value = next
  // 切换一级版块时清空已选二级，避免沿用上一级的子版块名
  activeChild.value = ''
  reload()
}
function setChild(next: string, parentKey?: string) {
  // 二级「全部」只清除栏目筛选，保留当前一级版块
  if (!next) {
    if (!activeChild.value) return
    activeChild.value = ''
    reload()
    return
  }
  const nextParent = parentKey || board.value
  if (activeChild.value === next && board.value === nextParent) return
  // 从「全部」直接点某个二级栏目时，同步切到它所属的一级版块
  board.value = nextParent
  activeChild.value = next
  reload()
}
function setSort(next: string) {
  if (sort.value === next) return
  sort.value = next
  reload()
}
function applyKeyword() {
  keyword.value = keywordInput.value.trim()
  reload()
}
function clearKeyword() {
  keywordInput.value = ''
  keyword.value = ''
  reload()
}

function openDetail(id: string) {
  uni.navigateTo({ url: `/pages/forum-detail/index?id=${encodeURIComponent(id)}` })
}
function openPost() {
  uni.navigateTo({ url: '/pages/forum-post/index' })
}
function switchTab(next: ForumTab) {
  if (activeTab.value === next) return
  activeTab.value = next
  // 切回时刷新对应面板数据
  if (next === 'community') void load(true)
  if (next === 'message') void messagesRef.value?.reload?.()
  if (next === 'mine') void mineRef.value?.reload?.()
}

onBackPress((options) => handlePageBackPress(options.from))

onLoad(() => {
  void fetchForumBoards().then((rows) => { boards.value = rows || [] }).catch(() => { boards.value = [] })
  void load(true)
})
onShow(() => {
  // 从发帖/详情返回时刷新社区列表（仅社区 tab 需要）
  if (activeTab.value === 'community' && items.value.length) void load(true)
})
onReachBottom(() => {
  if (activeTab.value !== 'community') return
  if (!finished.value && !loadingMore.value) {
    page.value += 1
    void load(false)
  }
})

onPullDownRefresh(async () => {
  try {
    if (activeTab.value === 'community') await load(true)
    else if (activeTab.value === 'message') await messagesRef.value?.reload?.()
    else if (activeTab.value === 'mine') await mineRef.value?.reload?.()
  } finally {
    uni.stopPullDownRefresh()
  }
})
</script>

<style scoped>
/* flex 列布局：内容区(flex:1)撑满导航栏与底导之间，「我的」面板的宫格可用 margin-top:auto 贴底，
   避免宫格下方空出一大块。仅保留固定底导(120rpx)+安全区的底部预留。 */
.page { min-height:100vh; display:flex; flex-direction:column; background:var(--bg-page); padding-bottom:calc(120rpx + env(safe-area-inset-bottom) + 16rpx); }
.fm-body { padding:16rpx 24rpx 0; }

/* 品牌头：与设计稿一致的浅蓝底白卡，不用重渐变与柔光 */
.fm-hero {
  position:relative; overflow:hidden; min-height:172rpx;
  padding:28rpx 30rpx; border-radius:var(--radius-card); color:var(--text-1);
  background:var(--tint-brand); border:2rpx solid var(--line-brand);
  display:flex; align-items:flex-end;
}
.fm-hero-glow { display:none; }
.fm-hero-content { position:relative; z-index:1; }
.fm-hero-brand { font-size:20rpx; letter-spacing:2rpx; color:var(--primary); font-weight:600; }
.fm-hero-title { font-size:34rpx; font-weight:600; margin-top:6rpx; letter-spacing:0; }
.fm-hero-sub { font-size:22rpx; color:var(--text-4); margin-top:8rpx; }

/* 一级/二级版块 chips：选中态浅蓝底 */
.fm-boards { white-space:nowrap; margin-top:24rpx; }
.fm-boards-inner { display:flex; gap:14rpx; padding-bottom:6rpx; }
.fm-board { display:inline-block; padding:12rpx 28rpx; border-radius:20rpx; background:var(--bg-card); color:var(--text-4); font-size:26rpx; box-shadow:var(--card-shadow); }
.fm-board.active { background:var(--tint-brand); color:var(--primary); font-weight:600; }
.fm-sub-boards { margin-top:12rpx; }
.fm-sub-board { padding:8rpx 22rpx; font-size:24rpx; background:transparent; box-shadow:none; }
.fm-sub-board.active { background:var(--tint-brand); color:var(--primary); box-shadow:none; }

/* 搜索 + 排序 */
.fm-bar { display:flex; align-items:center; gap:16rpx; margin-top:22rpx; }
.fm-search { flex:1; height:76rpx; line-height:76rpx; background:var(--bg-card); border-radius:var(--radius-btn); padding:0 30rpx; font-size:26rpx; color:var(--text-1); }
.fm-sorts { display:flex; gap:8rpx; background:var(--bg-card); border-radius:var(--radius-btn); padding:6rpx; }
.fm-sorts text { font-size:26rpx; color:var(--text-3); padding:10rpx 18rpx; border-radius:20rpx; }
.fm-sorts text.on { color:var(--primary); background:var(--tint-brand); font-weight:600; }
.fm-hint { font-size:24rpx; color:var(--text-3); margin-top:16rpx; }
.fm-hint text { color:var(--primary); }
.fm-state { text-align:center; color:var(--text-3); font-size:26rpx; padding:80rpx 0; }
.fm-state.small { padding:30rpx 0; font-size:22rpx; }
.fm-state.error { color:var(--danger); }
.fm-retry { display:block; color:var(--primary); margin-top:16rpx; }

/* 帖子卡片 */
.fm-list { margin-top:22rpx; }
.fm-card { background:var(--bg-card); border-radius:var(--radius-card); padding:26rpx 28rpx; margin-bottom:20rpx; box-shadow:var(--card-shadow); }
.fm-card-head { display:flex; align-items:center; gap:12rpx; }
.fm-flag { font-size:20rpx; padding:5rpx 14rpx; border-radius:8rpx; font-weight:500; }
.fm-flag.pin { background:var(--tint-danger); color:var(--danger); }
.fm-flag.solved { background:var(--tint-success); color:var(--success); }
.fm-flag.reward { background:var(--tint-warn); color:var(--warning); }
.fm-card-board { font-size:22rpx; color:var(--primary); background:var(--tint-brand); padding:5rpx 16rpx; border-radius:20rpx; margin-left:auto; }
.fm-card-title { font-size:34rpx; font-weight:700; color:var(--text-1); margin-top:16rpx; line-height:1.45; }
.fm-card-brief { font-size:26rpx; color:var(--text-3); margin-top:10rpx; line-height:1.6; display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; overflow:hidden; }
.fm-card-cover { margin-top:16rpx; }
.fm-card-cover image { width:100%; border-radius:24rpx; }
.fm-card-tags { display:flex; flex-wrap:wrap; align-items:center; gap:12rpx; margin-top:16rpx; }
.fm-tag { display:inline-flex; align-items:center; justify-content:center; flex:0 0 auto; height:36rpx; padding:0 16rpx; font-size:22rpx; line-height:1; color:var(--primary); background:var(--tint-brand); border-radius:20rpx; box-sizing:border-box; }
.fm-card-foot { display:flex; align-items:center; justify-content:space-between; margin-top:20rpx; padding-top:18rpx; border-top:1rpx solid var(--line); }
.fm-card-author { display:flex; align-items:center; gap:12rpx; }
.fm-avatar { border-radius:50%; overflow:hidden; }
.fm-author { color:var(--text-2); font-size:24rpx; }
.fm-card-stats { display:flex; align-items:center; gap:18rpx; }
.fm-stat { font-size:22rpx; color:var(--text-3); }
.fm-time { font-size:22rpx; color:var(--text-5); }

/* 悬浮发帖 */
.fm-fab { position:fixed; right:36rpx; bottom:200rpx; width:104rpx; height:104rpx; border-radius:50%; background:var(--primary); color:var(--on-accent); font-size: 44rpx; font-weight:300; line-height:96rpx; text-align:center; box-shadow:0 8rpx 24rpx rgba(47,84,235,.28); z-index:20; }

/* 底部导航 */
.fm-tabbar { position:fixed; left:0; right:0; bottom:0; height:120rpx; display:flex; background:var(--bg-card); border-top:1rpx solid var(--line); z-index:30; padding-bottom:env(safe-area-inset-bottom); box-shadow:0 -4rpx 20rpx rgba(17,24,39,.03); }
.fm-tab { position:relative; flex:1; display:flex; flex-direction:column; align-items:center; justify-content:center; gap:6rpx; font-size:22rpx; color:var(--text-5); }
.fm-tab.active { color:var(--primary); font-weight:600; }
.fm-tab-ico { width:44rpx; height:44rpx; background:currentColor; -webkit-mask-repeat:no-repeat; mask-repeat:no-repeat; -webkit-mask-position:center; mask-position:center; -webkit-mask-size:contain; mask-size:contain; }
.fm-tab-indicator { position:absolute; top:12rpx; width:36rpx; height:5rpx; border-radius:3rpx; background:var(--primary); }
</style>
