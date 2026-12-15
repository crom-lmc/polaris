<template>
  <view class="panel">
    <view class="toolbar" :style="{ top: stickyTop || '0' }">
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
      <scroll-view class="filters" scroll-x>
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
          <view class="item-bottom">
            <text class="status">{{ item.status }}</text>
            <view v-if="feature.api" class="actions" @tap.stop>
              <text v-if="item.approvalInstanceId" class="action" @tap.stop="onApproval(item)">查看审批</text>
              <text v-if="canWithdraw(item)" class="action" @tap.stop="onWithdraw(item)">撤回</text>
              <text v-if="item.draft" class="action danger" @tap.stop="onDelete(item)">删除</text>
              <text class="detail-tip" @tap.stop="onOpen(item)">查看详情 ›</text>
            </view>
            <text v-else class="detail-tip">查看详情 ›</text>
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

    <DetailModal
      :visible="!!detail"
      :title="detail?.title || ''"
      :rows="detailRows"
      @close="detail = null"
    />
    <ApprovalDetailModal
      :visible="approvalVisible"
      :instance-id="approvalItem?.approvalInstanceId || ''"
      :can-withdraw="approvalItem ? canWithdraw(approvalItem) : false"
      @close="approvalVisible = false"
      @withdraw="approvalItem && onWithdraw(approvalItem)"
    />
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, type Ref } from 'vue'
import ApprovalDetailModal from '@/components/ApprovalDetailModal.vue'
import DetailModal, { type DetailRow } from '@/components/DetailModal.vue'
import { invalidateCache } from '@/core/network/api-client'
import { usePagedList, type PageData, type PageParams } from '@/shared/use-paged-list'
import { fetchFeatureRecords as fetchDemo, type FeatureRecord } from '@/services/demo-features'
import {
  deleteFeatureRecord,
  displayStatus,
  fetchFeatureRecords as fetchApi,
  withdrawApproval,
} from '@/services/business-api'
import { optionsOf, type FeatureDef } from '@/services/features'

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

const detail: Ref<FeatureRecord | null> = ref(null) as Ref<FeatureRecord | null>
const detailRows = computed<DetailRow[]>(() => {
  if (!detail.value) return []
  const rows: DetailRow[] = [
    { label: '单号', value: detail.value.id },
    { label: '类型', value: detail.value.categoryName },
    { label: '状态', value: displayStatus(props.feature.code, detail.value.status) },
    { label: '提交时间', value: detail.value.time },
  ]
  for (const field of props.feature.fields) {
    const raw = detail.value.values[field.key] || ''
    // select 字段存的是编码，详情按选项映射成中文 label
    const label = field.type === 'select'
      ? (optionsOf(field).find((o) => o.value === raw)?.label || raw)
      : raw
    rows.push({ label: field.label, value: label })
  }
  return rows
})

function onOpen(item: FeatureRecord) {
  detail.value = item
}

/** 审批实例状态 0 = 审批中，只有发起人能看到自己的单据，撤回由审批中心再校验一次。 */
function canWithdraw(item: FeatureRecord): boolean {
  return !!item.approvalInstanceId && item.approvalStatus === 0
}

const approvalVisible = ref(false)
const approvalItem: Ref<FeatureRecord | null> = ref(null) as Ref<FeatureRecord | null>
const acting = ref(false)

function onApproval(item: FeatureRecord) {
  approvalItem.value = item
  approvalVisible.value = true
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
        approvalVisible.value = false
        toast('已撤回')
      })
    },
  })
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
        if (detail.value?.id === item.id) detail.value = null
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

onMounted(() => { reload() })

defineExpose({ loadMore, reload })
</script>

<style scoped>
.panel { background: #f5f6f8; }
.toolbar {
  position: -webkit-sticky;
  position: sticky;
  z-index: 10;
  background: #fff;
  padding: 20rpx 28rpx 8rpx;
  box-shadow: 0 2rpx 12rpx rgba(0, 0, 0, 0.04);
}
.search {
  display: flex; align-items: center; height: 72rpx;
  background: #f5f6f8; border-radius: 12rpx; padding: 0 20rpx;
}
.search-icon { font-size: 32rpx; color: #9ca3af; margin-right: 12rpx; }
.search-input { flex: 1; font-size: 26rpx; color: #111827; }
.ph { color: #9ca3af; }
.filters { margin-top: 16rpx; white-space: nowrap; }
.filter-row { display: inline-flex; gap: 16rpx; padding-bottom: 12rpx; }
.filter {
  padding: 10rpx 26rpx; font-size: 24rpx; color: #6b7280;
  background: #f5f6f8; border-radius: 28rpx;
}
.filter.active { color: #fff; background: #2f54eb; }

.list { padding: 20rpx 28rpx 0; }
.item {
  background: #fff; border-radius: 16rpx; padding: 24rpx 26rpx;
  margin-bottom: 20rpx; box-shadow: 0 4rpx 16rpx rgba(0,0,0,0.03);
}
.item-top { display: flex; align-items: center; justify-content: space-between; }
.badge {
  font-size: 20rpx; padding: 6rpx 16rpx; border-radius: 20rpx;
  color: #2f54eb; background: #eef2ff;
}
.time { font-size: 22rpx; color: #9ca3af; }
.title { display: block; font-size: 28rpx; font-weight: 600; color: #111827; margin-top: 16rpx; }
.summary { display: block; font-size: 24rpx; color: #6b7280; margin-top: 8rpx; line-height: 1.5; }
.item-bottom { display: flex; align-items: center; justify-content: space-between; margin-top: 16rpx; }
.status { font-size: 22rpx; color: #13a8a8; }
.actions { display: flex; align-items: center; gap: 20rpx; }
.action { font-size: 22rpx; color: #6b7280; white-space: nowrap; }
.action.danger { color: #cf1322; }
.detail-tip { font-size: 22rpx; color: #2f54eb; white-space: nowrap; }
.list-foot { text-align: center; font-size: 22rpx; color: #9ca3af; padding: 12rpx 0 0; }

.state { text-align: center; padding: 100rpx 0; font-size: 26rpx; color: #9ca3af; }
.empty { display: flex; flex-direction: column; align-items: center; }
.empty-big {
  width: 112rpx; height: 112rpx; border-radius: 28rpx; background: #eef2ff;
  color: #2f54eb; font-size: 44rpx; font-weight: 700;
  display: flex; align-items: center; justify-content: center;
}
.empty-title { margin-top: 28rpx; font-size: 28rpx; color: #374151; }
.empty-sub { margin-top: 10rpx; font-size: 24rpx; color: #9ca3af; }
.error { color: #cf1322; }
.retry { text-decoration: underline; }
</style>
