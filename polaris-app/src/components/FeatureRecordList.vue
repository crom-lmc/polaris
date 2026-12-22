<template>
  <view class="panel">
    <view
      class="toolbar"
      :class="{ 'no-filters': !feature.filters.length }"
      :style="{ top: stickyTop || 'var(--nav-total-height)' }"
    >
      <view class="search">
        <text class="search-icon">⌕</text>
        <input
          class="search-input"
          v-model="keywordModel"
          :placeholder="feature.searchHint || '搜索关键词'"
          placeholder-class="ph"
          confirm-type="search"
        />
      </view>
      <scroll-view v-if="feature.filters.length" class="filters" scroll-x>
        <view class="filter-row">
          <view
            v-for="f in feature.filters"
            :key="f.value"
            class="filter"
            :class="{ active: type === f.value }"
            @tap="setType(f.value)"
          >{{ f.label }}</view>
        </view>
      </scroll-view>
    </view>

    <view class="list">
      <view v-if="loading" class="state">加载中…</view>
      <template v-else-if="!empty">
        <view v-for="item in items" :key="item.id" class="item" @tap="onOpen(item)">
          <view class="item-top">
            <text class="badge">{{ item.categoryName }}</text>
            <text class="time">{{ item.time }}</text>
          </view>
          <text class="title">{{ item.title }}</text>
          <text class="summary">{{ item.summary }}</text>
          <text v-if="item.no" class="bill-no">{{ item.no }}</text>
          <view class="item-bottom">
            <text class="status">{{ item.status }}</text>
            <view v-if="feature.api" class="actions" @tap.stop>
              <text v-if="item.approvalInstanceId" class="action" @tap.stop="onApproval(item)">查看审批</text>
              <text v-if="canWithdraw(item)" class="action" @tap.stop="onWithdraw(item)">撤回审批</text>
              <text v-if="canEdit(item)" class="action" @tap.stop="onEdit(item)">编辑</text>
              <text v-if="item.draft" class="action danger" @tap.stop="onDelete(item)">删除</text>
              <text class="detail-tip" @tap.stop="onOpen(item)">查看 ›</text>
            </view>
            <text v-else class="detail-tip" @tap.stop="onOpen(item)">查看 ›</text>
          </view>
        </view>
        <view class="list-foot">
          <text v-if="loadingMore">加载更多…</text>
          <text v-else-if="finished">— 已加载全部 {{ total }} 条 —</text>
          <text v-else>上滑加载更多</text>
        </view>
      </template>
      <view v-else class="state empty">
        <text class="empty-big">单</text>
        <text class="empty-title">{{ keyword || type ? '没有匹配的记录' : '暂无记录' }}</text>
        <text class="empty-sub">{{ keyword || type ? '换个关键字或筛选条件试试' : '发起申请后会显示在这里' }}</text>
      </view>
      <view v-if="error" class="state error">{{ error }} · <text class="retry" @tap="reload">重试</text></view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { invalidateCache } from '@/core/network/api-client'
import { putRecord } from '@/services/record-store'
import { on, EV_APPROVAL_CHANGED } from '@/shared/bus'
import { usePagedList, type PageData, type PageParams } from '@/shared/use-paged-list'
import { fetchFeatureRecords as fetchDemo, type FeatureRecord } from '@/services/demo-features'
import {
  deleteFeatureRecord,
  fetchFeatureRecords as fetchApi,
  withdrawApproval,
  isEditableRecord,
} from '@/services/business-api'
import type { FeatureDef } from '@/services/features'

const props = defineProps<{ feature: FeatureDef; stickyTop?: string }>()

function fetchRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  return props.feature.api
    ? fetchApi(props.feature.code, params)
    : fetchDemo(props.feature.code, params)
}

const {
  items, keyword, type, total, loading, loadingMore, error, finished, empty,
  reload, loadMore, setType, setKeyword,
} = usePagedList<FeatureRecord>(fetchRecords)

const keywordModel = computed({
  get: () => keyword.value,
  set: (v: string) => setKeyword(v),
})

/** 详情改全屏页：先把记录（含原始编码值）存入缓存，URL 只传 id。 */
function onOpen(item: FeatureRecord) {
  putRecord({ ...item, featureCode: props.feature.code }, props.feature.code)
  uni.navigateTo({ url: `/pages/record-detail/index?id=${encodeURIComponent(item.id)}` })
}

/** 审批实例状态 0 = 审批中，只有发起人能看到自己的单据，撤回由审批中心再校验一次。 */
function canWithdraw(item: FeatureRecord): boolean {
  return !!item.approvalInstanceId && item.approvalStatus === 0
}

const acting = ref(false)

/** 审批详情改为全屏页面打开，字段展示与 PC 端审批抽屉一致。 */
function onApproval(item: FeatureRecord) {
  if (!item.approvalInstanceId) return
  uni.navigateTo({
    url: `/pages/approval-detail/index?id=${encodeURIComponent(item.approvalInstanceId)}`,
  })
}

function toast(message: string) {
  uni.showToast({ title: message, icon: 'none' })
}

function onWithdraw(item: FeatureRecord) {
  if (acting.value || !item.approvalInstanceId) return
  uni.showModal({
    title: '撤回申请',
    content: '撤回后本次审批流程终止，确认继续？',
    success: (res) => {
      if (!res.confirm) return
      void runAction(item, async () => {
        await withdrawApproval(item.approvalInstanceId as string)
        toast('已撤回')
      })
    },
  })
}

/** 草稿/驳回/撤销单可编辑重提：离职走专用面板，其余走通用编辑页 */
function canEdit(item: FeatureRecord): boolean {
  return isEditableRecord(props.feature.code, item.rawStatus, item.draft)
}
function onEdit(item: FeatureRecord) {
  putRecord({ ...item, featureCode: props.feature.code }, props.feature.code)
  if (props.feature.code === 'resign') {
    uni.navigateTo({ url: `/pages/feature/index?code=resign&editId=${encodeURIComponent(item.id)}` })
  } else {
    uni.navigateTo({ url: `/pages/record-edit/index?id=${encodeURIComponent(item.id)}` })
  }
}

function onDelete(item: FeatureRecord) {
  if (acting.value || !item.draft) return
  uni.showModal({
    title: '删除草稿',
    content: '草稿删除后不可恢复，确认删除？',
    success: (res) => {
      if (!res.confirm) return
      void runAction(item, async () => {
        await deleteFeatureRecord(props.feature.code, item.id)
        toast('已删除')
      })
    },
  })
}

/** 写操作后必须清 GET 缓存，否则 reload 会命中旧列表，看起来「没生效」。 */
async function runAction(item: FeatureRecord, action: () => Promise<void>) {
  acting.value = true
  try {
    await action()
    invalidateCache()
    reload()
  } catch (e) {
    toast((e as Error)?.message || '操作失败')
  } finally {
    acting.value = false
  }
}

/** 详情页撤回后通知本组件刷新，避免返回时列表还显示旧的审批中状态。 */
const offApprovalChanged = on(EV_APPROVAL_CHANGED, () => {
  invalidateCache()
  reload()
})

onMounted(() => { reload() })
onUnmounted(() => { offApprovalChanged() })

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
.toolbar.no-filters { padding-bottom: 20rpx; }
.search {
  display: flex; align-items: center; height: 72rpx;
  background:var(--bg-page); border-radius:12rpx; padding: 0 24rpx;
}
.search-icon { font-size: 34rpx; color:var(--text-5); margin-right: 12rpx; }
.search-input { flex: 1; font-size: 26rpx; color:var(--text-1); }
.ph { color:var(--text-5); }
.filters { margin-top: 16rpx; white-space: nowrap; }
.filter-row { display: inline-flex; gap: 16rpx; padding-bottom: 12rpx; }
.filter {
  padding: 10rpx 26rpx; font-size: 24rpx; color:var(--text-4);
  background:var(--bg-page); border-radius:28rpx;
}
.filter.active { color:var(--on-accent); background:var(--primary); }

.list { padding: 20rpx 28rpx 0; }
.item {
  background:var(--bg-card); border-radius:var(--radius-card); padding: 24rpx 26rpx;
  margin-bottom: 20rpx; box-shadow: 0 4rpx 16rpx rgba(0,0,0,0.03);
}
.item-top { display: flex; align-items: center; justify-content: space-between; }
.badge {
  font-size: 20rpx; padding: 6rpx 16rpx; border-radius:20rpx;
  color:var(--primary); background:var(--tint-brand);
}
.time { font-size: 22rpx; color:var(--text-5); }
.title { display: block; font-size: 28rpx; font-weight: 600; color:var(--text-1); margin-top: 16rpx; }
.summary { display: block; font-size: 24rpx; color:var(--text-4); margin-top: 8rpx; line-height: 1.5; }
.bill-no { display: block; font-size: 22rpx; color:var(--text-5); margin-top: 8rpx; }
.item-bottom { display: flex; align-items: center; justify-content: space-between; margin-top: 16rpx; }
.status { font-size: 22rpx; color:var(--fg-success); }
.actions { display: flex; align-items: center; gap: 20rpx; }
.action { font-size: 22rpx; color:var(--text-4); white-space: nowrap; }
.action.danger { color:var(--danger); }
.detail-tip { font-size: 22rpx; color:var(--primary); white-space: nowrap; }
.list-foot { text-align: center; font-size: 22rpx; color:var(--text-5); padding: 12rpx 0 0; }

/* 空态填满「导航栏 + 页签 + 搜索栏」之后的剩余空间，不叠加撑出一屏导致滚动条 */
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: calc(100vh - var(--nav-total-height, 64px) - 250rpx);
  text-align: center; padding: 40rpx 0;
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
