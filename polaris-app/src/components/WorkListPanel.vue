<template>
  <view class="panel">
    <!-- 搜索（待办/审批已并入消息，顶层三个页签即筛选，不再重复放类型 chips） -->
    <view class="toolbar" :style="{ top: stickyTop || 'var(--nav-total-height)' }">
      <view class="search">
        <text class="search-icon">⌕</text>
        <input
          class="search-input"
          v-model="keywordModel"
          :placeholder="searchHint"
          placeholder-class="ph"
          confirm-type="search"
        />
      </view>
    </view>

    <!-- 列表（置顶单独一组；其余按今天·昨天·具体日期·三天前·更早） -->
    <view class="list">
      <view v-if="loading" class="state">加载中…</view>
      <template v-else-if="!empty">
        <view v-for="group in groups" :key="group.label" class="group">
          <view class="date-group">{{ group.label }}</view>
          <view
            v-for="item in group.items" :key="item.id" class="item"
            :class="{ unread: item.unread }" @tap="onOpen(item)"
          >
            <view class="item-icon" :class="iconClass(item)"><image class="item-icon-img" :src="messageIconUri(iconCode(item))" mode="aspectFit" /></view>
            <view class="item-main">
              <view class="item-top">
                <view class="title-line">
                  <text v-if="item.pinned" class="pin">置顶</text>
                  <text class="title">{{ item.title }}</text>
                  <text v-if="item.unread" class="msg-dot" />
                </view>
                <text class="time">{{ displayTime(item) }}</text>
              </view>
              <text class="summary">{{ item.summary }}</text>
              <view class="item-bottom">
                <text class="tag" :class="tagClass(item)">{{ item.categoryName }}</text>
                <text v-if="item.hasAttachment" class="att-flag">附件</text>
              </view>
            </view>
          </view>
        </view>
        <view class="list-foot">
          <text v-if="loadingMore">加载更多…</text>
          <text v-else-if="finished">— 已加载全部 {{ total }} 条 —</text>
          <text v-else>上滑加载更多</text>
        </view>
      </template>
      <view v-else class="state empty">
        <text class="empty-big">{{ mark }}</text>
        <text class="empty-title">暂无内容</text>
        <text class="empty-sub">有新的内容会显示在这里</text>
      </view>
      <view v-if="error" class="state error">{{ error }} · <text class="retry" @tap="reload">重试</text></view>
    </view>

  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { usePagedList } from '@/shared/use-paged-list'
import { on, EV_APPROVAL_CHANGED, EV_MESSAGE_READ } from '@/shared/bus'
import { fetchWorkList, type WorkKind, type WorkItem } from '@/services/worklist'
import { readAllNotices, fetchAnnouncementDetail } from '@/services/business-api'
import { messageIconUri } from '@/services/icons'
import { refreshMessageBadge } from '@/services/tab-badge'

const props = defineProps<{ kind: WorkKind; mark: string; stickyTop?: string }>()

const list = usePagedList<WorkItem>((params) => fetchWorkList(props.kind, params))
const {
  items,
  keyword,
  type,
  total,
  loading,
  loadingMore,
  error,
  finished,
  empty,
  reload,
  loadMore,
  setType,
  setKeyword,
} = list

const SEARCH_HINTS: Record<WorkKind, string> = {
  all: '搜索标题或内容',
  message: '搜索待办、消息或审批',
  todo: '搜索待办标题或发起人',
  approval: '搜索审批标题或发起人',
  notice: '搜索通知标题',
}
const searchHint = computed(() => SEARCH_HINTS[props.kind] || '搜索关键词')

/** 公告分类 → 图标编码（对应 icons.ts 的 MESSAGE_ICON_DEFS）+ 配色类（与设计稿分色一致） */
const NOTICE_ICONS: Record<string, { code: string; cls: string }> = {
  HOLIDAY: { code: 'HOLIDAY', cls: 'ico-holiday' },
  APPOINTMENT: { code: 'APPOINTMENT', cls: 'ico-appoint' },
  RECRUITMENT: { code: 'RECRUITMENT', cls: 'ico-hire' },
  PROMOTION: { code: 'PROMOTION', cls: 'ico-rank' },
  DEPARTMENT: { code: 'DEPARTMENT', cls: 'ico-dept' },
  COMMENDATION: { code: 'COMMENDATION', cls: 'ico-praise' },
}
const WORK_ICONS: Record<string, { code: string; cls: string }> = {
  system: { code: 'system', cls: 'ico-system' },
  approval: { code: 'approval', cls: 'ico-approve' },
  remind: { code: 'remind', cls: 'ico-remind' },
  leave: { code: 'leave', cls: 'ico-approve' },
  overtime: { code: 'overtime', cls: 'ico-approve' },
  expense: { code: 'expense', cls: 'ico-approve' },
  pending: { code: 'pending', cls: 'ico-approve' },
  done: { code: 'done', cls: 'ico-result' },
  mine: { code: 'mine', cls: 'ico-remind' },
}

function iconMeta(item: import('@/services/worklist').WorkItem): { code: string; cls: string } {
  if (item.kind === 'notice' || item.noticeId) return NOTICE_ICONS[item.category] || { code: 'DEPARTMENT', cls: 'ico-dept' }
  const meta = WORK_ICONS[item.category]
  if (meta) return meta
  // 全部聚合：按真实来源 kind 兜底
  if (item.kind === 'todo') return { code: 'remind', cls: 'ico-remind' }
  if (item.kind === 'approval') return { code: 'approval', cls: 'ico-approve' }
  return { code: 'system', cls: 'ico-system' }
}
function iconCode(item: import('@/services/worklist').WorkItem): string { return iconMeta(item).code }
function iconClass(item: import('@/services/worklist').WorkItem): string { return iconMeta(item).cls }
function tagClass(item: import('@/services/worklist').WorkItem): string {
  if (item.kind === 'notice' || item.noticeId) return 'tag-' + (item.noticeIcon || 'dept')
  return 'tag-' + (item.category || 'other')
}

/** 解析 item.time（形如 YYYY-MM-DD HH:mm 或 MM-DD HH:mm）为日期部分与时刻部分 */
function parseTime(time: string): { date: string; hm: string } {
  const t = (time || '').trim()
  const m = t.match(/^(\d{4}-)?(\d{2}-\d{2})\s+(\d{2}:\d{2})/)
  if (m) return { date: m[1] ? `${m[1]}${m[2]}` : m[2], hm: m[3] }
  return { date: t.slice(0, 10), hm: '' }
}

/** 距今天数：0=今天，1=昨天，2~6=具体日期，≥7=更早 */
function daysAgo(dateStr: string): number {
  const m = (dateStr || '').match(/^(\d{4}-)?(\d{2})-(\d{2})$/)
  if (!m) return 999
  const now = new Date()
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  const year = m[1] ? Number(m[1]) : now.getFullYear()
  let d = new Date(year, Number(m[2]) - 1, Number(m[3]))
  // 无年份的 MM-DD 若落在未来，视为去年
  if (!m[1] && d.getTime() > today.getTime()) d = new Date(year - 1, Number(m[2]) - 1, Number(m[3]))
  return Math.round((today.getTime() - d.getTime()) / 86400000)
}

/** 分组标题：今天 / 昨天 / 具体日期（2~6 天）/ 更早（≥7 天） */
function groupLabel(dateStr: string): string {
  const d = daysAgo(dateStr)
  if (d <= 0) return '今天'
  if (d === 1) return '昨天'
  if (d <= 6) return dateStr.slice(-5)
  return '更早'
}

/** 列表项时间：今天/昨天只显示时刻，更早显示 MM-DD HH:mm */
function displayTime(item: import('@/services/worklist').WorkItem): string {
  const p = parseTime(item.time)
  if (daysAgo(p.date) <= 1) return p.hm
  return item.time
}

interface ItemGroup { label: string; items: import('@/services/worklist').WorkItem[] }

/**
 * 分组渲染：所有页签统一按「今天 / 昨天 / 具体日期（2~6 天）/ 更早（≥7 天）」归集；
 * 通知页签的置顶公告仍单独置顶一组。items 已按时间倒序，这里只做顺序归集，不重排。
 */
const groups = computed<ItemGroup[]>(() => {
  if (!items.value.length) return []
  const out: ItemGroup[] = []
  if (props.kind === 'notice') {
    const pinned = items.value.filter((i) => i.pinned)
    if (pinned.length) out.push({ label: '置顶', items: pinned })
  }
  const buckets = new Map<string, ItemGroup>()
  items.value
    .filter((i) => !(props.kind === 'notice' && i.pinned))
    .forEach((i) => {
      const label = groupLabel(parseTime(i.time).date)
      let g = buckets.get(label)
      if (!g) { g = { label, items: [] }; buckets.set(label, g); out.push(g) }
      g.items.push(i)
    })
  return out
})

const keywordModel = computed({
  get: () => keyword.value,
  set: (v: string) => setKeyword(v),
})

function onOpen(item: WorkItem) {
  // 通知公告：跳公告详情全屏页（后端打开即记读，返回富文本正文 + 附件）
  if (item.noticeId) {
    uni.navigateTo({
      url: `/pages/announcement-detail/index?id=${encodeURIComponent(item.noticeId)}`,
    })
    return
  }
  // 消息/待办（无移动端单据）：跳消息详情全屏页（设计稿：正文 + 单据卡片 + 标记已读/去审批）
  if (item.kind === 'message' || item.kind === 'todo') {
    uni.navigateTo({
      url: `/pages/message-detail/index?d=${encodeURIComponent(JSON.stringify(item))}`,
    })
    return
  }
  // 审批 tab 的真实单据：统一走审批详情全屏页（按 PC 版式渲染，可审批）
  if (item.kind === 'approval' && item.instanceId) {
    uni.navigateTo({
      url: `/pages/approval-detail/index?id=${encodeURIComponent(item.instanceId)}`,
    })
    return
  }
  uni.showToast({ title: `${item.title} · 即将接入`, icon: 'none' })
}

/** 审批详情里通过/驳回/撤回后刷新：消息/审批/全部页签都含审批项，需一并刷新；同步更新未读角标 */
const offApprovalChanged = on(EV_APPROVAL_CHANGED, () => {
  if (props.kind === 'approval' || props.kind === 'message' || props.kind === 'all') reload()
  void refreshMessageBadge()
})
/** 消息详情页标记已读后，列表与未读角标同步刷新 */
const offMessageRead = on(EV_MESSAGE_READ, () => {
  reload()
  void refreshMessageBadge()
})

onMounted(() => { reload() })
onUnmounted(() => { offApprovalChanged(); offMessageRead() })
// kind 切换（页面双 tab）时重置筛选并重新加载
watch(() => props.kind, () => {
  keyword.value = ''
  type.value = ''
  reload()
})

/** 全部已读：消息/待办/全部走后端 read-all；通知逐条打开详情记读（后端无批量端点） */
async function readAll(): Promise<void> {
  if (props.kind === 'notice') {
    const unreadNoticeIds = items.value.filter((i) => i.unread && i.noticeId).map((i) => i.noticeId as string)
    if (!unreadNoticeIds.length) {
      uni.showToast({ title: '没有未读通知', icon: 'none' })
      return
    }
    uni.showLoading({ title: '处理中' })
    try {
      await Promise.all(unreadNoticeIds.map((id) => fetchAnnouncementDetail(id).catch(() => undefined)))
      uni.hideLoading()
      uni.showToast({ title: '已全部标为已读', icon: 'success' })
      reload()
      void refreshMessageBadge()
    } catch {
      uni.hideLoading()
      uni.showToast({ title: '操作失败', icon: 'none' })
    }
    return
  }
  if (props.kind === 'approval') {
    uni.showToast({ title: '审批暂无未读标记', icon: 'none' })
    return
  }
  try {
    await readAllNotices()
    const hasTodo = props.kind === 'todo' || items.value.some((i) => i.kind === 'todo')
    items.value.forEach((i) => { if (i.unread) { i.unread = false; i.status = '已读' } })
    uni.showToast({
      title: hasTodo ? '消息已全部已读，待办需办理后清除' : '已全部标为已读',
      icon: 'none',
    })
    // 后端「全部已读」只清消息(kind=2)，待办(kind=1)须业务办结置读；重新拉列表并同步角标
    reload()
    void refreshMessageBadge()
  } catch {
    uni.showToast({ title: '操作失败', icon: 'none' })
  }
}

defineExpose({ loadMore, reload, readAll })
</script>

<style scoped>
.panel { background:var(--bg-page); }
.toolbar {
  position: -webkit-sticky;
  position: sticky;
  z-index: 10;
  background:var(--bg-card);
  padding: 20rpx 28rpx 8rpx;
  box-shadow: 0 2rpx 12rpx rgba(0, 0, 0, 0.04);
}
.search {
  display: flex; align-items: center; height: 72rpx;
  background:var(--bg-page); border-radius:12rpx; padding: 0 24rpx;
}
.search-icon { font-size: 34rpx; color:var(--text-5); margin-right: 12rpx; }
.search-input { flex: 1; font-size: 26rpx; color:var(--text-1); }
.ph { color:var(--text-5); }
.list { padding: 12rpx 28rpx 0; }
.date-group {
  font-size: 24rpx; color:var(--text-5); font-weight: 600;
  padding: 20rpx 4rpx 12rpx;
}
.group:first-child .date-group { padding-top: 8rpx; }
.item {
  position: relative; display: flex; align-items: center; gap: 20rpx;
  background:var(--bg-card); border-radius:var(--radius-card); padding: 24rpx 26rpx;
  margin-bottom: 20rpx; box-shadow: 0 4rpx 16rpx rgba(0,0,0,0.03);
  overflow: hidden;
}
.item.unread { background:var(--tint-brand); }
.item.unread::before {
  content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 6rpx;
  background:var(--primary);
}
.item-icon {
  width: 76rpx; height: 76rpx; border-radius:20rpx; flex: 0 0 76rpx;
  display: flex; align-items: center; justify-content: center;
}
.item-icon-img { width: 44rpx; height: 44rpx; }
.ico-approve { background:var(--tint-brand); color:var(--fg-brand); }
.ico-system  { background:var(--tint-purple); color:var(--fg-purple); }
.ico-result  { background:var(--tint-success); color:var(--fg-success); }
.ico-remind  { background:var(--tint-warn); color:var(--fg-warn); }
.ico-holiday { background:var(--tint-danger); color:var(--fg-danger); }
.ico-appoint { background:var(--tint-brand); color:var(--fg-brand); }
.ico-hire    { background:var(--tint-purple); color:var(--fg-purple); }
.ico-rank    { background:var(--tint-warn); color:var(--fg-warn); }
.ico-dept    { background:var(--tint-cyan); color:var(--fg-cyan); }
.ico-praise  { background:var(--tint-lime); color:var(--fg-lime); }
.item-main { flex: 1; min-width: 0; }
.item-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 12rpx; }
.title-line { display: flex; align-items: center; flex: 1; min-width: 0; gap: 8rpx; }
.pin {
  flex: 0 0 auto; font-size: 20rpx; padding: 2rpx 10rpx; border-radius:6rpx;
  background:var(--tint-danger); color:var(--fg-danger); font-weight: 600;
}
.title {
  font-size: 28rpx; font-weight: 600; color:var(--text-1);
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.msg-dot { flex: 0 0 14rpx; width: 14rpx; height: 14rpx; border-radius: 50%; background:var(--dot-unread); }
.time { flex: 0 0 auto; font-size: 22rpx; color:var(--text-5); margin-top: 4rpx; }
.summary { display: block; font-size: 24rpx; color:var(--text-4); margin-top: 10rpx; line-height: 1.5; }
.item-bottom { display: flex; align-items: center; gap: 14rpx; margin-top: 14rpx; }
.tag { font-size: 20rpx; padding: 4rpx 14rpx; border-radius:8rpx; color:var(--text-4); background:var(--bg-fill); }
.tag-approve, .tag-leave, .tag-overtime, .tag-expense, .tag-pending, .tag-appoint { color:var(--fg-brand); background:var(--tint-brand); }
.tag-system, .tag-hire { color:var(--fg-purple); background:var(--tint-purple); }
.tag-done, .tag-result, .tag-praise { color:var(--fg-success); background:var(--tint-success); }
.tag-remind, .tag-rank { color:var(--fg-warn); background:var(--tint-warn); }
.tag-holiday { color:var(--fg-danger); background:var(--tint-danger); }
.tag-dept, .tag-mine { color:var(--fg-cyan); background:var(--tint-cyan); }
.att-flag { font-size: 20rpx; color:var(--text-5); padding: 4rpx 10rpx; border:1rpx solid var(--line); border-radius:8rpx; }
.list-foot { text-align: center; font-size: 22rpx; color:var(--text-5); padding: 12rpx 0 0; }

.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 60vh; text-align: center; padding: 40rpx 0;
  font-size: 26rpx; color:var(--text-5);
}
.empty { display: flex; flex-direction: column; align-items: center; justify-content: center; }
.empty-big {
  width: 112rpx; height: 112rpx; border-radius:28rpx; background:var(--tint-brand);
  color:var(--primary); font-size: 44rpx; font-weight: 700;
  display: flex; align-items: center; justify-content: center;
}
.empty-title { margin-top: 28rpx; font-size: 28rpx; color:var(--text-2); }
.empty-sub { margin-top: 10rpx; font-size: 24rpx; color:var(--text-5); }
.error { color:var(--danger); }
.retry { text-decoration: underline; }
</style>
