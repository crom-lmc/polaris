<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  buildDirTree, downloadArticle, getBrowseArticle, getInteractionState, listBrowseArticles, listDirTree,
  toggleFavorite, toggleLike, type ArticleVO, type DirVO
} from '@/api/wiki'
import { fmtTime } from '@/utils/format'
import { downloadBase64, triggerDownload } from '@/utils/download'
import { useWikiDicts } from '@/composables/useWikiDicts'
import { useUserStore } from '@/stores/user'
import WikiDirTree from '@/components/WikiDirTree.vue'
import WikiOrgTree from '@/components/WikiOrgTree.vue'
import KnowledgePreview from '@/components/KnowledgePreview.vue'

const store = useUserStore()
const dicts = useWikiDicts()
const route = useRoute()

/** 从概览页跳转过来时：tab/文章名由 URL 参数带出，openId 用于默认打开查看抽屉。 */
const incomingOpenId = String(route.query.openId || '')
const canPublic = () => store.can('wiki:browse:list:public')
const canScoped = () => store.can('wiki:browse:list:authorized')
const initialTab: 'public' | 'scoped' = route.query.tab === 'scoped'
  ? (canScoped() ? 'scoped' : 'public')
  : (canPublic() ? 'public' : 'scoped')
const tab = ref<'public' | 'scoped'>(initialTab)
const loading = ref(false)
const rows = ref<ArticleVO[]>([])
const total = ref(0)
const keyword = ref(String(route.query.keyword || ''))
const category = ref<string | undefined>(undefined)
const selectedDir = ref('')
const selectedOrg = ref('')
const dirs = ref<DirVO[]>([])
const query = reactive({ current: 1, size: 20 })

/** 表格纵向滚动高度：内容区扣除表头与分页后剩余高度，窗口变化时重算。 */
const tableHostRef = ref<HTMLElement | null>(null)
const tableScrollY = ref(0)
let tableResizeObserver: ResizeObserver | undefined
function measureTableHeight() {
  const host = tableHostRef.value
  if (!host) return
  const head = host.querySelector('.ant-table-thead') as HTMLElement | null
  const pager = host.querySelector('.ant-table-pagination') as HTMLElement | null
  const available = host.clientHeight - (head?.offsetHeight || 40) - (pager?.offsetHeight || 52) - 8
  tableScrollY.value = Math.max(120, Math.floor(available))
}

const viewOpen = ref(false)
const viewRow = ref<ArticleVO | null>(null)

const dirTree = computed(() => buildDirTree(dirs.value))
/** 公开知识归属空间=公开目录名；授权知识归属空间=部门名（spaceName）。 */
function spaceNameOf(row: ArticleVO): string {
  if (row.visibility === 'PUBLIC' && row.dirId) {
    return dirs.value.find((d) => d.id === row.dirId)?.name || row.spaceName || '-'
  }
  return row.spaceName || '-'
}

const columns: any[] = [
  { title: '编号', dataIndex: 'no', key: 'no', width: 170 },
  { title: '标题', dataIndex: 'title', key: 'title', width: 260 },
  { title: '分类', dataIndex: 'category', key: 'category', width: 110, align: 'center' },
  { title: '归属空间', dataIndex: 'spaceName', key: 'spaceName', width: 160 },
  { title: '作者', dataIndex: 'authorName', key: 'authorName', width: 110 },
  { title: '状态', dataIndex: 'status', key: 'status', width: 100, align: 'center' },
  { title: '浏览', dataIndex: 'viewCount', key: 'viewCount', width: 90, align: 'right' },
  { title: '更新时间', dataIndex: 'updatedAt', key: 'updatedAt', width: 150 },
  { title: '操作', key: 'action', width: 160, align: 'left' }
]

async function load() {
  loading.value = true
  try {
    const res = await listBrowseArticles({
      view: tab.value, keyword: keyword.value || undefined, category: category.value || undefined,
      dirId: tab.value === 'public' ? (selectedDir.value || undefined) : undefined,
      orgCode: tab.value === 'scoped' ? (selectedOrg.value || undefined) : undefined,
      current: query.current, size: query.size
    })
    rows.value = res?.list || []
    total.value = Number(res?.total || 0)
  } finally {
    loading.value = false
  }
}

function resetAndLoad() { query.current = 1; void load() }
/** AntDV table @change 第一个参数是 pagination 对象，不是 page/size 两个数字。 */
function onPageChange(pagination: { current?: number; pageSize?: number }) {
  query.current = Number(pagination?.current) || 1
  query.size = Number(pagination?.pageSize) || 20
  void load()
}
function onTabChange(key: string) {
  tab.value = key as 'public' | 'scoped'
  keyword.value = ''
  category.value = undefined
  selectedDir.value = ''
  selectedOrg.value = ''
  resetAndLoad()
}
const favored = ref(false)
const liked = ref(false)
async function openView(row: ArticleVO) {
  try {
    viewRow.value = await getBrowseArticle(row.id)
    viewOpen.value = true
    const state = await getInteractionState(row.id).catch(() => ({ favorite: false, like: false }))
    favored.value = !!state.favorite
    liked.value = !!state.like
  } catch (e: any) {
    message.error(e?.message || '读取知识详情失败')
  }
}
async function doFavorite() {
  if (!viewRow.value) return
  if (!store.can('wiki:favorite:edit')) { message.warning('没有收藏权限'); return }
  try {
    const res = await toggleFavorite(viewRow.value.id)
    favored.value = res.active
    message.success(res.active ? '已收藏' : '已取消收藏')
  } catch (e: any) { message.error(e?.message || '操作失败') }
}
async function doLike() {
  if (!viewRow.value) return
  if (!store.can('wiki:favorite:edit')) { message.warning('没有点赞权限'); return }
  try {
    const res = await toggleLike(viewRow.value.id)
    liked.value = res.active
    message.success(res.active ? '已点赞' : '已取消点赞')
  } catch (e: any) { message.error(e?.message || '操作失败') }
}
/** 附件走文件服务 DOWNLOAD 直链，富文本/Markdown 由后端转 PDF 后下载。 */
async function download(row: ArticleVO) {
  try {
    const res = await downloadArticle(row.id)
    if (res.type === 'URL' && res.url) triggerDownload(res.fileName || row.title, res.url)
    else if (res.type === 'PDF' && res.content) downloadBase64(res.fileName || `${row.title}.pdf`, res.content)
    else message.error('下载失败：没有可用文件')
  } catch (e: any) {
    message.error(e?.message || '下载失败')
  }
}

function statusColor(status?: string) {
  return ({ DRAFT: 'default', PENDING: 'processing', PUBLISHED: 'green', ARCHIVED: 'default' } as Record<string, string>)[status || ''] || 'default'
}

watch(tab, () => { void load() })
onMounted(async () => {
  await dicts.load()
  dirs.value = (await listDirTree().catch(() => [])) || []
  await load()
  await nextTick()
  measureTableHeight()
  tableResizeObserver = new ResizeObserver(() => measureTableHeight())
  if (tableHostRef.value) tableResizeObserver.observe(tableHostRef.value)
  // 概览跳转过来时按 openId 默认打开查看抽屉
  if (incomingOpenId) await openView({ id: incomingOpenId } as ArticleVO)
})
onBeforeUnmount(() => tableResizeObserver?.disconnect())
watch([rows, loading], async () => {
  await nextTick()
  measureTableHeight()
})
</script>

<template>
  <section class="ft-page wiki-browse">
    <a-tabs v-model:activeKey="tab" class="wiki-tabs" @change="onTabChange">
      <a-tab-pane v-if="store.can('wiki:browse:list:public')" key="public" :tab="store.permName('wiki:browse:list:public', '公开知识')" />
      <a-tab-pane v-if="store.can('wiki:browse:list:authorized')" key="scoped" :tab="store.permName('wiki:browse:list:authorized', '授权知识')" />
    </a-tabs>

    <section class="ft-head toolbar">
      <a-input-search v-model:value="keyword" allow-clear placeholder="标题 / 编号 / 摘要" class="wiki-search" @search="resetAndLoad" />
      <a-select v-model:value="category" allow-clear placeholder="分类" class="wiki-select"
                :options="dicts.categories.value" @change="resetAndLoad" />
      <span class="grow" />
      <a-button v-if="store.can('wiki:browse:list:refresh')" @click="resetAndLoad">
        {{ store.permName('wiki:browse:list:refresh', '刷新') }}
      </a-button>
    </section>

    <section class="panel-tree-layout ft-bottom">
      <aside class="panel-tree-side">
        <WikiDirTree
          v-if="tab === 'public'"
          :nodes="dirTree" :selected="selectedDir" readonly
          @select="(id: string) => { selectedDir = id; resetAndLoad() }"
        />
        <WikiOrgTree v-else :selected="selectedOrg"
                     @select="(code: string) => { selectedOrg = code; resetAndLoad() }" />
      </aside>

      <section ref="tableHostRef" class="panel-tree-main ft-scroll ft-bottom">
        <div class="ft-table tree-table-card" :style="{ '--ft-min-width': '1360px' }">
          <a-table
            :columns="columns"
            :data-source="rows"
            :loading="loading"
            :pagination="{
              current: query.current, pageSize: query.size, total,
              showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`,
              pageSizeOptions: ['10', '20', '50', '100']
            }"
            :scroll="rows.length ? { x: 1360, y: tableScrollY > 0 ? tableScrollY : 320 } : undefined"
            :class="{ 'tbl-empty-mode': !loading && !rows.length }"
            row-key="id"
            size="middle"
            @change="onPageChange"
          >
            <template #emptyText>
              <div class="tbl-empty"><a-empty v-if="!loading" description="暂无知识" /></div>
            </template>
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'title'">
                <a-tooltip :title="record.title"><span class="cell-ellipsis">{{ record.title }}</span></a-tooltip>
              </template>
              <template v-else-if="column.key === 'spaceName'">
                <a-tooltip :title="spaceNameOf(record)"><span class="cell-ellipsis">{{ spaceNameOf(record) }}</span></a-tooltip>
              </template>
              <template v-else-if="column.key === 'category'">{{ dicts.categoryText(record.category) }}</template>
              <template v-else-if="column.key === 'status'">
                <a-tag :color="statusColor(record.status)">{{ dicts.statusText(record.status) }}</a-tag>
              </template>
              <template v-else-if="column.key === 'updatedAt'">{{ fmtTime(record.updatedAt) }}</template>
              <template v-else-if="column.key === 'action'">
                <span class="action-links">
                  <a v-if="store.can('wiki:browse:list:view')" @click="openView(record)">{{ store.permName('wiki:browse:list:view', '查看') }}</a>
                  <a v-if="store.can('wiki:browse:download')" @click="download(record)">{{ store.permName('wiki:browse:download', '下载') }}</a>
                </span>
              </template>
            </template>
          </a-table>
        </div>
      </section>
    </section>

    <a-drawer v-model:open="viewOpen" :title="viewRow?.title || '查看知识'" :width="980" placement="right"
              class="drawer-body-flex" :footer="null"
              :body-style="{ display: 'flex', flexDirection: 'column', height: '100%' }">
      <div v-if="viewRow" class="view-meta">
        <a-descriptions :column="2" size="small" bordered>
          <a-descriptions-item label="编号">{{ viewRow.no }}</a-descriptions-item>
          <a-descriptions-item label="分类">{{ dicts.categoryText(viewRow.category) }}</a-descriptions-item>
          <a-descriptions-item label="归属空间">{{ spaceNameOf(viewRow) }}</a-descriptions-item>
          <a-descriptions-item label="作者">{{ viewRow.authorName || '-' }}</a-descriptions-item>
        </a-descriptions>
        <div class="view-actions">
          <a-button :type="favored ? 'primary' : 'default'" size="small" :disabled="!store.can('wiki:favorite:edit')" @click="doFavorite">
            {{ favored ? '★ 已收藏' : '☆ 收藏' }}
          </a-button>
          <a-button :type="liked ? 'primary' : 'default'" size="small" :disabled="!store.can('wiki:favorite:edit')" @click="doLike">
            {{ liked ? '👍 已点赞' : '点赞' }}
          </a-button>
        </div>
      </div>
      <KnowledgePreview v-if="viewRow" :row="viewRow" />
    </a-drawer>
  </section>
</template>

<style scoped>
.wiki-browse { height: calc(100vh - 96px); }
.wiki-tabs { flex: 0 0 auto; }
.wiki-search { width: 360px; }
.wiki-select { width: 150px; }
.tree-table-card { flex: 1 1 auto; min-height: 0; display: flex; flex-direction: column; }
.tree-table-card :deep(.ant-table-wrapper),
.tree-table-card :deep(.ant-spin-nested-loading),
.tree-table-card :deep(.ant-spin-container),
.tree-table-card :deep(.ant-table) { flex: 1 1 auto !important; min-height: 0; display: flex; flex-direction: column; }
.view-meta { flex: 0 0 auto; margin-bottom: 12px; }
.view-actions { display: flex; gap: 8px; margin-top: 10px; justify-content: flex-end; }
</style>
