<template>
  <view class="panel">
    <view class="toolbar">
      <view class="toolbar-row">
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
        <!-- 工资条：年份选择器放右侧，默认今年；年份来自后端可见数据 -->
        <picker
          v-if="isPayslip"
          class="year-picker"
          mode="selector"
          :range="yearOptions"
          :value="yearIndex"
          @change="onYearChange"
        >
          <view class="year-picker-inner">{{ selectedYear }} 年<text class="year-caret">▾</text></view>
        </picker>
      </view>
      <!-- 通讯录：下拉选择组织树；其它信息类保留横向过滤器 -->
      <OrgTreePicker
        v-if="kind === 'contacts'"
        :nodes="orgTree"
        :model-value="selectedOrgId"
        @update:model-value="onOrgChange"
      />
      <scroll-view v-else-if="!isPayslip && feature.filters.length" class="filters" scroll-x>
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
          <text v-if="kind === 'contacts' && (row.empNo || row.mobile)" class="contact-line">
            工号 {{ row.empNo || '—' }}　手机 {{ row.mobile || '—' }}
          </text>
          <view class="item-bottom">
            <text class="time">{{ row.time }}</text>
            <text class="detail-tip">查看 ›</text>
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

  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { usePagedList, type PageData, type PageParams } from '@/shared/use-paged-list'
import { fetchInfoRows as fetchDemo, findInfoRow, type InfoRow } from '@/services/demo-features'
import {
  fetchInfoRows as fetchApi, fetchOrgTree, fetchPayslipDetail, fetchPayslipYears, type OrgTreeNode,
} from '@/services/business-api'
import OrgTreePicker from '@/components/OrgTreePicker.vue'
import { putInfoDetail } from '@/services/info-store'
import type { FeatureDef } from '@/services/features'

const props = defineProps<{ feature: FeatureDef }>()
const kind = props.feature.infoKind ?? 'payslip'
const isPayslip = kind === 'payslip' && !!props.feature.api
const currentYear = String(new Date().getFullYear())
const yearOptions = ref<string[]>([currentYear])
const selectedYear = computed(() => type.value || currentYear)
const yearIndex = computed(() => Math.max(0, yearOptions.value.indexOf(selectedYear.value)))

function onYearChange(e: { detail: { value: number } }) {
  const year = yearOptions.value[Number(e?.detail?.value ?? 0)]
  if (year) setType(year)
}

/** 通讯录组织树筛选：选中节点（含子树）按 orgId 下推后端 */
const orgTree = ref<OrgTreeNode[]>([])
const selectedOrgId = ref('')

function fetchRows(params: PageParams): Promise<PageData<InfoRow>> {
  return props.feature.api
    ? fetchApi(kind, params, selectedOrgId.value || undefined)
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
async function onOpen(row: InfoRow) {
  let rows: Array<{ label: string; value: string }> = []
  // 真实工资条：列表不带金额，点击时按 id 拉明细；其余信息类沿用列表内嵌 fields
  if (props.feature.api && kind === 'payslip') {
    try {
      rows = await fetchPayslipDetail(row.id)
    } catch (e) {
      uni.showToast({ title: (e as Error)?.message || '详情加载失败', icon: 'none' })
      return
    }
  } else {
    const full = props.feature.api ? row : findInfoRow(kind, row.id) || row
    rows = full.fields || []
  }
  // 详情改全屏页：明细存入内存，URL 只传 id
  putInfoDetail({ id: row.id, title: row.title, rows })
  uni.navigateTo({ url: `/pages/info-detail/index?id=${encodeURIComponent(row.id)}` })
}

function onOrgChange(orgId: string) {
  selectedOrgId.value = orgId
  reload()
}

onMounted(() => {
  if (isPayslip) {
    // 默认查今年，年份选项取后端可见年份；接口异常时至少保留今年
    type.value = currentYear
    fetchPayslipYears().then((years) => {
      const next = Array.from(new Set([currentYear, ...(years || [])]))
        .filter((y) => /^\d{4}$/.test(y)).sort((a, b) => b.localeCompare(a))
      if (next.length) yearOptions.value = next
    }).catch(() => { /* 年份接口异常时保留今年 */ })
  }
  reload()
  if (kind === 'contacts' && props.feature.api) {
    fetchOrgTree().then((tree) => { orgTree.value = tree }).catch(() => { /* 树不可用时下拉显示空态 */ })
  }
})

defineExpose({ loadMore, reload })
</script>

<style scoped>
.panel { background:var(--bg-page); padding-bottom: 28rpx; }
.toolbar {
  position: -webkit-sticky;
  position: sticky;
  top: var(--nav-total-height);
  z-index: 10;
  background:var(--bg-card);
  padding: 20rpx 28rpx 8rpx;
  box-shadow: 0 2rpx 12rpx rgba(0, 0, 0, 0.04);
}
.toolbar-row { display: flex; align-items: center; gap: 16rpx; }
.search {
  flex: 1; min-width: 0;
  display: flex; align-items: center; height: 72rpx;
  background:var(--bg-page); border-radius:12rpx; padding: 0 20rpx;
}
.year-picker {
  flex: 0 0 auto; height: 72rpx; display: flex; align-items: center;
  padding: 0 20rpx; background:var(--bg-page); border-radius:12rpx;
}
.year-picker-inner { font-size: 26rpx; color:var(--text-1); white-space: nowrap; }
.year-caret { margin-left: 8rpx; font-size: 22rpx; color:var(--text-4); }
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
.title { font-size: 28rpx; font-weight: 600; color:var(--text-1); }
.badge {
  font-size: 20rpx; padding: 6rpx 16rpx; border-radius:20rpx;
  color:#13a8a8; background:var(--tint-success);
}
.subtitle { display: block; font-size: 24rpx; color:var(--text-4); margin-top: 10rpx; line-height: 1.5; }
.contact-line { display: block; font-size: 23rpx; color:var(--text-4); margin-top: 8rpx; }
.item-bottom { display: flex; align-items: center; justify-content: space-between; margin-top: 16rpx; }
.time { font-size: 22rpx; color:var(--text-5); }
.detail-tip { font-size: 22rpx; color:#2f54eb; }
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
</style>
