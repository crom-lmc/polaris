<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { message, Modal } from 'ant-design-vue'
import {
  addComment, deleteComment, getBrowseArticle, listComments, listMyFavorites, listVersions,
  type ArticleVO, type CommentVO, type FavoriteVO, type VersionVO
} from '@/api/wiki'
import { fmtTime } from '@/utils/format'
import { useUserStore } from '@/stores/user'
import { useWikiDicts } from '@/composables/useWikiDicts'
import KnowledgePreview from '@/components/KnowledgePreview.vue'

type FavoriteTab = 'favorite' | 'like' | 'published'
const store = useUserStore()
const dicts = useWikiDicts()

const tab = ref<FavoriteTab>('favorite')
const loading = ref(false)
const rows = ref<FavoriteVO[]>([])
const title = ref('')
const no = ref('')
const space = ref('')
const author = ref('')
const query = reactive({ current: 1, size: 20 })

const viewOpen = ref(false)
const viewRow = ref<ArticleVO | null>(null)
const detailTab = ref('content')
const comments = ref<CommentVO[]>([])
const versions = ref<VersionVO[]>([])
const selectedVersionId = ref('')
const commentText = ref('')

/** 历史版本仅知识上传人可查看；账号 ID 取 JWT sub 精确值，中文昵称兜底；服务端同口径校验。 */
function isOwner(row: ArticleVO | null): boolean {
  if (!row) return false
  if (row.authorId && store.accountId && String(row.authorId) === store.accountId) return true
  return !!row.authorName && row.authorName === store.displayName
}
const selectedVersion = computed(() => versions.value.find((v) => v.id === selectedVersionId.value) || null)
const versionPreviewRow = computed<ArticleVO>(() => {
  const base = viewRow.value
  const v = selectedVersion.value
  return base ? {
    ...base,
    summary: v?.summary ?? base.summary,
    content: v?.content ?? base.content,
    templateName: v?.templateName ?? base.templateName
  } : ({} as ArticleVO)
})

const columns: any[] = [
  { title: '标题', dataIndex: 'title', key: 'title', width: 320 },
  { title: '编号', dataIndex: 'no', key: 'no', width: 150 },
  { title: '归属空间', dataIndex: 'spaceName', key: 'spaceName', width: 150 },
  { title: '作者', dataIndex: 'authorName', key: 'author', width: 90 },
  { title: '分类', dataIndex: 'category', key: 'category', width: 100 },
  { title: '更新', dataIndex: 'updatedAt', key: 'updatedAt', width: 150 },
  { title: '操作', key: 'action', width: 80, align: 'left' }
]

const emptyText = computed(() => ({
  favorite: '暂无收藏知识', like: '暂无点赞知识', published: '暂无发布知识'
})[tab.value])

async function load() {
  loading.value = true
  try {
    rows.value = await listMyFavorites({
      kind: tab.value,
      keyword: title.value || undefined,
      spaceName: space.value || undefined,
      author: author.value || undefined
    })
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
function onTabChange() { query.current = 1; void load() }
watch(tab, onTabChange)

async function openView(row: FavoriteVO) {
  try {
    viewRow.value = await getBrowseArticle(row.id)
    viewOpen.value = true
    detailTab.value = 'content'
    commentText.value = ''
    selectedVersionId.value = ''
    await loadDetail(row.id)
  } catch (e: any) {
    message.error(e?.message || '读取知识详情失败')
  }
}
async function loadDetail(id: string) {
  const [c, v] = await Promise.all([
    listComments(id).catch(() => []),
    isOwner(viewRow.value) ? listVersions(id).catch(() => []) : Promise.resolve([])
  ])
  comments.value = c || []
  versions.value = v || []
  selectedVersionId.value = versions.value[0]?.id || ''
}
async function submitComment() {
  if (!viewRow.value) return
  if (!commentText.value.trim()) { message.warning('请输入评论内容'); return }
  try {
    await addComment(viewRow.value.id, commentText.value.trim())
    commentText.value = ''
    message.success('评论已发表')
    await loadDetail(viewRow.value.id)
  } catch (e: any) { message.error(e?.message || '评论失败') }
}
function removeComment(id: string) {
  if (!viewRow.value) return
  Modal.confirm({
    title: '删除该评论？', centered: true,
    onOk: async () => { await deleteComment(id); message.success('已删除'); await loadDetail(viewRow.value!.id) }
  })
}

onMounted(async () => { await dicts.load(); await load() })
</script>

<template>
  <section class="ft-page wiki-favorites">
    <section class="ft-head">
      <a-tabs v-model:activeKey="tab" class="wiki-tabs">
        <a-tab-pane key="favorite" :tab="store.permName('wiki:favorite:list:my-favorite', '我的收藏')" />
        <a-tab-pane key="like" :tab="store.permName('wiki:favorite:list:my-liked', '我点赞的')" />
        <a-tab-pane key="published" :tab="store.permName('wiki:favorite:list:my-published', '我发布的')" />
      </a-tabs>
    </section>

    <section class="ft-head toolbar kb-favorite-toolbar">
      <a-input v-model:value="title" allow-clear placeholder="标题" class="fav-title" @pressEnter="resetAndLoad" />
      <a-input v-model:value="no" allow-clear placeholder="编号" class="fav-no" @pressEnter="resetAndLoad" />
      <a-input v-model:value="space" allow-clear placeholder="归属空间" class="fav-space" @pressEnter="resetAndLoad" />
      <a-input v-model:value="author" allow-clear placeholder="作者" class="fav-author" @pressEnter="resetAndLoad" />
      <span class="grow" />
      <a-button v-if="store.can('wiki:favorite:list:refresh')" @click="resetAndLoad">{{ store.permName('wiki:favorite:list:refresh', '刷新') }}</a-button>
    </section>

    <section class="ft-scroll ft-bottom">
      <div class="ft-table" :style="{ '--ft-min-width': '1040px' }">
        <a-table
          :columns="columns" :data-source="rows" :loading="loading"
          :pagination="{
            current: query.current, pageSize: query.size, total: rows.length,
            showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`,
            pageSizeOptions: ['10', '20', '50', '100']
          }"
          :scroll="rows.length ? { x: 1040 } : undefined"
          :class="{ 'tbl-empty-mode': !loading && !rows.length }"
          row-key="id" size="middle" @change="onPageChange"
        >
          <template #emptyText>
            <div class="tbl-empty"><a-empty v-if="!loading" :description="emptyText" /></div>
          </template>
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'title'">
              <a-tooltip :title="record.title"><a class="cell-ellipsis" @click="openView(record)">{{ record.title }}</a></a-tooltip>
            </template>
            <template v-else-if="column.key === 'spaceName'">
              <a-tooltip :title="record.spaceName || '-'"><span class="cell-ellipsis">{{ record.spaceName || '-' }}</span></a-tooltip>
            </template>
            <template v-else-if="column.key === 'category'">{{ dicts.categoryText(record.category) }}</template>
            <template v-else-if="column.key === 'updatedAt'">{{ fmtTime(record.updatedAt) }}</template>
            <template v-else-if="column.key === 'action'">
              <span class="action-links"><a v-if="store.can('wiki:favorite:list:view')" @click="openView(record)">{{ store.permName('wiki:favorite:list:view', '查看') }}</a></span>
            </template>
          </template>
        </a-table>
      </div>
    </section>

    <a-drawer v-model:open="viewOpen" :title="viewRow?.title || '查看知识'" :width="980" placement="right"
              class="drawer-body-flex" :footer="null"
              :body-style="{ display: 'flex', flexDirection: 'column', height: '100%' }">
      <a-tabs v-model:activeKey="detailTab">
        <a-tab-pane key="content" tab="正文" />
        <a-tab-pane key="comments" :tab="`评论(${comments.length})`" />
        <a-tab-pane v-if="isOwner(viewRow)" key="versions" :tab="`版本(${versions.length})`" />
      </a-tabs>
      <div v-if="detailTab === 'content' && viewRow" class="detail-pane">
        <KnowledgePreview :row="viewRow" />
      </div>
      <div v-else-if="detailTab === 'comments'" class="detail-pane">
        <div class="comment-form">
          <a-textarea v-model:value="commentText" :rows="3" maxlength="1000" placeholder="发表评论（最多 1000 字）" />
          <a-button type="primary" :disabled="!store.can('wiki:favorite:edit')" @click="submitComment">{{ store.permName('wiki:favorite:edit', '发表评论') }}</a-button>
        </div>
        <a-list :data-source="comments" size="small">
          <template #renderItem="{ item }">
            <a-list-item>
              <a-list-item-meta :title="`${item.authorName} · ${fmtTime(item.createdAt)}`" :description="item.content" />
              <template #actions>
                <a v-if="store.can('wiki:favorite:edit')" @click="removeComment(item.id)">删除</a>
              </template>
            </a-list-item>
          </template>
        </a-list>
        <a-empty v-if="!comments.length" description="暂无评论" />
      </div>
      <div v-else-if="detailTab === 'versions'" class="detail-pane version-pane">
        <a-list :data-source="versions" size="small">
          <template #renderItem="{ item }">
            <a-list-item :class="{ 'version-active': item.id === selectedVersionId }"
                         @click="selectedVersionId = item.id">
              <a-list-item-meta
                :title="`V${item.version} · ${item.source} · ${item.editorName}`"
                :description="`${item.changeNote || '无变更说明'} · ${fmtTime(item.createdAt)}`" />
            </a-list-item>
          </template>
        </a-list>
        <a-empty v-if="!versions.length" description="暂无版本记录" />
        <div class="version-preview">
          <KnowledgePreview v-if="selectedVersion" :row="versionPreviewRow" />
          <a-empty v-else description="请选择版本查看正文" />
        </div>
      </div>
    </a-drawer>
  </section>
</template>

<style scoped>
.kb-favorite-toolbar { margin-bottom: 18px !important; }
.fav-title { width: 200px; }
.fav-no { width: 150px; }
.fav-space { width: 160px; }
.fav-author { width: 120px; }
.detail-pane { flex: 1 1 auto; min-height: 0; display: flex; flex-direction: column; padding-top: 12px; }
.comment-form { display: flex; flex-direction: column; gap: 8px; margin-bottom: 16px; }
.comment-form .ant-btn { align-self: flex-end; }
.version-pane { flex: 1 1 auto; min-height: 0; display: flex; flex-direction: column; gap: 12px; }
.version-pane :deep(.ant-list-item) { cursor: pointer; }
.version-pane :deep(.version-active) { background: rgba(47, 84, 235, .06); }
.version-preview { flex: 1 1 auto; min-height: 0; display: flex; flex-direction: column; overflow: auto; border: 1px solid var(--border-subtle, #eef0f4); border-radius: 6px; padding: 8px 12px; }
.version-preview :deep(.kb-preview) { flex: 1 1 auto; min-height: 0; }
</style>
