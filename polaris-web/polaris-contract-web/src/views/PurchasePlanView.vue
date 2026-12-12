<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { message, Modal } from 'ant-design-vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { useUserStore } from '@/stores/user'
import { useIsMobile } from '@/composables/useIsMobile'
import { useOrgDirectory } from '@/composables/useOrgDirectory'
import {
  listPurchasePlans, summaryPurchasePlans, getPurchasePlan, savePurchasePlan, updatePurchasePlan, submitPurchasePlan, deletePurchasePlan,
  uploadContractAttachment, fetchPurchasePlanProfile, fetchPlanApprovalInfo,
  type PurchasePlanVO, type PurchasePlanSummary, type ContractVO
} from '@/api/contract'
import { loadMaterialChildren, loadMaterialPage } from '@/composables/useMaterialPicker'
import MaterialPickerModal, { type MaterialPick } from '@shared/components/MaterialPickerModal.vue'
import AttachmentUpload from '@shared/components/AttachmentUpload.vue'
import ContractFormDrawer from '@/components/ContractFormDrawer.vue'
import ContractDetailDrawer from '@/components/ContractDetailDrawer.vue'
import ApprovalDetailDrawer from '@/components/ApprovalDetailDrawer.vue'
import { useApprovalWithdraw } from '@/composables/useApprovalWithdraw'
import { useCreatedRange } from '@/composables/useCreatedRange'
import { yuan } from '@/utils/format'

const store = useUserStore()
const route = useRoute()
const isMobile = useIsMobile()
const { orgNodes, employees, load: loadOrgDirectory } = useOrgDirectory()
const drawerWidth = computed(() => (isMobile.value ? '100%' : 760))

const loading = ref(false)
const rows = ref<PurchasePlanVO[]>([])
const total = ref(0)
const query = reactive({ no: '', status: undefined as string | undefined, dept: undefined as string | undefined, keyword: '', page: 1, size: 20 })
const { createdRange, createdParams } = useCreatedRange()

const statusLabel: Record<string, string> = {
  DRAFT: '草稿', PENDING: '待审批', APPROVED: '已批准', REJECTED: '已驳回', CONVERTED: '已转合同'
}
const statusColor: Record<string, string> = {
  DRAFT: 'default', PENDING: 'orange', APPROVED: 'blue', REJECTED: 'red', CONVERTED: 'green'
}
const statusOptions = Object.entries(statusLabel).map(([value, label]) => ({ value, label }))
const queryDeptOptions = computed(() => [...new Set(rows.value.map((r) => r.dept).filter(Boolean))].map((v) => ({ label: v, value: v })))

function onPageChange(page: number, size: number) {
  // change 同时覆盖翻页与切每页条数；切条数时 antd 会把 page 重置为 1
  query.page = page
  query.size = size
  load()
}

// 概览统计走后端全量聚合：按当前筛选 + 数据范围统计全部可见单据，不是当前分页
const stats = ref<PurchasePlanSummary>({ total: 0, amount: 0, pending: 0, converted: 0 })

async function load() {
  loading.value = true
  const params = {
    no: query.no || undefined, status: query.status, keyword: query.keyword || undefined,
    ...createdParams.value
  }
  try {
    const [res, sum] = await Promise.all([
      listPurchasePlans({ ...params, page: query.page, size: query.size }),
      summaryPurchasePlans(params)
    ])
    rows.value = res.records || []
    total.value = res.total || 0
    stats.value = sum
  } catch (e: any) {
    message.error(e?.message || '加载采购计划失败')
  } finally {
    loading.value = false
  }
}
function resetAndLoad() { query.page = 1; load() }

const columns = [
  { title: '计划编号', dataIndex: 'no', key: 'no', width: 160 },
  { title: '计划名称', key: 'title', width: 220 },
  { title: '需求部门', dataIndex: 'dept', key: 'dept', width: 110 },
  { title: '申请人', dataIndex: 'applicant', key: 'applicant', width: 100 },
  { title: '计划日期', dataIndex: 'date', key: 'date', width: 110 },
  { title: '需求日期', dataIndex: 'needDate', key: 'needDate', width: 110 },
  { title: '明细数', dataIndex: 'itemCount', key: 'itemCount', align: 'center' as const, width: 90 },
  { title: '计划金额', key: 'amount', align: 'right' as const, width: 130 },
  { title: '状态', key: 'status', align: 'center' as const, width: 110 },
  { title: '关联合同', key: 'contract', width: 170 },
  { title: '附件', key: 'attachments', align: 'center' as const, width: 110 },
  { title: '操作', key: 'action', width: 370 }
]
const itemColumns = [
  { title: '物料编码', dataIndex: 'materialCode', key: 'materialCode', width: 130 },
  { title: '物料名称', key: 'materialName', width: 150 },
  { title: '规格', dataIndex: 'spec', key: 'spec', width: 130 },
  { title: '单位', dataIndex: 'unit', key: 'unit', align: 'center' as const, width: 70 },
  { title: '数量', dataIndex: 'qty', key: 'qty', align: 'right' as const, width: 80 },
  { title: '单价', key: 'price', align: 'right' as const, width: 100 },
  { title: '金额', key: 'amount', align: 'right' as const, width: 110 }
]

/* 详情 */
const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<PurchasePlanVO | null>(null)
async function openDetail(id: string) {
  detailOpen.value = true
  detailLoading.value = true
  try { detail.value = await getPurchasePlan(id) } catch (e: any) { message.error(e?.message || '加载详情失败') }
  finally { detailLoading.value = false }
}

/* 关联合同：打开只读合同详情抽屉（复用合同台账详情） */
const contractDetailOpen = ref(false)
const contractDetailNo = ref<string | null>(null)
function openContractDetail(no: string) { contractDetailNo.value = no; contractDetailOpen.value = true }

/* 查看审批：打开与审批中心同款详情。业务域薄接口按 bizType+bizId 反查实例号，详情由账号中心接口渲染 */
const approvalOpen = ref(false)
const approvalInstanceId = ref<string | null>(null)
async function openApproval(row: PurchasePlanVO) {
  try {
    const info = await fetchPlanApprovalInfo(row.id)
    if (!info?.id) { message.warning('该采购计划尚未发起审批'); return }
    approvalInstanceId.value = info.id
    approvalOpen.value = true
  } catch (e: any) { message.error(e?.message || '审批信息加载失败') }
}
/* 撤回：审批中 + 发起人，详情抽屉里的撤回按钮是同一入口 */
const { withdraw, withdrawing } = useApprovalWithdraw(fetchPlanApprovalInfo, load)

/* 新建 */
const createOpen = ref(false)
const createSaving = ref(false)
/** 非空表示编辑草稿：复用新建抽屉，保存走 PUT */
const editingId = ref<string | null>(null)
type DraftItem = { materialCode: string; materialName: string; qty: number; price: number }
const createForm = reactive({
  title: '', dept: '', applicant: '', date: undefined as string | undefined,
  needDate: undefined as string | undefined,
  items: [] as DraftItem[], fileIds: [] as string[]
})
const createTotal = computed(() => createForm.items.reduce((s, i) => s + (Number(i.qty) || 0) * (Number(i.price) || 0), 0))
/** 旧逻辑兜底：EHR 未返回默认部门时，仍尽量用本地组织目录推导（accountId 雪花 ID 可能丢精度） */
const currentApplicant = computed(() => {
  const me = store.me
  const id = me?.accountId == null ? '' : String(me.accountId)
  const hit = employees.value.find((e) => e.id === id)
  return hit?.name || store.displayName || ''
})
const currentDept = computed(() => {
  const me = store.me
  const id = me?.accountId == null ? '' : String(me.accountId)
  const emp = employees.value.find((e) => e.id === id)
  return emp?.orgId ? (orgNodes.value.find((n) => n.id === emp.orgId)?.name || '') : ''
})
async function openCreate() {
  editingId.value = null
  // 申请人/需求部门以服务端按 AccountContext 从 EHR 反查为准（雪花 ID 在浏览器会丢精度），本地目录仅兜底
  let profile: { applicant: string; dept: string } | null = null
  try { profile = await fetchPurchasePlanProfile() } catch { /* EHR 不可用时回退本地目录 */ }
  createForm.title = ''
  createForm.dept = profile?.dept || currentDept.value
  createForm.applicant = profile?.applicant || currentApplicant.value
  createForm.date = undefined
  createForm.needDate = undefined
  createForm.items = []
  createForm.fileIds = []
  createOpen.value = true
}
/** 编辑草稿：复用新建抽屉回填完整计划（明细/附件），保存走 update */
async function openEdit(row: PurchasePlanVO) {
  if (row.status !== 'DRAFT') return
  detailOpen.value = false
  try {
    const plan = await getPurchasePlan(row.id)
    editingId.value = plan.id
    createForm.title = plan.title
    createForm.dept = plan.dept
    createForm.applicant = plan.applicant
    createForm.date = plan.date
    createForm.needDate = plan.needDate
    createForm.items = (plan.items || []).map((i) => ({
      materialCode: i.materialCode, materialName: i.materialName,
      qty: Number(i.qty), price: Number(i.price)
    }))
    createForm.fileIds = [...(plan.fileIds || [])]
    createOpen.value = true
  } catch (e: any) { message.error(e?.message || '加载采购计划失败') }
}
function addItem() { createForm.items.push({ materialCode: '', materialName: '', qty: 1, price: 0 }) }
function removeItem(idx: number) { createForm.items.splice(idx, 1) }

/** 明细行选料统一走公共弹窗：左侧分类树按需展开，右侧分页搜索 */
const pickerOpen = ref(false)
const pickerIndex = ref(-1)
const pickerInitial = computed<MaterialPick[]>(() => {
  const item = createForm.items[pickerIndex.value]
  return item?.materialCode ? [{ code: item.materialCode, name: item.materialName || item.materialCode }] : []
})
function openMaterialPicker(idx: number) {
  pickerIndex.value = idx
  pickerOpen.value = true
}
function onMaterialConfirm(picks: MaterialPick[]) {
  const m = picks[0]
  const item = createForm.items[pickerIndex.value]
  if (!m || !item) return
  item.materialCode = m.code
  item.materialName = m.name
  if (!item.price && m.price) item.price = m.price
}
function validateCreate(): boolean {
  if (!createForm.title.trim()) { message.warning('请填写计划名称'); return false }
  if (!createForm.items.length || createForm.items.some((i) => !i.materialCode || !i.qty || i.price < 0)) {
    message.warning('请至少添加一条明细，并填写物料、数量与单价')
    return false
  }
  return true
}
function buildCreatePayload() {
  return {
    title: createForm.title.trim(), dept: createForm.dept || currentDept.value || undefined, applicant: createForm.applicant || currentApplicant.value || undefined,
    date: createForm.date, needDate: createForm.needDate,
    fileIds: createForm.fileIds,
    items: createForm.items.map((i) => ({ materialCode: i.materialCode, qty: Number(i.qty), price: Number(i.price) }))
  }
}
async function submitCreate() {
  if (!validateCreate()) return
  createSaving.value = true
  try {
    const payload = buildCreatePayload()
    if (editingId.value) {
      await updatePurchasePlan(editingId.value, payload)
      message.success('采购计划已修改')
    } else {
      await savePurchasePlan(payload)
      message.success('采购计划已创建，可提交审批')
    }
    createOpen.value = false
    resetAndLoad()
  } catch (e: any) { message.error(e?.message || '保存失败') }
  finally { createSaving.value = false }
}
/** 保存后立即提交审批；提交失败时草稿已落库，提示到列表重试 */
async function saveAndSubmitPlan() {
  if (!validateCreate()) return
  createSaving.value = true
  try {
    const payload = buildCreatePayload()
    let id: string
    if (editingId.value) {
      await updatePurchasePlan(editingId.value, payload)
      id = editingId.value
    } else {
      const saved = await savePurchasePlan(payload)
      id = saved.id
    }
    try {
      await submitPurchasePlan(id)
      message.success('采购计划已保存并提交审批，可在「审批信息」查看进度')
    } catch (e: any) {
      message.warning(`计划已保存，但提交审批失败：${e?.message || '请在列表中重试'}`)
    }
    createOpen.value = false
    resetAndLoad()
  } catch (e: any) { message.error(e?.message || '保存失败') }
  finally { createSaving.value = false }
}

/* 提交审批：草稿→PENDING，由审批中心审批并回调推进（不再提供手工审批入口） */
async function submitPlan(row: PurchasePlanVO) {
  try {
    await submitPurchasePlan(row.id)
    message.success('已提交审批，可在「审批信息」查看进度')
    resetAndLoad()
  } catch (e: any) { message.error(e?.message || '提交审批失败') }
}

/* 删除草稿计划：服务端再次校验仅 DRAFT 可删 */
function remove(row: PurchasePlanVO) {
  Modal.confirm({
    centered: true,
    title: '删除采购计划',
    content: `确定删除「${row.title}」吗？仅草稿状态可删除。`,
    okButtonProps: { danger: true },
    onOk: async () => {
      try { await deletePurchasePlan(row.id); message.success('已删除'); resetAndLoad() }
      catch (e: any) { message.error(e?.message || '删除失败') }
    }
  })
}

/* 转合同：复用合同表单抽屉，计划数据由组件预填；保存后切换为编辑态继续维护清单/付款计划 */
const contractFormOpen = ref(false)
const convertPlan = ref<PurchasePlanVO | null>(null)
const editingContract = ref<ContractVO | null>(null)
function openConvert(plan: PurchasePlanVO) {
  convertPlan.value = plan
  editingContract.value = null
  detailOpen.value = false
  contractFormOpen.value = true
}
function onFormSaved(saved: ContractVO) {
  resetAndLoad()
  convertPlan.value = null
  // 仅转合同/新建后进入编辑态；编辑态保存后关闭抽屉
  if (!editingContract.value) {
    editingContract.value = saved
    contractFormOpen.value = true
  }
}

onMounted(() => {
  load(); loadOrgDirectory()
  // 待办深链：?no=计划编号 → 按编号定位并弹出详情抽屉
  void openFromTodoLink()
})

/** 待办跳转：读取 ?no= 单号，清掉默认近一月范围避免漏单，定位后弹出查看抽屉 */
async function openFromTodoLink() {
  const no = typeof route.query.no === 'string' ? route.query.no.trim() : ''
  if (!no) return
  query.no = no
  query.status = undefined
  query.keyword = ''
  createdRange.value = null
  await load()
  const hit = rows.value.find((r) => r.no === no)
  if (hit) openDetail(hit.id)
}
</script>

<template>
  <section class="ft-page">
    <section class="ft-head toolbar">
      <a-input-search v-model:value="query.no" placeholder="计划编号" style="width: 170px" allow-clear @search="resetAndLoad" />
      <a-input-search v-model:value="query.keyword" placeholder="名称 / 申请人" style="width: 200px" allow-clear @search="resetAndLoad" />
      <a-select v-model:value="query.status" :options="statusOptions" placeholder="计划状态" style="width: 120px" allow-clear @change="resetAndLoad" />
      <a-select v-model:value="query.dept" :options="queryDeptOptions" placeholder="需求部门" style="width: 130px" allow-clear @change="resetAndLoad" />
      <a-range-picker v-model:value="createdRange" value-format="YYYY-MM-DD" :placeholder="['创建起日', '创建止日']"
                      style="width: 240px" allow-clear @change="resetAndLoad" />
      <span class="grow" />
      <a-button v-if="store.can('contract:plan:list:refresh')" @click="load"><ReloadOutlined />{{ store.permName('contract:plan:list:refresh', '刷新') }}</a-button>
      <a-button v-if="store.can('contract:plan:edit')" type="primary" @click="openCreate">{{ store.permName('contract:plan:edit', '＋ 新建计划') }}</a-button>
    </section>
    <section class="ft-scroll ft-bottom" v-top-scrollbar>
      <div class="stat-grid">
        <div class="stat-card"><span class="st-label">采购计划</span><strong class="st-value">{{ stats.total }} 份</strong><span class="st-foot"><b>全部可见</b></span></div>
        <div class="stat-card"><span class="st-label">计划金额</span><strong class="st-value">{{ yuan(stats.amount) }}</strong><span class="st-foot"><b>全部合计</b></span></div>
        <div class="stat-card"><span class="st-label">待审批</span><strong class="st-value">{{ stats.pending }} 份</strong><span class="st-foot"><b>全部</b></span></div>
        <div class="stat-card"><span class="st-label">已转合同</span><strong class="st-value">{{ stats.converted }} 份</strong><span class="st-foot"><b>全部</b></span></div>
      </div>
      <a-table class="ft-table" row-key="id" :columns="columns" :data-source="rows" :loading="loading"
               :pagination="false" :class="{ 'tbl-empty-mode': !loading && !rows.length }"
               style="--ft-min-width: 1800px">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'title'">
            <a-tooltip :title="record.title"><span class="cell-ellipsis">{{ record.title }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'amount'">{{ yuan(record.amount) }}</template>
          <template v-else-if="column.key === 'status'">
            <a-tag :color="statusColor[record.status] || 'default'">{{ statusLabel[record.status] || record.status }}</a-tag>
          </template>
          <template v-else-if="column.key === 'attachments'">
            <a v-if="record.fileIds?.length && record.attachmentUrls?.[0]" :href="record.attachmentUrls[0]" target="_blank">{{ store.permName('contract:plan:attachment:upload', '附件') }}（{{ record.fileIds.length }}）</a>
            <span v-else-if="record.fileIds?.length" class="muted">{{ record.fileIds.length }} 个</span>
            <span v-else class="muted">-</span>
          </template>
          <template v-else-if="column.key === 'no'">
            <a-tooltip :title="record.no"><span class="cell-ellipsis">{{ record.no }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'contract'">
            <a-tooltip v-if="record.contractNo" :title="record.contractNo">
              <a class="cell-ellipsis" @click="openContractDetail(record.contractNo)">{{ record.contractNo }}</a>
            </a-tooltip>
            <span v-else class="muted">未转合同</span>
          </template>
          <template v-else-if="column.key === 'action'">
            <a-space :size="4" class="action-links">
              <a v-if="store.can('contract:plan:list:detail')" @click="openDetail(record.id)">{{ store.permName('contract:plan:list:detail', '详情') }}</a>
              <a v-if="store.can('contract:plan:list:approval') && record.status !== 'DRAFT'" @click="openApproval(record)">{{ store.permName('contract:plan:list:approval', '审批信息') }}</a>
              <a v-if="store.can('contract:plan:list:withdraw') && record.status === 'PENDING'" :class="{ 'link-disabled': withdrawing === record.id }" @click="withdraw(record)">{{ store.permName('contract:plan:list:withdraw', '撤回') }}</a>
              <template v-if="store.can('contract:plan:edit')">
                <a v-if="store.can('contract:plan:list:edit') && record.status === 'DRAFT'" @click="openEdit(record)">{{ store.permName('contract:plan:list:edit', '编辑') }}</a>
                <a v-if="store.can('contract:plan:list:submit') && record.status === 'DRAFT'" @click="submitPlan(record)">{{ store.permName('contract:plan:list:submit', '提交审批') }}</a>
                <!-- 提交审批后由审批中心审批/驳回并回调推进，不再提供手工审批入口 -->
                <a v-if="store.can('contract:plan:list:to-contract') && record.status === 'APPROVED'" @click="openConvert(record)">{{ store.permName('contract:plan:list:to-contract', '转合同') }}</a>
              </template>
              <a v-if="store.can('contract:plan:list:delete') && record.status === 'DRAFT'" @click="remove(record)">{{ store.permName('contract:plan:list:delete', '删除') }}</a>
            </a-space>
          </template>
        </template>
        <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="暂无采购计划" /></div></template>
      </a-table>
    </section>
    <div class="list-pager">
      <a-pagination
        :current="query.page"
        :page-size="query.size"
        :total="total"
        :page-size-options="['10', '20', '50', '100']"
        :show-total="(t: number) => `共 ${t} 条`"
        show-size-changer
        size="small"
        @change="onPageChange"
      />
    </div>

    <a-drawer v-model:open="detailOpen" title="采购计划详情" :width="drawerWidth" placement="right">
      <a-spin :spinning="detailLoading">
        <template v-if="detail">
          <a-card class="panel-card" size="small" title="基本信息">
            <a-descriptions :column="1" bordered size="small">
              <a-descriptions-item label="计划编号">{{ detail.no }}</a-descriptions-item>
              <a-descriptions-item label="计划名称">{{ detail.title }}</a-descriptions-item>
              <a-descriptions-item label="需求部门 / 申请人">{{ detail.dept || '-' }} · {{ detail.applicant || '-' }}</a-descriptions-item>
              <a-descriptions-item label="计划日期">{{ detail.date || '-' }}</a-descriptions-item>
              <a-descriptions-item label="需求日期">{{ detail.needDate || '-' }}</a-descriptions-item>
              <a-descriptions-item label="计划金额">{{ yuan(detail.amount) }}（{{ detail.itemCount }} 条明细）</a-descriptions-item>
              <a-descriptions-item label="状态">{{ statusLabel[detail.status] || detail.status }}</a-descriptions-item>
              <a-descriptions-item label="关联采购合同">
                <a v-if="detail.contractNo" @click="openContractDetail(detail.contractNo)">{{ detail.contractNo }}</a>
                <span v-else class="muted">未转合同</span>
              </a-descriptions-item>
              <a-descriptions-item label="计划附件">
                <template v-if="detail.fileIds?.length">
                  <a v-for="(url, idx) in detail.attachmentUrls || []" :key="url" :href="url" target="_blank" style="margin-right: 12px">附件 {{ idx + 1 }}</a>
                  <span v-if="!detail.attachmentUrls?.length" class="muted">{{ detail.fileIds.length }} 个（签名链接不可用）</span>
                </template>
                <span v-else class="muted">无附件</span>
              </a-descriptions-item>
            </a-descriptions>
          </a-card>
          <div class="panel-section-title">计划明细（来自物料库）</div>
          <a-table class="ft-table" row-key="id" :columns="itemColumns" :data-source="detail.items || []"
                   :pagination="false" :scroll="(detail.items || []).length ? { x: 780 } : undefined">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'materialName'">
                <a-tooltip :title="`${record.materialName} ${record.spec || ''}`"><span class="cell-ellipsis">{{ record.materialName }}</span></a-tooltip>
              </template>
              <template v-else-if="['price', 'amount'].includes(String(column.key))">{{ yuan(record[column.key as 'price' | 'amount']) }}</template>
            </template>
            <template #emptyText><div class="tbl-empty"><a-empty description="暂无明细" /></div></template>
          </a-table>
        </template>
      </a-spin>
      <template #footer>
        <div class="drawer-footer">
          <a-button @click="detailOpen = false">关闭</a-button>
          <template v-if="store.can('contract:plan:edit') && detail">
            <a-button v-if="detail.status === 'DRAFT'" @click="openEdit(detail)">{{ store.permName('contract:plan:list:edit', '编辑') }}</a-button>
            <a-button v-if="detail.status === 'DRAFT'" type="primary" @click="submitPlan(detail)">{{ store.permName('contract:plan:list:submit', '提交审批') }}</a-button>
            <a-button v-if="store.can('contract:plan:list:to-contract') && detail.status === 'APPROVED'" type="primary" @click="openConvert(detail)">{{ store.permName('contract:plan:list:to-contract', '转采购合同') }}</a-button>
          </template>
        </div>
      </template>
    </a-drawer>

    <ContractDetailDrawer v-model:open="contractDetailOpen" :contract-no="contractDetailNo" />

    <ContractFormDrawer v-model:open="contractFormOpen" :convert-plan="convertPlan" :contract="editingContract" @saved="onFormSaved" />

    <a-drawer v-model:open="createOpen" :title="editingId ? '编辑采购计划' : '新建采购计划'" :width="drawerWidth" placement="right">
      <a-form layout="vertical">
        <a-form-item label="计划名称" required><a-input v-model:value="createForm.title" placeholder="如：研发服务器扩容计划" /></a-form-item>
        <a-row :gutter="12">
          <a-col :span="12">
            <a-form-item label="需求部门">
              <a-input :value="createForm.dept || currentDept" readonly placeholder="自动取当前登录人所在部门" />
            </a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item label="申请人">
              <a-input :value="createForm.applicant || currentApplicant" readonly placeholder="自动取当前登录人" />
            </a-form-item>
          </a-col>
        </a-row>
        <a-row :gutter="12">
          <a-col :span="12">
            <a-form-item label="计划日期">
              <a-date-picker v-model:value="createForm.date" value-format="YYYY-MM-DD" format="YYYY-MM-DD" style="width: 100%" />
            </a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item label="需求日期">
              <a-date-picker v-model:value="createForm.needDate" value-format="YYYY-MM-DD" format="YYYY-MM-DD" style="width: 100%" />
            </a-form-item>
          </a-col>
        </a-row>
        <AttachmentUpload v-if="store.can('contract:plan:attachment:upload')" v-model="createForm.fileIds" label="计划附件" button-text="上传计划附件"
                          :upload="(file) => uploadContractAttachment(file, 'purchase-plan')" @error="message.error" />
        <div class="panel-section-title">计划明细（从物料库选料）</div>
        <div v-for="(item, idx) in createForm.items" :key="idx" class="plan-item-row">
          <a-button style="flex: 2 1 220px; text-align: left" @click="openMaterialPicker(idx)">
            {{ item.materialCode ? `${item.materialCode} · ${item.materialName}` : '从物料库选择物料' }}
          </a-button>
          <a-input-number v-model:value="item.qty" :min="1" placeholder="数量" style="width: 90px" />
          <a-input-number v-model:value="item.price" :min="0" :precision="2" placeholder="单价" style="width: 110px" />
          <span class="plan-item-amt">{{ yuan(item.qty * item.price) }}</span>
          <a @click="removeItem(idx)">删除</a>
        </div>
        <a-button type="dashed" block @click="addItem">＋ 添加明细行</a-button>
        <div class="plan-total">计划金额：<b>{{ yuan(createTotal) }}</b></div>
      </a-form>
      <template #footer>
        <div class="drawer-footer">
          <a-button @click="createOpen = false">取消</a-button>
          <a-button :loading="createSaving" @click="submitCreate">{{ editingId ? '保存修改' : '保存计划' }}</a-button>
          <a-button v-if="store.can('contract:plan:edit')" type="primary" :loading="createSaving" @click="saveAndSubmitPlan">
            保存并提交审批
          </a-button>
        </div>
      </template>
    </a-drawer>

    <MaterialPickerModal v-model:open="pickerOpen" title="选择物料" :initial-materials="pickerInitial"
                         :load-children="loadMaterialChildren" :load-materials="loadMaterialPage"
                         @confirm="onMaterialConfirm" />

    <ApprovalDetailDrawer v-model:open="approvalOpen" :instance-id="approvalInstanceId" :width="isMobile ? '100%' : 860" @done="load" />
  </section>
</template>
