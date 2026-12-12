<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { QuestionCircleOutlined } from '@ant-design/icons-vue'
import {
  createTopic, deleteTopic, getArticle, getTopic, listTopicArticleOptions, listTopics,
  updateTopic, type ArticleVO, type TopicArticleVO, type TopicSave, type TopicVO
} from '@/api/wiki'
import { fmtTime } from '@/utils/format'
import { useUserStore } from '@/stores/user'
import { useWikiDicts } from '@/composables/useWikiDicts'
import KnowledgePreview from '@/components/KnowledgePreview.vue'

const store = useUserStore()
const dicts = useWikiDicts()
const loading = ref(false)
const keyword = ref('')
const maintainer = ref('')
const rows = ref<TopicVO[]>([])
const query = reactive({ current: 1, size: 20 })

const columns: any[] = [
  { title: '专题名称', dataIndex: 'name', key: 'name', width: 180 },
  { title: '说明', dataIndex: 'description', key: 'description', width: 280 },
  { title: '维护人', dataIndex: 'ownerName', key: 'ownerName', width: 100 },
  { title: '所属空间', dataIndex: 'spaceName', key: 'spaceName', width: 140 },
  { title: '文章数', dataIndex: 'articleCount', key: 'articleCount', width: 90, align: 'right' },
  { title: '更新', dataIndex: 'updatedAt', key: 'updatedAt', width: 150 },
  { title: '操作', key: 'action', width: 190, align: 'left' }
]

async function load() {
  loading.value = true
  try {
    rows.value = await listTopics({ keyword: keyword.value || undefined, maintainer: maintainer.value || undefined })
  } finally {
    loading.value = false
  }
}
function resetAndLoad() { query.current = 1; void load() }
/** AntDV table @change 第一个参数是 pagination 对象，不是 page/size 两个数字。 */
function onPageChange(pagination: { current?: number; pageSize?: number }) {
  query.current = Number(pagination?.current) || 1
  query.size = Number(pagination?.pageSize) || 20
}

const formOpen = ref(false)
const editing = ref<TopicVO | null>(null)
const saving = ref(false)
const form = reactive<TopicSave>({ name: '', description: '', articleIds: [] })
const articleOptions = ref<TopicArticleVO[]>([])

const detailOpen = ref(false)
const detailRow = ref<TopicVO | null>(null)
const selectedArticleId = ref('')
const detailPreview = ref<ArticleVO | null>(null)
const detailArticles = computed(() => detailRow.value?.articles || [])

async function openDetail(row: TopicVO) {
  try {
    detailRow.value = await getTopic(row.id)
    detailPreview.value = null
    const first = detailArticles.value[0] || null
    selectedArticleId.value = first?.id || ''
    detailOpen.value = true
    if (first) await openDetailArticle(first)
  } catch (e: any) { message.error(e?.message || '读取专题详情失败') }
}
async function openDetailArticle(article: TopicArticleVO) {
  selectedArticleId.value = article.id
  try {
    detailPreview.value = await getArticle(article.id)
  } catch (e: any) { message.error(e?.message || '读取知识正文失败') }
}

async function openCreate() {
  if (!store.can('wiki:topic:edit')) { message.warning('没有维护专题权限'); return }
  editing.value = null
  form.name = ''; form.description = ''; form.articleIds = []
  await ensureOptions()
  formOpen.value = true
}
async function openEdit(row: TopicVO) {
  if (!store.can('wiki:topic:edit')) { message.warning('没有维护专题权限'); return }
  try {
    const detail = await getTopic(row.id)
    editing.value = detail
    form.name = detail.name
    form.description = detail.description || ''
    form.articleIds = (detail.articles || []).map((a) => a.id)
    await ensureOptions()
    formOpen.value = true
  } catch (e: any) { message.error(e?.message || '读取专题详情失败') }
}
async function ensureOptions() {
  if (!articleOptions.value.length) articleOptions.value = await listTopicArticleOptions().catch(() => [])
}
async function saveTopic() {
  if (!form.name.trim()) { message.warning('请输入专题名称'); return }
  saving.value = true
  try {
    if (editing.value) await updateTopic(editing.value.id, { ...form })
    else await createTopic({ ...form })
    message.success(editing.value ? '已保存' : '已创建')
    formOpen.value = false
    await load()
  } finally { saving.value = false }
}
function remove(row: TopicVO) {
  if (!store.can('wiki:topic:edit')) { message.warning('没有维护专题权限'); return }
  Modal.confirm({
    title: '删除该专题？', content: `「${row.name}」删除后不可恢复，确认吗？`,
    okButtonProps: { danger: true }, centered: true,
    onOk: async () => { await deleteTopic(row.id); message.success('已删除'); await load() }
  })
}

onMounted(async () => { await dicts.load(); await load() })
</script>

<template>
  <section class="ft-page wiki-topics">
    <section class="ft-head toolbar">
      <a-input v-model:value="keyword" allow-clear placeholder="专题名称 / 维护人" class="topic-search" @pressEnter="resetAndLoad" />
      <a-input v-model:value="maintainer" allow-clear placeholder="维护人" class="topic-select" @pressEnter="resetAndLoad" />
      <span class="grow" />
      <a-button v-if="store.can('wiki:topic:list:refresh')" @click="resetAndLoad">{{ store.permName('wiki:topic:list:refresh', '刷新') }}</a-button>
      <a-button v-if="store.can('wiki:topic:edit')" type="primary" @click="openCreate">{{ store.permName('wiki:topic:edit', '＋ 新建专题') }}</a-button>
    </section>

    <section class="ft-scroll ft-bottom">
      <div class="ft-table" :style="{ '--ft-min-width': '1150px' }">
        <a-table
          :columns="columns" :data-source="rows" :loading="loading"
          :pagination="{
            current: query.current, pageSize: query.size, total: rows.length,
            showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`,
            pageSizeOptions: ['10', '20', '50', '100']
          }"
          :scroll="rows.length ? { x: 1150 } : undefined"
          :class="{ 'tbl-empty-mode': !loading && !rows.length }"
          row-key="id" size="middle" @change="onPageChange"
        >
          <template #emptyText>
            <div class="tbl-empty"><a-empty v-if="!loading" description="暂无专题" /></div>
          </template>
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'name'">
              <a-tooltip :title="record.name"><a class="cell-ellipsis" @click="openDetail(record)">{{ record.name }}</a></a-tooltip>
            </template>
            <template v-else-if="column.key === 'description'">
              <a-tooltip :title="record.description"><span class="cell-ellipsis">{{ record.description || '-' }}</span></a-tooltip>
            </template>
            <template v-else-if="column.key === 'updatedAt'">{{ fmtTime(record.updatedAt) }}</template>
            <template v-else-if="column.key === 'action'">
              <span class="action-links">
                <a v-if="store.can('wiki:topic:list:detail')" @click="openDetail(record)">{{ store.permName('wiki:topic:list:detail', '详情') }}</a>
                <a v-if="store.can('wiki:topic:edit') && store.can('wiki:topic:edit:edit')" @click="openEdit(record)">{{ store.permName('wiki:topic:edit:edit', '编辑') }}</a>
                <a v-if="store.can('wiki:topic:edit') && store.can('wiki:topic:edit:delete')" @click="remove(record)">{{ store.permName('wiki:topic:edit:delete', '删除') }}</a>
              </span>
            </template>
          </template>
        </a-table>
      </div>
    </section>

    <a-drawer v-model:open="detailOpen" :title="detailRow?.name || '专题详情'" :width="980" placement="right"
              class="drawer-body-flex" :footer="null"
              :body-style="{ display: 'flex', flexDirection: 'column', height: '100%' }">
      <template v-if="detailRow">
        <a-descriptions :column="2" size="small" bordered class="topic-detail-meta">
          <a-descriptions-item label="专题编号">{{ detailRow.no }}</a-descriptions-item>
          <a-descriptions-item label="所属空间">{{ detailRow.spaceName || '-' }}</a-descriptions-item>
          <a-descriptions-item label="维护人">{{ detailRow.ownerName || '-' }}</a-descriptions-item>
          <a-descriptions-item label="文章数">{{ detailArticles.length }} 篇</a-descriptions-item>
          <a-descriptions-item label="更新时间">{{ fmtTime(detailRow.updatedAt) }}</a-descriptions-item>
          <a-descriptions-item label="说明" :span="2">{{ detailRow.description || '-' }}</a-descriptions-item>
        </a-descriptions>
        <div class="topic-detail-body">
          <div class="topic-article-list">
            <div v-for="(article, i) in detailArticles" :key="article.id"
                 class="topic-article-item" :class="{ active: article.id === selectedArticleId }"
                 @click="openDetailArticle(article)">
              <span class="topic-order">{{ i + 1 }}</span>
              <div class="topic-article-main">
                <div class="topic-article-title">{{ article.title }}</div>
                <div class="topic-article-sub">{{ article.no }} · {{ dicts.categoryText(article.category || '') }}</div>
              </div>
            </div>
            <a-empty v-if="!detailArticles.length" description="该专题暂无可见文章" />
          </div>
          <div class="topic-article-preview">
            <KnowledgePreview v-if="detailPreview" :row="detailPreview" />
            <a-empty v-else description="请选择文章查看正文" />
          </div>
        </div>
      </template>
    </a-drawer>

    <a-modal v-model:open="formOpen" :title="editing ? '编辑专题' : '新建专题'" :width="720"
             :confirm-loading="saving" centered @ok="saveTopic">
      <a-form layout="vertical">
        <a-form-item label="专题名称" required>
          <a-input v-model:value="form.name" maxlength="100" placeholder="请输入专题名称" />
        </a-form-item>
        <a-form-item label="说明">
          <a-textarea v-model:value="form.description" :rows="3" maxlength="500" placeholder="请输入专题说明" />
        </a-form-item>
        <a-form-item>
          <template #label>
            <span>专题文章</span>
            <a-tooltip title="文章按选择顺序展示">
              <QuestionCircleOutlined class="ft-tip-icon" />
            </a-tooltip>
          </template>
          <a-select v-model:value="form.articleIds" mode="multiple" allow-clear
                    :options="articleOptions.map((a) => ({ value: a.id, label: `${a.title}（${a.no}）` }))"
                    placeholder="选择知识文章" style="width: 100%" :max-tag-count="5" />
        </a-form-item>
      </a-form>
    </a-modal>
  </section>
</template>

<style scoped>
.topic-search { width: 260px; }
.topic-select { width: 160px; }
.ft-tip-icon { margin-left: 5px; font-size: 13px; color: var(--muted, #999); cursor: help; }
.topic-detail-meta { flex: 0 0 auto; margin-bottom: 12px; }
.topic-detail-body { display: flex; gap: 12px; min-height: 0; flex: 1 1 auto; }
.topic-article-list { flex: 0 0 320px; overflow: auto; border: 1px solid var(--border-subtle, #eef0f4); border-radius: 6px; padding: 8px; }
.topic-article-item { display: flex; align-items: center; gap: 10px; padding: 8px 10px; border-radius: 6px; cursor: pointer; }
.topic-article-item.active { background: rgba(47, 84, 235, .06); }
.topic-order { flex: 0 0 24px; height: 24px; line-height: 24px; text-align: center; border-radius: 50%; background: rgba(47, 84, 235, .1); color: var(--primary, #2f54eb); font-size: 12px; font-weight: 500; }
.topic-article-main { flex: 1 1 auto; min-width: 0; }
.topic-article-title { font-size: 13px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.topic-article-sub { font-size: 11px; color: var(--muted, #999); margin-top: 2px; }
.topic-article-preview { flex: 1 1 auto; min-width: 0; display: flex; flex-direction: column; overflow: auto; border: 1px solid var(--border-subtle, #eef0f4); border-radius: 6px; padding: 8px 12px; }
</style>
