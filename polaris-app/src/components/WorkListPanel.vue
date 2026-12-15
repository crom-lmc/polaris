<template>
  <view class="panel">
    <!-- 搜索 + 类型过滤 -->
    <view class="toolbar" :style="{ top: stickyTop || '0' }">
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
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, watch } from 'vue'
import { usePagedList } from '@/shared/use-paged-list'
import { fetchWorkList, workFilters, type WorkKind, type WorkItem } from '@/services/worklist'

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

function onOpen(item: WorkItem) {
  uni.showToast({ title: `${item.title} · 即将接入`, icon: 'none' })
}

onMounted(() => { reload() })
// kind 切换（页面双 tab）时重置筛选并重新加载
watch(() => props.kind, () => {
  keyword.value = ''
  type.value = ''
  reload()
})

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
.badge-leave, .badge-system, .badge-pending { color: #2f54eb; background: #eef2ff; }
.badge-overtime, .badge-remind, .badge-done { color: #722ed1; background: #f3f0ff; }
.badge-expense, .badge-approval, .badge-mine { color: #fa8c16; background: #fff7e6; }
.badge-other { color: #6b7280; background: #f3f4f6; }
.time { font-size: 22rpx; color: #9ca3af; }
.title { display: block; font-size: 28rpx; font-weight: 600; color: #111827; margin-top: 16rpx; }
.summary { display: block; font-size: 24rpx; color: #6b7280; margin-top: 8rpx; line-height: 1.5; }
.item-bottom { display: flex; align-items: center; gap: 16rpx; margin-top: 16rpx; }
.status { font-size: 22rpx; color: #9ca3af; }
.unread { font-size: 20rpx; color: #cf1322; background: #fef2f2; padding: 4rpx 12rpx; border-radius: 16rpx; }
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
