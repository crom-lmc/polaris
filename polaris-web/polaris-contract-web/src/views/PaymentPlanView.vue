<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { useUserStore } from '@/stores/user'
import { useIsMobile } from '@/composables/useIsMobile'
import {
  listContracts, listPaymentPlansPage, getPaymentPlanStats, savePaymentPlan, updatePaymentPlan, deletePaymentPlan, applyPaymentPlan,
  listPaymentTerms, listItems, listAppliedPaymentItems, paymentStageLabel,
  fetchPaymentApprovalInfo,
  type PaymentPlanVO, type ContractVO, type PaymentTermVO, type ItemVO, type PaymentPlanStats
} from '@/api/contract'
import ApprovalDetailDrawer from '@/components/ApprovalDetailDrawer.vue'
import { useApprovalWithdraw } from '@/composables/useApprovalWithdraw'
import { useCreatedRange } from '@/composables/useCreatedRange'
import { yuan } from '@/utils/format'

const store = useUserStore()
const route = useRoute()
/** 菜单固定方向：付款计划=PURCHASE(FK)，收款计划=SALES(SK) */
const direction = computed(() => (route.meta.direction === 'SALES' ? 'SALES' : 'PURCHASE') as 'PURCHASE' | 'SALES')
const planWord = computed(() => direction.value === 'SALES' ? '收款' : '付款')
/** 付款/收款共用本组件，按当前方向选对应操作权限码 */
const opPerm = computed(() => direction.value === 'SALES'
  ? {
      refresh: 'contract:payment:sales:list:refresh', create: 'contract:payment:edit:create-receipt',
      view: 'contract:payment:sales:list:view', approval: 'contract:payment:sales:list:approval',
      withdraw: 'contract:payment:sales:list:withdraw', edit: 'contract:payment:sales:list:edit',
      delete: 'contract:payment:sales:list:delete', apply: 'contract:payment:sales:apply'
    }
  : {
      refresh: 'contract:payment:purchase:list:refresh', create: 'contract:payment:edit',
      view: 'contract:payment:purchase:list:view', approval: 'contract:payment:purchase:list:approval',
      withdraw: 'contract:payment:purchase:list:withdraw', edit: 'contract:payment:purchase:list:edit',
      delete: 'contract:payment:purchase:list:delete', apply: 'contract:payment:edit:apply'
    })
const isMobile = useIsMobile()
const drawerWidth = computed(() => (isMobile.value ? '100%' : 560))

const loading = ref(false)
const rows = ref<PaymentPlanVO[]>([])
const total = ref(0)
const contracts = ref<ContractVO[]>([])
const query = reactive({
  contractNo: undefined as string | undefined, status: undefined as string | undefined,
  keyword: '', page: 1, size: 20
})
const { createdRange, createdParams, resetCreatedRange } = useCreatedRange()

const statusLabel = computed<Record<string, string>>(() => ({
  WAITING: '待申请', PENDING: '待审批',
  APPROVED: direction.value === 'SALES' ? '已审批待收' : '已审批待付',
  POSTED: '已入账', PAID: direction.value === 'SALES' ? '已收款' : '已付款', REJECTED: '已驳回',
  // 历史造数遗留值，语义同 PAID（settled_amount 已覆盖整笔）；兼容展示，不再漏出原始编码
  SETTLED: direction.value === 'SALES' ? '已收款' : '已付款'
}))
const statusColor: Record<string, string> = {
  WAITING: 'default', PENDING: 'orange', APPROVED: 'blue', POSTED: 'green', PAID: 'green', REJECTED: 'red', SETTLED: 'green'
}
const statusOptions = computed(() => Object.entries(statusLabel.value).map(([value, label]) => ({ value, label })))
/** 待审批由谁审：付款走 contract.payment，收款走 contract.receipt */
const approvalHint = computed(() => direction.value === 'SALES'
  ? '审批中：合同归口部门负责人 → 财务中心负责人；本期金额超过升级线时加总经理终审（settings 埋点 contract.receipt.approval-amount）'
  : '审批中：合同归口部门负责人 → 财务中心负责人；本期金额超过升级线时加总经理终审（settings 埋点 contract.payment.approval-amount）')
const contractOptions = computed(() => contracts.value.map((c) => ({ label: `${c.no} · ${c.name}`, value: c.no })))
const stageOptions = [
  { value: 'PREPAY', label: '预付款' }, { value: 'GOODS', label: '到货款' },
  { value: 'ACCEPT', label: '验收款' }, { value: 'WARRANTY', label: '质保金' }
]
function stageText(value?: string) { return paymentStageLabel(value) }

function onPageChange(page: number, size: number) {
  // change 同时覆盖翻页与切每页条数；切条数时 antd 会把 page 重置为 1
  query.page = page
  query.size = size
  load()
}
/** 顶部统计由后端按当前筛选 + 数据范围全量聚合，不随翻页变化 */
const stats = ref<PaymentPlanStats>({ total: 0, amount: 0, pending: 0, applied: 0 })

/** 列表按菜单方向 + 创建时间范围走服务端分页；合同候选与统计并行加载 */
async function load() {
  loading.value = true
  try {
    const filters = {
      direction: direction.value, contractNo: query.contractNo, status: query.status,
      keyword: query.keyword || undefined, ...createdParams.value
    }
    const [res, cs, st] = await Promise.all([
      listPaymentPlansPage({ ...filters, page: query.page, size: query.size }),
      listContracts({ page: 1, size: 200, type: direction.value }),
      getPaymentPlanStats(filters)
    ])
    rows.value = res.records || []
    total.value = res.total || 0
    contracts.value = cs.records || []
    stats.value = st || { total: 0, amount: 0, pending: 0, applied: 0 }
  } catch (e: any) { message.error(e?.message || `加载${planWord.value}计划失败`) }
  finally { loading.value = false }
}
function resetPage() { query.page = 1; load() }

const columns = [
  { title: '计划单号', dataIndex: 'no', key: 'no', width: 170 },
  { title: '合同编号', dataIndex: 'contractNo', key: 'contractNo', width: 240 },
  { title: '合同名称', key: 'contractName', width: 220 },
  { title: '阶段', dataIndex: 'stage', key: 'stage', width: 140 },
  { title: '本期金额', key: 'amount', align: 'right' as const, width: 140 },
  { title: '累计结算金额', key: 'settledAmount', align: 'right' as const, width: 140 },
  { title: '计划日期', dataIndex: 'dueDate', key: 'dueDate', width: 110 },
  { title: '到期提醒', key: 'reminder', align: 'center' as const, width: 120 },
  { title: '计划状态', key: 'status', align: 'center' as const, width: 120 },
  { title: '操作', key: 'action', width: 405 }
]
async function apply(row: PaymentPlanVO) {
  try { await applyPaymentPlan(row.id); message.success(`${planWord.value}计划已发起，等待审批`); await load() }
  catch (e: any) { message.error(e?.message || '发起申请失败') }
}

/* 查看：复用列表行数据（VO 已含单号/财务单据号/凭证号/附件），无需额外接口 */
const viewOpen = ref(false)
const viewRow = ref<PaymentPlanVO | null>(null)
function openView(row: PaymentPlanVO) { viewRow.value = row; viewOpen.value = true }

/* 查看审批：打开与审批中心同款详情。业务域薄接口按 bizType+bizId 反查实例号，详情由账号中心接口渲染 */
const approvalOpen = ref(false)
const approvalInstanceId = ref<string | null>(null)
async function openApproval(row: PaymentPlanVO) {
  try {
    const info = await fetchPaymentApprovalInfo(row.id)
    if (!info?.id) { message.warning(`该${planWord.value}计划尚未发起审批`); return }
    approvalInstanceId.value = info.id
    approvalOpen.value = true
  } catch (e: any) {
    message.error(e?.message || '审批信息加载失败')
  }
}
/* 撤回：审批中 + 发起人，详情抽屉里的撤回按钮是同一入口 */
const { withdraw, withdrawing } = useApprovalWithdraw(fetchPaymentApprovalInfo, load)

/* 发起付款申请：一步完成「新建计划 + 发起申请」。仅生成待申请计划的入口在合同详情的付款计划编辑器。 */
const applyOpen = ref(false)
const saving = ref(false)
/** 编辑待申请计划：复用申请抽屉的表单，editingId 非空表示编辑态（只保存、不发起） */
const editingId = ref<string | null>(null)
const form = reactive({
  contractNo: undefined as string | undefined,
  termId: undefined as string | undefined,
  stage: undefined as string | undefined,
  itemIds: [] as string[],
  remainingAmount: undefined as number | undefined,
  amount: undefined as number | undefined,
  dueDate: undefined as string | undefined
})
const terms = ref<PaymentTermVO[]>([])
const items = ref<ItemVO[]>([])
/** 已被付款申请占用的清单行 ID；到货清单行下拉据此过滤，编辑时排除自身计划 */
const appliedItemIds = ref<string[]>([])
const selectedTerm = computed(() => terms.value.find((t) => t.id === form.termId))
const termMode = computed(() => terms.value.length > 0)
/** 所选清单行金额合计（GOODS 按行带出金额的基础） */
const selectedItemAmount = computed(() => items.value
  .filter((i) => form.itemIds.includes(String(i.id)))
  .reduce((s, i) => s + Number(i.amount || 0), 0))
/**
 * 可申请金额：到货款节点按「所选行金额 × 节点比例」带出，且不超过节点余额；
 * 节点余额本身已扣除该节点全部已申请额，不得再减一次，否则最后一行额度会被扣成 0 无法发起。
 * 其余阶段沿用节点余额；存量无节点沿用合同剩余额。
 */
const appliableAmount = computed(() => {
  const term = selectedTerm.value
  if (!term) return Number(form.remainingAmount ?? 0)
  const available = Number(term.availableAmount ?? 0)
  if (form.stage !== 'GOODS' || !form.itemIds.length) return available
  const byItems = selectedItemAmount.value * Number(term.ratio ?? 0) / 100
  return Math.max(0, Math.min(available, Math.round(byItems * 100) / 100))
})
/** GOODS 可选清单行：已到货签收且未被其它付款申请占用 */
const goodsRows = computed(() => items.value.filter((i) =>
  Number(i.signedQty || 0) > 0 && !appliedItemIds.value.includes(String(i.id))))
/** 清单行变化后：未填金额或原金额超过新上限时，自动带出可申请金额 */
watch(appliableAmount, (v) => {
  if (form.amount == null || form.amount > v) form.amount = v
})
const termOptions = computed(() => terms.value.map((t) => ({
  value: t.id,
  label: `${paymentStageLabel(t.stage)} ${t.ratio}% · 可申请 ${yuan(t.availableAmount ?? 0)}`,
  disabled: t.stage === 'WARRANTY' && (!warrantyDueDate.value || warrantyDueDate.value > new Date().toISOString().slice(0, 10))
})))
const warrantyDueDate = computed(() => contracts.value.find((c) => c.no === form.contractNo)?.warrantyDueDate)
/** 剩余未付金额 = 可申请金额 - 本期付款金额，纯展示派生字段，不落库 */
const unpaidAmount = computed(() => {
  if (appliableAmount.value == null) return undefined
  return Math.round((appliableAmount.value - Number(form.amount ?? 0)) * 100) / 100
})
/** 节点已被付款申请占用的额度（节点金额 - 可申请余额） */
const termApplied = computed(() => {
  const t = selectedTerm.value
  if (!t) return 0
  return Math.max(0, Number(t.amount ?? 0) - Number(t.availableAmount ?? 0))
})
/** 额度被已发起申请占满时的提交提示：直接说明原因，避免只报「本期付款金额必填」 */
const noAvailableHint = computed(() => {
  if (!termMode.value || !selectedTerm.value || appliableAmount.value > 0) return ''
  if (termApplied.value > 0) {
    return `该${planWord.value}节点已发起${planWord.value}申请（已占用 ${yuan(termApplied.value)}），当前可申请金额为 0，请重新选择清单行或到${planWord.value}计划列表查看`
  }
  return `该${planWord.value}节点可申请金额为 0，请重新选择${planWord.value}节点`
})
/** 选择合同后带出合同剩余金额，并加载该合同的付款节点与清单行 */
async function onContractChange(no?: string, excludePlanId?: string) {
  form.contractNo = no
  form.termId = undefined
  form.stage = undefined
  form.itemIds = []
  form.remainingAmount = contracts.value.find((c) => c.no === no)?.pendingAmount
  form.amount = undefined
  if (!no) { terms.value = []; items.value = []; appliedItemIds.value = []; return }
  try {
    const [t, i, a] = await Promise.all([
      listPaymentTerms(no, excludePlanId), listItems(no), listAppliedPaymentItems(no, excludePlanId)
    ])
    terms.value = t || []
    items.value = i || []
    appliedItemIds.value = a || []
  } catch (e: any) { message.error(e?.message || `${planWord.value}节点/清单加载失败`) }
}
function onTermChange() {
  form.stage = selectedTerm.value?.stage
  form.amount = undefined
  form.itemIds = []
}
function resetForm() {
  form.contractNo = undefined
  form.termId = undefined
  form.stage = undefined
  form.itemIds = []
  form.remainingAmount = undefined
  form.amount = undefined
  form.dueDate = undefined
  terms.value = []
  items.value = []
}
function openApply() {
  editingId.value = null
  resetForm()
  applyOpen.value = true
}
/** 编辑待申请计划：回填当前值，合同锁定不可改 */
async function openEdit(row: PaymentPlanVO) {
  editingId.value = row.id
  await onContractChange(row.contractNo, row.id)
  form.termId = row.termId
  form.stage = row.stage
  form.itemIds = row.itemIds ? row.itemIds.split(',').filter(Boolean) : []
  form.amount = Number(row.amount || 0)
  form.dueDate = row.dueDate
  applyOpen.value = true
}
/** 删除待申请计划（服务端再次校验仅 WAITING 可删） */
async function remove(row: PaymentPlanVO) {
  try {
    await deletePaymentPlan(row.id)
    message.success(`${planWord.value}计划已删除`)
    await load()
  } catch (e: any) { message.error(e?.message || '删除失败') }
}
/** 校验并构造计划载荷；校验失败返回 null */
function validateAndBuildApply() {
  if (noAvailableHint.value) { message.warning(noAvailableHint.value); return null }
  const amount = form.amount
  const missing: string[] = []
  if (!form.contractNo) missing.push('所属合同')
  if (termMode.value && !form.termId) missing.push(`${planWord.value}节点`)
  if (!termMode.value && !form.stage) missing.push(`${planWord.value}阶段`)
  if (!amount || amount <= 0) missing.push(`本期${planWord.value}金额`)
  if (!form.dueDate) missing.push(direction.value === 'SALES' ? '应收日期' : '应付日期')
  if (form.stage === 'GOODS' && !form.itemIds.length) missing.push('到货清单行')
  if (missing.length) { message.warning(`请填写必填项：${missing.join('、')}`); return null }
  if (amount == null) return null
  if (amount > appliableAmount.value) {
    message.warning(`本期${planWord.value}金额不能超过${selectedTerm.value ? '该节点可申请金额' : '合同剩余金额'} ${yuan(appliableAmount.value)}`)
    return null
  }
  return {
    termId: form.termId, stage: form.stage,
    itemIds: form.itemIds.length ? form.itemIds.join(',') : undefined,
    amount: Number(amount), dueDate: form.dueDate
  }
}
async function submitApply() {
  const payload = validateAndBuildApply()
  if (!payload) return
  saving.value = true
  try {
    if (editingId.value) {
      // 编辑待申请计划：只保存，不发起
      await updatePaymentPlan(editingId.value, payload)
      message.success(`${planWord.value}计划已保存`)
    } else {
      const saved = await savePaymentPlan(form.contractNo!, payload)
      try {
        await applyPaymentPlan(saved.id)
        message.success(`${planWord.value}计划已保存并发起申请，等待审批`)
      } catch (e: any) {
        // 计划已落库为待申请：验收未过账等条件下发起失败时保留计划，供列表行「发起申请」重试
        message.warning(`${planWord.value}计划已保存，但发起申请失败：${e?.message || '请在列表中重试'}`)
      }
    }
    applyOpen.value = false
    await load()
  } catch (e: any) { message.error(e?.message || '保存失败') }
  finally { saving.value = false }
}
/** 编辑态保存后立即发起申请；发起失败时计划已落库，可在列表重试 */
async function saveAndApplyEdit() {
  const payload = validateAndBuildApply()
  if (!payload) return
  saving.value = true
  try {
    await updatePaymentPlan(editingId.value!, payload)
    try {
      await applyPaymentPlan(editingId.value!)
      message.success(`${planWord.value}计划已保存并发起申请，等待审批`)
    } catch (e: any) {
      message.warning(`${planWord.value}计划已保存，但发起申请失败：${e?.message || '请在列表中重试'}`)
    }
    applyOpen.value = false
    await load()
  } catch (e: any) { message.error(e?.message || '保存失败') }
  finally { saving.value = false }
}
// 付款/收款两个菜单复用同一组件实例，切换路由时按新方向重新查询并重置筛选
watch(() => route.path, () => {
  query.contractNo = undefined
  query.status = undefined
  query.keyword = ''
  query.page = 1
  resetCreatedRange()
  applyOpen.value = false
  viewOpen.value = false
  approvalOpen.value = false
  load()
})

onMounted(() => {
  load()
  // 待办深链：?no=收付款计划编号 → 按编号定位并弹出详情抽屉
  void openFromTodoLink()
})

/** 待办跳转：读取 ?no= 单号，清掉筛选与默认近一月范围避免漏单，定位后弹出查看抽屉 */
async function openFromTodoLink() {
  const no = typeof route.query.no === 'string' ? route.query.no.trim() : ''
  if (!no) return
  query.contractNo = undefined
  query.status = undefined
  query.keyword = no
  createdRange.value = null
  await load()
  const hit = rows.value.find((r) => r.no === no)
  if (hit) openView(hit)
}
</script>

<template>
  <section class="ft-page">
    <section class="ft-head toolbar">
      <a-select v-model:value="query.contractNo" :options="contractOptions" placeholder="全部合同" style="width: 240px"
                allow-clear show-search @change="resetPage" />
      <a-select v-model:value="query.status" :options="statusOptions" placeholder="计划状态" style="width: 130px" allow-clear @change="resetPage" />
      <a-input-search v-model:value="query.keyword" placeholder="阶段 / 单据号" style="width: 200px" allow-clear @search="resetPage" />
      <a-range-picker v-model:value="createdRange" value-format="YYYY-MM-DD" :placeholder="['创建起日', '创建止日']"
                      style="width: 240px" allow-clear @change="resetPage" />
      <span class="grow" />
      <a-button v-if="store.can(opPerm.refresh)" @click="load"><ReloadOutlined /> {{ store.permName(opPerm.refresh, '刷新') }}</a-button>
      <a-button v-if="store.can(opPerm.create)" type="primary" @click="openApply">{{ store.permName(opPerm.create, '＋ 发起' + planWord + '计划') }}</a-button>
    </section>
    <section class="ft-scroll ft-bottom" v-top-scrollbar>
      <div class="stat-grid">
        <div class="stat-card"><span class="st-label">{{ planWord }}计划</span><strong class="st-value">{{ stats.total }} 笔</strong><span class="st-foot"><b>按筛选条件</b></span></div>
        <div class="stat-card"><span class="st-label">本期金额</span><strong class="st-value">{{ yuan(stats.amount) }}</strong><span class="st-foot"><b>按筛选条件合计</b></span></div>
        <div class="stat-card"><span class="st-label">待审批</span><strong class="st-value">{{ stats.pending }} 笔</strong><span class="st-foot"><b>按筛选条件</b></span></div>
        <div class="stat-card"><span class="st-label">已发起申请</span><strong class="st-value">{{ stats.applied }} 笔</strong><span class="st-foot"><b>按筛选条件</b></span></div>
      </div>
      <a-table class="ft-table" row-key="id" :columns="columns" :data-source="rows" :loading="loading"
               :pagination="false" :class="{ 'tbl-empty-mode': !loading && !rows.length }"
               style="--ft-min-width: 1805px">
          <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'no'">
            <a-tooltip v-if="record.no" :title="record.no"><span class="cell-ellipsis">{{ record.no }}</span></a-tooltip>
            <span v-else class="muted">-</span>
          </template>
          <template v-else-if="column.key === 'contractNo'">
            <a-tooltip :title="record.contractNo"><span class="cell-ellipsis">{{ record.contractNo || '-' }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'contractName'">
            <a-tooltip :title="record.contractName"><span class="cell-ellipsis">{{ record.contractName || '-' }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'stage'">
            {{ record.termName || stageText(record.stage) }}<a-tag v-if="record.termId" color="blue" style="margin-left: 4px">节点</a-tag>
          </template>
          <template v-else-if="column.key === 'amount'">{{ yuan(record.amount) }}</template>
          <template v-else-if="column.key === 'settledAmount'">{{ yuan(record.settledAmount) }}</template>
          <template v-else-if="column.key === 'dueDate'">{{ record.dueDate || '-' }}</template>
          <template v-else-if="column.key === 'reminder'">
            <a-tooltip v-if="record.overdue" :title="planWord === '收款' ? '应收日期已过且未收款' : '应付日期已过且未付款'">
              <a-tag color="red">已逾期</a-tag>
            </a-tooltip>
            <a-tooltip v-else-if="record.dueSoon" :title="`到期前 ${record.remindDays ?? 7} 天提醒（settings 埋点配置）`">
              <a-tag color="orange">临近到期</a-tag>
            </a-tooltip>
            <span v-else class="muted">-</span>
          </template>
          <template v-else-if="column.key === 'status'">
            <a-tooltip v-if="record.status === 'PENDING'" :title="approvalHint">
              <a-tag color="orange">{{ statusLabel[record.status] }}</a-tag>
            </a-tooltip>
            <a-tag v-else :color="statusColor[record.status] || 'default'">{{ statusLabel[record.status] || record.status }}</a-tag>
          </template>
          <template v-else-if="column.key === 'action'">
            <a-space :size="4" class="action-links">
              <a v-if="store.can(opPerm.view)" @click="openView(record)">{{ store.permName(opPerm.view, '查看') }}</a>
              <a v-if="store.can(opPerm.approval) && record.status !== 'WAITING'" @click="openApproval(record)">{{ store.permName(opPerm.approval, '审批信息') }}</a>
              <a v-if="store.can(opPerm.withdraw) && record.status === 'PENDING'" :class="{ 'link-disabled': withdrawing === record.id }" @click="withdraw(record)">{{ store.permName(opPerm.withdraw, '撤回') }}</a>
              <template v-if="record.status === 'WAITING'">
                <a v-if="store.can(opPerm.edit)" @click="openEdit(record)">{{ store.permName(opPerm.edit, '编辑') }}</a>
              </template>
              <!-- 删除：后端按「待申请/已驳回 + 制单人」精确下发 canDelete，非制单人不展示 -->
              <a-popconfirm v-if="store.can(opPerm.delete) && record.canDelete"
                            :title="'确认删除该' + (record.status === 'REJECTED' ? '已驳回' : '待申请') + planWord + '计划？删除后不可恢复'"
                            ok-text="删除" cancel-text="取消" @confirm="remove(record)">
                <a class="link-danger">{{ store.permName(opPerm.delete, '删除') }}</a>
              </a-popconfirm>
              <a v-if="store.can(opPerm.apply) && (record.status === 'WAITING' || record.status === 'REJECTED')"
                 @click="apply(record)">{{ store.permName(opPerm.apply, '发起申请') }}</a>
            </a-space>
          </template>
        </template>
        <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" :description="'暂无' + planWord + '计划'" /></div></template>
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

    <a-drawer v-model:open="applyOpen" :title="editingId ? '编辑' + planWord + '计划' : '发起' + planWord + '申请'" :width="drawerWidth" placement="right">
      <a-form layout="vertical">
        <a-form-item label="所属合同" required>
          <a-select v-model:value="form.contractNo" :options="contractOptions" placeholder="请选择合同" show-search
                    :disabled="!!editingId" style="width: 100%" @change="onContractChange" />
        </a-form-item>
        <a-form-item v-if="termMode" :label="planWord + '节点'" required>
          <a-select v-model:value="form.termId" :options="termOptions" placeholder="请选择付款节点" show-search
                    style="width: 100%" @change="onTermChange" />
        </a-form-item>
        <a-form-item v-else :label="planWord + '阶段'" required>
          <a-select v-model:value="form.stage" :options="stageOptions" placeholder="请选择付款阶段" show-search style="width: 100%" />
        </a-form-item>
        <a-form-item v-if="form.stage === 'GOODS'" label="到货清单行" required>
          <a-select v-model:value="form.itemIds" mode="multiple" placeholder="选择已验收的清单行"
                    style="width: 100%" :max-tag-count="3">
            <a-select-option v-for="i in goodsRows" :key="i.id" :value="i.id">
              {{ i.materialName }} · 已签收 {{ i.signedQty }}/{{ i.qty }} · 行金额 {{ yuan(i.amount || 0) }}
            </a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item :label="form.stage === 'GOODS' && form.itemIds.length ? '所选清单行可申请金额' : (selectedTerm ? '本节点可申请金额' : '合同剩余金额')" required>
          <a-input-number :value="appliableAmount" :controls="false" :precision="2" readonly
                          style="width: 100%" addon-before="¥" />
        </a-form-item>
        <a-alert v-if="noAvailableHint" type="warning" show-icon style="margin-bottom: 12px" :message="noAvailableHint" />
        <a-form-item :label="'本期' + planWord + '金额'" required>
          <a-input-number v-model:value="form.amount" :min="0" :max="appliableAmount || undefined" :precision="2"
                          style="width: 100%" addon-before="¥" />
        </a-form-item>
        <a-form-item :label="'剩余未' + (planWord === '收款' ? '收' : '付') + '金额'">
          <a-input-number :value="unpaidAmount" :controls="false" :precision="2" readonly
                          placeholder="自动计算：可申请金额 - 本期付款金额" style="width: 100%" addon-before="¥" />
        </a-form-item>
        <a-form-item :label="planWord === '收款' ? '应收日期' : '应付日期'" required>
          <a-date-picker v-model:value="form.dueDate" value-format="YYYY-MM-DD" format="YYYY-MM-DD" style="width: 100%" />
        </a-form-item>
      </a-form>
      <template #footer>
        <div class="drawer-footer">
          <a-button @click="applyOpen = false">取消</a-button>
          <a-button :loading="saving" @click="submitApply">{{ editingId ? '保存修改' : '保存草稿' }}</a-button>
          <a-button v-if="store.can('contract:payment:edit')" type="primary" :loading="saving" @click="editingId ? saveAndApplyEdit() : submitApply()">
            保存并发起审批
          </a-button>
        </div>
      </template>
    </a-drawer>

    <a-drawer v-model:open="viewOpen" :title="planWord + '申请详情'" :width="drawerWidth" placement="right">
      <template v-if="viewRow">
        <a-descriptions :column="1" bordered size="small">
          <a-descriptions-item :label="planWord + '申请单号'"><b>{{ viewRow.no || '-' }}</b></a-descriptions-item>
          <a-descriptions-item label="合同编号">{{ viewRow.contractNo }}</a-descriptions-item>
          <a-descriptions-item label="合同名称">{{ viewRow.contractName || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="planWord + '阶段'">{{ viewRow.termName || stageText(viewRow.stage) }}</a-descriptions-item>
          <a-descriptions-item v-if="viewRow.itemIds" label="到货清单行">{{ viewRow.itemIds }}</a-descriptions-item>
          <a-descriptions-item :label="'本期' + planWord + '金额'">{{ yuan(viewRow.amount) }}</a-descriptions-item>
          <a-descriptions-item label="累计结算金额">{{ yuan(viewRow.settledAmount) }}</a-descriptions-item>
          <a-descriptions-item label="应付日期">{{ viewRow.dueDate || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="planWord + '状态'">
            <a-tag :color="statusColor[viewRow.status] || 'default'">{{ statusLabel[viewRow.status] || viewRow.status }}</a-tag>
          </a-descriptions-item>
          <a-descriptions-item label="付款事由">{{ viewRow.summary || '-' }}</a-descriptions-item>
          <a-descriptions-item label="财务单据号">{{ viewRow.sourceDocNo || '-' }}</a-descriptions-item>
          <a-descriptions-item label="凭证号">{{ viewRow.voucherNo || '尚未生成' }}</a-descriptions-item>
        </a-descriptions>
        <div v-if="viewRow.attachmentUrls?.length" class="view-attachments">
          <div class="view-attachments-title">合同与验收凭证</div>
          <div class="view-attachments-list">
            <a v-for="(u, i) in viewRow.attachmentUrls" :key="i" :href="u" target="_blank" rel="noopener">附件 {{ i + 1 }}</a>
          </div>
        </div>
      </template>
      <template #footer>
        <div class="drawer-footer">
          <a-button @click="viewOpen = false">关闭</a-button>
          <a-button v-if="viewRow && store.can(opPerm.approval)" type="primary" @click="openApproval(viewRow)">{{ store.permName(opPerm.approval, '查看审批') }}</a-button>
        </div>
      </template>
    </a-drawer>

    <ApprovalDetailDrawer v-model:open="approvalOpen" :instance-id="approvalInstanceId" :width="isMobile ? '100%' : 860" @done="load" />
  </section>
</template>

<style scoped>
.link-danger { color: var(--danger, #dc2626); }
.view-attachments { margin-top: 16px; }
.view-attachments-title { font-weight: 600; margin-bottom: 8px; }
.view-attachments-list { display: flex; flex-wrap: wrap; gap: 8px 16px; }
</style>
