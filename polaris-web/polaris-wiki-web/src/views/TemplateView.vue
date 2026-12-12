<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import WikiRichEditor from '@/components/WikiRichEditor.vue'
import WikiMarkdownEditor from '@/components/WikiMarkdownEditor.vue'
import { useThemeStore } from '@/stores/theme'
import {
  createTemplate, deleteTemplate, listTemplates, toggleTemplate, updateTemplate,
  type TemplateSave, type TemplateVO
} from '@/api/wiki'
import { fmtTime } from '@/utils/format'
import { useWikiDicts } from '@/composables/useWikiDicts'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const theme = useThemeStore()
const dicts = useWikiDicts()
const loading = ref(false)
const allRows = ref<TemplateVO[]>([])
const keyword = ref('')
const enabled = ref<boolean | undefined>(undefined)
const current = ref(1)
const pageSize = ref(20)

// 文档模板为配置类小数据（后端 listTemplates 一次性返回全量，无历史截断风险），此处仅本地分页展示；
// 与「业务列表必须服务端真分页」的红线不同，这里不是假分页。若将来模板量增长需改后端分页端点。
const rows = computed(() => allRows.value.slice((current.value - 1) * pageSize.value, current.value * pageSize.value))
const columns: any[] = [
  { title: '模板名称', dataIndex: 'name', key: 'name', width: 200 },
  { title: '分类', dataIndex: 'category', key: 'category', width: 120, align: 'center' },
  { title: '使用次数', dataIndex: 'usedCount', key: 'usedCount', width: 100, align: 'right' },
  { title: '状态', dataIndex: 'enabled', key: 'enabled', width: 100, align: 'center' },
  { title: '维护人', dataIndex: 'ownerName', key: 'ownerName', width: 120 },
  { title: '更新时间', dataIndex: 'updatedAt', key: 'updatedAt', width: 150 },
  { title: '操作', key: 'action', width: 200, align: 'left' }
]

const formOpen = ref(false)
const saving = ref(false)
const editingId = ref('')
const richEditorRef = ref<any>(null)
const form = reactive<TemplateSave>({ name: '', category: '', bodyTemplate: '', bodyFormat: 'RICH_TEXT', enabled: true, description: '' })
const bodyFormatOptions = [
  { value: 'RICH_TEXT', label: '富文本' },
  { value: 'MARKDOWN', label: 'Markdown' }
]

/** 切换正文格式时清空正文，避免 HTML 被 Markdown 编辑器当成纯文本（反之亦然）。 */
function onBodyFormatChange() { form.bodyTemplate = '' }

async function load() {
  loading.value = true
  try {
    allRows.value = (await listTemplates({ keyword: keyword.value || undefined, enabled: enabled.value })) || []
  } finally {
    loading.value = false
  }
}
function resetAndLoad() { current.value = 1; void load() }
/** AntDV table @change 第一个参数是 pagination 对象，不是 page/size 两个数字。 */
function onPageChange(pagination: { current?: number; pageSize?: number }) {
  current.value = Number(pagination?.current) || 1
  pageSize.value = Number(pagination?.pageSize) || 20
}
function onEnabledChange(v: boolean | undefined) { enabled.value = v; resetAndLoad() }

function openCreate() {
  editingId.value = ''
  Object.assign(form, { name: '', category: '', bodyTemplate: '', bodyFormat: 'RICH_TEXT', enabled: true, description: '' })
  formOpen.value = true
}
async function openEdit(row: TemplateVO) {
  editingId.value = row.id
  Object.assign(form, {
    name: row.name, category: row.category,
    bodyTemplate: row.bodyTemplate || '', bodyFormat: row.bodyFormat || 'RICH_TEXT',
    enabled: !!row.enabled, description: row.description || ''
  })
  formOpen.value = true
  if ((row.bodyFormat || 'RICH_TEXT') === 'RICH_TEXT' && row.bodyTemplate) {
    await nextTick()
    richEditorRef.value?.setTemplateHtml?.(row.bodyTemplate)
  }
}
async function save() {
  if (!form.name.trim()) { message.warning('请输入模板名称'); return }
  saving.value = true
  try {
    const payload: TemplateSave = {
      name: form.name.trim(), category: form.category,
      bodyTemplate: form.bodyTemplate || '', bodyFormat: form.bodyFormat || 'RICH_TEXT',
      enabled: form.enabled, description: form.description || ''
    }
    if (editingId.value) await updateTemplate(editingId.value, payload)
    else await createTemplate(payload)
    message.success('已保存')
    formOpen.value = false
    await load()
  } finally { saving.value = false }
}
async function toggle(row: TemplateVO) {
  try {
    await toggleTemplate(row.id, !row.enabled)
    await load()
  } catch (e: any) { message.error(e?.message || '操作失败') }
}
function remove(row: TemplateVO) {
  Modal.confirm({
    title: '删除该模板？', content: `「${row.name}」删除后不可恢复，确认吗？`,
    okButtonProps: { danger: true }, centered: true,
    onOk: async () => { await deleteTemplate(row.id); message.success('已删除'); await load() }
  })
}

onMounted(async () => { await dicts.load(); await load() })
</script>

<template>
  <section class="ft-page wiki-templates">
    <section class="ft-head toolbar">
      <a-input v-model:value="keyword" allow-clear placeholder="模板名 / 分类 / 负责人" class="wiki-search" @pressEnter="resetAndLoad" />
      <a-select v-model:value="enabled" allow-clear placeholder="状态" class="wiki-select"
                :options="[{ value: true, label: '启用' }, { value: false, label: '停用' }]"
                @change="onEnabledChange" />
      <span class="grow" />
      <a-button v-if="store.can('wiki:template:list:refresh')" @click="resetAndLoad">
        {{ store.permName('wiki:template:list:refresh', '刷新') }}
      </a-button>
      <a-button v-if="store.can('wiki:template:edit')" type="primary" @click="openCreate">{{ store.permName('wiki:template:edit', '新建模板') }}</a-button>
    </section>

    <section class="ft-scroll ft-bottom">
      <div class="ft-table" :style="{ '--ft-min-width': '1000px' }">
        <a-table
          :columns="columns"
          :data-source="rows"
          :loading="loading"
          :pagination="{
            current, pageSize, total: allRows.length, showSizeChanger: true,
            showTotal: (t: number) => `共 ${t} 条`, pageSizeOptions: ['10', '20', '50', '100']
          }"
          :scroll="rows.length ? { x: 1000 } : undefined"
          :class="{ 'tbl-empty-mode': !loading && !allRows.length }"
          row-key="id" size="middle"
          @change="onPageChange"
        >
          <template #emptyText>
            <div class="tbl-empty"><a-empty v-if="!loading" description="暂无模板" /></div>
          </template>
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'category'">{{ dicts.categoryText(record.category) }}</template>
            <template v-else-if="column.key === 'enabled'">
              <a-tag :color="record.enabled ? 'green' : 'default'">{{ record.enabled ? '启用' : '停用' }}</a-tag>
            </template>
            <template v-else-if="column.key === 'updatedAt'">{{ fmtTime(record.updatedAt) }}</template>
            <template v-else-if="column.key === 'action'">
              <span class="action-links">
                <a v-if="store.can('wiki:template:edit') && store.can('wiki:template:edit:edit') && !record.enabled" @click="openEdit(record)">{{ store.permName('wiki:template:edit:edit', '编辑') }}</a>
                <a v-if="store.can('wiki:template:edit') && store.can('wiki:template:edit:toggle')" @click="toggle(record)">{{ record.enabled ? store.permName('wiki:template:edit:toggle', '停用') : store.permName('wiki:template:edit:toggle', '启用') }}</a>
                <a v-if="store.can('wiki:template:edit') && store.can('wiki:template:edit:delete') && !record.enabled" @click="remove(record)">{{ store.permName('wiki:template:edit:delete', '删除') }}</a>
                <span v-if="!store.can('wiki:template:edit')" class="link-disabled">只读</span>
              </span>
            </template>
          </template>
        </a-table>
      </div>
    </section>

    <a-drawer v-model:open="formOpen" :title="editingId ? '编辑模板' : '新建模板'" :width="820"
              placement="right" :footer="null">
      <a-form layout="vertical">
        <a-form-item label="模板名称" required>
          <a-input v-model:value="form.name" maxlength="60" placeholder="请输入模板名称" />
        </a-form-item>
        <a-form-item label="分类">
          <a-select v-model:value="form.category" allow-clear :options="dicts.categories.value" />
        </a-form-item>
        <a-form-item label="正文模板">
          <div class="body-tpl-format">
            <span class="body-tpl-format-label">正文格式</span>
            <a-radio-group v-model:value="form.bodyFormat" size="small" @change="onBodyFormatChange">
              <a-radio-button v-for="o in bodyFormatOptions" :key="o.value" :value="o.value">{{ o.label }}</a-radio-button>
            </a-radio-group>
          </div>
          <div class="body-tpl-editor">
            <WikiRichEditor
              v-if="(form.bodyFormat || 'RICH_TEXT') === 'RICH_TEXT'"
              ref="richEditorRef"
              v-model="form.bodyTemplate"
              :theme="theme.mode"
              placeholder="排版成品文档正文，选择该模板的知识将自动载入正文"
            />
            <WikiMarkdownEditor
              v-else
              v-model="form.bodyTemplate"
              :theme="theme.mode"
              :height="260"
            />
          </div>
        </a-form-item>
        <a-form-item label="说明">
          <a-textarea v-model:value="form.description" :rows="3" maxlength="300" />
        </a-form-item>
        <a-form-item label="状态">
          <a-switch v-model:checked="form.enabled" />
        </a-form-item>
      </a-form>
      <div class="drawer-footer">
        <a-button @click="formOpen = false">取消</a-button>
        <a-button type="primary" :loading="saving" @click="save">保存</a-button>
      </div>
    </a-drawer>
  </section>
</template>

<style scoped>
.wiki-templates { height: calc(100vh - 96px); }
.wiki-search { width: 260px; }
.wiki-select { width: 150px; }
.body-tpl-format { display: flex; align-items: center; gap: 10px; margin-bottom: 8px; }
.body-tpl-format-label { font-size: 12px; color: var(--muted, #999); flex: 0 0 auto; }
.body-tpl-editor { border: 1px solid var(--border-subtle, #e5e6eb); border-radius: 6px; overflow: hidden; }
.body-tpl-editor :deep(.wiki-rich-editor), .body-tpl-editor :deep(.wiki-md-editor) { border: 0; border-radius: 0; }
.drawer-footer { display: flex; justify-content: flex-end; gap: 8px; padding-top: 12px; }
</style>
