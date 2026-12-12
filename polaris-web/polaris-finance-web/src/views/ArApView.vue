<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import dayjs from 'dayjs'
import { message, Modal } from 'ant-design-vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import {
  listArAp, getArApStats, listAging, getArAp, createArAp, updateArAp, submitArAp, fetchArApApprovalInfo,
  approveArAp, postArAp, writeOffArAp, deleteArAp, uploadArApAttachment,
  fetchPublicDict, fetchPartnerOptions, fetchContractOptions, subjectOptions, fetchPayablePaymentPlans, fetchReceivablePaymentPlans,
  type ArApVO, type ArApStatsVO, type ArApSave, type AgingBucketVO, type WriteOffRequest, type DictOption, type PaymentPlanOptionVO
} from '@/api/finance'
import ApprovalDetailDrawer from '@/components/ApprovalDetailDrawer.vue'
import VoucherDetailDrawer from '@/components/VoucherDetailDrawer.vue'
import { useApprovalWithdraw } from '@/composables/useApprovalWithdraw'
import AttachmentUpload from '@shared/components/AttachmentUpload.vue'
import AttachmentLinks from '@shared/components/AttachmentLinks.vue'
import { useUserStore } from '@/stores/user'
import { useOrgDirectory } from '@/composables/useOrgDirectory'
import { paginateLocalPicker, financeDeptColumns, orgRows } from '@/composables/useEntityPickers'
import { useCreatedRange } from '@/composables/useCreatedRange'
import { useDebouncedWatch } from '@/composables/useDebouncedWatch'
import EntityPickerModal, { type PickerLoadParams, type PickerResult, type PickerRow } from '@shared/components/EntityPickerModal.vue'
import { arApTypeColor, arApTypeLabel, fmtDate, fmtDateTime, statusColor, statusLabel, subjectName, yuan, yuanOrMasked } from '@/utils/format'

const store = useUserStore()
const route = useRoute()
const canWrite = () => store.can('finance:ar-ap:write')
const { orgNodes, pathOf, load: loadOrgDirectory } = useOrgDirectory()

const loading = ref(false)
const rows = ref<ArApVO[]>([])
const stats = ref<ArApStatsVO>({ arBalance: 0, apBalance: 0, overdue: 0, arCount: 0, apCount: 0 })
const aging = ref<AgingBucketVO[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const type = ref<string>()
const status = ref<string>()
const keyword = ref('')
const contractNo = ref<string | undefined>()
const ageFilter = ref<AgingBucketVO | null>(null)
const ageMin = ref<number | undefined>(undefined)
const ageMax = ref<number | undefined>(undefined)
const { createdRange, createdParams, resetCreatedRange } = useCreatedRange()

const typeOptions = [{ label: '应收', value: 'AR' }, { label: '应付', value: 'AP' }]
const statusOptions = [
  { label: '草稿', value: 'DRAFT' }, { label: '待审批', value: 'PENDING' },
  { label: '已通过', value: 'APPROVED' }, { label: '已驳回', value: 'REJECTED' },
  { label: '已入账', value: 'POSTED' }, { label: '已付款', value: 'PAID' }
]

/** 审批信息、撤回 —— 复用报销同款详情抽屉与撤回 composable */
const approvalOpen = ref(false)
const approvalInstanceId = ref<string | null>(null)
async function openApproval(row: ArApVO) {
  const info = await fetchArApApprovalInfo(row.id)
  if (!info?.id) { message.warning('该单据尚未发起审批'); return }
  approvalInstanceId.value = info.id
  approvalOpen.value = true
}
const reload = () => { load(); loadStats() }
const { withdraw, withdrawing } = useApprovalWithdraw(fetchArApApprovalInfo, reload)

/** 查看单据详情：只读抽屉，列表所有状态可点；详情走后端 getArAp（含 org 数据权限校验） */
const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<ArApVO | null>(null)
async function openDetail(row: ArApVO) {
  detailOpen.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getArAp(row.id)
  } catch (e: any) {
    message.error(e?.message || '加载单据详情失败')
  } finally {
    detailLoading.value = false
  }
}
/** 详情抽屉的附件链接：fileIds 与签名 URL 按索引配对，缺签名时显示降级文案 */
const detailAttachments = computed(() => {
  const d = detail.value
  if (!d) return []
  const files = d.fileIds || []
  const urls = d.attachmentUrls || []
  return files.map((fileId, i) => ({ fileId, name: `附件 ${i + 1}`, url: urls[i] || null }))
})
/** 发票类型存字典 value，详情展示 label */
const detailInvoiceType = computed(() => {
  const v = detail.value?.invoiceType
  if (!v) return '-'
  return invoiceTypeOptions.value.find((o) => o.value === v)?.label || v
})

/** 关联凭证：列表与单据详情里的凭证号均直接打开凭证信息抽屉 */
const voucherOpen = ref(false)
const voucherNo = ref<string | undefined>()
function openVoucher(no?: string) {
  if (!no) return
  voucherNo.value = no
  voucherOpen.value = true
}

const columns = [
  { title: '单号', dataIndex: 'no', key: 'no', width: 170 },
  { title: '往来单位', key: 'party', width: 220 },
  { title: '类型', key: 'type', align: 'center' as const, width: 80 },
  { title: '金额', key: 'amount', align: 'right' as const, width: 120 },
  { title: '未核销余额', key: 'balance', align: 'right' as const, width: 130 },
  { title: '账龄', key: 'ageDays', align: 'right' as const, width: 90 },
  { title: '关联合同', key: 'contract', width: 160 },
  { title: '关联计划', key: 'paymentPlan', width: 170 },
  { title: '关联凭证', key: 'voucher', width: 160 },
  { title: '发票号', dataIndex: 'invoiceNo', key: 'invoiceNo', width: 150 },
  { title: '到期日', dataIndex: 'dueDate', key: 'dueDate', width: 110 },
  { title: '状态', key: 'status', align: 'center' as const, width: 100 },
  { title: '日期', dataIndex: 'date', key: 'date', width: 110 },
  { title: '操作', key: 'action', width: 340 }
]
const filterParams = () => ({
  type: type.value || undefined, status: status.value || undefined,
  keyword: keyword.value || undefined, contractNo: contractNo.value || undefined,
  ageMin: ageMin.value, ageMax: ageMax.value,
  ...createdParams.value
})
const query = (p: number, s: number) => ({ ...filterParams(), page: p, size: s })

async function load() {
  loading.value = true
  try {
    const res = await listArAp(query(page.value, size.value))
    rows.value = res.list || []
    total.value = res.total
  } catch (e: any) { message.error(e?.message || '加载应收应付失败') }
  finally { loading.value = false }
}
async function loadStats() {
  try {
    const [s, buckets] = await Promise.all([getArApStats(filterParams()), listAging(filterParams())])
    stats.value = s
    aging.value = buckets || []
  } catch { /* 统计失败不影响列表 */ }
}
function onPagerChange(p: number, s: number) {
  const changed = s !== size.value
  page.value = changed ? 1 : p
  size.value = s
  load()
}
function reset() {
  type.value = undefined; status.value = undefined; keyword.value = ''
  contractNo.value = undefined; resetCreatedRange(); ageFilter.value = null
  ageMin.value = undefined; ageMax.value = undefined
  page.value = 1; load(); loadStats()
}
watch([type, status, contractNo, createdRange, ageMin, ageMax], () => { page.value = 1; load(); loadStats() })
useDebouncedWatch(keyword, () => { page.value = 1; load(); loadStats() })

const invoiceTypeOptions = ref<{ label: string; value: string }[]>([])
const creditPeriodOptions = ref<{ label: string; value: number }[]>([])
const partnerOptions = ref<{ label: string; value: string }[]>([])
const contractOptions = ref<{ label: string; value: string; type?: string; partnerName?: string; no: string;
  amount?: number; paidAmount?: number; inFlightAmount?: number; pendingAmount?: number }[]>([])
const paymentPlanOptions = ref<PaymentPlanOptionVO[]>([])
/** AR 收款计划候选（销售合同），与 AP 付款申请候选共用 form.paymentPlanNo 与选中回调 */
const receivablePlanOptions = ref<PaymentPlanOptionVO[]>([])
const paymentStageText: Record<string, string> = {
  PREPAY: '预付款', GOODS: '到货款', ACCEPT: '验收款', WARRANTY: '质保金'
}
/** 当前类型的计划候选：AP=付款申请，AR=收款计划 */
const activePlanOptions = computed(() =>
  form.type === 'AR' ? receivablePlanOptions.value : paymentPlanOptions.value)
const planWord = computed(() => form.type === 'AR' ? '收款计划' : '付款申请')
const paymentPlanSelectOptions = computed(() => activePlanOptions.value.map((p) => ({
  label: `${p.no} · ${paymentStageText[p.stage || ''] || p.stage || ''} · 可建 ¥${Number(p.remainAmount ?? p.amount ?? 0).toLocaleString('zh-CN')}（${planWord.value} ¥${Number(p.amount || 0).toLocaleString('zh-CN')}）`,
  value: p.no
})))
/** 原始会计科目（含类别），下拉按单据类型过滤；value 用编码避免同名科目撞车 */
const allSubjects = ref<{ code: string; name: string; category: string }[]>([])
/** 应收单取资产类往来科目、应付单取负债类往来科目，杜绝把费用类科目挂在往来单上 */
const accountSubjectOptions = computed(() => {
  const category = form.type === 'AR' ? 'ASSET' : 'LIABILITY'
  return allSubjects.value
    .filter((s) => s.category === category)
    .map((s) => ({ label: `${s.code} · ${s.name}`, value: s.code }))
})

async function loadPartners() {
  const role = form.type === 'AR' ? 'CUSTOMER' : 'SUPPLIER'
  try {
    partnerOptions.value = (await fetchPartnerOptions(role) || [])
      .map((p) => ({ label: `${p.code} · ${p.name}`, value: p.name }))
  } catch { partnerOptions.value = [] }
}
async function loadFormOptions() {
  await loadPartners()
  try {
    contractOptions.value = (await fetchContractOptions() || [])
      .map((c) => ({ label: `${c.no} · ${c.name}`, value: c.no, no: c.no, type: c.type, partnerName: c.partnerName,
        amount: c.amount, paidAmount: c.paidAmount, inFlightAmount: c.inFlightAmount, pendingAmount: c.pendingAmount }))
  } catch { contractOptions.value = [] }
  try {
    allSubjects.value = (await subjectOptions() || [])
      .map((s) => ({ code: s.code, name: s.name, category: s.category }))
  } catch { allSubjects.value = [] }
  try {
    const periods: DictOption[] = await fetchPublicDict('finance.credit_period') || []
    creditPeriodOptions.value = periods.map((d) => ({ label: d.label, value: Number(d.value) }))
  } catch { creditPeriodOptions.value = [] }
}
onMounted(async () => {
  try {
    const dicts: DictOption[] = await fetchPublicDict('finance.invoice_type') || []
    invoiceTypeOptions.value = dicts.map((d) => ({ label: d.label, value: d.value }))
  } catch { /* 字典可空，不阻断列表 */ }
  await loadFormOptions()
  load(); loadStats(); loadOrgDirectory()
  // 待办深链：?no=单据号 → 按单号定位并弹出详情抽屉（清单本身已按单号可检索）
  void openFromTodoLink()
})

/** 待办跳转：读取 ?no= 单号，清掉默认近一月范围避免漏单，定位后弹出查看抽屉 */
async function openFromTodoLink() {
  const no = typeof route.query.no === 'string' ? route.query.no.trim() : ''
  if (!no) return
  type.value = undefined; status.value = undefined; keyword.value = no
  contractNo.value = undefined; ageFilter.value = null
  ageMin.value = undefined; ageMax.value = undefined
  createdRange.value = null
  await load()
  const hit = rows.value.find((r) => r.no === no)
  if (hit) openDetail(hit)
}

// 余额、逾期与笔数均由后端 SQL 聚合，避免拉全量 VO 到前端统计
const arBalance = computed(() => stats.value.arBalance || 0)
const apBalance = computed(() => stats.value.apBalance || 0)
const overdue = computed(() => stats.value.overdue || 0)

function pickAging(b: AgingBucketVO) {
  const active = ageFilter.value?.label === b.label
  ageFilter.value = active ? null : b
  ageMin.value = active ? undefined : b.minDays
  ageMax.value = active ? undefined : (b.maxDays >= 2147483647 ? undefined : b.maxDays)
}

async function act(row: ArApVO, fn: (id: string) => Promise<unknown>, ok: string) {
  try { await fn(row.id); message.success(ok); load(); loadStats() }
  catch (e: any) { message.error(e?.message || '操作失败') }
}
function onDelete(row: ArApVO) {
  Modal.confirm({
    title: '删除应收应付单', content: `确定删除 ${row.no} 吗？`, centered: true,
    onOk: async () => {
      try { await deleteArAp(row.id); message.success('已删除'); load(); loadStats() }
      catch (e: any) { message.error(e?.message || '删除失败') }
    }
  })
}

const writeOffOpen = ref(false)
const writeOffTarget = ref<ArApVO | null>(null)
const writeOffForm = reactive<WriteOffRequest>({ amount: 0, targetNo: '', date: dayjs().format('YYYY-MM-DD') })
function openWriteOff(row: ArApVO) {
  writeOffTarget.value = row
  Object.assign(writeOffForm, { amount: Number(row.balance || 0), targetNo: '', date: dayjs().format('YYYY-MM-DD') })
  writeOffOpen.value = true
}
async function submitWriteOff() {
  if (!writeOffTarget.value) return
  if (!writeOffForm.amount || writeOffForm.amount <= 0) { message.warning('请填写核销金额'); return }
  try {
    await writeOffArAp(writeOffTarget.value.id, { ...writeOffForm })
    writeOffOpen.value = false
    message.success(`单据 ${writeOffTarget.value.no} 已核销`)
    load(); loadStats()
  } catch (e: any) { message.error(e?.message || '核销失败') }
}

const createOpen = ref(false)
const editingId = ref<string | null>(null)
const saving = ref(false)
const form = reactive<ArApSave>({
  party: '', type: 'AR', amount: 0, contractNo: '', subject: '', summary: '', fileIds: [],
  invoiceNo: '', invoiceType: '', creditDays: undefined, dueDate: undefined,
  date: dayjs().format('YYYY-MM-DD'), dept: ''
})
/** 编辑回填期间抑制类型 watch，避免刚填的字段被清空 */
let suppressTypeWatch = false
/** 类型切换：合同候选跟着切销售/采购，已选合同、计划与带出的往来单位、金额一并清空，避免串类型 */
watch(() => form.type, () => {
  if (suppressTypeWatch) return
  form.contractNo = ''; form.party = ''; form.amount = 0
  form.paymentPlanNo = undefined; paymentPlanOptions.value = []; receivablePlanOptions.value = []
  form.subject = '' // 科目按类型过滤，切换时清空避免跨类残留
})
/** 应付选采购合同、应收选销售合同 */
const filteredContractOptions = computed(() => {
  const expected = form.type === 'AR' ? 'SALES' : 'PURCHASE'
  return contractOptions.value.filter((c) => c.type === expected)
})
const payableWord = computed(() => form.type === 'AR' ? '应收' : '应付')
const paidWord = computed(() => form.type === 'AR' ? '实收' : '实付')
/**
 * 当前金额：AP 取所选付款申请剩余额度，AR 取所选收款计划剩余额度（均按单建，剩余 = 计划额 − 已建单额）。
 * 2026-11-28：AR 不再取合同 pendingAmount（清单合计），改为按收款计划建单，与 AP 对称。
 * 未选计划时不展示合同余额，避免把「合同剩余额度」误当「某笔应收/应付」。
 */
const currentPayable = computed(() => {
  const p = activePlanOptions.value.find((x) => x.no === form.paymentPlanNo)
  const remain = p?.remainAmount ?? p?.amount
  return remain == null ? undefined : Number(remain)
})
/** 剩余应收/应付 = 当前应收/应付 - 本次实收/实付，纯展示派生字段不落库 */
const remainingPayable = computed(() => {
  if (currentPayable.value == null) return undefined
  return Math.round((currentPayable.value - Number(form.amount || 0)) * 100) / 100
})
/** 选中付款申请后带出该笔金额，本次实付默认填满 */
function onPaymentPlanChange(no?: string) {
  form.paymentPlanNo = no || undefined
  form.amount = currentPayable.value || 0
}
/** 选合同后带出往来单位；同时加载该合同可建单的计划候选（AP=付款申请，AR=收款计划） */
async function onContractChange(no?: string) {
  form.contractNo = no || ''
  form.paymentPlanNo = undefined
  paymentPlanOptions.value = []
  receivablePlanOptions.value = []
  form.amount = 0
  if (!no) { form.party = ''; return }
  const c = contractOptions.value.find((x) => x.no === no)
  form.party = c?.partnerName || ''
  if (!form.party) {
    message.warning('该合同未维护往来单位，请先到合同台账补充后再建单')
  }
  try {
    if (form.type === 'AP') {
      paymentPlanOptions.value = await fetchPayablePaymentPlans(no) || []
    } else {
      receivablePlanOptions.value = await fetchReceivablePaymentPlans(no) || []
    }
  } catch {
    if (form.type === 'AP') paymentPlanOptions.value = []
    else receivablePlanOptions.value = []
  }
  if (!activePlanOptions.value.length) {
    message.warning(form.type === 'AP'
      ? '该合同暂无可建应付单的付款申请（需已审批待付且剩余额度大于 0）'
      : '该合同暂无可建应收单的收款计划（需已审批待收且剩余额度大于 0）')
  }
}

/* ===== 主数据弹窗选择：归属部门（往来单位改由合同带出，不再手工选） ===== */
const deptPickerOpen = ref(false)
const partnerLabel = computed(() => form.type === 'AR' ? '客户' : '供应商')

async function loadDeptPicker(params: PickerLoadParams): Promise<PickerResult> {
  // 组织树是全量主数据、后端无分页接口，这里仅做本地分页展示
  return paginateLocalPicker(orgRows(orgNodes.value, pathOf), params)
}
function onDeptPicked(row: PickerRow) { form.dept = row.name }
/** 账期或发生日期变化即推算到期日；账期清空时到期日一并清空，由后端再做最终派生 */
watch([() => form.creditDays, () => form.date], () => {
  form.dueDate = form.creditDays == null || !form.date
    ? undefined
    : dayjs(form.date).add(Number(form.creditDays), 'day').format('YYYY-MM-DD')
})
function openCreate() {
  editingId.value = null
  Object.assign(form, {
    party: '', type: type.value || 'AR', amount: 0, contractNo: '', paymentPlanNo: undefined,
    subject: '', summary: '', fileIds: [],
    invoiceNo: '', invoiceType: '', creditDays: undefined, dueDate: undefined,
    date: dayjs().format('YYYY-MM-DD'), dept: ''
  })
  paymentPlanOptions.value = []
  receivablePlanOptions.value = []
  createOpen.value = true
}
/** 编辑草稿 / 已驳回单据：回填原值并加载该合同的计划候选，科目下拉 value 需从名称转回编码 */
async function openEdit(row: ArApVO) {
  try {
    const detail = await getArAp(row.id)
    editingId.value = row.id
    suppressTypeWatch = true
    Object.assign(form, {
      party: detail.party, type: detail.type, amount: Number(detail.amount || 0),
      contractNo: detail.contractNo || '', paymentPlanNo: detail.paymentPlanNo || undefined,
      subject: allSubjects.value.find((s) => s.name === detail.subject)?.code || detail.subject || '',
      summary: detail.summary || '', fileIds: detail.fileIds || [],
      invoiceNo: detail.invoiceNo || '', invoiceType: detail.invoiceType || '',
      creditDays: detail.creditDays, dueDate: detail.dueDate,
      date: detail.date || dayjs().format('YYYY-MM-DD'), dept: detail.dept || ''
    })
    const planNo = detail.paymentPlanNo || undefined
    const amount = Number(detail.amount || 0)
    await onContractChange(detail.contractNo || undefined)
    // onContractChange 会清空计划与金额；编辑时恢复原计划，并把自身占用加回候选剩余额度
    form.paymentPlanNo = planNo
    form.amount = amount
    const plan = activePlanOptions.value.find((x) => x.no === planNo)
    if (plan) plan.remainAmount = Number(plan.remainAmount ?? 0) + amount
    else if (planNo) (form.type === 'AR' ? receivablePlanOptions : paymentPlanOptions).value.push({
      no: planNo, contractNo: detail.contractNo || '', amount, remainAmount: amount
    })
    suppressTypeWatch = false
    createOpen.value = true
  } catch (e: any) {
    suppressTypeWatch = false
    message.error(e?.message || '加载单据失败')
  }
}
/** 校验 + 构造载荷；下拉科目 value 是编码，落库存名称（凭证/账龄沿用名称口径） */
function validateAndBuild() {
  const missing: string[] = []
  if (!form.type) missing.push('类型')
  if (!form.contractNo) missing.push('关联合同')
  if (!form.paymentPlanNo) missing.push(planWord.value)
  if (!form.party?.trim()) missing.push('往来单位')
  if (!form.amount || form.amount <= 0) missing.push(`本次${paidWord.value}`)
  if (!form.subject?.trim()) missing.push('会计科目')
  if (!form.invoiceNo?.trim()) missing.push('发票号')
  if (!form.invoiceType?.trim()) missing.push('发票类型')
  if (form.creditDays == null) missing.push('账期天数')
  if (!form.dueDate) missing.push('到期日')
  if (!form.date) missing.push('发生日期')
  if (!form.dept?.trim()) missing.push('归属部门')
  if (missing.length) { message.warning(`请填写：${missing.join('、')}`); return null }
  if (currentPayable.value != null && Number(form.amount) > currentPayable.value) {
    message.warning(`本次${paidWord.value}不能超过该${planWord.value}剩余可建金额 ${yuan(currentPayable.value)}`)
    return null
  }
  return { ...form, subject: allSubjects.value.find((s) => s.code === form.subject)?.name || form.subject || '', amount: Number(form.amount) }
}
async function submitCreate() {
  const payload = validateAndBuild()
  if (!payload) return
  saving.value = true
  try {
    if (editingId.value) {
      await updateArAp(editingId.value, payload)
      message.success('应收应付单已保存，可重新提交审批')
    } else {
      await createArAp(payload)
      message.success('应收应付单已创建，可在列表提交审批')
    }
    createOpen.value = false
    page.value = 1; reload()
  } catch (e: any) { message.error(e?.message || '保存失败') }
  finally { saving.value = false }
}
/** 保存后立即提交审批；提交失败时草稿已落库，提示到列表重试 */
async function saveAndSubmit() {
  const payload = validateAndBuild()
  if (!payload) return
  saving.value = true
  try {
    let id: string
    if (editingId.value) {
      await updateArAp(editingId.value, payload)
      id = editingId.value
    } else {
      const saved = await createArAp(payload)
      id = saved.id
    }
    try {
      await submitArAp(id)
      message.success('应收应付单已保存并提交审批，可在「审批信息」查看进度')
    } catch (e: any) {
      message.warning(`单据已保存，但提交审批失败：${e?.message || '请在列表中重试'}`)
    }
    createOpen.value = false
    page.value = 1; reload()
  } catch (e: any) { message.error(e?.message || '保存失败') }
  finally { saving.value = false }
}
</script>

<template>
  <section class="ft-page">
    <section class="ft-head toolbar">
      <a-select v-model:value="type" :options="typeOptions" placeholder="全部往来" style="width: 110px" allow-clear />
      <a-select v-model:value="status" :options="statusOptions" placeholder="状态" style="width: 110px" allow-clear />
      <a-input-search v-model:value="keyword" placeholder="单号 / 往来单位 / 摘要" style="width: 220px" allow-clear />
      <a-input-search v-model:value="contractNo" placeholder="合同号" style="width: 150px" allow-clear />
      <a-range-picker v-model:value="createdRange" value-format="YYYY-MM-DD" :placeholder="['创建起日', '创建止日']"
                      style="width: 240px" allow-clear />
      <a-button v-if="store.can('finance:ar-ap:reset')" @click="reset">{{ store.permName('finance:ar-ap:reset', '重置') }}</a-button>
      <span class="grow" />
      <a-button v-if="store.can('finance:ar-ap:refresh')" @click="load"><ReloadOutlined />{{ store.permName('finance:ar-ap:refresh', '刷新') }}</a-button>
      <a-button v-if="canWrite()" type="primary" @click="openCreate">{{ store.permName('finance:ar-ap:create', '＋ 新增单据') }}</a-button>
    </section>
    <section class="ft-scroll" v-top-scrollbar>
      <div class="stat-grid two">
        <div class="stat-card clickable" @click="type = 'AR'">
          <span class="st-label">应收余额（未核销）</span>
          <strong class="st-value">{{ yuanOrMasked(arBalance) }}</strong>
          <span class="st-foot"><b class="trend-up">逾期 {{ yuanOrMasked(overdue) }}</b><span class="muted">账龄 &gt; 30 天</span></span>
        </div>
        <div class="stat-card clickable" @click="type = 'AP'">
          <span class="st-label">应付余额（未付款）</span>
          <strong class="st-value">{{ yuanOrMasked(apBalance) }}</strong>
          <span class="st-foot"><b class="trend-down">{{ stats.apCount }} 笔</b><span class="muted">含合同应付</span></span>
        </div>
      </div>
      <a-card class="panel-card" title="应收账龄分布" size="small">
        <div class="aging">
          <div v-for="a in aging" :key="a.label" class="aging-row clickable"
               :class="{ active: ageFilter?.label === a.label }" @click="pickAging(a)">
            <span class="ag-label">{{ a.label }}</span>
            <div class="ag-track"><i :style="{ width: `${a.percent}%` }" /></div>
            <span class="ag-value">{{ yuan(a.value) }}</span>
            <span class="ag-percent">{{ a.percent }}%</span>
          </div>
          <div v-if="!aging.length" class="hint">暂无账龄数据</div>
        </div>
      </a-card>
      <a-card class="panel-card" title="往来明细（合同 → 应收应付单 → 会计凭证）" size="small">
        <a-table class="ft-table" style="--ft-min-width: 2130px" row-key="id" :columns="columns" :data-source="rows"
                 :loading="loading" :pagination="false"
                 :class="{ 'tbl-empty-mode': !loading && !rows.length }">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'no'">
              <a-tooltip :title="record.no"><span class="cell-ellipsis">{{ record.no }}</span></a-tooltip>
            </template>
            <template v-else-if="column.key === 'invoiceNo'">
              <a-tooltip v-if="record.invoiceNo" :title="record.invoiceNo"><span class="cell-ellipsis">{{ record.invoiceNo }}</span></a-tooltip>
              <span v-else class="muted">-</span>
            </template>
            <template v-else-if="column.key === 'party'">
              <a-tooltip :title="record.party"><span class="cell-ellipsis">{{ record.party }}</span></a-tooltip>
            </template>
            <template v-else-if="column.key === 'type'">
              <a-tag :color="arApTypeColor(record.type)">{{ arApTypeLabel(record.type) }}</a-tag>
            </template>
            <template v-else-if="column.key === 'amount'">
              <a-tooltip :title="record.amount === null ? '薪资类往来金额已按 finance:salary:view 脱敏' : yuan(record.amount)">
                <span>{{ yuanOrMasked(record.amount) }}</span>
              </a-tooltip>
            </template>
            <template v-else-if="column.key === 'balance'">
              <a-tooltip :title="record.balance === null ? '薪资类往来余额已按 finance:salary:view 脱敏' : yuan(record.balance)">
                <span>{{ yuanOrMasked(record.balance) }}</span>
              </a-tooltip>
            </template>
            <template v-else-if="column.key === 'ageDays'">
              <a-tooltip :title="record.ageDays == null ? '已结清、无未核销余额或单据日期在未来，不计算账龄' : `${record.ageDays} 天`">
                <span>{{ record.ageDays == null ? '—' : `${record.ageDays} 天` }}</span>
              </a-tooltip>
            </template>
            <template v-else-if="column.key === 'contract'">
              <a-tooltip v-if="record.contractNo" :title="record.contractNo">
                <a class="cell-ellipsis" @click="message.info(`合同号 ${record.contractNo}`)">{{ record.contractNo }}</a>
              </a-tooltip>
              <span v-else class="muted">-</span>
            </template>
            <template v-else-if="column.key === 'paymentPlan'">
              <a-tooltip v-if="record.paymentPlanNo" :title="record.paymentPlanNo">
                <span class="cell-ellipsis">{{ record.paymentPlanNo }}</span>
              </a-tooltip>
              <span v-else class="muted">-</span>
            </template>
            <template v-else-if="column.key === 'voucher'">
              <a-tooltip v-if="record.voucherNo" :title="`查看凭证 ${record.voucherNo}`">
                <a class="cell-ellipsis" @click="openVoucher(record.voucherNo)">{{ record.voucherNo }}</a>
              </a-tooltip>
              <span v-else class="muted">未生成</span>
            </template>
            <template v-else-if="column.key === 'status'">
              <a-tag :color="statusColor(record.status)">{{ statusLabel(record.status) }}</a-tag>
            </template>
            <template v-else-if="column.key === 'date'">{{ fmtDate(record.date) }}</template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="4">
                <a v-if="store.can('finance:ar-ap:view')" @click="openDetail(record)">{{ store.permName('finance:ar-ap:view', '查看') }}</a>
                <a v-if="store.can('finance:ar-ap:approval') && record.status !== 'DRAFT'" @click="openApproval(record)">{{ store.permName('finance:ar-ap:approval', '审批信息') }}</a>
                <a v-if="canWrite() && store.can('finance:ar-ap:edit') && ['DRAFT', 'REJECTED'].includes(record.status)" @click="openEdit(record)">{{ store.permName('finance:ar-ap:edit', '编辑') }}</a>
                <a v-if="canWrite() && store.can('finance:ar-ap:submit') && ['DRAFT', 'REJECTED'].includes(record.status)"
                   :class="{ 'link-disabled': withdrawing === record.id }"
                   @click="act(record, submitArAp, `单据 ${record.no} 已提交审批`)">{{ store.permName('finance:ar-ap:submit', '提交审批') }}</a>
                <a v-if="canWrite() && store.can('finance:ar-ap:withdraw') && record.status === 'PENDING'" :class="{ 'link-disabled': withdrawing === record.id }"
                   @click="withdraw(record)">{{ store.permName('finance:ar-ap:withdraw', '撤回') }}</a>
                <a v-if="canWrite() && store.can('finance:ar-ap:confirm') && record.status === 'PENDING'" @click="act(record, approveArAp, `单据 ${record.no} 已审批通过`)">{{ store.permName('finance:ar-ap:confirm', '确认') }}</a>
                <a v-if="canWrite() && store.can('finance:ar-ap:post') && record.status === 'APPROVED'" @click="act(record, postArAp, `单据 ${record.no} 已过账并生成凭证`)">{{ store.permName('finance:ar-ap:post', '过账') }}</a>
                <a v-if="canWrite() && store.can('finance:ar-ap:write-off') && (record.status === 'APPROVED' || record.status === 'POSTED')" @click="openWriteOff(record)">{{ store.permName('finance:ar-ap:write-off', '核销') }}</a>
                <a v-if="canWrite() && store.can('finance:ar-ap:delete') && ['DRAFT', 'REJECTED'].includes(record.status)" @click="onDelete(record)">{{ store.permName('finance:ar-ap:delete', '删除') }}</a>
                <span v-if="!canWrite()" class="muted">-</span>
              </a-space>
            </template>
          </template>
          <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="该筛选条件下暂无往来" /></div></template>
        </a-table>
      </a-card>
    </section>
    <div class="list-pager">
      <a-pagination :current="page" :page-size="size" :total="total"
                    :page-size-options="['10', '20', '50', '100']"
                    show-size-changer size="small"
                    :show-total="(t: number) => `共 ${t} 条`" @change="onPagerChange" />
    </div>

    <a-modal v-model:open="writeOffOpen" title="核销应收应付单" :centered="true" @ok="submitWriteOff" ok-text="确定核销">
      <a-alert v-if="writeOffTarget" type="info" show-icon class="drawer-alert"
               :message="`单据 ${writeOffTarget.no} · 余额 ${yuanOrMasked(writeOffTarget.balance)}`" />
      <a-form layout="vertical">
        <a-form-item label="核销金额" required>
          <a-input-number v-model:value="writeOffForm.amount" :min="0" :precision="2" style="width: 100%" />
        </a-form-item>
        <a-form-item label="核销日期">
          <a-date-picker v-model:value="writeOffForm.date" value-format="YYYY-MM-DD" style="width: 100%" />
        </a-form-item>
      </a-form>
    </a-modal>

    <a-drawer v-model:open="createOpen" :title="editingId ? '编辑应收应付单' : '新增应收应付单'" :width="520" placement="right">
      <a-form layout="vertical">
        <a-form-item label="类型" required>
          <a-select v-model:value="form.type" :options="typeOptions" placeholder="先选应收或应付" style="width: 100%" />
        </a-form-item>
        <a-form-item :label="form.type === 'AR' ? '销售合同' : '采购合同'" required>
          <a-select v-model:value="form.contractNo" :options="filteredContractOptions" placeholder="选择合同后自动带出往来单位"
                    allow-clear show-search option-filter-prop="label" style="width: 100%" @change="onContractChange" />
        </a-form-item>
        <a-form-item :label="planWord" required>
          <a-select v-model:value="form.paymentPlanNo" :options="paymentPlanSelectOptions"
                    :placeholder="form.type === 'AR' ? '选择该合同已审批待收的收款计划' : '选择该合同已审批待付的付款申请'" show-search option-filter-prop="label"
                    style="width: 100%" @change="onPaymentPlanChange" />
        </a-form-item>
        <a-form-item :label="partnerLabel" required extra="由所选合同自动带出，不可修改">
          <a-input :value="form.party" readonly placeholder="选择合同后自动带出" style="width: 100%" />
        </a-form-item>
        <a-form-item :label="`当前可建${payableWord}`">
          <a-input-number :value="currentPayable" :controls="false" :precision="2" readonly
                          :placeholder="`选${planWord}后带出剩余可建金额`"
                          style="width: 100%" addon-before="¥" />
        </a-form-item>
        <a-form-item :label="`本次${paidWord}`" required>
          <a-input-number v-model:value="form.amount" :min="0" :max="currentPayable || undefined" :precision="2"
                          style="width: 100%" addon-before="¥" />
        </a-form-item>
        <a-form-item :label="`剩余${payableWord}`">
          <a-input-number :value="remainingPayable" :controls="false" :precision="2" readonly
                          placeholder="自动计算：当前金额 - 本次金额" style="width: 100%" addon-before="¥" />
        </a-form-item>
        <a-form-item label="会计科目" required>
          <a-select v-model:value="form.subject" :options="accountSubjectOptions" placeholder="从财务会计科目选择"
                    allow-clear show-search option-filter-prop="label" style="width: 100%" />
        </a-form-item>
        <a-form-item label="摘要"><a-textarea v-model:value="form.summary" :rows="3" placeholder="选填" /></a-form-item>
        <a-row :gutter="12">
          <a-col :span="12">
            <a-form-item label="发票号" required><a-input v-model:value="form.invoiceNo" placeholder="请输入发票号" /></a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item label="发票类型" required>
              <a-select v-model:value="form.invoiceType" :options="invoiceTypeOptions" placeholder="从字典选择"
                        allow-clear show-search option-filter-prop="label" style="width: 100%" />
            </a-form-item>
          </a-col>
        </a-row>
        <a-row :gutter="12">
          <a-col :span="12">
            <a-form-item label="账期天数" required>
              <a-select v-model:value="form.creditDays" :options="creditPeriodOptions" placeholder="从字典选择"
                        allow-clear style="width: 100%" />
            </a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item label="到期日" required>
              <a-date-picker v-model:value="form.dueDate" value-format="YYYY-MM-DD" placeholder="选账期自动带出" style="width: 100%" />
            </a-form-item>
          </a-col>
        </a-row>
        <a-row :gutter="12">
          <a-col :span="12">
            <a-form-item label="发生日期" required>
              <a-date-picker v-model:value="form.date" value-format="YYYY-MM-DD" style="width: 100%" />
            </a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item label="归属部门" required>
              <a-input :value="form.dept" readonly placeholder="点击选择" style="width: 100%; cursor: pointer"
                       @click="deptPickerOpen = true" />
            </a-form-item>
          </a-col>
        </a-row>
        <AttachmentUpload v-model="form.fileIds" label="附件" :upload="uploadArApAttachment"
                          button-text="上传附件" @error="(msg: string) => message.error(msg)" />
      </a-form>
      <template #footer>
        <div class="drawer-footer">
          <a-button @click="createOpen = false">取消</a-button>
          <a-button :loading="saving" @click="submitCreate">{{ editingId ? '保存修改' : '保存草稿' }}</a-button>
          <a-button v-if="store.can('finance:ar-ap:write')" type="primary" :loading="saving" @click="saveAndSubmit">{{ store.permName('finance:ar-ap:write', '保存并提交审批') }}</a-button>
        </div>
      </template>
    </a-drawer>

    <a-drawer v-model:open="detailOpen" :title="detail ? `单据详情 · ${detail.no}` : '单据详情'" :width="640" placement="right">
      <a-spin :spinning="detailLoading">
        <a-descriptions :column="2" bordered size="small" v-if="detail">
          <a-descriptions-item label="单号" :span="2">{{ detail.no }}</a-descriptions-item>
          <a-descriptions-item label="类型">
            <a-tag :color="arApTypeColor(detail.type)">{{ arApTypeLabel(detail.type) }}</a-tag>
          </a-descriptions-item>
          <a-descriptions-item label="状态">
            <a-tag :color="statusColor(detail.status)">{{ statusLabel(detail.status) }}</a-tag>
          </a-descriptions-item>
          <a-descriptions-item label="往来单位" :span="2">{{ detail.party }}</a-descriptions-item>
          <a-descriptions-item label="本次金额">{{ yuanOrMasked(detail.amount) }}</a-descriptions-item>
          <a-descriptions-item label="未核销余额">{{ yuanOrMasked(detail.balance) }}</a-descriptions-item>
          <a-descriptions-item label="关联合同" :span="2">{{ detail.contractNo || '-' }}</a-descriptions-item>
          <a-descriptions-item label="关联计划">{{ detail.paymentPlanNo || '-' }}</a-descriptions-item>
          <a-descriptions-item label="付款阶段">{{ paymentStageText[detail.paymentStage || ''] || detail.paymentStage || '-' }}</a-descriptions-item>
          <a-descriptions-item label="关联凭证">
            <a v-if="detail.voucherNo" @click="openVoucher(detail.voucherNo)">{{ detail.voucherNo }}</a>
            <span v-else>-</span>
          </a-descriptions-item>
          <a-descriptions-item label="发票号">{{ detail.invoiceNo || '-' }}</a-descriptions-item>
          <a-descriptions-item label="发票类型">{{ detailInvoiceType }}</a-descriptions-item>
          <a-descriptions-item label="账期天数">{{ detail.creditDays ?? '-' }}</a-descriptions-item>
          <a-descriptions-item label="到期日">{{ fmtDate(detail.dueDate) }}</a-descriptions-item>
          <a-descriptions-item label="发生日期">{{ fmtDate(detail.date) }}</a-descriptions-item>
          <a-descriptions-item label="账龄">{{ detail.ageDays == null ? '—' : `${detail.ageDays} 天` }}</a-descriptions-item>
          <a-descriptions-item label="会计科目" :span="2">{{ subjectName(detail.subject, allSubjects) }}</a-descriptions-item>
          <a-descriptions-item label="归属部门">{{ detail.dept || '-' }}</a-descriptions-item>
          <a-descriptions-item label="创建时间">{{ fmtDateTime(detail.createdAt) }}</a-descriptions-item>
          <a-descriptions-item label="摘要" :span="2">{{ detail.summary || '-' }}</a-descriptions-item>
          <a-descriptions-item label="附件" :span="2">
            <AttachmentLinks :links="detailAttachments" fallback="无附件" />
          </a-descriptions-item>
        </a-descriptions>
      </a-spin>
      <template #footer>
        <div class="drawer-footer">
          <a-button @click="detailOpen = false">关闭</a-button>
        </div>
      </template>
    </a-drawer>

    <EntityPickerModal v-model:open="deptPickerOpen" title="选择归属部门" :columns="financeDeptColumns"
                       row-key="code" initial-match-key="name" :initial-value="form.dept" placeholder="部门名称 / 编码"
                       :load="loadDeptPicker" @confirm="onDeptPicked" />
    <ApprovalDetailDrawer v-model:open="approvalOpen" :instance-id="approvalInstanceId" :width="860" @done="reload" />
    <VoucherDetailDrawer v-model:open="voucherOpen" :voucher-no="voucherNo" />
  </section>
</template>
