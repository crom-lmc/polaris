<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  fetchDashboardStats,
  type ContributorRowVO, type CategoryStatRowVO, type SpaceStatRowVO, type StatCardVO, type TrendRowVO
} from '@/api/wiki'
import { useWikiDicts } from '@/composables/useWikiDicts'
import { useUserStore } from '@/stores/user'
const store = useUserStore()

const dicts = useWikiDicts()
const loading = ref(false)
const loadError = ref('')
const stats = ref<StatCardVO[]>([])
/** 后端 StatCardVO 只有 label，无权限码字段；按 buildStats 固定顺序映射卡片权限码 */
const statPerms = ['wiki:stats:total', 'wiki:stats:views', 'wiki:stats:month-new', 'wiki:stats:contributors']
const trend = ref<TrendRowVO[]>([])
const categories = ref<CategoryStatRowVO[]>([])
const spaces = ref<SpaceStatRowVO[]>([])
const contributors = ref<ContributorRowVO[]>([])

const maxPublished = computed(() => Math.max(1, ...trend.value.map((r) => Number(r.published) || 0)))
const maxViews = computed(() => Math.max(1, ...trend.value.map((r) => Number(r.views) || 0)))
const maxCategory = computed(() => Math.max(1, ...categories.value.map((r) => Number(r.count) || 0)))

const spaceColumns: any[] = [
  { title: '空间', dataIndex: 'spaceName', key: 'spaceName', width: 220 },
  { title: '组织名称', dataIndex: 'orgName', key: 'orgName', width: 220 },
  { title: '知识数', dataIndex: 'count', key: 'count', width: 110, align: 'right' },
  { title: '浏览量', dataIndex: 'views', key: 'views', width: 110, align: 'right' }
]
const contributorColumns: any[] = [
  { title: '贡献人', dataIndex: 'name', key: 'name', width: 180 },
  { title: '部门', dataIndex: 'dept', key: 'dept', width: 240 },
  { title: '贡献知识数', dataIndex: 'contributions', key: 'contributions', width: 140, align: 'right' }
]

/** 聚合接口一次返回全部图表数据；前端不再额外拉组织树，组织名称由后端解析。 */
async function load() {
  loading.value = true
  loadError.value = ''
  try {
    let data = await fetchDashboardStats()
    if (!data?.stats?.length && !data?.trend?.length && !data?.categories?.length
      && !data?.spaces?.length && !data?.contributors?.length) {
      data = await fetchDashboardStats()
    }
    stats.value = data?.stats || []
    trend.value = (data?.trend || []).map((r) => ({
      month: String(r.month), published: Number(r.published || 0), views: Number(r.views || 0)
    }))
    categories.value = (data?.categories || []).map((r) => ({
      category: String(r.category), count: Number(r.count || 0)
    }))
    spaces.value = (data?.spaces || []).map((r) => ({
      spaceName: String(r.spaceName || r.orgName || '-'),
      orgCode: String(r.orgCode || ''),
      orgName: String(r.orgName || r.orgCode || ''),
      count: Number(r.count || 0), views: Number(r.views || 0)
    }))
    contributors.value = (data?.contributors || []).map((r) => ({
      name: String(r.name || ''), dept: String(r.dept || ''), contributions: Number(r.contributions || 0)
    }))
  } catch (e: any) {
    loadError.value = e?.message || '统计数据加载失败'
    stats.value = []
    trend.value = []
    categories.value = []
    spaces.value = []
    contributors.value = []
  } finally {
    loading.value = false
  }
}

onMounted(() => { void dicts.load(); void load() })
</script>

<template>
  <section class="wiki-stats">
    <a-spin :spinning="loading">
      <a-alert v-if="loadError" type="error" show-icon class="stats-error"
               :message="loadError" description="请检查网络或登录状态后重试">
        <template #action><a-button size="small" danger @click="load">重试</a-button></template>
      </a-alert>
      <div class="stat-grid four">
        <template v-for="(card, i) in stats" :key="statPerms[i] || card.label">
          <a-card v-if="statPerms[i] && store.can(statPerms[i])" class="stat-card" size="small">
            <div class="st-label">{{ store.permName(statPerms[i], card.label) }}</div>
            <div class="st-value">{{ card.value }}</div>
            <div class="st-foot"><span>{{ card.foot }}</span></div>
          </a-card>
        </template>
      </div>

      <div class="stats-grid">
        <a-card size="small" :title="store.permName('wiki:stats:trend','发布 / 浏览趋势')" class="rank-card">
          <div class="chart-legend">
            <span><i class="dot income" />发布数</span>
            <span><i class="dot expense" />浏览量</span>
          </div>
          <div class="chart">
            <div v-for="row in trend" :key="row.month" class="bar-group">
              <div class="bars">
                <span class="bar income" :style="{ height: `${Math.max(2, row.published / maxPublished * 100)}%` }" :title="`发布 ${row.published}`" />
                <span class="bar expense" :style="{ height: `${Math.max(2, row.views / maxViews * 100)}%` }" :title="`浏览 ${row.views}`" />
              </div>
              <span class="bar-label">{{ row.month.slice(2) }}</span>
            </div>
          </div>
        </a-card>

        <a-card size="small" :title="store.permName('wiki:stats:category-dist','分类分布')" class="rank-card">
          <div class="category-list">
            <div v-for="row in categories" :key="row.category" class="category-row">
              <span class="category-name">{{ dicts.categoryText(row.category) }}</span>
              <span class="category-track"><i :style="{ width: `${row.count / maxCategory * 100}%` }" /></span>
              <span class="category-count">{{ row.count }}</span>
            </div>
            <a-empty v-if="!categories.length" :image-style="{ height: '40px' }" description="暂无数据" />
          </div>
        </a-card>
      </div>

      <a-card size="small" :title="store.permName('wiki:stats:space-rank','空间知识排行')" class="rank-card rank-wide">
        <section class="rank-table">
          <div class="ft-table" :style="{ '--ft-min-width': '660px' }">
            <a-table
              :columns="spaceColumns" :data-source="spaces" size="small"
              :pagination="{ pageSize: 10, showSizeChanger: false, showTotal: (t: number) => `共 ${t} 条` }"
              :scroll="spaces.length ? { x: 660 } : undefined"
              row-key="orgCode"
            >
              <template #emptyText><div class="rank-empty"><a-empty description="暂无数据" /></div></template>
            </a-table>
          </div>
        </section>
      </a-card>

      <a-card size="small" :title="store.permName('wiki:stats:contributors-rank','贡献榜')" class="rank-card rank-wide">
        <section class="rank-table">
          <div class="ft-table" :style="{ '--ft-min-width': '580px' }">
            <a-table
              :columns="contributorColumns" :data-source="contributors" size="small"
              :pagination="{ pageSize: 10, showSizeChanger: false, showTotal: (t: number) => `共 ${t} 条` }"
              :scroll="contributors.length ? { x: 580 } : undefined"
              row-key="name"
            >
              <template #emptyText><div class="rank-empty"><a-empty description="暂无数据" /></div></template>
            </a-table>
          </div>
        </section>
      </a-card>
    </a-spin>

  </section>
</template>

<style scoped>
.wiki-stats { flex: 1 1 auto; min-height: 0; overflow: auto; display: flex; flex-direction: column; }
.stats-error { margin-bottom: 12px; }
.stats-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; margin-bottom: 12px; }
.rank-card { margin-bottom: 12px; }
.rank-wide { width: 100%; }
/* 榜单卡片：每页固定 10 条，高度随内容自适应，卡片内部不出现滚动条 */
.rank-table { overflow: visible; }
.rank-table :deep(.ant-table-pagination) { margin: 12px 0 0; }
.rank-empty { padding: 24px 0; display: flex; align-items: center; justify-content: center; }
/* 分类列表保留滚动条，但右侧留白避免滚动条压住计数数字 */
.category-list { height: 180px; overflow: auto; padding-right: 14px; box-sizing: border-box; scrollbar-gutter: stable; }
.category-row { display: flex; align-items: center; gap: 10px; margin-bottom: 10px; font-size: 12px; }
.category-name { flex: 0 0 100px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.category-track { flex: 1 1 auto; height: 10px; border-radius: 5px; background: var(--bg-page); overflow: hidden; }
.category-track i { display: block; height: 100%; background: var(--primary); }
.category-count { flex: 0 0 40px; text-align: right; }
@media (max-width: 1024px) { .stats-grid { grid-template-columns: 1fr; } }
</style>
