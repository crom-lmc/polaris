<template>
  <div class="submit-page">
    <div class="panel-card">
      <a-form :model="form" layout="vertical" class="form">
        <a-form-item label="服务分类" required>
          <a-select v-model:value="form.category" :options="categories" @change="onCategoryChange" />
        </a-form-item>
        <a-form-item label="服务事项" required>
          <a-select v-model:value="form.itemCode" :options="items" @change="onItemChange" />
        </a-form-item>
        <a-form-item label="标题" required><a-input v-model:value="form.title" /></a-form-item>
        <a-form-item label="紧急程度" required>
          <a-select v-model:value="form.urgency" :options="urgencyOptions" />
        </a-form-item>
        <a-form-item label="申请人" required>
          <a-input v-model:value="form.applicantName" readonly placeholder="点击选择人员" class="pick-input" @click="personPickerOpen = true">
            <template #suffix><UserOutlined class="pick-icon" /></template>
          </a-input>
        </a-form-item>
        <a-form-item label="申请部门">
          <a-input v-model:value="form.deptName" readonly placeholder="选择申请人后自动带出，不可修改" />
        </a-form-item>
        <a-form-item label="问题描述" required><a-input v-model:value="form.description" type="textarea" :rows="4" /></a-form-item>
      </a-form>
      <a-alert v-if="kindTip" :message="kindTip.title" :description="kindTip.desc" type="info" show-icon class="kind-tip" />
      <div class="actions">
        <a-button type="primary" :loading="saving" @click="save(false)">保存草稿</a-button>
        <a-button :loading="saving" @click="save(true)">保存并提交</a-button>
      </div>
    </div>
    <EntityPickerModal v-model:open="personPickerOpen" title="选择人员" :columns="personColumns"
                       row-key="empNo" :initial-value="form.applicantName" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadPersonPicker" @confirm="onPersonPicked" />
  </div>
</template>
<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { UserOutlined } from '@ant-design/icons-vue'
import EntityPickerModal, { type PickerColumn, type PickerLoadParams, type PickerResult, type PickerRow } from '@shared/components/EntityPickerModal.vue'
import { get, post } from '@/api/app'
import { useRouter } from 'vue-router'

const router = useRouter()
const saving = ref(false)
const catalog = reactive<{ categories: Array<Record<string, any>>; items: Array<Record<string, any>> }>({ categories: [], items: [] })
const form = reactive<Record<string, any>>({ category: 'IT', urgency: 'NORMAL', title: '', itemCode: '', itemName: '', kind: 'service', applicantName: '', deptName: '', description: '' })

// 人员选择（复用 contract 组织代理，选人带出组织）
const personPickerOpen = ref(false)
const personColumns: PickerColumn[] = [
  { title: '姓名', dataIndex: 'name', width: 110 },
  { title: '工号', dataIndex: 'empNo', width: 130 },
  { title: '所属组织', dataIndex: 'orgName', ellipsis: true }
]
const orgNodes = ref<Array<{ id: string; name: string }>>([])
async function loadPersonPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    if (!orgNodes.value.length) orgNodes.value = await get<Array<{ id: string; name: string }>>('/api/contract/orgs/tree') || []
    const all = await get<Array<{ id: string; name: string; empNo: string; orgId: string }>>('/api/contract/orgs/employees/active') || []
    const kw = params.keyword.trim().toLowerCase()
    const orgNameOf = (orgId?: string) => orgId ? (orgNodes.value.find((n) => n.id === orgId)?.name || '') : ''
    const filtered = all.filter((e) => !kw || e.name.toLowerCase().includes(kw) || (e.empNo || '').toLowerCase().includes(kw))
    const start = (params.page - 1) * params.size
    return {
      records: filtered.slice(start, start + params.size).map((e) => ({ name: e.name, empNo: e.empNo, orgName: orgNameOf(e.orgId) })),
      total: filtered.length
    }
  } catch { return { records: [], total: 0 } }
}
function onPersonPicked(row: PickerRow) {
  form.applicantName = row.name
  form.deptName = row.orgName || ''
}
const categories = computed(() => catalog.categories.map((c) => ({ value: c.value, label: c.label })))
const items = computed(() => {
  const prefix = form.category + '-'
  return catalog.items.filter((i) => String(i.value).startsWith(prefix)).map((i) => ({ value: i.value, label: i.label }))
})
const urgencyOptions = [{ value: 'LOW', label: '低' }, { value: 'NORMAL', label: '普通' }, { value: 'HIGH', label: '紧急' }]
const kindTip = computed(() => {
  const item = catalog.items.find((i) => i.value === form.itemCode)
  if (!item?.remark) return null
  try {
    const remark = JSON.parse(item.remark)
    const map: Record<string, { title: string; desc: string }> = {
      consumable: { title: '该申请将走低值易耗品领用（费用）', desc: '审批通过后由北极星仓·资产中心扣减库存并推费用单/费用凭证，不生成固定资产卡片；服务台不建资产台账。' },
      'asset-use': { title: '该申请将走资产领用', desc: '审批通过后由北极星仓·资产中心分配闲置资产卡片，服务台只保留工单入口与来源单号。' },
      'asset-repair': { title: '该申请将生成资产维修单', desc: '审批通过后流转到北极星仓·资产中心维修管理，服务台通过来源工单号追溯。' },
      purchase: { title: '该申请将转入采购流程', desc: '审批通过后由合同平台发起采购计划/合同，服务台只保留来源单号。' }
    }
    return map[remark.kind] || null
  } catch { return null }
})

function onCategoryChange() { form.itemCode = ''; form.itemName = ''; form.kind = 'service' }
function onItemChange() {
  const item = catalog.items.find((i) => i.value === form.itemCode)
  form.itemName = item?.label || ''
  try { form.kind = item?.remark ? (JSON.parse(item.remark).kind || 'service') : 'service' } catch { form.kind = 'service' }
}
async function save(submit: boolean) {
  if (!form.title || !form.itemCode || !form.description) { message.warning('请填写标题、服务事项和问题描述'); return }
  if (!form.applicantName) { message.warning('请选择申请人'); return }
  saving.value = true
  try {
    const saved = await post<{ id: string }>('/api/service/tickets', { ...form })
    if (submit) await post(`/api/service/tickets/${saved.id}/submit`, {})
    message.success(submit ? '已提交' : '草稿已保存')
    router.push('/tickets')
  } catch (e: any) { message.error(e?.message || '保存失败') } finally { saving.value = false }
}
onMounted(async () => {
  try { Object.assign(catalog, await get('/api/service/catalog')) } catch { /* ignore */ }
})
</script>
<style scoped>
.submit-page { display: flex; justify-content: center; }
.panel-card { width: 100%; max-width: 760px; padding: 20px; background: var(--panel-bg); border: 1px solid var(--panel-border); border-radius: 8px; }
.form { max-width: 620px; }
.kind-tip { margin-top: 8px; }
.actions { display: flex; justify-content: flex-end; gap: 12px; margin-top: 18px; }
.pick-input { cursor: pointer; }
.pick-input :deep(input) { cursor: pointer; }
.pick-icon { color: var(--muted, #8a9099); }
</style>
