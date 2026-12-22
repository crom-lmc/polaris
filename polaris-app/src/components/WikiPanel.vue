<template>
  <view class="page">
    <view class="sticky-head">
      <view class="hero">
        <view class="hero-title">{{ mode === 'browse' ? '知识库' : '我的收藏' }}</view>
        <view class="hero-sub">{{ mode === 'browse' ? '公开知识与授权知识，一站检索' : '收藏、点赞与发布的知识，随时回顾' }}</view>
        <view class="tabs">
          <view
            v-for="t in tabs"
            :key="t.value"
            class="tab"
            :class="{ active: type === t.value }"
            @tap="setType(t.value)"
          >{{ t.label }}</view>
        </view>
        <view class="search-row">
          <text class="search-icon">搜</text>
          <input
            class="search-input"
            :value="keyword"
            type="text"
            confirm-type="search"
            :placeholder="mode === 'browse' ? '搜索标题或摘要' : '搜索标题'"
            placeholder-class="search-ph"
            @input="onInput"
            @confirm="reload"
          />
          <text v-if="keyword" class="search-clear" @tap="clearKeyword">清除</text>
        </view>
      </view>

      <!-- 知识分类：与组织通讯录同款树形下拉（单层树，可扩展多级） -->
      <OrgTreePicker
        v-if="mode === 'browse'"
        class="cat-picker"
        :nodes="categoryTree"
        :model-value="category"
        title="选择知识分类"
        root-label="全部分类"
        icon="📚"
        empty-text="知识分类加载中或不可用"
        @update:model-value="setCategory"
      />
    </view>

    <view v-if="loading && !items.length" class="state">正在加载知识…</view>
    <view v-else-if="error && !items.length" class="state error">
      <text>{{ error }}</text>
      <text class="retry" @tap="reload">点击重试</text>
    </view>
    <view v-else-if="empty" class="state">{{ mode === 'browse' ? '没有找到相关知识，换个关键词试试' : '这里还没有知识' }}</view>

    <view v-else class="list">
      <view v-for="item in items" :key="item.id" class="card" @tap="open(item.id)">
        <text class="card-title">{{ item.title || '未命名知识' }}</text>
        <text v-if="briefOf(item)" class="card-brief">{{ briefOf(item) }}</text>
        <view class="card-meta">
          <text v-if="categoryText(item)" class="badge">{{ categoryText(item) }}</text>
          <text v-if="item.spaceName" class="meta-space">{{ item.spaceName }}</text>
          <text class="meta-time">{{ shortTime(item.updatedAt) }}</text>
        </view>
        <view class="card-foot">
          <text v-if="item.authorName" class="meta-author">{{ item.authorName }}</text>
          <text v-if="item.viewCount" class="meta-views">浏览 {{ item.viewCount }}</text>
        </view>
      </view>
    </view>

    <view v-if="loadingMore" class="state small">加载更多中…</view>
    <view v-else-if="finished && items.length" class="state small">已加载全部</view>

  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  fetchWikiBrowseArticles, fetchWikiFavorites, loadWikiCategories,
  wikiCategoryText,
  type WikiArticle, type WikiFavorite, type DictOption, type OrgTreeNode,
} from '@/services/business-api'
import { wikiPlainText } from '@/services/wiki-content'
import { usePagedList } from '@/shared/use-paged-list'
import { on, EV_WIKI_CHANGED } from '@/shared/bus'
import OrgTreePicker from '@/components/OrgTreePicker.vue'

const props = withDefaults(defineProps<{ mode: 'browse' | 'favorite' }>(), { mode: 'browse' })

type WikiRow = WikiArticle & Partial<WikiFavorite>

const tabs = computed(() => props.mode === 'browse'
  ? [{ value: 'public', label: '公开知识' }, { value: 'scoped', label: '授权知识' }]
  : [{ value: 'favorite', label: '我的收藏' }, { value: 'like', label: '我点赞的' }, { value: 'published', label: '我发布的' }],
)

const categories = ref<DictOption[]>([])

const {
  items, keyword, type, loading, loadingMore, error, finished, empty,
  reload, loadMore, setKeyword, setType,
} = usePagedList<WikiRow>(
  (p) => props.mode === 'browse'
    ? fetchWikiBrowseArticles({
        view: (p.type || 'public') as 'public' | 'scoped',
        keyword: p.keyword || undefined,
        category: category.value || undefined,
        current: p.page,
        size: p.size,
      })
    : fetchWikiFavorites({
        kind: (p.type || 'favorite') as 'favorite' | 'like' | 'published',
        keyword: p.keyword || undefined,
      }).then((list) => ({ list: list as WikiRow[], total: list.length })),
  { size: 10, debounce: 300 },
)

// 知识浏览默认公开知识；我的收藏默认收藏
type.value = props.mode === 'browse' ? 'public' : 'favorite'

const category = ref('')
/** 分类字典映射成树形下拉节点：value→id、label→name；字典扁平故均为根节点 */
const categoryTree = computed<OrgTreeNode[]>(() =>
  categories.value.map((c) => ({ id: c.value, name: c.label })),
)
function setCategory(next: string) {
  if (category.value === next) return
  category.value = next
  void reload()
}

// 详情改为独立页面：收藏/点赞后详情页发 EV_WIKI_CHANGED，回到本页时刷新列表
function open(id: string) {
  const rid = String(id || '')
  if (!rid) return
  uni.navigateTo({ url: `/pages/wiki-detail/index?id=${encodeURIComponent(rid)}` })
}
on(EV_WIKI_CHANGED, () => { void reload() })

function briefOf(row: WikiRow): string {
  const src = (row as WikiArticle).summary || ''
  const text = wikiPlainText(src)
  return text.length > 60 ? text.slice(0, 60) + '…' : text
}
function categoryText(row: WikiRow): string {
  const c = (row as WikiArticle).category ?? (row as WikiFavorite).category
  return wikiCategoryText(c, categories.value)
}
function shortTime(v?: string): string {
  return (v || '').replace('T', ' ').slice(0, 16)
}
function onInput(e: Event) {
  setKeyword(String((e as unknown as { detail?: { value?: string } }).detail?.value ?? ''))
}
function clearKeyword() { setKeyword('') }

onMounted(async () => {
  categories.value = await loadWikiCategories()
  await reload()
})

defineExpose({ loadMore, reload })
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding-bottom: 32rpx; }
.sticky-head { position: sticky; top: var(--nav-total-height); z-index: 20; background:var(--bg-page); box-shadow: 0 6rpx 16rpx rgba(0,0,0,0.05); }
.hero { background:linear-gradient(135deg, var(--primary) 0%, #1d39c4 100%); padding: 36rpx 32rpx 32rpx; color:#fff; }
.hero-title { font-size: 44rpx; font-weight: 600; }
.hero-sub { margin-top: 12rpx; font-size: 24rpx; opacity: 0.86; line-height: 1.5; }
/* tab 切换放进蓝色头部内：半透明白底 + 白字，选中实心白底蓝字，与头部统一 */
.tabs { display: flex; gap: 16rpx; margin-top: 24rpx; }
.tab { padding: 12rpx 32rpx; border-radius:32rpx; background:rgba(255,255,255,0.16); color:rgba(255,255,255,0.88); font-size: 26rpx; }
.tab.active { background:#fff; color:var(--primary); font-weight: 600; }
.search-row { display: flex; align-items: center; margin-top: 24rpx; background:var(--bg-card); border-radius:var(--radius-card); padding: 0 24rpx; height: 76rpx; }
.search-icon { font-size: 24rpx; color:var(--primary); font-weight: 600; margin-right: 16rpx; }
.search-input { flex: 1; font-size: 26rpx; color:var(--text-1b); }
.search-ph { color:var(--text-5); }
.search-clear { font-size: 24rpx; color:var(--text-4); padding-left: 16rpx; }
/* OrgTreePicker 内部自带 margin-top:16rpx，这里只补左右边距与底部间距 */
.cat-picker { padding: 0 32rpx 4rpx; }
.list { padding: 16rpx 24rpx 0; }
.card { background:var(--bg-card); border-radius:20rpx; padding: 26rpx 28rpx; margin-bottom: 18rpx; box-shadow: 0 4rpx 20rpx rgba(0,0,0,0.03); }
.card-title { display: block; font-size: 28rpx; font-weight: 600; color:var(--text-1); line-height: 1.55; }
.card-brief { display: block; margin-top: 10rpx; font-size: 24rpx; color:var(--text-4); line-height: 1.6; }
.card-meta { display: flex; align-items: center; gap: 14rpx; margin-top: 18rpx; }
.badge { font-size: 20rpx; color:var(--primary); background:var(--tint-brand); padding: 4rpx 14rpx; border-radius:20rpx; }
.meta-space { font-size: 22rpx; color:var(--text-4); }
.meta-time { margin-left: auto; font-size: 22rpx; color:var(--text-5); }
.card-foot { display: flex; align-items: center; margin-top: 10rpx; }
.meta-author { font-size: 22rpx; color:var(--text-5); }
.meta-views { margin-left: auto; font-size: 22rpx; color:var(--text-5); }
.state { display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 55vh; text-align: center; padding: 40rpx; color:var(--text-5); font-size: 26rpx; }
.state.small { display: block; min-height: 0; padding: 24rpx 40rpx 40rpx; font-size: 22rpx; }
.state.error { color:var(--danger); }
.retry { display: block; margin-top: 16rpx; color:var(--primary); }
</style>
