<template>
  <view class="page">
    <view class="sticky-head">
      <view class="hero">
        <view class="hero-title">遇到问题？先在这里找答案</view>
        <view class="hero-sub">覆盖 IT / 行政 / HR 高频问题，关键词搜索可查全部知识</view>
        <view class="search-row">
          <text class="search-icon">搜</text>
          <input
            class="search-input"
            :value="keyword"
            type="text"
            confirm-type="search"
            placeholder="输入问题关键词，如 VPN、报销、门禁"
            placeholder-class="search-ph"
            @input="onInput"
            @confirm="reload"
          />
          <text v-if="keyword" class="search-clear" @tap="clearKeyword">清除</text>
        </view>
      </view>

      <view class="tabs">
        <view
          class="tab"
          :class="{ active: type === 'featured' }"
          @tap="setType('featured')"
        >常见问题</view>
        <view
          class="tab"
          :class="{ active: type === '' }"
          @tap="setType('')"
        >全部知识</view>
      </view>
    </view>

    <view v-if="loading && !items.length" class="state">正在加载知识…</view>
    <view v-else-if="error && !items.length" class="state error">
      <text>{{ error }}</text>
      <text class="retry" @tap="reload">点击重试</text>
    </view>
    <view v-else-if="empty" class="state">没有找到相关知识，换个关键词试试</view>

    <view v-else class="list">
      <view v-for="item in items" :key="item.id" class="faq-card">
        <view class="question-row" @tap="toggle(item.id)">
          <text class="question">{{ item.question }}</text>
          <text class="arrow" :class="{ open: expanded.includes(item.id) }">▾</text>
        </view>
        <view class="meta-row">
          <text v-if="item.featured === 1" class="badge">常见</text>
          <text class="catalog">{{ itemLabel(item.itemCode) }}</text>
          <text class="help-count">{{ item.helpCount || 0 }} 人觉得有帮助</text>
        </view>
        <view v-if="expanded.includes(item.id)" class="answer-wrap">
          <text class="answer" selectable>{{ item.answer }}</text>
          <view class="help-row">
            <text
              class="help-btn"
              :class="{ marked: marked.includes(item.id) }"
              @tap="markHelp(item)"
            >{{ marked.includes(item.id) ? '已反馈有帮助' : '这条有帮助' }}</text>
          </view>
        </view>
      </view>
    </view>

    <view v-if="loadingMore" class="state small">加载更多中…</view>
    <view v-else-if="finished && items.length" class="state small">已加载全部知识</view>
  </view>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { fetchFaqs, loadServiceCatalog, markFaqHelp, type FaqVO } from '@/services/business-api'
import { usePagedList } from '@/shared/use-paged-list'

const {
  items,
  keyword,
  type,
  loading,
  loadingMore,
  error,
  finished,
  empty,
  reload,
  loadMore,
  setKeyword,
  setType,
} = usePagedList<FaqVO>(fetchFaqs, { size: 10, debounce: 300 })

const expanded = ref<string[]>([])
const marked = ref<string[]>([])
const labels = ref<Record<string, string>>({})

// PC 默认展示常见问题；搜索时后端覆盖全部条目。
type.value = 'featured'

onMounted(async () => {
  await Promise.all([
    reload(),
    loadServiceCatalog()
      .then((catalog) => {
        const next: Record<string, string> = {}
        for (const row of catalog.items) next[row.value] = row.label
        labels.value = next
      })
      .catch(() => { /* 目录不可用时回退为通用标签，不影响知识列表 */ }),
  ])
})

function onInput(e: Event) {
  const value = (e as unknown as { detail?: { value?: string } }).detail?.value ?? ''
  setKeyword(String(value))
}

function clearKeyword() {
  setKeyword('')
}

function toggle(id: string) {
  const i = expanded.value.indexOf(id)
  if (i >= 0) expanded.value.splice(i, 1)
  else expanded.value.push(id)
}

function itemLabel(code?: string): string {
  return (code && labels.value[code]) || '服务知识'
}

async function markHelp(item: FaqVO) {
  if (marked.value.includes(item.id)) return
  try {
    await markFaqHelp(item.id)
    marked.value.push(item.id)
    item.helpCount = Number(item.helpCount || 0) + 1
    uni.showToast({ title: '感谢反馈', icon: 'success' })
  } catch (e) {
    uni.showToast({ title: (e as Error).message || '反馈失败', icon: 'none' })
  }
}

defineExpose({ loadMore, reload })
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding-bottom: 32rpx; }
/* 顶部搜索卡片与分类切换吸顶，列表滚动时始终可见 */
.sticky-head {
  position: sticky;
  top: var(--nav-total-height);
  z-index: 20;
  background:var(--bg-page);
  box-shadow: 0 6rpx 16rpx rgba(0,0,0,0.05);
}
.hero {
  background:var(--primary);
  padding: 44rpx 32rpx 40rpx; color:var(--on-accent);
}
.hero-title { font-size: 34rpx; font-weight: 600; }
.hero-sub { margin-top: 12rpx; font-size: 24rpx; opacity: 0.86; line-height: 1.5; }
.search-row {
  display: flex; align-items: center; margin-top: 28rpx;
  background:var(--bg-card); border-radius:var(--radius-card); padding: 0 24rpx; height: 76rpx;
}
.search-icon { font-size: 24rpx; color:var(--fg-brand); font-weight: 600; margin-right: 16rpx; }
.search-input { flex: 1; font-size: 26rpx; color:var(--text-1b); }
.search-ph { color:var(--text-5); }
.search-clear { font-size: 24rpx; color:var(--text-4); padding-left: 16rpx; }

.tabs { display: flex; padding: 16rpx 28rpx; gap: 16rpx; }
.tab {
  padding: 10rpx 28rpx; border-radius:16rpx; background:var(--bg-card);
  color:var(--text-4); font-size: 28rpx; border:2rpx solid var(--line);
}
.tab.active { background:var(--tint-brand); color:var(--primary); border-color:var(--line-brand); font-weight: 600; }

.list { padding: 16rpx 24rpx 0; }
.faq-card {
  background:var(--bg-card); border-radius:20rpx; padding: 26rpx 28rpx;
  margin-bottom: 18rpx; box-shadow: 0 4rpx 20rpx rgba(0,0,0,0.03);
}
.question-row { display: flex; align-items: flex-start; }
.question { flex: 1; font-size: 28rpx; font-weight: 600; color:var(--text-1); line-height: 1.55; }
.arrow { font-size: 26rpx; color:var(--text-5); margin-left: 16rpx; transition: transform .2s; }
.arrow.open { transform: rotate(180deg); }
.meta-row { display: flex; align-items: center; margin-top: 16rpx; gap: 14rpx; }
.badge {
  font-size: 20rpx; color:var(--fg-brand); background:var(--tint-brand);
  padding: 4rpx 12rpx; border-radius:20rpx;
}
.catalog { font-size: 22rpx; color:var(--text-4); }
.help-count { margin-left: auto; font-size: 22rpx; color:var(--text-5); }
.answer-wrap {
  margin-top: 20rpx; padding-top: 20rpx; border-top:2rpx solid var(--line);
}
.answer { display: block; font-size: 26rpx; color:var(--text-3); line-height: 1.75; }
.help-row { display: flex; justify-content: flex-end; margin-top: 20rpx; }
.help-btn {
  font-size: 24rpx; color:var(--fg-brand); border:2rpx solid var(--line-brand);
  padding: 10rpx 26rpx; border-radius:28rpx;
}
.help-btn.marked { color:var(--text-5); border-color:var(--line); }

.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 55vh; text-align: center; padding: 40rpx;
  color:var(--text-5); font-size: 26rpx;
}
.state.small {
  display: block; min-height: 0; padding: 24rpx 40rpx 40rpx; font-size: 22rpx;
}
.state.error { color:var(--fg-danger); }
.retry { display: block; margin-top: 16rpx; color:var(--fg-brand); }
</style>
