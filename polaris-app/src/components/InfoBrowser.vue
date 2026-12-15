<template>
  <view class="panel">
    <view class="toolbar">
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
        <view v-for="row in items" :key="row.id" class="item" @tap="onOpen(row)">
          <view class="item-top">
            <text class="title">{{ row.title }}</text>
            <text class="badge">{{ row.badge }}</text>
          </view>
          <text class="subtitle">{{ row.subtitle }}</text>
          <view class="item-bottom">
            <text class="time">{{ row.time }}</text>
            <text class="detail-tip">查看详情 ›</text>
          </view>
        </view>
        <view class="list-foot">
          <text v-if="loadingMore">加载更多…</text>
          <text v-else-if="finished">— 已加载全部 {{ total }} 条 —</text>
          <text v-else>上滑加载更多</text>
        </view>
      </template>
      <view v-else class="state empty">
        <text class="empty-big">查</text>
        <text class="empty-title">{{ keyword || type ? '没有匹配的结果' : '暂无数据' }}</text>
        <text class="empty-sub">{{ keyword || type ? '换个关键字或筛选条件试试' : '暂无数据' }}</text>
      </view>
      <view v-if="error" class="state error">{{ error }} · <text class="retry" @tap="reload">重试</text></view>
    </view>

    <DetailModal
      :visible="!!detail"
      :title="detail?.title || ''"
      :rows="detailRows"
      @close="detail = null"
    />
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, type Ref } from 'vue'
import DetailModal, { type DetailRow } from '@/components/DetailModal.vue'
import { usePagedList, type PageData, type PageParams } from '@/shared/use-paged-list'
import { fetchInfoRows as fetchDemo, findInfoRow, type InfoRow } from '@/services/demo-features'
import { fetchInfoRows as fetchApi, fetchPayslipDetail } from '@/services/business-api'
import type { FeatureDef } from '@/services/features'

const props = defineProps<{ feature: FeatureDef }>()
const kind = props.feature.infoKind ?? 'payslip'

function fetchRows(params: PageParams): Promise<PageData<InfoRow>> {
  return props.feature.api
    ? fetchApi(kind, params)
    : fetchDemo(kind, params)
}

const {
  items, keyword, type, total, loading, loadingMore, error, finished, empty,
  reload, loadMore, setType, setKeyword,
} = usePagedList<InfoRow>(fetchRows)

const keywordModel = computed({
  get: () => keyword.value,
  set: (v: string) => setKeyword(v),
})
const detail: Ref<InfoRow | null> = ref(null) as Ref<InfoRow | null>
const detailRows: Ref<DetailRow[]> = ref([]) as Ref<DetailRow[]>

async function onOpen(row: InfoRow) {
  detail.value = row
  // 真实工资条：列表不带金额，点击时按 id 拉明细；其余信息类沿用列表内嵌 fields
  if (props.feature.api && kind === 'payslip') {
    detailRows.value = []
    try {
      detailRows.value = await fetchPayslipDetail(row.id)
    } catch (e) {
      uni.showToast({ title: (e as Error)?.message || '详情加载失败', icon: 'none' })
    }
  } else {
    const full = props.feature.api ? row : findInfoRow(kind, row.id) || row
    detailRows.value = full.fields || []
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
  top: 0;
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
.title { font-size: 28rpx; font-weight: 600; color: #111827; }
.badge {
  font-size: 20rpx; padding: 6rpx 16rpx; border-radius: 20rpx;
  color: #13a8a8; background: #e8fbf8;
}
.subtitle { display: block; font-size: 24rpx; color: #6b7280; margin-top: 10rpx; }
.item-bottom { display: flex; align-items: center; justify-content: space-between; margin-top: 16rpx; }
.time { font-size: 22rpx; color: #9ca3af; }
.detail-tip { font-size: 22rpx; color: #2f54eb; }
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
