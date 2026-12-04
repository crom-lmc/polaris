<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { useUserStore } from '@/stores/user'
import {
  listSlaThresholds, createSlaThreshold, updateSlaThreshold,
  updateSlaThresholdEnabled, deleteSlaThreshold,
  type SlaThreshold, type SlaThresholdPayload
} from '@/api/sla'
import { listItems, type DictItem } from '@/api/settings'

const store = useUserStore()
const canManage = computed(() => store.can('sla:manage'))

const loading = ref(false)
const rows = ref<SlaThreshold[]>([])
const keyword = ref('')

const scopeOptions = [
  { value: 'GLOBAL', label: '总阈值' },
  { value: 'CATEGORY', label: '大类' },
  { value: 'ITEM', label: '子类' }
]
const SCOPE_LABEL: Record<string, string> = { GLOBAL: '总阈值', CATEGORY: '大类', ITEM: '子类' }

// 分类 / 事项候选来自 settings 字典，与工单字段同口径；加载失败保持空态，不写死。
const categories = ref<DictItem[]>([])
const items = ref<DictItem[]>([])
const categoryOptions = computed(() => categories.value.map((d) => ({ value: prefixOf(d.value), label: d.label })))
const itemOptions = computed(() => items.value.map((d) => ({ value: d.value, label: `${d.value} ${d.label}` })))
// 事项编码前缀即分类（IT-04 → IT）；分类字典 value 可能是中文名，统一取前缀。
function prefixOf(value: string): string {
  const v = String(value || '')
  if (/^(IT|AD|HR)[-\s]/i.test(v)) return v.slice(0, 2).toUpperCase()
  if (v.includes('IT')) return 'IT'
  if (v.includes('行政') || v.includes('AD')) return 'AD'
  if (v.includes('HR') || v.includes('人事')) return 'HR'
  return v
}

const columns = [
  { title: '序号', key: 'index', width: 60 },
  { title: '作用域', key: 'scope', width: 110 },
  { title: '目标', key: 'target', width: 220, ellipsis: true },
  { title: 'SLA 阈值', key: 'slaHours', width: 120, align: 'center' as const },
  { title: '排序', dataIndex: 'sort', key: 'sort', width: 70, align: 'center' as const },
  { title: '启用', key: 'enabled', width: 80, align: 'center' as const },
  { title: '操作', key: 'action', width: 120 }
]

async function load() {
  loading.value = true
  try {
    const [list, cats, its] = await Promise.all([
      listSlaThresholds(keyword.value || undefined),
      listItems('service.category', true).catch(() => [] as DictItem[]),
      listItems('service.item', true).catch(() => [] as DictItem[])
    ])
    rows.value = list
    categories.value = cats
    items.value = its
  } catch (e: any) {
    message.error(e?.message || '加载 SLA 阈值失败')
  } finally {
    loading.value = false
  }
}

onMounted(load)

const modalOpen = ref(false)
const saving = ref(false)
const editing = ref<SlaThreshold | null>(null)
const formRef = ref()
const form = reactive<SlaThresholdPayload>({
  scope: 'CATEGORY', targetCode: '', targetName: '', slaHours: 4, enabled: 1, sort: 0
})

function openCreate() {
  editing.value = null
  Object.assign(form, { scope: 'CATEGORY', targetCode: '', targetName: '', slaHours: 4, enabled: 1, sort: 0 })
  modalOpen.value = true
}

function openEdit(record: SlaThreshold) {
  editing.value = record
  Object.assign(form, {
    scope: record.scope, targetCode: record.targetCode, targetName: record.targetName,
    slaHours: record.slaHours, enabled: record.enabled, sort: record.sort
  })
  modalOpen.value = true
}

const isGlobal = computed(() => form.scope === 'GLOBAL')
const targetOptions = computed(() => form.scope === 'CATEGORY' ? categoryOptions.value
  : form.scope === 'ITEM' ? itemOptions.value : [])

function onScopeChange() {
  form.targetCode = ''
  form.targetName = ''
}

function onTargetChange(value: string) {
  const hit = targetOptions.value.find((o) => o.value === value)
  form.targetName = hit ? String(hit.label) : value
}

async function submit() {
  if (!form.slaHours || form.slaHours <= 0) { message.warning('SLA 阈值必须大于 0 小时'); return }
  if (!isGlobal.value && !form.targetCode) { message.warning('请选择大类或子类'); return }
  saving.value = true
  try {
    const payload: SlaThresholdPayload = {
      ...form,
      targetCode: isGlobal.value ? '' : form.targetCode,
      targetName: isGlobal.value ? '全局默认' : (form.targetName || form.targetCode)
    }
    if (editing.value) {
      await updateSlaThreshold(editing.value.id, payload)
      message.success('已保存')
    } else {
      await createSlaThreshold(payload)
      message.success('已创建')
    }
    modalOpen.value = false
    await load()
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function switchEnabled(record: SlaThreshold, checked: boolean) {
  try {
    await updateSlaThresholdEnabled(record.id, checked ? 1 : 0)
    record.enabled = checked ? 1 : 0
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  }
}

function remove(record: SlaThreshold) {
  Modal.confirm({
    title: '删除 SLA 阈值',
    content: `删除「${record.targetName || record.targetCode}」后，该目标将回退到 ${record.scope === 'ITEM' ? '大类或总阈值' : '总阈值'}，确定吗？`,
    okText: '删除', okType: 'danger', centered: true,
    onOk: async () => {
      try {
        await deleteSlaThreshold(record.id)
        message.success('已删除')
        await load()
      } catch (e: any) {
        message.error(e?.message || '删除失败')
      }
    }
  })
}

function targetText(row: SlaThreshold): string {
  if (row.scope === 'GLOBAL') return '总阈值（所有未单独配置的类型）'
  return row.targetName || row.targetCode
}
</script>

<template>
  <div class="page-container">
    <div class="page-root">
      <div class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">SLA 阈值配置</div>
            <div class="panel-sub">首次响应耗时不超过阈值即达标；优先级：子类 &gt; 大类 &gt; 总阈值。总阈值必填，未配置具体大类/子类时取它。</div>
          </div>
          <a-space>
            <a-input v-model:value="keyword" placeholder="搜索目标" allow-clear style="width:180px" @press-enter="load" />
            <a-button @click="load">刷新</a-button>
            <a-button v-if="canManage" type="primary" @click="openCreate">新建阈值</a-button>
          </a-space>
        </div>
        <div class="panel-body table-body">
          <a-table
            :columns="columns" :data-source="rows" :loading="loading"
            row-key="id" size="small" :pagination="false" :scroll="{ x: 780 }"
          >
            <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="暂无 SLA 阈值配置" /></div></template>
            <template #bodyCell="{ column, record, index }">
              <template v-if="column.key === 'index'">{{ index + 1 }}</template>
              <template v-else-if="column.key === 'scope'">
                <a-tag :color="record.scope === 'GLOBAL' ? 'blue' : record.scope === 'CATEGORY' ? 'green' : 'purple'">
                  {{ SCOPE_LABEL[record.scope] || record.scope }}
                </a-tag>
              </template>
              <template v-else-if="column.key === 'target'"><span class="cell-ellipsis">{{ targetText(record) }}</span></template>
              <template v-else-if="column.key === 'slaHours'"><b>{{ record.slaHours }}</b> 小时</template>
              <template v-else-if="column.key === 'enabled'">
                <a-switch size="small" :checked="record.enabled === 1" :disabled="!canManage || record.builtIn === 1"
                          @change="(v: boolean) => switchEnabled(record, v)" />
              </template>
              <template v-else-if="column.key === 'action'">
                <a-space :size="10">
                  <a v-if="canManage" @click="openEdit(record)">编辑</a>
                  <a v-if="canManage && record.builtIn !== 1" class="danger" @click="remove(record)">删除</a>
                  <a-tooltip v-else-if="record.builtIn === 1" title="全局默认不允许删除，修改阈值即可">
                    <span class="muted">内置</span>
                  </a-tooltip>
                  <span v-else class="muted">—</span>
                </a-space>
              </template>
            </template>
          </a-table>
        </div>
      </div>
    </div>

    <a-modal v-model:open="modalOpen" :title="editing ? '编辑 SLA 阈值' : '新建 SLA 阈值'"
             :confirm-loading="saving" centered @ok="submit">
      <a-form ref="formRef" :model="form" layout="vertical">
        <a-form-item label="作用域" required>
          <a-select v-model:value="form.scope" :options="scopeOptions"
                    :disabled="!!editing && editing.builtIn === 1" @change="onScopeChange" />
        </a-form-item>
        <a-form-item v-if="!isGlobal" :label="form.scope === 'CATEGORY' ? '大类' : '子类'" required>
          <a-select v-model:value="form.targetCode" :options="targetOptions"
                    placeholder="请选择" show-search option-filter-prop="label" @change="onTargetChange" />
        </a-form-item>
        <a-form-item label="SLA 阈值（小时）" required>
          <a-input-number v-model:value="form.slaHours" :min="1" :max="720" style="width:100%" addon-after="小时" />
        </a-form-item>
        <a-form-item label="排序"><a-input-number v-model:value="form.sort" :min="0" style="width:100%" /></a-form-item>
      </a-form>
      <div class="sd-hint">总阈值必须有且仅有一条，不能删除或停用；大类/子类未配置时自动取总阈值。</div>
    </a-modal>
  </div>
</template>

<style scoped>
.panel-sub { color: var(--text-secondary, #8c8c8c); font-size: 12px; margin-top: 4px; }
.sd-hint { color: var(--text-secondary, #8c8c8c); font-size: 12px; }
.danger { color: #e05252; }
.muted { color: var(--text-secondary, #8c8c8c); }
.cell-ellipsis { display: inline-block; max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
