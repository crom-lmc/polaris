<template>
  <view class="panel">
    <!-- 搜索 + 类型过滤 -->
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
      <scroll-view class="filters" scroll-x>
        <view class="filter-row">
          <view
            v-for="f in filters"
            :key="f.value"
            class="filter"
            :class="{ active: type === f.value }"
            @tap="setType(f.value)"
          >{{ f.label }}</view>
        </view>
      </scroll-view>
    </view>

    <!-- 列表 -->
    <view class="list">
      <view v-if="loading" class="state">加载中…</view>
      <template v-else-if="!empty">
        <view v-for="item in items" :key="item.id" class="item" @tap="onOpen(item)">
          <view class="item-top">
            <text class="badge" :class="'badge-' + item.category">{{ item.categoryName }}</text>
            <text class="time">{{ item.time }}</text>
          </view>
          <text class="title">{{ item.title }}</text>
          <text class="summary">{{ item.summary }}</text>
          <view class="item-bottom">
            <text class="status">{{ item.status }}</text>
            <text v-if="item.unread" class="unread">未读</text>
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
        <text class="empty-title">{{ keyword || type ? '没有匹配的内容' : '暂无内容' }}</text>
        <text class="empty-sub">{{ keyword || type ? '换个关键字或筛选条件试试' : '有新的内容会显示在这里' }}</text>
      </view>
      <view v-if="error" class="state error">{{ error }} · <text class="retry" @tap="reload">重试</text></view>
    </view>

    <!-- 消息详情弹窗：点击消息即标记已读并展示正文 -->
    <view v-if="messageDetail" class="mask" @tap="messageDetail = null">
      <view class="dialog" @tap.stop>
        <view class="dialog-head">
          <text class="badge" :class="'badge-' + messageDetail.category">{{ messageDetail.categoryName }}</text>
          <text class="dialog-time">{{ messageDetail.time }}</text>
        </view>
        <text class="dialog-title">{{ messageDetail.title }}</text>
        <text class="dialog-body">{{ messageDetail.summary }}</text>
        <view class="dialog-foot">
          <text class="dialog-status">{{ messageDetail.status }}</text>
          <view class="dialog-ok" @tap.stop="messageDetail = null">知道了</view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { usePagedList } from '@/shared/use-paged-list'
import { on, EV_APPROVAL_CHANGED } from '@/shared/bus'
import { fetchWorkList, markMessageRead, workFilters, type WorkKind, type WorkItem } from '@/services/worklist'
import { isMobileApprovalBiz } from '@/services/business-api'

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
  message: '搜索消息标题或内容',
  todo: '搜索待办标题或发起人',
  approval: '搜索审批标题或发起人',
}
const searchHint = computed(() => SEARCH_HINTS[props.kind] || '搜索关键词')

const filters = computed(() => workFilters[props.kind])
const keywordModel = computed({
  get: () => keyword.value,
  set: (v: string) => setKeyword(v),
})

/** 当前展示的消息详情；有值时展示弹窗 */
const messageDetail = ref<WorkItem | null>(null)

function onOpen(item: WorkItem) {
  // 消息：标记已读并弹窗展示正文（消息均为演示数据，不涉及单据详情）
  if (item.kind === 'message') {
    markMessageRead(item.id)
    item.unread = false
    item.status = '已读'
    messageDetail.value = item
    return
  }
  // 审批 tab 的真实单据：统一走审批详情全屏页（按 PC 版式渲染，可审批）
  if (item.kind === 'approval' && item.instanceId) {
    uni.navigateTo({
      url: `/pages/approval-detail/index?id=${encodeURIComponent(item.instanceId)}`,
    })
    return
  }
  // 待办 tab：已接入移动端的审批业务（请假/加班/报销/服务台）跳对应单据详情，
  // 未接入的（系统通知/提醒/调岗/会议室等）继续提示「即将接入」
  if (item.kind === 'todo' && item.instanceId && isMobileApprovalBiz(item.bizType)) {
    uni.navigateTo({
      url: `/pages/approval-detail/index?id=${encodeURIComponent(item.instanceId)}`,
    })
    return
  }
  uni.showToast({ title: `${item.title} · 即将接入`, icon: 'none' })
}

/** 审批详情里通过/驳回/撤回后通知列表刷新（审批 tab 走真实接口） */
const offApprovalChanged = on(EV_APPROVAL_CHANGED, () => {
  if (props.kind === 'approval') reload()
})

onMounted(() => { reload() })
onUnmounted(() => { offApprovalChanged() })
// kind 切换（页面双 tab）时重置筛选并重新加载
watch(() => props.kind, () => {
  keyword.value = ''
  type.value = ''
  reload()
})

defineExpose({ loadMore, reload })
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
  background:var(--bg-page); border-radius:12rpx; padding: 0 20rpx;
}
.search-icon { font-size: 32rpx; color:var(--text-5); margin-right: 12rpx; }
.search-input { flex: 1; font-size: 26rpx; color:var(--text-1); }
.ph { color:var(--text-5); }
.filters { margin-top: 16rpx; white-space: nowrap; }
.filter-row { display: inline-flex; gap: 16rpx; padding-bottom: 12rpx; }
.filter {
  padding: 10rpx 26rpx; font-size: 24rpx; color:var(--text-4);
  background:var(--bg-page); border-radius:28rpx;
}
.filter.active { color:#fff; background:#2f54eb; }

.list { padding: 20rpx 28rpx 0; }
.item {
  background:var(--bg-card); border-radius:16rpx; padding: 24rpx 26rpx;
  margin-bottom: 20rpx; box-shadow: 0 4rpx 16rpx rgba(0,0,0,0.03);
}
.item-top { display: flex; align-items: center; justify-content: space-between; }
.badge {
  font-size: 20rpx; padding: 6rpx 16rpx; border-radius:20rpx;
  color:#2f54eb; background:var(--tint-brand);
}
.badge-leave, .badge-system, .badge-pending { color:#2f54eb; background:var(--tint-brand); }
.badge-overtime, .badge-remind, .badge-done { color:#722ed1; background:var(--tint-purple); }
.badge-expense, .badge-approval, .badge-mine { color:#fa8c16; background:var(--tint-warn); }
.badge-other { color:var(--text-4); background:var(--bg-fill); }
.time { font-size: 22rpx; color:var(--text-5); }
.title { display: block; font-size: 28rpx; font-weight: 600; color:var(--text-1); margin-top: 16rpx; }
.summary { display: block; font-size: 24rpx; color:var(--text-4); margin-top: 8rpx; line-height: 1.5; }
.item-bottom { display: flex; align-items: center; gap: 16rpx; margin-top: 16rpx; }
.status { font-size: 22rpx; color:var(--text-5); }
.unread { font-size: 20rpx; color:#cf1322; background:var(--tint-danger); padding: 4rpx 12rpx; border-radius:16rpx; }
.list-foot { text-align: center; font-size: 22rpx; color:var(--text-5); padding: 12rpx 0 0; }

.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 60vh; text-align: center; padding: 40rpx 0;
  font-size: 26rpx; color:var(--text-5);
}
.empty { display: flex; flex-direction: column; align-items: center; justify-content: center; }
.empty-big {
  width: 112rpx; height: 112rpx; border-radius:28rpx; background:var(--tint-brand);
  color:#2f54eb; font-size: 44rpx; font-weight: 700;
  display: flex; align-items: center; justify-content: center;
}
.empty-title { margin-top: 28rpx; font-size: 28rpx; color:var(--text-2); }
.empty-sub { margin-top: 10rpx; font-size: 24rpx; color:var(--text-5); }
.error { color:#cf1322; }
.retry { text-decoration: underline; }

/* 消息详情弹窗 */
.mask {
  position: fixed; left: 0; top: 0; right: 0; bottom: 0; z-index: 100;
  background:rgba(0, 0, 0, 0.45);
  display: flex; align-items: center; justify-content: center;
  padding: 0 48rpx;
}
.dialog {
  width: 100%; max-width: 640rpx; background:var(--bg-card); border-radius:20rpx;
  padding: 36rpx 32rpx 28rpx; box-shadow: 0 12rpx 48rpx rgba(0,0,0,0.16);
}
.dialog-head { display: flex; align-items: center; justify-content: space-between; }
.dialog-time { font-size: 22rpx; color:var(--text-5); }
.dialog-title { display: block; font-size: 32rpx; font-weight: 600; color:var(--text-1); margin-top: 24rpx; }
.dialog-body {
  display: block; font-size: 27rpx; color:var(--text-3); line-height: 1.7;
  margin-top: 20rpx; padding: 20rpx; background:var(--bg-page); border-radius:12rpx;
}
.dialog-foot {
  display: flex; align-items: center; justify-content: space-between; margin-top: 32rpx;
}
.dialog-status { font-size: 22rpx; color:var(--text-5); }
.dialog-ok {
  min-width: 160rpx; text-align: center; padding: 16rpx 0;
  font-size: 26rpx; color:#fff; background:#2f54eb; border-radius:40rpx;
}
</style>
