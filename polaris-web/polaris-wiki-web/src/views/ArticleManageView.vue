<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { message, Modal } from 'ant-design-vue'
import {
  buildDirTree, changeArticleStatus, deleteArticle, deleteDir, downloadArticle, fetchArticleApproval, getArticle,
  listArticles, listDirTree, listVersions, renameDir, createDir, rollbackVersion, submitArticle,
  type ArticleVO, type DirVO, type VersionVO
} from '@/api/wiki'
import { fmtTime } from '@/utils/format'
import { downloadBase64, triggerDownload } from '@/utils/download'
import { useWikiDicts } from '@/composables/useWikiDicts'
import { useApprovalSwitch } from '@/composables/useApprovalSwitch'
import { useUserStore } from '@/stores/user'
import WikiDirTree from '@/components/WikiDirTree.vue'
import WikiOrgTree from '@/components/WikiOrgTree.vue'
import ArticleFormDrawer from '@/components/ArticleFormDrawer.vue'
import KnowledgePreview from '@/components/KnowledgePreview.vue'
import ApprovalDetailDrawer from '@/components/ApprovalDetailDrawer.vue'

const store = useUserStore()
const dicts = useWikiDicts()
const approvalSwitch = useApprovalSwitch()

const canPublic = () => store.can('wiki:article:list:public')
const canScoped = () => store.can('wiki:article:list:authorized')
const tab = ref<'public' | 'scoped'>(canPublic() ? 'public' : 'scoped')
const loading = ref(false)
const rows = ref<ArticleVO[]>([])
const total = ref(0)
const keyword = ref('')
const category = ref<string | undefined>(undefined)
const status = ref<string | undefined>(undefined)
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
  { title: '可见范围', dataIndex: 'visibility', key: 'visibility', width: 120, align: 'center' },
  { title: '归属空间', dataIndex: 'spaceName', key: 'spaceName', width: 160 },
  { title: '作者', dataIndex: 'authorName', key: 'authorName', width: 110 },
  { title: '状态', dataIndex: 'status', key: 'status', width: 100, align: 'center' },
  { title: '版本', dataIndex: 'version', key: 'version', width: 80, align: 'center' },
  { title: '更新时间', dataIndex: 'updatedAt', key: 'updatedAt', width: 150 },
  { title: '操作', key: 'action', width: 360, align: 'left', fixed: 'right' }
]

/** 附件走签名直链，富文本/Markdown 走后端生成的 PDF 字节。 */
async function downloadRow(row: ArticleVO) {
  try {
    const res = await downloadArticle(row.id)
    if (res.type === 'URL' && res.url) triggerDownload(res.fileName || row.title, res.url)
    else if (res.type === 'PDF' && res.content) downloadBase64(res.fileName || `${row.title}.pdf`, res.content)
    else message.error('下载失败：没有可用文件')
  } catch (e: any) {
    message.error(e?.message || '下载失败')
  }
}

const formOpen = ref(false)
const editing = ref<ArticleVO | null>(null)
const formView = ref<'public' | 'scoped'>('public')

const viewOpen = ref(false)
const viewRow = ref<ArticleVO | null>(null)
const approvalOpen = ref(false)
const approvalInstanceId = ref<string | null>(null)

const versionOpen = ref(false)
const versionRow = ref<ArticleVO | null>(null)
const versions = ref<VersionVO[]>([])
const selectedVersionId = ref('')
const versionSaving = ref(false)

/** 历史版本查看/回滚只认知识上传人：账号 ID 取 JWT sub 精确值，中文昵称兜底兼容存量数据。 */
function isOwner(row: ArticleVO | null): boolean {
  if (!row) return false
  if (row.authorId && store.accountId && String(row.authorId) === store.accountId) return true
  return !!row.authorName && row.authorName === store.displayName
}
const selectedVersion = computed(() => versions.value.find((v) => v.id === selectedVersionId.value) || null)
const versionPreviewRow = computed<ArticleVO>(() => {
  const base = versionRow.value
  const v = selectedVersion.value
  return base ? {
    ...base,
    summary: v?.summary ?? base.summary,
    content: v?.content ?? base.content,
    templateName: v?.templateName ?? base.templateName
  } : ({} as ArticleVO)
})

const dirModalOpen = ref(false)
const dirSaving = ref(false)
const dirEditing = ref<DirVO | null>(null)
const dirParent = ref('')
const dirName = ref('')

async function load() {
  loading.value = true
  try {
    const res = await listArticles({
      view: tab.value, keyword: keyword.value || undefined, category: category.value || undefined,
      status: status.value || undefined, dirId: tab.value === 'public' ? (selectedDir.value || undefined) : undefined,
      orgCode: tab.value === 'scoped' ? (selectedOrg.value || undefined) : undefined,
      current: query.current, size: query.size
    })
    rows.value = res?.list || []
    total.value = Number(res?.total || 0)
  } finally {
    loading.value = false
  }
}
async function loadDirs() {
  dirs.value = (await listDirTree().catch(() => [])) || []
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
  keyword.value = ''; category.value = undefined; status.value = undefined
  selectedDir.value = ''; selectedOrg.value = ''
  resetAndLoad()
}

function openCreate() {
  if (!store.can('wiki:article:create')) { message.warning('没有新建知识权限'); return }
  editing.value = null
  formView.value = tab.value
  formOpen.value = true
}
async function openEdit(row: ArticleVO) {
  if (!store.can('wiki:article:edit')) { message.warning('没有编辑知识权限'); return }
  try {
    editing.value = await getArticle(row.id)
    formView.value = tab.value
    formOpen.value = true
  } catch (e: any) { message.error(e?.message || '读取知识详情失败') }
}
async function openView(row: ArticleVO) {
  try {
    viewRow.value = await getArticle(row.id)
    viewOpen.value = true
  } catch (e: any) { message.error(e?.message || '读取知识详情失败') }
}
async function openApproval(row: ArticleVO) {
  try {
    const info = await fetchArticleApproval(row.id)
    if (!info?.instanceId) { message.info('该知识尚未发起审批'); return }
    approvalInstanceId.value = info.instanceId
    approvalOpen.value = true
  } catch (e: any) { message.error(e?.message || '反查审批信息失败') }
}
async function openVersions(row: ArticleVO) {
  if (!isOwner(row)) { message.warning('仅知识上传人可查看历史版本'); return }
  versionRow.value = row
  versions.value = []
  selectedVersionId.value = ''
  versionOpen.value = true
  try {
    versions.value = await listVersions(row.id)
    selectedVersionId.value = versions.value[0]?.id || ''
  } catch (e: any) { message.error(e?.message || '读取历史版本失败') }
}
function rollbackSelected() {
  const row = versionRow.value
  const version = selectedVersion.value
  if (!row || !version || !isOwner(row)) return
  Modal.confirm({
    title: `回滚到 V${version.version}？`,
    content: '将以该版本的正文覆盖当前正文，并生成一条新的版本记录，确认吗？',
    centered: true,
    onOk: async () => {
      versionSaving.value = true
      try {
        await rollbackVersion(row.id, version.id)
        message.success('已回滚，新版本已生成')
        versions.value = await listVersions(row.id)
        selectedVersionId.value = versions.value[0]?.id || ''
        await load()
      } catch (e: any) { message.error(e?.message || '回滚失败') } finally { versionSaving.value = false }
    }
  })
}
function submit(row: ArticleVO, bizType: string) {
  if (!store.can('wiki:article:submit')) { message.warning('没有提交审批权限'); return }
  Modal.confirm({
    title: bizType === 'wiki.article.offline' ? '提交下线审批？' : '提交发布审批？',
    content: '提交后将进入审批流程，由审批中心审批通过后生效，确认吗？',
    centered: true,
    onOk: async () => {
      await submitArticle(row.id, bizType)
      message.success('已提交审批')
      await load()
    }
  })
}
function changeStatus(row: ArticleVO, status: 'PUBLISHED' | 'ARCHIVED') {
  if (!store.can('wiki:article:submit')) { message.warning('没有发布/下线权限'); return }
  const publish = status === 'PUBLISHED'
  Modal.confirm({
    title: publish ? '发布该公开知识？' : '下线该公开知识？',
    content: publish
      ? '发布后所有有知识库访问权限的人都可以看到，确认吗？'
      : '下线后将不再出现在知识浏览中，确认吗？',
    centered: true,
    onOk: async () => {
      await changeArticleStatus(row.id, status)
      message.success(publish ? '已发布' : '已下线')
      await load()
    }
  })
}
function remove(row: ArticleVO) {
  if (!store.can('wiki:article:delete')) { message.warning('没有删除知识权限'); return }
  Modal.confirm({
    title: tab.value === 'public' ? '删除该公开知识？' : '删除该草稿知识？',
    content: `「${row.title}」删除后不可恢复，确认吗？`,
    okButtonProps: { danger: true }, centered: true,
    onOk: async () => { await deleteArticle(row.id); message.success('已删除'); await load() }
  })
}

function openCreateDir(parentId: string) {
  dirEditing.value = null
  dirParent.value = parentId || ''
  dirName.value = ''
  dirModalOpen.value = true
}
function openRenameDir(node: DirVO) {
  dirEditing.value = node
  dirParent.value = node.parentId || ''
  dirName.value = node.name
  dirModalOpen.value = true
}
async function saveDir() {
  if (!dirName.value.trim()) { message.warning('请输入目录名称'); return }
  dirSaving.value = true
  try {
    if (dirEditing.value) await renameDir(dirEditing.value.id, { name: dirName.value.trim() })
    else await createDir({ name: dirName.value.trim(), parentId: dirParent.value || null })
    message.success('已保存')
    dirModalOpen.value = false
    await loadDirs()
    await load()
  } finally { dirSaving.value = false }
}
async function removeDir(node: DirVO) {
  try {
    await deleteDir(node.id)
    message.success('已删除')
    if (selectedDir.value === node.id) selectedDir.value = ''
    await loadDirs()
    await load()
  } catch (e: any) { message.error(e?.message || '删除目录失败') }
}
function statusColor(value?: string) {
  return ({ DRAFT: 'default', PENDING: 'processing', PUBLISHED: 'green', ARCHIVED: 'default' } as Record<string, string>)[value || ''] || 'default'
}
function visibilityColor(value?: string) {
  return ({ PUBLIC: 'blue', ORG: 'cyan', SPECIFIED: 'purple' } as Record<string, string>)[value || ''] || 'default'
}

onMounted(async () => {
  await Promise.all([dicts.load(), approvalSwitch.load()])
  await loadDirs()
  await load()
  await nextTick()
  measureTableHeight()
  tableResizeObserver = new ResizeObserver(() => measureTableHeight())
  if (tableHostRef.value) tableResizeObserver.observe(tableHostRef.value)
})
onBeforeUnmount(() => tableResizeObserver?.disconnect())
watch([rows, loading, tab], async () => {
  await nextTick()
  measureTableHeight()
})
</script>

<template>
  <section class="ft-page wiki-manage">
    <a-tabs v-model:activeKey="tab" class="wiki-tabs" @change="onTabChange">
      <a-tab-pane v-if="canPublic()" key="public" :tab="store.permName('wiki:article:list:public', '公开知识')" />
      <a-tab-pane v-if="canScoped()" key="scoped" :tab="store.permName('wiki:article:list:authorized', '授权知识')" />
    </a-tabs>

    <section class="ft-head toolbar">
      <a-input-search v-model:value="keyword" allow-clear placeholder="标题 / 编号" class="wiki-search" @search="resetAndLoad" />
      <a-select v-model:value="category" allow-clear placeholder="分类" class="wiki-select"
                :options="dicts.categories.value" @change="resetAndLoad" />
      <a-select v-model:value="status" allow-clear placeholder="状态" class="wiki-select"
                :options="dicts.statuses.value" @change="resetAndLoad" />
      <span class="grow" />
      <a-button v-if="store.can('wiki:article:list:refresh')" @click="resetAndLoad">
        {{ store.permName('wiki:article:list:refresh', '刷新') }}
      </a-button>
      <a-button v-if="store.can('wiki:article:create')" type="primary" @click="openCreate">{{ store.permName('wiki:article:create', '新建知识') }}</a-button>
    </section>

    <section class="panel-tree-layout ft-bottom">
      <aside class="panel-tree-side">
        <WikiDirTree
          v-if="tab === 'public'"
          :nodes="dirTree" :selected="selectedDir"
          :readonly="!store.can('wiki:article:list:kb-manage')"
          @select="(id: string) => { selectedDir = id; resetAndLoad() }"
          @create="openCreateDir" @rename="openRenameDir" @delete="removeDir"
        />
        <WikiOrgTree v-else :selected="selectedOrg"
                     @select="(code: string) => { selectedOrg = code; resetAndLoad() }" />
      </aside>

      <section ref="tableHostRef" class="panel-tree-main ft-scroll ft-bottom">
        <div class="ft-table tree-table-card" :style="{ '--ft-min-width': '1620px' }">
          <a-table
            :columns="columns"
            :data-source="rows"
            :loading="loading"
            :pagination="{
              current: query.current, pageSize: query.size, total,
              showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`,
              pageSizeOptions: ['10', '20', '50', '100']
            }"
            :scroll="rows.length ? { x: 1620, y: tableScrollY > 0 ? tableScrollY : 320 } : undefined"
            :class="{ 'tbl-empty-mode': !loading && !rows.length }"
            row-key="id" size="middle"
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
              <template v-else-if="column.key === 'visibility'">
                <a-tag :color="visibilityColor(record.visibility)">{{ dicts.visibilityText(record.visibility) }}</a-tag>
              </template>
              <template v-else-if="column.key === 'status'">
                <a-tag :color="statusColor(record.status)">{{ dicts.statusText(record.status) }}</a-tag>
              </template>
              <template v-else-if="column.key === 'updatedAt'">{{ fmtTime(record.updatedAt) }}</template>
              <template v-else-if="column.key === 'action'">
                <span class="action-links">
                  <a v-if="store.can('wiki:article:list:view')" @click="openView(record)">{{ store.permName('wiki:article:list:view', '查看') }}</a>
                  <a v-if="store.can('wiki:article:list:download')" @click="downloadRow(record)">{{ store.permName('wiki:article:list:download', '下载') }}</a>
                  <a v-if="store.can('wiki:article:list:history-version') && isOwner(record)" @click="openVersions(record)">{{ store.permName('wiki:article:list:history-version', '历史版本') }}</a>
                  <a v-if="store.can('wiki:article:edit') && (record.status === 'DRAFT' || record.status === 'ARCHIVED')"
                     @click="openEdit(record)">{{ store.permName('wiki:article:edit', '编辑') }}</a>
                  <template v-if="record.visibility === 'PUBLIC' || !approvalSwitch.enabled.value">
                    <a v-if="store.can('wiki:article:submit') && record.status === 'ARCHIVED'"
                       @click="changeStatus(record, 'PUBLISHED')">{{ store.permName('wiki:article:submit', '发布') }}</a>
                    <a v-if="store.can('wiki:article:submit') && record.status === 'DRAFT'"
                       @click="changeStatus(record, 'PUBLISHED')">{{ store.permName('wiki:article:submit', '发布') }}</a>
                    <a v-if="store.can('wiki:article:submit') && store.can('wiki:article:submit:offline') && record.status === 'PUBLISHED'"
                       @click="changeStatus(record, 'ARCHIVED')">{{ store.permName('wiki:article:submit:offline', '下线') }}</a>
                  </template>
                  <template v-else>
                    <a v-if="store.can('wiki:article:submit') && store.can('wiki:article:submit:submit') && record.status === 'DRAFT'"
                       @click="submit(record, 'wiki.article.publish')">{{ store.permName('wiki:article:submit:submit', '提交审批') }}</a>
                    <a v-if="store.can('wiki:article:submit') && store.can('wiki:article:submit:offline') && record.status === 'PUBLISHED'"
                       @click="submit(record, 'wiki.article.offline')">{{ store.permName('wiki:article:submit:offline', '下线') }}</a>
                    <a v-if="store.can('wiki:article:submit') && store.can('wiki:article:list:approval') && record.status !== 'DRAFT'" @click="openApproval(record)">{{ store.permName('wiki:article:list:approval', '审批信息') }}</a>
                  </template>
                  <a v-if="store.can('wiki:article:delete') && (record.status === 'DRAFT' || record.status === 'ARCHIVED')"
                     @click="remove(record)">{{ store.permName('wiki:article:delete', '删除') }}</a>
                </span>
              </template>
            </template>
          </a-table>
        </div>
      </section>
    </section>

    <ArticleFormDrawer v-model:open="formOpen" :editing="editing" :view="formView" @saved="load" />

    <a-drawer v-model:open="viewOpen" :title="viewRow?.title || '查看知识'" :width="980" placement="right"
              class="drawer-body-flex" :footer="null"
              :body-style="{ display: 'flex', flexDirection: 'column', height: '100%' }">
      <div v-if="viewRow" class="view-meta">
        <a-descriptions :column="2" size="small" bordered>
          <a-descriptions-item label="编号">{{ viewRow.no }}</a-descriptions-item>
          <a-descriptions-item label="分类">{{ dicts.categoryText(viewRow.category) }}</a-descriptions-item>
          <a-descriptions-item label="可见范围">{{ dicts.visibilityText(viewRow.visibility) }}</a-descriptions-item>
          <a-descriptions-item label="状态">{{ dicts.statusText(viewRow.status) }}</a-descriptions-item>
          <a-descriptions-item label="归属空间">{{ spaceNameOf(viewRow) }}</a-descriptions-item>
          <a-descriptions-item label="作者">{{ viewRow.authorName || '-' }}</a-descriptions-item>
        </a-descriptions>
      </div>
      <KnowledgePreview v-if="viewRow" :row="viewRow" />
    </a-drawer>

    <a-drawer v-model:open="versionOpen" title="历史版本" :width="980" placement="right"
              class="version-drawer drawer-body-flex" :footer="null"
              :body-style="{ display: 'flex', flexDirection: 'column', height: '100%' }">
      <template v-if="versionRow">
        <div class="version-head">
          <span>{{ versionRow.no }} · {{ versionRow.title }}</span>
          <span v-if="isOwner(versionRow)" class="version-owner-tip">仅上传人可查看与回滚</span>
        </div>
        <div class="version-body">
          <div class="version-list">
            <a-list v-if="versions.length" :data-source="versions" size="small">
              <template #renderItem="{ item }">
                <a-list-item :class="{ 'version-active': item.id === selectedVersionId }"
                             @click="selectedVersionId = item.id">
                  <a-list-item-meta
                    :title="`V${item.version} · ${item.source} · ${item.editorName}`"
                    :description="`${item.changeNote || '无变更说明'} · ${fmtTime(item.createdAt)}`" />
                </a-list-item>
              </template>
            </a-list>
            <a-empty v-else description="暂无版本记录" />
          </div>
          <div class="version-preview">
            <KnowledgePreview v-if="selectedVersion" :row="versionPreviewRow" />
            <a-empty v-else description="请选择版本查看正文" />
          </div>
        </div>
        <div class="version-footer">
          <a-button v-if="isOwner(versionRow) && store.can('wiki:article:edit') && (versionRow.status === 'DRAFT' || versionRow.status === 'ARCHIVED')"
                    danger :disabled="!selectedVersion" :loading="versionSaving" @click="rollbackSelected">{{ store.permName('wiki:article:edit', '回滚到该版本') }}</a-button>
          <span v-else-if="isOwner(versionRow)" class="version-owner-tip">已发布或审批中的知识不可回滚，请先下线</span>
        </div>
      </template>
    </a-drawer>

    <ApprovalDetailDrawer v-model:open="approvalOpen" :instance-id="approvalInstanceId" @done="load" />

    <a-modal v-model:open="dirModalOpen" :title="dirEditing ? '重命名目录' : '新建目录'" :width="480"
             :confirm-loading="dirSaving" centered @ok="saveDir">
      <a-form layout="vertical">
        <a-form-item label="目录名称" required>
          <a-input v-model:value="dirName" maxlength="60" placeholder="请输入目录名称" />
        </a-form-item>
      </a-form>
    </a-modal>
  </section>
</template>

<style scoped>
.wiki-manage { height: calc(100vh - 96px); }
.wiki-tabs { flex: 0 0 auto; }
.wiki-search { width: 360px; }
.wiki-select { width: 150px; }
.tree-table-card { flex: 1 1 auto; min-height: 0; display: flex; flex-direction: column; }
/* 本页操作链接最多六个，收紧间距后可容纳在 300px 操作列内，避免无谓留白 */
.tree-table-card .action-links { gap: 8px; }
.tree-table-card :deep(.ant-table-wrapper),
.tree-table-card :deep(.ant-spin-nested-loading),
.tree-table-card :deep(.ant-spin-container),
.tree-table-card :deep(.ant-table) { flex: 1 0 auto; display: flex; flex-direction: column; }
.view-meta { flex: 0 0 auto; margin-bottom: 12px; }
.version-head { flex: 0 0 auto; display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.version-owner-tip { color: var(--muted, #999); font-size: 12px; }
.version-body { display: flex; gap: 12px; flex: 1 1 auto; min-height: 0; overflow: hidden; }
.version-list { flex: 0 0 320px; display: flex; flex-direction: column; overflow: auto; border: 1px solid var(--border-subtle, #eef0f4); border-radius: 6px; }
.version-list :deep(.ant-list-item) { cursor: pointer; }
.version-list :deep(.version-active) { background: rgba(47, 84, 235, .06); }
.version-list :deep(.ant-empty), .version-preview :deep(.ant-empty) { margin: auto; }
.version-preview { flex: 1 1 auto; min-width: 0; display: flex; flex-direction: column; overflow: auto; border: 1px solid var(--border-subtle, #eef0f4); border-radius: 6px; padding: 8px 12px; }
.version-preview :deep(.kb-preview) { flex: 1 1 auto; min-height: 0; }
.version-footer { flex: 0 0 auto; display: flex; justify-content: flex-end; padding-top: 12px; }
</style>
