<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  fetchHotArticles, fetchOverview, fetchOverviewStats, fetchRecentArticles,
  type ArticleVO, type StatCardVO
} from '@/api/wiki'
import { fmtTime } from '@/utils/format'
import { useWikiDicts } from '@/composables/useWikiDicts'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const store = useUserStore()
const dicts = useWikiDicts()
const loading = ref(false)
const loadError = ref('')
const stats = ref<StatCardVO[]>([])
const hot = ref<ArticleVO[]>([])
const recent = ref<ArticleVO[]>([])

const storeCanArticle = computed(() => store.can('wiki:article:list'))
/** 概览列表条数：常规屏一屏可展示 8 条，小屏靠卡片内滚动查看。 */
const OVERVIEW_LIMIT = 8

/** 聚合接口一次返回三类数据；后端未发布新接口时自动回退旧三接口，避免统计卡片消失。 */
async function load() {
  loading.value = true
  loadError.value = ''
  try {
    let result: { stats: StatCardVO[]; hot: ArticleVO[]; recent: ArticleVO[] } | null = null
    try {
      const data = await fetchOverview(OVERVIEW_LIMIT)
      if (data) result = { stats: data.stats || [], hot: data.hot || [], recent: data.recent || [] }
    } catch { /* 聚合接口未部署或异常时使用旧接口回退 */ }
    if (!result) {
      const [s, h, r] = await Promise.all([
        fetchOverviewStats(), fetchHotArticles(OVERVIEW_LIMIT), fetchRecentArticles(OVERVIEW_LIMIT)
      ])
      result = { stats: s || [], hot: h || [], recent: r || [] }
    }
    if (!result.stats.length && !result.hot.length && !result.recent.length) {
      const [s, h, r] = await Promise.all([
        fetchOverviewStats(), fetchHotArticles(OVERVIEW_LIMIT), fetchRecentArticles(OVERVIEW_LIMIT)
      ])
      result = { stats: s || [], hot: h || [], recent: r || [] }
    }
    stats.value = result.stats
    hot.value = result.hot
    recent.value = result.recent
  } catch (e: any) {
    loadError.value = e?.message || '概览数据加载失败'
    stats.value = []
    hot.value = []
    recent.value = []
  } finally {
    loading.value = false
  }
}

/** 概览点击文章：把文章名带到浏览页搜索框，并按可见范围默认打开该文章的查看抽屉。 */
function openFromOverview(item: ArticleVO) {
  void router.push({
    path: '/browse',
    query: {
      keyword: item.title,
      openId: item.id,
      tab: item.visibility === 'PUBLIC' ? 'public' : 'scoped'
    }
  })
}

onMounted(() => { void dicts.load(); void load() })
</script>

<template>
  <div class="wiki-overview">
    <a-spin :spinning="loading">
      <a-alert v-if="loadError" type="error" show-icon class="overview-error"
               :message="loadError" description="请检查网络或登录状态后重试">
        <template #action><a-button size="small" danger @click="load">重试</a-button></template>
      </a-alert>
      <div class="stat-grid four">
        <a-card v-for="card in stats" :key="card.label" class="stat-card" size="small">
          <div class="st-label">{{ card.label }}</div>
          <div class="st-value">{{ card.value }}</div>
          <div class="st-foot"><span>{{ card.foot }}</span><b>当前可见范围</b></div>
        </a-card>
      </div>

      <div class="overview-grid">
        <a-card size="small" :title="store.permName('wiki:overview:hot','热门知识')" class="overview-card">
          <a-list :data-source="hot" size="small" :locale="{ emptyText: '暂无数据' }">
            <template #renderItem="{ item }">
              <a-list-item>
                <a-list-item-meta :description="`${dicts.categoryText(item.category)} · ${item.viewCount} 次浏览`">
                  <template #title>
                    <a @click="openFromOverview(item)">{{ item.title }}</a>
                  </template>
                </a-list-item-meta>
                <div class="list-extra">{{ fmtTime(item.updatedAt) }}</div>
              </a-list-item>
            </template>
          </a-list>
        </a-card>

        <a-card size="small" :title="store.permName('wiki:overview:recent','最近更新')" class="overview-card">
          <a-list :data-source="recent" size="small" :locale="{ emptyText: '暂无数据' }">
            <template #renderItem="{ item }">
              <a-list-item>
                <a-list-item-meta :description="`${item.authorName || '-'} · ${dicts.visibilityText(item.visibility)}`">
                  <template #title>
                    <a @click="openFromOverview(item)">{{ item.title }}</a>
                  </template>
                </a-list-item-meta>
                <div class="list-extra">{{ fmtTime(item.updatedAt) }}</div>
              </a-list-item>
            </template>
          </a-list>
        </a-card>
      </div>

      <a-card size="small" :title="store.permName('wiki:overview:entries','常用入口')" class="overview-card">
        <div class="quick-links">
          <a-button v-if="store.can('wiki:browse:list')" @click="router.push('/browse')">{{ store.permName('wiki:browse:list', '知识浏览') }}</a-button>
          <a-button v-if="storeCanArticle" @click="router.push('/articles')">{{ store.permName('wiki:article:list', '知识管理') }}</a-button>
          <a-button v-if="store.can('wiki:template:list')" @click="router.push('/templates')">{{ store.permName('wiki:template:list', '知识模板') }}</a-button>
          <a-button v-if="store.can('wiki:stats:list')" @click="router.push('/stats')">{{ store.permName('wiki:stats:list', '统计报表') }}</a-button>
        </div>
      </a-card>
    </a-spin>
  </div>
</template>

<style scoped>
.wiki-overview { flex: 1 1 auto; height: 100%; min-height: 0; overflow: auto; display: flex; flex-direction: column; }
/* a-spin 会插入两层容器，补齐高度链，否则卡片无法继承内容区高度 */
.wiki-overview :deep(.ant-spin-nested-loading),
.wiki-overview :deep(.ant-spin-container) { flex: 1 1 auto; height: 100%; min-height: 0; display: flex; flex-direction: column; }
.overview-error { flex: 0 0 auto; margin-bottom: 12px; }
.stat-grid { flex: 0 0 auto; }
.overview-grid { flex: 1 1 auto; min-height: 280px; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); grid-template-rows: minmax(0, 1fr); gap: 12px; margin-bottom: 12px; }
.overview-card { display: flex; flex-direction: column; min-height: 0; margin-bottom: 12px; }
.overview-card :deep(.ant-card-body) { flex: 1 1 auto; min-height: 0; overflow: auto; scrollbar-width: thin; }
.overview-card :deep(.ant-card-body::-webkit-scrollbar) { width: 6px; height: 6px; }
.overview-card :deep(.ant-card-body::-webkit-scrollbar-thumb) { background: rgba(140, 140, 140, .45); border-radius: 3px; }
/* 无数据时列表空态在卡片内垂直居中，卡片高度仍撑满剩余空间 */
.overview-card :deep(.ant-list) { height: 100%; }
.overview-card :deep(.ant-list-empty-text) { height: 100%; min-height: 180px; display: flex; align-items: center; justify-content: center; }
.list-extra { color: var(--muted); font-size: 12px; white-space: nowrap; }
.quick-links { display: flex; flex-wrap: wrap; gap: 12px; }
/* 小屏：两卡片改为上下排布并限高，8 条在卡片内部滚动，不把整页撑长 */
@media (max-width: 1024px) {
  .overview-grid { flex: 0 0 auto; grid-template-columns: 1fr; grid-template-rows: none; grid-auto-rows: minmax(0, 300px); }
  .overview-card { margin-bottom: 0; }
}
</style>
