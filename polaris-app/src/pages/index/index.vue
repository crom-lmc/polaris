<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="工作台" :show-back="false">
      <template #right>
        <text class="nav-layout" @tap="openLayoutPicker">布局</text>
      </template>
    </AppNavbar>

    <!-- 原版：一级分组大卡片 + 四列宫格 -->
    <view v-if="layoutMode === 'classic'" class="groups">
      <view v-for="group in visibleGroups" :key="group.name" class="group">
        <view class="group-head">
          <view class="group-bar"></view>
          <text class="group-title">{{ group.name }}</text>
          <text class="group-count">{{ group.apps.length }} 个功能</text>
        </view>
        <view class="grid">
          <view v-for="app in group.apps" :key="app.code" class="app-item" @tap="onOpen(app)">
            <view class="app-icon" :style="{ background: app.color }">
              <image class="icon-img" :src="iconUri(app.code)" mode="aspectFit" />
            </view>
            <text class="app-name">{{ app.name }}</text>
          </view>
        </view>
      </view>
    </view>

    <!-- 布局一：常用置顶 + 分组收拢（可展开） -->
    <view v-else-if="layoutMode === 'grouped'" class="wrap">
      <view class="card quick">
        <view class="card-head"><text class="card-title">常用功能</text><text class="card-sub">固定入口</text></view>
        <view class="grid">
          <view v-for="app in commonApps" :key="app.code" class="app-item" @tap="onOpen(app)">
            <view class="app-icon" :style="{ background: app.color }">
              <image class="icon-img" :src="iconUri(app.code)" mode="aspectFit" />
            </view>
            <text class="app-name">{{ app.name }}</text>
          </view>
        </view>
      </view>
      <view class="card group-list">
        <view v-for="group in visibleGroups" :key="group.name" class="group-fold">
          <view class="fold-head" @tap="toggleGroup(group.name)">
            <text class="fold-title">{{ group.name }}</text>
            <text class="fold-meta">{{ group.apps.length }} 项 · {{ expanded[group.name] ? '收起' : '展开' }}</text>
          </view>
          <view v-if="expanded[group.name]" class="grid fold-grid">
            <view v-for="app in group.apps" :key="app.code" class="app-item" @tap="onOpen(app)">
              <view class="app-icon" :style="{ background: app.color }">
                <image class="icon-img" :src="iconUri(app.code)" mode="aspectFit" />
              </view>
              <text class="app-name">{{ app.name }}</text>
            </view>
          </view>
        </view>
      </view>
    </view>

    <!-- 布局二：打卡置顶 + 搜索 + 分类筛选 + 两列宫格 -->
    <view v-else-if="layoutMode === 'compact'" class="wrap">
      <view class="card punch-card" @tap="onOpenPunch">
        <view class="card-head"><text class="card-title">今日打卡</text><text class="card-sub">{{ snapshot?.date || '—' }}</text></view>
        <view class="punch-row">
          <view class="punch-clock"><text class="punch-label">上班</text><text class="punch-value">{{ snapshot?.clockIn || '--:--' }}</text></view>
          <view class="punch-clock"><text class="punch-label">下班</text><text class="punch-value">{{ snapshot?.clockOut || '--:--' }}</text></view>
          <text class="punch-action">去打卡</text>
        </view>
      </view>
      <view class="card search-card">
        <input v-model="keyword" class="search-input" placeholder="搜索功能" confirm-type="search" />
      </view>
      <scroll-view scroll-x class="chips">
        <text
          v-for="cat in categories"
          :key="cat.code"
          class="chip"
          :class="{ active: category === cat.code }"
          @tap="category = cat.code"
        >{{ cat.name }}</text>
      </scroll-view>
      <view class="grid two-col">
        <view v-for="app in filteredApps" :key="app.code" class="app-item" @tap="onOpen(app)">
          <view class="app-icon big" :style="{ background: app.color }">
            <image class="icon-img" :src="iconUri(app.code)" mode="aspectFit" />
          </view>
          <text class="app-name">{{ app.name }}</text>
        </view>
        <view v-if="!filteredApps.length" class="empty">没有匹配的功能</view>
      </view>
    </view>

    <!-- 布局三：任务概览（真实数据，无数据显示空态） -->
    <view v-else class="wrap">
      <view class="card overview">
        <view class="card-head"><text class="card-title">今日概览</text><text class="card-sub">实时数据</text></view>
        <view class="stats">
          <view class="stat"><text class="stat-num">{{ todoTotal }}</text><text class="stat-label">待办</text></view>
          <view class="stat"><text class="stat-num">{{ approvalTotal }}</text><text class="stat-label">审批</text></view>
          <view class="stat"><text class="stat-num small">{{ attendanceText }}</text><text class="stat-label">考勤</text></view>
        </view>
      </view>
      <view class="card task-card">
        <view class="card-head"><text class="card-title">待处理</text><text class="card-sub">{{ taskRows.length }} 项</text></view>
        <view v-if="!taskRows.length" class="empty">暂无待处理事项</view>
        <view v-for="row in taskRows" :key="row.id" class="task-row" @tap="onOpenTask(row)">
          <view class="task-main">
            <text class="task-title">{{ row.title }}</text>
            <text class="task-detail">{{ row.detail || row.time }}</text>
          </view>
          <text class="task-action">{{ row.action }}</text>
        </view>
      </view>
      <view class="card quick">
        <view class="card-head"><text class="card-title">更多应用</text><text class="card-sub">切到紧凑宫格查看全部</text></view>
        <view class="grid">
          <view v-for="app in commonApps" :key="app.code" class="app-item" @tap="onOpen(app)">
            <view class="app-icon" :style="{ background: app.color }">
              <image class="icon-img" :src="iconUri(app.code)" mode="aspectFit" />
            </view>
            <text class="app-name">{{ app.name }}</text>
          </view>
        </view>
        <text class="more-link" @tap="layoutMode = 'compact'; saveLayout('compact')">查看全部功能 ›</text>
      </view>
    </view>

    <!-- 布局偏好弹窗：只影响工作台 -->
    <view v-if="showLayoutPicker" class="picker-mask" @tap="showLayoutPicker = false">
      <view class="picker" @tap.stop>
        <text class="picker-title">工作台布局</text>
        <text class="picker-sub">选择你习惯的展示方式，只影响工作台。</text>
        <view
          v-for="opt in layoutOptions"
          :key="opt.code"
          class="picker-option"
          :class="{ active: draftLayout === opt.code }"
          @tap="draftLayout = opt.code"
        >
          <view class="radio" :class="{ on: draftLayout === opt.code }"></view>
          <view class="picker-text">
            <view class="picker-name">{{ opt.name }}<text v-if="opt.badge" class="picker-badge">{{ opt.badge }}</text></view>
            <text class="picker-desc">{{ opt.desc }}</text>
          </view>
        </view>
        <view class="picker-foot">
          <text class="picker-btn" @tap="showLayoutPicker = false">取消</text>
          <text class="picker-btn primary" @tap="saveLayout(draftLayout)">保存</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { themeClass, applyPageChrome } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { filterVisibleGroups, initAppAccess } from '@/core/authz/app-access'
import { findFeature, groupFeatures, type FeatureDef } from '@/services/features'
import { iconUri } from '@/services/icons'
import {
  fetchApprovalList,
  fetchAttendanceSnapshot,
  fetchNoticeFeed,
  isMobileApprovalBiz,
  type ApprovalListItem,
  type NoticeFeedItem,
} from '@/services/business-api'

type LayoutMode = 'classic' | 'grouped' | 'compact' | 'tasks'
type Snapshot = Awaited<ReturnType<typeof fetchAttendanceSnapshot>>

interface TaskRow {
  id: string
  kind: 'approval' | 'todo'
  title: string
  detail: string
  time: string
  action: string
  raw: ApprovalListItem | NoticeFeedItem
}

const LAYOUT_KEY = 'polaris_workbench_layout'
const layoutOptions: Array<{ code: LayoutMode; name: string; desc: string; badge?: string }> = [
  { code: 'classic', name: '原版分组卡片', desc: '按一级分类展示，分类边界最清楚' },
  { code: 'grouped', name: '分组收拢', desc: '常用功能置顶，一级分组可展开' },
  { code: 'compact', name: '紧凑宫格', desc: '打卡置顶，搜索 + 分类筛选 + 两列宫格', badge: '推荐' },
  { code: 'tasks', name: '任务概览', desc: '待办、审批、考勤按今日任务组织' },
]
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
const COMMON_CODES = ['leave', 'overtime', 'correction', 'punch']

function readLayout(): LayoutMode {
  try {
    const saved = String(uni.getStorageSync(LAYOUT_KEY) || '')
    return layoutOptions.some((o) => o.code === saved) ? (saved as LayoutMode) : 'compact'
  } catch {
    return 'compact'
  }
}

/** 一级/二级菜单统一由功能注册表派生，新增功能只改 services/features.ts。 */
const groups = groupFeatures()
const visibleGroups = ref(groups)
const layoutMode = ref<LayoutMode>(readLayout())
const showLayoutPicker = ref(false)
const draftLayout = ref<LayoutMode>(layoutMode.value)
const expanded = ref<Record<string, boolean>>({})
const category = ref('ALL')
const keyword = ref('')
const snapshot = ref<Snapshot | null>(null)
const todos = ref<NoticeFeedItem[]>([])
const approvals = ref<ApprovalListItem[]>([])
const todoTotal = ref(0)
const approvalTotal = ref(0)

const allApps = computed(() => visibleGroups.value.flatMap((g) => g.apps))
const commonApps = computed(() => COMMON_CODES.map((code) => findFeature(code)).filter((a): a is FeatureDef => !!a))
const categories = computed(() => [
  { code: 'ALL', name: '全部' },
  ...visibleGroups.value.map((g) => ({ code: g.name, name: GROUP_SHORT[g.name] || g.name.replace(/^.*·/, '') })),
])
const filteredApps = computed(() => {
  let list = allApps.value
  if (category.value !== 'ALL') list = list.filter((a) => a.group === category.value)
  const kw = keyword.value.trim().toLowerCase()
  if (kw) list = list.filter((a) => a.name.toLowerCase().includes(kw) || a.code.includes(kw))
  return list
})
const attendanceText = computed(() => {
  const s = snapshot.value
  if (!s) return '—'
  if (s.exceptionCount > 0) return `${s.exceptionCount} 项异常`
  return s.clockIn ? '正常' : '待打卡'
})
const fmtTime = (v?: string) => (v || '').slice(0, 16).replace('T', ' ')
const taskRows = computed<TaskRow[]>(() => {
  const rows: TaskRow[] = approvals.value.slice(0, 4).map((a) => ({
    id: `a-${a.id}`,
    kind: 'approval',
    title: a.title || a.bizName || '审批事项',
    detail: a.applicantName || a.bizNo || '',
    time: fmtTime(a.createdAt),
    action: '去审批',
    raw: a,
  }))
  todos.value.slice(0, 4).forEach((t) => {
    rows.push({
      id: `t-${t.id}`,
      kind: 'todo',
      title: t.title || '待办事项',
      detail: t.content || t.groupName || '',
      time: fmtTime(t.createdAt),
      action: '查看',
      raw: t,
    })
  })
  return rows.slice(0, 5)
})

function openLayoutPicker() {
  draftLayout.value = layoutMode.value
  showLayoutPicker.value = true
}

function saveLayout(mode: LayoutMode) {
  layoutMode.value = mode
  showLayoutPicker.value = false
  try {
    uni.setStorageSync(LAYOUT_KEY, mode)
  } catch {
    // 本地存储不可用时本次会话内仍生效
  }
  if (mode === 'tasks') void loadTaskData()
}

function toggleGroup(name: string) {
  expanded.value = { ...expanded.value, [name]: !expanded.value[name] }
}

function onOpen(app: FeatureDef) {
  if (app.code === 'forum') {
    uni.navigateTo({ url: '/pages/forum/index' })
    return
  }
  uni.navigateTo({
    url: `/pages/feature/index?code=${app.code}&title=${encodeURIComponent(app.name)}`,
  })
}

function onOpenPunch() {
  const punch = findFeature('punch')
  if (punch) onOpen(punch)
}

function onOpenTask(row: TaskRow) {
  if (row.kind === 'approval') {
    uni.navigateTo({ url: `/pages/approval-detail/index?id=${encodeURIComponent(row.raw.id)}` })
    return
  }
  const todo = row.raw as NoticeFeedItem
  if (todo.bizType && isMobileApprovalBiz(todo.bizType) && todo.bizId) {
    uni.navigateTo({ url: `/pages/approval-detail/index?id=${encodeURIComponent(todo.bizId)}` })
    return
  }
  uni.showToast({ title: `${row.title} · 即将接入`, icon: 'none' })
}

async function loadSnapshot() {
  try {
    snapshot.value = await fetchAttendanceSnapshot()
  } catch {
    snapshot.value = null
  }
}

async function loadTodos() {
  try {
    const res = await fetchNoticeFeed({ kind: 1, page: 1, size: 5 })
    todos.value = res.list
    todoTotal.value = res.total
  } catch {
    todos.value = []
    todoTotal.value = 0
  }
}

async function loadApprovals() {
  try {
    const res = await fetchApprovalList('pending', { page: 1, size: 5 })
    approvals.value = res.list
    approvalTotal.value = res.total
  } catch {
    approvals.value = []
    approvalTotal.value = 0
  }
}

async function loadTaskData() {
  await Promise.allSettled([loadSnapshot(), loadTodos(), loadApprovals()])
}

onShow(() => {
  applyPageChrome()
  initAppAccess()
  visibleGroups.value = filterVisibleGroups(groups)
  void loadTaskData()
})
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
.nav-layout { font-size: 26rpx; color: var(--nav-fg); padding: 8rpx 16rpx; border: 2rpx solid var(--nav-fg); border-radius: 24rpx; opacity: 0.9; }
.wrap, .groups { padding: 28rpx 28rpx 0; }

.group {
  background:var(--bg-card); border-radius:20rpx; padding: 28rpx 28rpx 16rpx;
  margin-bottom: 24rpx; box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.group:last-child { margin-bottom: 0; }
.group-head { display: flex; align-items: center; margin-bottom: 28rpx; }
.group-bar { width: 8rpx; height: 32rpx; border-radius:8rpx; background:#2f54eb; margin-right: 16rpx; }
.group-title { font-size: 30rpx; font-weight: 600; color:var(--text-1); }
.group-count { margin-left: auto; font-size: 22rpx; color:var(--text-5); }
.grid { display: flex; flex-wrap: wrap; }
.app-item { width: 25%; display: flex; flex-direction: column; align-items: center; margin-bottom: 28rpx; }
.app-icon { width: 96rpx; height: 96rpx; border-radius:26rpx; display: flex; align-items: center; justify-content: center; }
.app-icon.big { width: 112rpx; height: 112rpx; border-radius:30rpx; }
.icon-img { width: 52rpx; height: 52rpx; }
.app-name { font-size: 24rpx; color:var(--text-2); margin-top: 14rpx; text-align: center; }
.two-col .app-item { width: 50%; }
.empty { width: 100%; text-align: center; padding: 48rpx 0; color: var(--text-5); font-size: 24rpx; }

.card {
  background: var(--bg-card); border-radius: 20rpx; padding: 28rpx;
  margin-bottom: 24rpx; box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.card-head { display: flex; align-items: center; margin-bottom: 24rpx; }
.card-title { font-size: 30rpx; font-weight: 600; color: var(--text-1); }
.card-sub { margin-left: auto; font-size: 22rpx; color: var(--text-5); }
.quick .app-item { margin-bottom: 12rpx; }
.group-list { padding: 8rpx 28rpx; }
.group-fold + .group-fold { border-top: 2rpx solid var(--line); }
.fold-head { display: flex; align-items: center; padding: 26rpx 0; }
.fold-title { font-size: 28rpx; color: var(--text-1); }
.fold-meta { margin-left: auto; font-size: 22rpx; color: var(--text-5); }
.fold-grid { padding-bottom: 24rpx; }

.punch-card { padding-bottom: 24rpx; }
.punch-row { display: flex; align-items: center; }
.punch-clock { width: 26%; display: flex; flex-direction: column; }
.punch-label { font-size: 22rpx; color: var(--text-5); }
.punch-value { font-size: 42rpx; font-weight: 600; color: var(--text-1); margin-top: 6rpx; }
.punch-action {
  margin-left: auto; padding: 14rpx 30rpx; border-radius: 28rpx;
  background: var(--brand-primary, #2f54eb); color: #ffffff; font-size: 24rpx;
}
.search-card { padding: 16rpx 24rpx; }
.search-input { font-size: 26rpx; color: var(--text-1); height: 48rpx; }
.chips { white-space: nowrap; margin-bottom: 24rpx; }
.chip {
  display: inline-flex; padding: 10rpx 24rpx; margin-right: 16rpx;
  border: 2rpx solid var(--line); border-radius: 28rpx; font-size: 24rpx; color: var(--text-3);
}
.chip.active { background: var(--brand-primary, #2f54eb); color: #ffffff; border-color: var(--brand-primary, #2f54eb); }

.stats { display: flex; }
.stat { flex: 1; display: flex; flex-direction: column; align-items: center; }
.stat-num { font-size: 48rpx; font-weight: 600; color: var(--text-1); }
.stat-num.small { font-size: 30rpx; margin-top: 12rpx; }
.stat-label { font-size: 22rpx; color: var(--text-5); margin-top: 8rpx; }
.task-card { padding-bottom: 8rpx; }
.task-row { display: flex; align-items: center; padding: 22rpx 0; border-top: 2rpx solid var(--line); }
.task-main { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.task-title { font-size: 26rpx; color: var(--text-1); overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.task-detail { font-size: 22rpx; color: var(--text-5); margin-top: 6rpx; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.task-action { flex: 0 0 auto; margin-left: 20rpx; padding: 10rpx 20rpx; border: 2rpx solid var(--line); border-radius: 24rpx; font-size: 22rpx; color: var(--text-3); }
.more-link { display: block; text-align: center; font-size: 24rpx; color: var(--brand-primary, #2f54eb); padding-top: 12rpx; }

.picker-mask {
  position: fixed; inset: 0; z-index: 200; background: rgba(0, 0, 0, 0.45);
  display: flex; align-items: flex-end;
}
.picker {
  width: 100%; background: var(--bg-card); border-radius: 32rpx 32rpx 0 0;
  padding: 36rpx 32rpx calc(36rpx + env(safe-area-inset-bottom));
}
.picker-title { display: block; font-size: 32rpx; font-weight: 600; color: var(--text-1); }
.picker-sub { display: block; font-size: 22rpx; color: var(--text-5); margin: 10rpx 0 24rpx; }
.picker-option {
  display: flex; align-items: center; gap: 20rpx; padding: 22rpx;
  border: 2rpx solid var(--line); border-radius: 20rpx; margin-bottom: 16rpx;
}
.picker-option.active { border-color: var(--brand-primary, #2f54eb); background: var(--bg-page); }
.radio { width: 32rpx; height: 32rpx; border-radius: 50%; border: 2rpx solid var(--text-5); flex: 0 0 auto; }
.radio.on { border: 10rpx solid var(--brand-primary, #2f54eb); }
.picker-text { flex: 1; }
.picker-name { font-size: 28rpx; color: var(--text-1); }
.picker-badge { margin-left: 12rpx; font-size: 20rpx; color: var(--brand-primary, #2f54eb); }
.picker-desc { display: block; font-size: 22rpx; color: var(--text-5); margin-top: 6rpx; line-height: 1.5; }
.picker-foot { display: flex; gap: 20rpx; margin-top: 24rpx; }
.picker-btn {
  flex: 1; text-align: center; padding: 20rpx 0; border-radius: 28rpx;
  border: 2rpx solid var(--line); font-size: 26rpx; color: var(--text-2);
}
.picker-btn.primary { background: var(--brand-primary, #2f54eb); color: #ffffff; border-color: var(--brand-primary, #2f54eb); }
</style>
