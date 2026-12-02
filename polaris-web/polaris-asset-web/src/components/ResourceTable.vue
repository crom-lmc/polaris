<template>
  <div class="page-shell">
    <div class="ft-head toolbar">
      <a-input v-model:value="keyword" :placeholder="config.searchPlaceholder" allow-clear class="search-input" @press-enter="load" />
      <a-select v-if="config.statusOptions?.length" v-model:value="status" placeholder="状态" allow-clear class="status-select"
                :options="config.statusOptions" @change="load" />
      <span class="grow" />
      <a-button title="刷新" @click="load">刷新</a-button>
      <a-button v-if="config.createPerm && store.can(config.createPerm)" type="primary" @click="openCreate">
        <PlusOutlined /> 新建
      </a-button>
    </div>
    <div v-if="!config.hideTable" class="panel-card ft-scroll ft-bottom">
      <a-table class="ft-table" row-key="id" :columns="tableColumns" :data-source="rows" :loading="loading"
               :scroll="rows.length ? { x: config.minWidth, y: 'max(320px, calc(100vh - 300px))' } : undefined"
               :pagination="pagination" :style="{ '--ft-min-width': config.minWidth + 'px' }"
               :class="{ 'tbl-empty-mode': !loading && !rows.length }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'status'">
            <a-tag :color="statusColor(String(record.status))">{{ statusText(String(record.status)) }}</a-tag>
          </template>
          <template v-else-if="column.dataIndex === 'action'">
            <span class="action-links">
              <a-button v-for="a in visibleActions(record)" :key="a.label" type="link" size="small"
                        :danger="a.danger" @click="runAction(a, record)">{{ a.label }}</a-button>
              <a-button v-if="canEdit(record)" type="link" size="small" @click="openEdit(record)">编辑</a-button>
            </span>
          </template>
          <template v-else-if="column.ellipsis">
            <a-tooltip :title="String(record[column.dataIndex] ?? '')">
              <span class="cell-ellipsis">{{ record[column.dataIndex] ?? '-' }}</span>
            </a-tooltip>
          </template>
          <template v-else>{{ record[column.dataIndex] ?? '-' }}</template>
        </template>
        <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="暂无数据" /></div></template>
      </a-table>
    </div>
    <a-empty v-if="config.hideTable" description="使用右上角按钮新建记录" class="empty-hint" />

    <a-drawer v-model:open="formOpen" :title="editingId ? '编辑' : '新建'" :width="560" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form :model="form" layout="vertical">
        <a-form-item v-for="f in config.fields" :key="f.key" :label="f.label" :required="f.required">
          <!-- 资产编号：只读输入框，点击弹出资产卡片选择弹窗 -->
          <a-input v-if="f.type === 'asset'" v-model:value="form[f.key]" readonly
                   :placeholder="f.placeholder || '点击选择资产编号'" class="pick-input"
                   @click="openPicker(f)">
            <template #suffix><ApartmentOutlined class="pick-icon" /></template>
          </a-input>
          <!-- 物品名称：只读输入框，点击弹出低值易耗品选择弹窗 -->
          <a-input v-else-if="f.type === 'consumable'" v-model:value="form[f.key]" readonly
                   :placeholder="f.placeholder || '点击选择物品'" class="pick-input"
                   @click="openPicker(f)">
            <template #suffix><ApartmentOutlined class="pick-icon" /></template>
          </a-input>
          <!-- 人员：只读输入框，点击弹出选人弹窗；选中带出组织 -->
          <a-input v-if="f.type === 'person'" v-model:value="form[f.key]" readonly
                   :placeholder="f.placeholder || '点击选择人员'" class="pick-input"
                   @click="openPicker(f)">
            <template #suffix><UserOutlined class="pick-icon" /></template>
          </a-input>
          <!-- 组织：只读展示（由人员带出）或点击弹窗独立选择 -->
          <a-input v-else-if="f.type === 'org' || f.readonly" v-model:value="form[f.key]" :readonly="!!f.readonly"
                   :placeholder="f.placeholder || (f.readonly ? '选择人员后自动带出，不可修改' : '点击选择组织')"
                   :class="{ 'pick-input': !f.readonly }" @click="!f.readonly && openPicker(f)">
            <template v-if="!f.readonly" #suffix><ApartmentOutlined class="pick-icon" /></template>
          </a-input>
          <a-select v-else-if="f.type === 'select' && f.options" v-model:value="form[f.key]" :options="f.options" allow-clear />
          <a-input v-else-if="f.type === 'textarea'" v-model:value="form[f.key]" type="textarea" :rows="3" :placeholder="f.placeholder" />
          <a-input-number v-else-if="f.type === 'number'" v-model:value="form[f.key]" class="full" :min="0" />
          <!-- 日期：统一日期选择器，value-format 让 v-model 直接拿到 yyyy-MM-dd 字符串 -->
          <a-date-picker v-else-if="f.type === 'date'" v-model:value="form[f.key]" value-format="YYYY-MM-DD"
                         class="full" :placeholder="f.placeholder || 'YYYY-MM-DD'" />
          <!-- 会计期间：月份选择器，提交 yyyy-MM -->
          <a-date-picker v-else-if="f.type === 'month'" v-model:value="form[f.key]" picker="month"
                         value-format="YYYY-MM" class="full" :placeholder="f.placeholder || 'YYYY-MM'" />
          <a-input v-else v-model:value="form[f.key]" :placeholder="f.placeholder" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="formOpen = false">取消</a-button>
          <a-button type="primary" :loading="saving" @click="submit">确定</a-button>
        </a-space>
      </template>
    </a-drawer>

    <!-- 物品名称选择弹窗：低值易耗品台账 -->
    <EntityPickerModal v-model:open="consumablePickerOpen" title="选择物品" :columns="consumableColumns"
                       row-key="id" :initial-value="pickerField ? form[pickerField.key] : ''" initial-match-key="name"
                       placeholder="物品名称 / 规格" :load="loadConsumablePicker" @confirm="onConsumablePicked" />
    <!-- 资产编号选择弹窗：资产卡片台账，仅显示在库资产 -->
    <EntityPickerModal v-model:open="assetPickerOpen" title="选择资产编号" :columns="assetColumns"
                       row-key="assetNo" :initial-value="pickerField ? form[pickerField.key] : ''" initial-match-key="assetNo"
                       placeholder="资产编号 / 资产名称 / 规格型号" :load="loadAssetPicker" @confirm="onAssetPicked" />
    <!-- 人员选择弹窗：复用合同/财务同款 EHR 组织代理数据 -->
    <EntityPickerModal v-model:open="personPickerOpen" title="选择人员" :columns="personColumns"
                       row-key="empNo" :initial-value="pickerField ? form[pickerField.key] : ''" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadPersonPicker" @confirm="onPersonPicked" />
    <!-- 组织选择弹窗 -->
    <EntityPickerModal v-model:open="orgPickerOpen" title="选择组织" :columns="orgColumns"
                       row-key="code" :initial-value="pickerField ? form[pickerField.key] : ''" initial-match-key="name"
                       placeholder="组织名称 / 编码" :load="loadOrgPicker" @confirm="onOrgPicked" />

    <a-drawer v-model:open="detailOpen" title="详情" :width="640">
      <a-descriptions :column="1" bordered>
        <a-descriptions-item v-for="c in config.columns.filter(c => c.dataIndex !== 'action')" :key="c.dataIndex" :label="c.title">
          {{ detailText(c, detailRow) }}
        </a-descriptions-item>
      </a-descriptions>
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { ApartmentOutlined, PlusOutlined, UserOutlined } from '@ant-design/icons-vue'
import EntityPickerModal, { type PickerColumn, type PickerLoadParams, type PickerResult, type PickerRow } from '@shared/components/EntityPickerModal.vue'
import { del, get, post, put } from '@/api/app'
import { useUserStore } from '@/stores/user'
import type { FieldDef, PageConfig, RowAction } from '@/config/pages'

const props = defineProps<{ config: PageConfig }>()
const store = useUserStore()
const basePath = computed(() => `/api/${props.config.appCode}/${props.config.path}`)
const rows = ref<Array<Record<string, any>>>([])
const keyword = ref('')
const status = ref<string | undefined>(undefined)
const current = ref(1)
const size = ref(20)
const total = ref(0)
const loading = ref(false)
const formOpen = ref(false)
const detailOpen = ref(false)
const detailRow = ref<Record<string, any>>({})
const editingId = ref('')
const saving = ref(false)
const form = reactive<Record<string, any>>({})

// ===== 人员/组织弹窗选择（复用 contract 组织代理端点，前端不直连 EHR）=====
const personPickerOpen = ref(false)
const orgPickerOpen = ref(false)
const assetPickerOpen = ref(false)
const consumablePickerOpen = ref(false)
const pickerField = ref<FieldDef | null>(null)
const consumableColumns: PickerColumn[] = [
  { title: '物品名称', dataIndex: 'name', ellipsis: true },
  { title: '分类', dataIndex: 'category', width: 120 },
  { title: '规格', dataIndex: 'spec', ellipsis: true },
  { title: '单位', dataIndex: 'unit', width: 80 },
  { title: '库存', dataIndex: 'stock', width: 80 }
]
const assetColumns: PickerColumn[] = [
  { title: '资产编号', dataIndex: 'assetNo', width: 170 },
  { title: '资产名称', dataIndex: 'name', ellipsis: true },
  { title: '规格型号', dataIndex: 'spec', ellipsis: true },
  { title: '使用部门', dataIndex: 'deptName', width: 140 },
  { title: '状态', dataIndex: 'statusText', width: 90 }
]
const personColumns: PickerColumn[] = [
  { title: '姓名', dataIndex: 'name', width: 110 },
  { title: '工号', dataIndex: 'empNo', width: 130 },
  { title: '所属组织', dataIndex: 'orgName', ellipsis: true }
]
const orgColumns: PickerColumn[] = [
  { title: '组织编码', dataIndex: 'code', width: 140 },
  { title: '组织名称', dataIndex: 'name', ellipsis: true },
  { title: '类型', dataIndex: 'typeName', width: 100 }
]
const orgNodes = ref<Array<{ id: string; name: string; code?: string }>>([])

function openPicker(f: FieldDef) {
  pickerField.value = f
  if (f.type === 'person') personPickerOpen.value = true
  else if (f.type === 'asset') assetPickerOpen.value = true
  else if (f.type === 'consumable') consumablePickerOpen.value = true
  else orgPickerOpen.value = true
}

async function loadConsumablePicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    const res = await get<{ records: Array<Record<string, any>> }>('/api/asset/consumables',
      { keyword: '', current: 1, size: 500 })
    const kw = params.keyword.trim().toLowerCase()
    const filtered = (res?.records || []).filter((r) => !kw ||
      [r.name, r.spec, r.category].join(' ').toLowerCase().includes(kw))
    const start = (params.page - 1) * params.size
    return { records: filtered.slice(start, start + params.size), total: filtered.length }
  } catch { return { records: [], total: 0 } }
}

async function loadAssetPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    const statuses = pickerField.value?.assetStatuses?.length ? pickerField.value.assetStatuses : ['IDLE']
    const res = await get<{ records: Array<Record<string, any>>; total?: number }>('/api/asset/cards',
      { keyword: '', current: 1, size: 500, status: statuses[0] })
    const kw = params.keyword.trim().toLowerCase()
    const filtered = (res?.records || []).filter((r) => statuses.includes(r.status) && (!kw ||
      [r.assetNo, r.name, r.spec, r.deptName].join(' ').toLowerCase().includes(kw)))
    const start = (params.page - 1) * params.size
    return {
      records: filtered.slice(start, start + params.size).map((r) => ({
        assetNo: r.assetNo, name: r.name, spec: r.spec, deptName: r.deptName,
        statusText: r.status === 'IN_USE' ? '在用' : '在库'
      })),
      total: filtered.length
    }
  } catch { return { records: [], total: 0 } }
}

async function ensureOrgNodes() {
  if (orgNodes.value.length) return
  try {
    orgNodes.value = await get<Array<{ id: string; name: string; code?: string }>>('/api/contract/orgs/tree') || []
  } catch { orgNodes.value = [] }
}

async function loadPersonPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    await ensureOrgNodes()
    const all = await get<Array<{ id: string; name: string; empNo: string; orgId: string }>>('/api/contract/orgs/employees/active') || []
    const kw = params.keyword.trim().toLowerCase()
    const orgNameOf = (orgId?: string) => orgId ? (orgNodes.value.find((n) => n.id === orgId)?.name || '') : ''
    const filtered = all.filter((e) => !kw || e.name.toLowerCase().includes(kw) || (e.empNo || '').toLowerCase().includes(kw))
    const start = (params.page - 1) * params.size
    return {
      records: filtered.slice(start, start + params.size).map((e) => ({
        name: e.name, empNo: e.empNo, orgName: orgNameOf(e.orgId), orgId: e.orgId
      })),
      total: filtered.length
    }
  } catch { return { records: [], total: 0 } }
}

async function loadOrgPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    await ensureOrgNodes()
    const kw = params.keyword.trim().toLowerCase()
    const filtered = orgNodes.value.filter((n) => !kw || n.name.toLowerCase().includes(kw) || (n.code || '').toLowerCase().includes(kw))
    const start = (params.page - 1) * params.size
    return { records: filtered.slice(start, start + params.size), total: filtered.length }
  } catch { return { records: [], total: 0 } }
}

function onPersonPicked(row: PickerRow) {
  const f = pickerField.value
  if (!f) return
  form[f.key] = row.name
  // 选人带出组织：写入关联的只读组织字段
  if (f.linkOrg) {
    const orgField = props.config.fields.find((x) => x.key === f.linkOrg)
    if (orgField) form[f.linkOrg] = row.orgName || ''
  }
}

function onOrgPicked(row: PickerRow) {
  const f = pickerField.value
  if (!f) return
  form[f.key] = row.name
}

function onAssetPicked(row: PickerRow) {
  const f = pickerField.value
  if (!f) return
  form[f.key] = row.assetNo
}

function onConsumablePicked(row: PickerRow) {
  const f = pickerField.value
  if (!f) return
  form[f.key] = row.id
}

const tableColumns = computed(() => [
  ...props.config.columns.map((c) => ({ title: c.title, dataIndex: c.dataIndex, width: c.width, ellipsis: c.ellipsis })),
  { title: '操作', dataIndex: 'action', width: 190 }
])
const pagination = computed(() => ({
  current: current.value, pageSize: size.value, total: total.value,
  showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`, position: ['bottomRight'] as ['bottomRight'],
  onChange: (p: number, s: number) => { current.value = p; size.value = s; load() }
}))

function statusText(value: string): string {
  const labels = props.config.columns.find((c) => c.dataIndex === 'status')?.labels
  return labels?.[value] || value || '-'
}
function statusColor(value: string): string {
  if (['CLOSED', 'RETURNED', 'RESOLVED', 'PUBLISHED'].includes(value)) return 'green'
  if (['WAITING', 'PROCESSING', 'PENDING', 'IN_USE'].includes(value)) return 'orange'
  if (['REJECTED', 'CANCELLED', 'DISPOSED'].includes(value)) return 'red'
  return 'blue'
}
function detailText(col: { dataIndex: string; labels?: Record<string, string> }, row: Record<string, any>): string {
  const v = String(row?.[col.dataIndex] ?? '')
  return col.labels?.[v] || v || '-'
}
function visibleActions(record: Record<string, any>): RowAction[] {
  return (props.config.rowActions || []).filter((a) => {
    if (!store.can(a.perm)) return false
    if (!a.visibleStatuses?.length) return true
    return a.visibleStatuses.includes(String(record.status))
  })
}
function canEdit(record: Record<string, any>): boolean {
  if (!props.config.editPerm || !store.can(props.config.editPerm)) return false
  if (!props.config.editableStatuses?.length) return true
  return props.config.editableStatuses.includes(String(record.status))
}

async function load() {
  loading.value = true
  try {
    const params: Record<string, unknown> = { keyword: keyword.value || undefined, current: current.value, size: size.value }
    if (status.value) params.status = status.value
    const res = await get<{ records: Array<Record<string, any>>; total: number }>(basePath.value, params)
    rows.value = res?.records || []
    total.value = Number(res?.total || 0)
  } catch (e: any) {
    message.error(e?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function resetForm() {
  for (const f of props.config.fields) form[f.key] = props.config.defaultForm?.[f.key] ?? ''
}
function openCreate() {
  editingId.value = ''
  resetForm()
  formOpen.value = true
}
function openEdit(record: Record<string, any>) {
  editingId.value = String(record.id)
  resetForm()
  for (const f of props.config.fields) form[f.key] = record[f.key] ?? ''
  formOpen.value = true
}
async function submit() {
  for (const f of props.config.fields) {
    const v = form[f.key]
    const empty = v === undefined || v === null || v === '' || (Array.isArray(v) && v.length === 0)
    if (f.required && empty) {
      message.warning(f.type === 'person' || f.type === 'org' || f.type === 'asset' || f.type === 'consumable' || f.type === 'date' || f.type === 'month'
        ? `请选择${f.label}` : `请填写${f.label}`)
      return
    }
  }
  saving.value = true
  try {
    const payload: Record<string, unknown> = {}
    for (const f of props.config.fields) if (form[f.key] !== '' && form[f.key] !== undefined) payload[f.key] = form[f.key]
    if (editingId.value) await put(`${basePath.value}/${editingId.value}`, payload)
    else await post(basePath.value, payload)
    message.success('保存成功')
    formOpen.value = false
    await load()
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}
async function runAction(action: RowAction, record: Record<string, any>) {
  if (action.detail) {
    detailRow.value = record
    detailOpen.value = true
    return
  }
  try {
    const path = action.path.replace('{id}', String(record.id))
    if (action.method === 'delete') await del(`/api/${props.config.appCode}/${path}`)
    else await post(`/api/${props.config.appCode}/${path}`, {})
    message.success(`${action.label}成功`)
    await load()
  } catch (e: any) {
    message.error(e?.message || `${action.label}失败`)
  }
}

onMounted(load)
</script>

<style scoped>
.page-shell { display: flex; flex-direction: column; min-height: 0; flex: 1 1 auto; height: 100%; }
.toolbar { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; flex-wrap: nowrap; }
.search-input { width: 280px; }
.status-select { width: 150px; }
.grow { flex: 1 1 auto; }
.panel-card { flex: 1 1 auto; min-height: 0; margin-bottom: 0; background: var(--panel-bg); border: 1px solid var(--panel-border); border-radius: 8px; padding: 12px; }
.full { width: 100%; }
.empty-hint { margin-top: 80px; }
.pick-input { cursor: pointer; }
.pick-input :deep(input) { cursor: pointer; }
.pick-icon { color: var(--muted, #8a9099); }
</style>
