<script setup lang="ts">
import { computed, reactive, ref, onMounted, onBeforeUnmount } from 'vue'
import { message } from 'ant-design-vue'
import { get, post } from '@/api/app'
import EntityPickerModal, { type PickerColumn, type PickerLoadParams, type PickerResult, type PickerRow } from '@shared/components/EntityPickerModal.vue'
import { bootstrapAssetData } from '@/data/assetRuntime'
import {
  assetCards, acceptanceRows, inboundRows, useRows, transferRows, repairRows, checkRows, depRows, disposeRows,
  consumables, assetCategories, categoryStats, statusColor, categoryColor, costCenters, orgs,
  closedLoopSteps, assetStats, reconcileStats, DESIGN_DEMO,
  type AssetCard, type AssetStatus, type AssetCategory
} from '@/data/assetRuntime'
import { scrollXOf, clientList } from '@/utils/table'

const props = defineProps<{ section: string }>()
const emit = defineEmits<{ (e: 'navigate', section: string): void }>()
const go = (s: string) => emit('navigate', s)

// ---------- 入库新建：验收单弹窗选择，合同号/供应商自动带出 ----------
const inboundFormOpen = ref(false)
const inboundPickerOpen = ref(false)
const inboundSaving = ref(false)
const inboundForm = reactive({
  acceptNo: '', contractNo: '', supplierName: '', itemName: '',
  spec: '', unit: '', qty: undefined as number | undefined, amount: undefined as number | undefined
})
const acceptanceColumns: PickerColumn[] = [
  { title: '验收单号', dataIndex: 'no', width: 165 },
  { title: '合同号', dataIndex: 'contractNo', width: 170 },
  { title: '供应商', dataIndex: 'supplierName', ellipsis: true },
  { title: '物料', dataIndex: 'itemName', ellipsis: true },
  { title: '规格', dataIndex: 'spec', width: 160 },
  { title: '单位', dataIndex: 'unit', width: 80 },
  { title: '数量', dataIndex: 'qty', width: 90 },
  { title: '入库属性', dataIndex: 'inboundLabel', width: 150 }
]
async function loadAcceptancePicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    const all = ((await get<any[]>('/api/asset/inbound-acceptances') as unknown as any[]) || []).map((row) => ({
      ...row,
      inboundDisabled: row.inboundEligible !== true
    }))
    const kw = params.keyword.trim().toLowerCase()
    const filtered = all.filter((row) => !kw ||
      [row.no, row.contractNo, row.supplierName, row.itemName, row.inboundLabel].join(' ').toLowerCase().includes(kw))
    const start = (params.page - 1) * params.size
    return { records: filtered.slice(start, start + params.size), total: filtered.length }
  } catch { return { records: [], total: 0 } }
}
function openInboundCreate() {
  Object.assign(inboundForm, {
    acceptNo: '', contractNo: '', supplierName: '', itemName: '',
    spec: '', unit: '', qty: undefined, amount: undefined
  })
  inboundFormOpen.value = true
}
function onAcceptancePicked(row: PickerRow) {
  if (row.inboundEligible !== true) {
    message.warning('仅采购合同的资产类验收单可入库，耗材与服务验收单请走领用/费用流程')
    return
  }
  inboundForm.acceptNo = String(row.no || '')
  inboundForm.contractNo = String(row.contractNo || '')
  inboundForm.supplierName = String(row.supplierName || '')
  inboundForm.itemName = String(row.itemName || '')
  inboundForm.spec = String(row.spec || '')
  inboundForm.unit = String(row.unit || '')
  if (row.qty != null) inboundForm.qty = Number(row.qty)
  inboundForm.amount = row.amount == null ? undefined : Number(row.amount)
}
async function submitInbound() {
  const required: Array<[string, unknown]> = [
    ['验收单号', inboundForm.acceptNo], ['合同号', inboundForm.contractNo],
    ['入库物品', inboundForm.itemName], ['规格型号', inboundForm.spec],
    ['单位', inboundForm.unit],     ['数量', inboundForm.qty],
    ['到货金额', inboundForm.amount], ['供应商', inboundForm.supplierName]
  ]
  const missing = required.filter(([, value]) => value === undefined || value === null || value === '')
  if (missing.length) {
    message.warning(`请填写或选择：${missing.map(([label]) => label).join('、')}`)
    return
  }
  inboundSaving.value = true
  try {
    await post('/api/asset/inbounds', {
      acceptNo: inboundForm.acceptNo,
      contractNo: inboundForm.contractNo,
      supplierName: inboundForm.supplierName,
      itemName: inboundForm.itemName,
      spec: inboundForm.spec,
      unit: inboundForm.unit,
      qty: inboundForm.qty
    })
    message.success('入库单创建成功')
    inboundFormOpen.value = false
    await bootstrapAssetData()
  } catch (e: any) {
    message.error(e?.message || '入库单创建失败')
  } finally {
    inboundSaving.value = false
  }
}

// ---------- 领用归还：资产编号弹窗选择 + 领用日期选择器 ----------
const useFormOpen = ref(false)
const useAssetPickerOpen = ref(false)
const usePersonPickerOpen = ref(false)
const useSaving = ref(false)
const useForm = reactive({ cardNo: '', applicantName: '', deptName: '', useDate: '' })
const useAssetColumns: PickerColumn[] = [
  { title: '资产编号', dataIndex: 'cardNo', width: 165 },
  { title: '资产名称', dataIndex: 'name', ellipsis: true },
  { title: '规格型号', dataIndex: 'spec', ellipsis: true },
  { title: '使用部门', dataIndex: 'dept', width: 140 },
  { title: '状态', dataIndex: 'status', width: 80 }
]
const usePersonColumns: PickerColumn[] = [
  { title: '姓名', dataIndex: 'name', width: 110 },
  { title: '工号', dataIndex: 'empNo', width: 130 },
  { title: '所属组织', dataIndex: 'orgName', ellipsis: true }
]
const useOrgNodes = ref<Array<{ id: string; name: string }>>([])
async function loadUseAssetPicker(params: PickerLoadParams): Promise<PickerResult> {
  const kw = params.keyword.trim().toLowerCase()
  const filtered = assetCards.filter((a) => a.status === '在库' && (!kw ||
    [a.cardNo, a.name, a.spec, a.dept].join(' ').toLowerCase().includes(kw)))
  const start = (params.page - 1) * params.size
  return { records: filtered.slice(start, start + params.size), total: filtered.length }
}
async function loadUsePersonPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    if (!useOrgNodes.value.length) {
      useOrgNodes.value = await get<Array<{ id: string; name: string }>>('/api/contract/orgs/tree') || []
    }
    const all = await get<Array<{ id: string; name: string; empNo: string; orgId: string }>>('/api/contract/orgs/employees/active') || []
    const kw = params.keyword.trim().toLowerCase()
    const orgNameOf = (orgId?: string) => orgId ? (useOrgNodes.value.find((n) => n.id === orgId)?.name || '') : ''
    const filtered = all.filter((e) => !kw || e.name.toLowerCase().includes(kw) || (e.empNo || '').toLowerCase().includes(kw))
    const start = (params.page - 1) * params.size
    return {
      records: filtered.slice(start, start + params.size).map((e) => ({
        name: e.name, empNo: e.empNo, orgName: orgNameOf(e.orgId)
      })),
      total: filtered.length
    }
  } catch { return { records: [], total: 0 } }
}
function openUseCreate() {
  Object.assign(useForm, { cardNo: '', applicantName: '', deptName: '', useDate: '' })
  useFormOpen.value = true
}
function onUseAssetPicked(row: PickerRow) {
  useForm.cardNo = String(row.cardNo || '')
}
function onUsePersonPicked(row: PickerRow) {
  useForm.applicantName = String(row.name || '')
  useForm.deptName = String(row.orgName || '')
}
async function submitUse() {
  const missing: string[] = []
  if (!useForm.cardNo) missing.push('资产编号')
  if (!useForm.applicantName) missing.push('领用人')
  if (!useForm.useDate) missing.push('领用日期')
  if (missing.length) { message.warning(`请选择：${missing.join('、')}`); return }
  useSaving.value = true
  try {
    await post('/api/asset/uses', {
      cardNo: useForm.cardNo, applicantName: useForm.applicantName,
      deptName: useForm.deptName, useDate: useForm.useDate
    })
    message.success('领用单创建成功')
    useFormOpen.value = false
    await bootstrapAssetData()
  } catch (e: any) {
    message.error(e?.message || '领用单创建失败')
  } finally {
    useSaving.value = false
  }
}

// ---------- 低值易耗品：新建抽屉（规格必填） ----------
const consumableFormOpen = ref(false)
const consumableSaving = ref(false)
const consumableForm = reactive({
  name: '', category: '', spec: '', unit: '', stock: undefined as number | undefined,
  threshold: undefined as number | undefined
})
const consumableCategories = [
  { value: 'OFFICE_SUPPLY', label: '办公用品' },
  { value: 'IT_SUPPLY', label: 'IT 耗材' }
]
function openConsumableCreate() {
  Object.assign(consumableForm, {
    name: '', category: '', spec: '', unit: '', stock: undefined, threshold: undefined
  })
  consumableFormOpen.value = true
}
async function submitConsumable() {
  const required: Array<[string, unknown]> = [
    ['物品名称', consumableForm.name], ['分类', consumableForm.category],
    ['规格', consumableForm.spec], ['单位', consumableForm.unit], ['库存', consumableForm.stock]
  ]
  const missing = required.filter(([, v]) => v === undefined || v === null || v === '').map(([label]) => label)
  if (missing.length) { message.warning(`请填写：${missing.join('、')}`); return }
  consumableSaving.value = true
  try {
    await post('/api/asset/consumables', {
      name: consumableForm.name, category: consumableForm.category, spec: consumableForm.spec,
      unit: consumableForm.unit, stock: consumableForm.stock, threshold: consumableForm.threshold
    })
    message.success('低值易耗品创建成功')
    consumableFormOpen.value = false
    await bootstrapAssetData()
  } catch (e: any) {
    message.error(e?.message || '创建失败')
  } finally {
    consumableSaving.value = false
  }
}

// ---------- 低值易耗品领用出库：物品名称弹窗选择 ----------
const consumableOutFormOpen = ref(false)
const consumableOutItemPickerOpen = ref(false)
const consumableOutPersonPickerOpen = ref(false)
const consumableOutSaving = ref(false)
const consumableOutForm = reactive({
  itemId: '', itemName: '', qty: undefined as number | undefined,
  applicantName: '', deptName: ''
})
const consumableOutPickerColumns: PickerColumn[] = [
  { title: '物品名称', dataIndex: 'name', ellipsis: true },
  { title: '分类', dataIndex: 'category', width: 120 },
  { title: '规格', dataIndex: 'spec', ellipsis: true },
  { title: '单位', dataIndex: 'unit', width: 80 },
  { title: '库存', dataIndex: 'stock', width: 80 }
]
async function loadConsumableOutItemPicker(params: PickerLoadParams): Promise<PickerResult> {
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
function openConsumableOut(row: Record<string, any>) {
  Object.assign(consumableOutForm, {
    itemId: row.id || '', itemName: row.name || '', qty: undefined, applicantName: '', deptName: ''
  })
  consumableOutFormOpen.value = true
}
function onConsumableOutItemPicked(row: PickerRow) {
  consumableOutForm.itemId = String(row.id || '')
  consumableOutForm.itemName = String(row.name || '')
}
function onConsumableOutPersonPicked(row: PickerRow) {
  consumableOutForm.applicantName = String(row.name || '')
  consumableOutForm.deptName = String(row.orgName || '')
}
async function submitConsumableOut() {
  const missing: string[] = []
  if (!consumableOutForm.itemId) missing.push('物品名称')
  if (!consumableOutForm.qty) missing.push('数量')
  if (!consumableOutForm.applicantName) missing.push('领用人')
  if (missing.length) { message.warning(`请选择或填写：${missing.join('、')}`); return }
  consumableOutSaving.value = true
  try {
    await post('/api/asset/consumable-outs', {
      itemId: Number(consumableOutForm.itemId), qty: consumableOutForm.qty,
      applicantName: consumableOutForm.applicantName, deptName: consumableOutForm.deptName
    })
    message.success('领用出库成功')
    consumableOutFormOpen.value = false
    await bootstrapAssetData()
  } catch (e: any) {
    message.error(e?.message || '领用出库失败')
  } finally {
    consumableOutSaving.value = false
  }
}

// ---------- 调拨管理：资产编号弹窗选择（仅「在用」资产） ----------
const transferFormOpen = ref(false)
const transferAssetPickerOpen = ref(false)
const transferPersonPickerOpen = ref(false)
const transferOrgPickerOpen = ref(false)
const transferSaving = ref(false)
const transferForm = reactive({
  cardNo: '', custodian: '', toDept: '', fromDept: ''
})
const transferAssetColumns: PickerColumn[] = [
  { title: '资产编号', dataIndex: 'cardNo', width: 165 },
  { title: '资产名称', dataIndex: 'name', ellipsis: true },
  { title: '规格型号', dataIndex: 'spec', ellipsis: true },
  { title: '使用部门', dataIndex: 'dept', width: 140 }
]
const transferOrgColumns: PickerColumn[] = [
  { title: '组织名称', dataIndex: 'name', ellipsis: true },
  { title: '组织ID', dataIndex: 'id', width: 180 }
]
async function loadTransferAssetPicker(params: PickerLoadParams): Promise<PickerResult> {
  const kw = params.keyword.trim().toLowerCase()
  const filtered = assetCards.filter((a) => a.status === '在用' && (!kw ||
    [a.cardNo, a.name, a.spec, a.dept].join(' ').toLowerCase().includes(kw)))
  const start = (params.page - 1) * params.size
  return { records: filtered.slice(start, start + params.size), total: filtered.length }
}
async function loadTransferOrgPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    if (!useOrgNodes.value.length) {
      useOrgNodes.value = await get<Array<{ id: string; name: string }>>('/api/contract/orgs/tree') || []
    }
    const kw = params.keyword.trim().toLowerCase()
    const filtered = useOrgNodes.value.filter((n) => !kw || n.name.toLowerCase().includes(kw))
    const start = (params.page - 1) * params.size
    return { records: filtered.slice(start, start + params.size), total: filtered.length }
  } catch { return { records: [], total: 0 } }
}
function openTransferCreate() {
  Object.assign(transferForm, { cardNo: '', custodian: '', toDept: '', fromDept: '' })
  transferFormOpen.value = true
}
function onTransferAssetPicked(row: PickerRow) {
  transferForm.cardNo = String(row.cardNo || '')
}
function onTransferPersonPicked(row: PickerRow) {
  transferForm.custodian = String(row.name || '')
  transferForm.toDept = String(row.orgName || '')
}
function onTransferOrgPicked(row: PickerRow) {
  transferForm.fromDept = String(row.name || '')
}
async function submitTransfer() {
  const missing: string[] = []
  if (!transferForm.cardNo) missing.push('资产编号')
  if (!transferForm.custodian) missing.push('接收保管人')
  if (!transferForm.fromDept) missing.push('原部门')
  if (missing.length) { message.warning(`请选择：${missing.join('、')}`); return }
  transferSaving.value = true
  try {
    await post('/api/asset/transfers', {
      cardNo: transferForm.cardNo, custodian: transferForm.custodian,
      fromDept: transferForm.fromDept, toDept: transferForm.toDept
    })
    message.success('调拨单创建成功')
    transferFormOpen.value = false
    await bootstrapAssetData()
  } catch (e: any) {
    message.error(e?.message || '调拨单创建失败')
  } finally {
    transferSaving.value = false
  }
}

// ---------- 折旧管理：资产编号弹窗 + 会计期间月份选择器 ----------
const depFormOpen = ref(false)
const depAssetPickerOpen = ref(false)
const depSaving = ref(false)
const depForm = reactive({ cardNo: '', period: '', amount: undefined as number | undefined })
const depAssetColumns: PickerColumn[] = [
  { title: '资产编号', dataIndex: 'cardNo', width: 165 },
  { title: '资产名称', dataIndex: 'name', ellipsis: true },
  { title: '规格型号', dataIndex: 'spec', ellipsis: true },
  { title: '状态', dataIndex: 'status', width: 80 }
]
async function loadDepAssetPicker(params: PickerLoadParams): Promise<PickerResult> {
  const kw = params.keyword.trim().toLowerCase()
  const filtered = assetCards.filter((a) => a.status !== '已报废' && (!kw ||
    [a.cardNo, a.name, a.spec].join(' ').toLowerCase().includes(kw)))
  const start = (params.page - 1) * params.size
  return { records: filtered.slice(start, start + params.size), total: filtered.length }
}
function openDepCreate() {
  Object.assign(depForm, { cardNo: '', period: '', amount: undefined })
  depFormOpen.value = true
}
function onDepAssetPicked(row: PickerRow) {
  depForm.cardNo = String(row.cardNo || '')
}
async function submitDep() {
  const missing: string[] = []
  if (!depForm.cardNo) missing.push('资产编号')
  if (!depForm.period) missing.push('会计期间')
  if (!depForm.amount) missing.push('折旧额')
  if (missing.length) { message.warning(`请选择或填写：${missing.join('、')}`); return }
  depSaving.value = true
  try {
    await post('/api/asset/depreciations', {
      cardNo: depForm.cardNo, period: depForm.period, amount: depForm.amount
    })
    message.success('折旧明细创建成功')
    depFormOpen.value = false
    await bootstrapAssetData()
  } catch (e: any) {
    message.error(e?.message || '折旧明细创建失败')
  } finally {
    depSaving.value = false
  }
}

// ---------- 卡片台账 ----------
const cardKeyword = ref('')
const cardStatus = ref<AssetStatus | undefined>()
const cardCategory = ref<AssetCategory | undefined>()
const cardOrg = ref<string | undefined>()
const filteredCards = computed(() => assetCards.filter(a =>
  (!cardKeyword.value || [a.cardNo, a.name, a.spec, a.sn, a.custodian].join(' ').toLowerCase().includes(cardKeyword.value.toLowerCase())) &&
  (!cardStatus.value || a.status === cardStatus.value) &&
  (!cardCategory.value || a.category === cardCategory.value) &&
  (!cardOrg.value || a.org === cardOrg.value)
))
const cardColumns = [
  { title: '卡片号', dataIndex: 'cardNo', key: 'cardNo', width: 155 },
  { title: '资产名称', key: 'name', width: 190 },
  { title: '分类', key: 'category', width: 100 },
  { title: '规格型号', key: 'spec', width: 190 },
  { title: '序列号', dataIndex: 'sn', key: 'sn', width: 135 },
  { title: '原值', key: 'originalValue', width: 100, align: 'right' as const },
  { title: '净值', key: 'netValue', width: 100, align: 'right' as const },
  { title: '归属组织', dataIndex: 'org', key: 'org', width: 140 },
  { title: '成本中心', key: 'costCenter', width: 130 },
  { title: '保管人', dataIndex: 'custodian', key: 'custodian', width: 90 },
  { title: '状态', key: 'status', width: 95 },
  { title: '操作', key: 'action', width: 180, fixed: 'right' as const }
]
const netValueOf = (a: AssetCard) => a.status === '已报废' ? 0
  : Math.round((a.originalValue - a.originalValue * (1 - a.residualRate / 100) / a.depMonths * a.depTaken) * 100) / 100
const statusOptions = (['在库', '在用', '维修中', '已报废'] as AssetStatus[]).map(v => ({ label: v, value: v }))
const categoryOptions = assetCategories.map(v => ({ label: v, value: v }))
const orgOptions = orgs.map(v => ({ label: v, value: v }))

// 详情抽屉
const detailOpen = ref(false)
const detailRow = ref<AssetCard | null>(null)
function openCard(row: AssetCard) { detailRow.value = row; detailOpen.value = true }

// ---------- 入库 ----------
const inboundColumns = [
  { title: '入库单号', dataIndex: 'inboundNo', width: 150 },
  { title: '日期', dataIndex: 'date', width: 110 },
  { title: '来源', dataIndex: 'sourceType', width: 110 },
  { title: '采购合同', dataIndex: 'contractNo', width: 165 },
  { title: '验收单', dataIndex: 'acceptNo', width: 150 },
  { title: '物品', dataIndex: 'itemName', width: 170 },
  { title: '数量', dataIndex: 'qty', width: 70, align: 'right' as const },
  { title: '金额', key: 'amount', width: 100, align: 'right' as const },
  { title: '资产卡片', dataIndex: 'cardNos', width: 160 },
  { title: '应付单', dataIndex: 'apNo', width: 165 },
  { title: '凭证号', dataIndex: 'voucherNo', width: 165 },
  { title: '状态', dataIndex: 'status', width: 95 }
]
const inboundStatusColor: Record<string, string> = { '已入库': 'green', '待入库': 'processing', '已冲销': 'default' }

// ---------- 领用归还 ----------
const useTab = ref('全部')
const useFiltered = computed(() => useRows.filter(r => useTab.value === '全部' || r.status === useTab.value))
const useColumns = [
  { title: '领用单号', dataIndex: 'useNo', width: 155 },
  { title: '类型', dataIndex: 'kind', width: 80 },
  { title: '资产卡片', dataIndex: 'cardNo', width: 155 },
  { title: '资产名称', dataIndex: 'assetName', width: 180 },
  { title: '申请人', dataIndex: 'applicant', width: 90 },
  { title: '组织', dataIndex: 'org', width: 140 },
  { title: '领用日期', dataIndex: 'useDate', width: 115 },
  { title: '预计归还', dataIndex: 'expectReturn', width: 115 },
  { title: '审批实例', dataIndex: 'approvalInstanceId', width: 165 },
  { title: '用途', dataIndex: 'purpose', width: 180 },
  { title: '状态', dataIndex: 'status', width: 110 },
  { title: '操作', key: 'action', width: 150, fixed: 'right' as const }
]

// ---------- 调拨 ----------
const transferColumns = [
  { title: '调拨单号', dataIndex: 'transferNo', width: 155 },
  { title: '日期', dataIndex: 'date', width: 110 },
  { title: '资产卡片', dataIndex: 'cardNo', width: 155 },
  { title: '资产', dataIndex: 'assetName', width: 170 },
  { title: '原组织', dataIndex: 'fromOrg', width: 130 },
  { title: '原保管人', dataIndex: 'fromCustodian', width: 100 },
  { title: '新组织', dataIndex: 'toOrg', width: 130 },
  { title: '新保管人', dataIndex: 'toCustodian', width: 100 },
  { title: '成本中心变化', key: 'cc', width: 200 },
  { title: '状态', dataIndex: 'status', width: 100 }
]

// ---------- 维修 ----------
const repairColumns = [
  { title: '维修单号', dataIndex: 'repairNo', width: 155 },
  { title: '资产卡片', dataIndex: 'cardNo', width: 155 },
  { title: '资产', dataIndex: 'assetName', width: 175 },
  { title: '审批实例', dataIndex: 'approvalInstanceId', width: 165 },
  { title: '故障描述', dataIndex: 'fault', width: 240 },
  { title: '维修商', dataIndex: 'vendor', width: 165 },
  { title: '送修日期', dataIndex: 'sendDate', width: 115 },
  { title: '预计返还', dataIndex: 'expectBack', width: 115 },
  { title: '费用', key: 'cost', width: 90, align: 'right' as const },
  { title: '状态', dataIndex: 'status', width: 100 }
]

// ---------- 盘点 ----------
const checkColumns = [
  { title: '盘点单号', dataIndex: 'checkNo', width: 155 },
  { title: '日期', dataIndex: 'date', width: 110 },
  { title: '盘点范围', dataIndex: 'scope', width: 240 },
  { title: '组织', dataIndex: 'org', width: 150 },
  { title: '应盘数', dataIndex: 'planCount', width: 90, align: 'right' as const },
  { title: '实盘数', dataIndex: 'actualCount', width: 90, align: 'right' as const },
  { title: '盘盈', dataIndex: 'profitCount', width: 80, align: 'right' as const },
  { title: '盘亏', dataIndex: 'lossCount', width: 80, align: 'right' as const },
  { title: '盘点人', dataIndex: 'checker', width: 90 },
  { title: '关联处置单', dataIndex: 'disposeNo', width: 150 },
  { title: '状态', dataIndex: 'status', width: 100 }
]

// ---------- 折旧 ----------
const depColumns = [
  { title: '资产卡片', dataIndex: 'cardNo', width: 155 },
  { title: '资产', dataIndex: 'assetName', width: 180 },
  { title: '期间', dataIndex: 'period', width: 100 },
  { title: '原值', key: 'originalValue', width: 100, align: 'right' as const },
  { title: '残值率', key: 'residualRate', width: 85, align: 'right' as const },
  { title: '折旧年限', key: 'depMonths', width: 100, align: 'right' as const },
  { title: '本月折旧', key: 'monthDep', width: 110, align: 'right' as const },
  { title: '累计折旧', key: 'accumDep', width: 110, align: 'right' as const },
  { title: '净值', key: 'netValue', width: 100, align: 'right' as const },
  { title: '成本中心', key: 'costCenter', width: 130 },
  { title: '科目', dataIndex: 'subject', width: 150 },
  { title: '折旧凭证', dataIndex: 'voucherNo', width: 170 }
]
const yuan = (n: number) => `¥ ${n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
/** 账实核对：在账原值对财务核销后固定资产科目，容差 0.01 元，差异非 0 仅告警不阻断结账 */
const reconcileDiff = computed(() => reconcileStats.hasData
  ? reconcileStats.diffAmount
  : Math.round((assetStats.inBookOriginalValue - reconcileStats.financeGross) * 100) / 100)
const releasedBudget = computed(() => disposeRows.reduce((s, d) => s + (d.releasedBudget || 0), 0))

// ---------- 报废 ----------
const disposeColumns = [
  { title: '处置单号', dataIndex: 'disposeNo', width: 155 },
  { title: '资产卡片', dataIndex: 'cardNo', width: 155 },
  { title: '资产', dataIndex: 'assetName', width: 175 },
  { title: '原值', key: 'originalValue', width: 100, align: 'right' as const },
  { title: '固定资产核销', key: 'writeOffAmount', width: 130, align: 'right' as const },
  { title: '净值', key: 'netValue', width: 100, align: 'right' as const },
  { title: '方式', dataIndex: 'method', width: 80 },
  { title: '原因', dataIndex: 'reason', width: 260 },
  { title: '申请日期', dataIndex: 'applyDate', width: 115 },
  { title: '来源盘点单', dataIndex: 'checkNo', width: 150 },
  { title: '清理凭证', dataIndex: 'clearVoucherNo', width: 170 },
  { title: '释放预算', key: 'releasedBudget', width: 110, align: 'right' as const },
  { title: '状态', dataIndex: 'status', width: 100 }
]

// ---------- 低值易耗品 ----------
const consumableColumns = [
  { title: '物品', dataIndex: 'name', width: 240 },
  { title: '单位', dataIndex: 'unit', width: 80 },
  { title: '库存', dataIndex: 'stock', width: 100, align: 'right' as const },
  { title: '安全库存', dataIndex: 'threshold', width: 100, align: 'right' as const },
  { title: '单价', key: 'amount', width: 100, align: 'right' as const },
  { title: '费用单号', dataIndex: 'expenseNo', width: 170 },
  { title: '费用凭证', dataIndex: 'voucherNo', width: 170 },
  { title: '操作', key: 'action', width: 160 }
]

// ---------- 闭环链路 ----------
const loopActive = ref('accept')
function jumpLoop(to: string) {
  // 合同平台属于另一设计域，用 @domain:section 协议跨域跳转
  if (to === 'contract') { go('@contract:contract-overview'); return }
  go(to)
}

// ---------- 各台账列表：客户端搜索 + 分页（与线上管理列表同口径）----------
const inboundList = clientList(() => inboundRows, r => [r.inboundNo, r.contractNo, r.acceptNo, r.itemName, r.cardNos, r.apNo, r.voucherNo], '单')
const useList = clientList(() => useFiltered.value, r => [r.useNo, r.cardNo, r.assetName, r.applicant, r.org, r.approvalInstanceId, r.purpose], '单')
const transferList = clientList(() => transferRows, r => [r.transferNo, r.cardNo, r.assetName, r.fromOrg, r.toOrg, r.fromCustodian, r.toCustodian], '单')
const repairList = clientList(() => repairRows, r => [r.repairNo, r.cardNo, r.assetName, r.approvalInstanceId, r.fault, r.vendor], '单')
const checkList = clientList(() => checkRows, r => [r.checkNo, r.scope, r.org, r.checker], '单')
const depList = clientList(() => depRows, r => [r.cardNo, r.assetName, r.period, r.subject, r.voucherNo], '条')
const disposeList = clientList(() => disposeRows, r => [r.disposeNo, r.cardNo, r.assetName, r.method, r.reason, r.clearVoucherNo], '单')
const consumableList = clientList(() => consumables, r => [r.name, r.unit], '项')

// ---------- 通用入口选择 ----------
const assetMenu = [
  { key: 'asset-overview', title: '资产概览' }, { key: 'asset-cards', title: '资产卡片台账' },
  { key: 'asset-inbound', title: '入库管理' }, { key: 'asset-use', title: '领用归还' },
  { key: 'asset-transfer', title: '调拨管理' }, { key: 'asset-repair', title: '维修管理' },
  { key: 'asset-check', title: '盘点管理' }, { key: 'asset-depreciation', title: '折旧管理' },
  { key: 'asset-dispose', title: '报废处置' }, { key: 'asset-consumable', title: '低值易耗品' },
  { key: 'asset-loop', title: '业务闭环' }, { key: 'asset-reconcile', title: '账实核对' },
  { key: 'asset-reuse', title: '平台能力复用' }
]
const isMobile = ref(false)
function onResize() { isMobile.value = window.innerWidth < 768 }
onMounted(() => { onResize(); window.addEventListener('resize', onResize) })
onBeforeUnmount(() => window.removeEventListener('resize', onResize))

const reuseCards = [
  { title: '字典', entry: 'settings cfg_dict_type / cfg_dict_item', detail: '资产分类/状态/使用类型由 settings 字典维护，前端 fetchPublicDict 消费，需加白名单。', api: 'GET /api/settings/public/dicts/{typeCode}' },
  { title: '埋点', entry: 'settings cfg_embed_point', detail: '折旧方法、临期提醒天数由埋点配置，读取失败走默认值，不建配置表。', api: 'SettingsClient.embedPoint' },
  { title: '单号', entry: 'settings cfg_code_rule + BizNoServiceImpl', detail: 'ZC/RK/LY/DB/WX/PD/BF 统一取号，空号 fail-closed，不自行拼号。', api: 'codeRuleApi.next' },
  { title: '审批', entry: 'settings 引擎 + 账号中心审批中心', detail: '领用/调拨/报废走审批，两段式取数，详情复用同款抽屉，不放宽参与者校验。', api: 'ApprovalApi.start → /{id}/approval' },
  { title: '消息', entry: 'cfg_notice_rule + NoticeApi', detail: '审批结果/逾期催办/盘点提醒按 ruleCode 发送，铃铛在账号中心。', api: 'NoticeApi.send / sendBatch' },
  { title: '待办', entry: '门户 /api/portal/todos', detail: '源为审批中心 pending，categoryOf 加「资产」分类，不建待办表/接口。', api: 'GET /api/portal/todos' }
]

// ---------- 设计视图剩余按钮接真实后端 ----------
const docFormOpen = ref(false)
const docAssetPickerOpen = ref(false)
const docForm = reactive({
  kind: 'repair', cardNo: '', approvalInstanceId: '', fault: '', vendor: '',
  checkName: '', checkDate: '', method: '', amount: undefined as number | undefined
})
function openDocCreate(kind: string) {
  Object.assign(docForm, {
    kind, cardNo: '', approvalInstanceId: '', fault: '', vendor: '',
    checkName: '', checkDate: new Date().toISOString().slice(0, 10), method: '', amount: undefined
  })
  docFormOpen.value = true
}
function onDocAssetPicked(row: PickerRow) {
  docForm.cardNo = String(row.cardNo || '')
}
async function submitDoc() {
  try {
    if (docForm.kind === 'repair') {
      if (!docForm.cardNo || !docForm.fault) { message.warning('请选择资产编号并填写故障描述'); return }
      await post('/api/asset/repairs', {
        cardNo: docForm.cardNo, approvalInstanceId: docForm.approvalInstanceId, fault: docForm.fault,
        vendor: docForm.vendor, amount: docForm.amount
      })
    } else if (docForm.kind === 'check') {
      if (!docForm.checkName) { message.warning('请填写盘点名称'); return }
      await post('/api/asset/checks', { checkName: docForm.checkName, checkDate: docForm.checkDate })
    } else {
      if (!docForm.cardNo || !docForm.method) { message.warning('请选择资产编号并填写处置方式'); return }
      await post('/api/asset/disposes', {
        cardNo: docForm.cardNo, method: docForm.method, amount: docForm.amount
      })
    }
    message.success('已保存到后端')
    docFormOpen.value = false
    await bootstrapAssetData()
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  }
}
async function returnUse(row: any) {
  try {
    await post(`/api/asset/uses/${row.id}/return`)
    message.success('归还已登记')
    await bootstrapAssetData()
  } catch (e: any) {
    message.error(e?.message || '归还登记失败')
  }
}
function exportCsv(filename: string, rows: any[], columns: Array<{ title: string; dataIndex?: string }>) {
  const keys = columns.filter((c) => c.dataIndex).map((c) => c.dataIndex as string)
  const head = keys.map((k) => columns.find((c) => c.dataIndex === k)?.title || k).join(',')
  const body = rows.map((r) => keys.map((k) => `"${String(r[k] ?? '').replace(/"/g, '""')}"`).join(',')).join('\n')
  const blob = new Blob(['\ufeff' + head + '\n' + body], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}
</script>

<template>
  <div class="ft-page asset-design">
    <!-- ============ 概览 ============ -->
    <template v-if="props.section === 'asset-overview'">
      <section class="ft-head toolbar">
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button>
        <a-button type="primary" @click="go('asset-inbound')">＋ 资产入库</a-button>
      </section>
      <section class="ft-scroll ad-fill">
        <div class="ad-stats">
          <div class="ad-stat clickable" @click="go('asset-cards')">
            <span class="ad-stat-label">资产卡片</span><strong class="ad-stat-value">{{ assetStats.total }}<span>台</span></strong>
            <span class="ad-stat-foot">一物一卡 · 台账真相源</span>
          </div>
          <div class="ad-stat clickable" @click="go('asset-cards')">
            <span class="ad-stat-label">资产原值</span><strong class="ad-stat-value">{{ (assetStats.originalValue / 10000).toFixed(1) }}<span>万元</span></strong>
            <span class="ad-stat-foot">来源均可追溯到合同验收</span>
          </div>
          <div class="ad-stat clickable" @click="go('asset-depreciation')">
            <span class="ad-stat-label">资产净值</span><strong class="ad-stat-value">{{ (assetStats.netValue / 10000).toFixed(1) }}<span>万元</span></strong>
            <span class="ad-stat-foot">资产中心算明细 · 财务出凭证</span>
          </div>
          <div class="ad-stat clickable" @click="go('asset-use')">
            <span class="ad-stat-label">在用 / 在库</span><strong class="ad-stat-value">{{ assetStats.inUse }}<span>/ {{ assetStats.inStock }}</span></strong>
            <span class="ad-stat-foot">维修 {{ assetStats.repairing }} · 处置审批中 {{ assetStats.toDispose }}</span>
          </div>
        </div>
        <a-alert v-if="DESIGN_DEMO" class="ad-alert" type="info" show-icon message="台账边界"
                 description="只有需要管到报废的实物（电脑、投影、门禁设备）才建资产卡片；办公用品等低值易耗品领用后直接走费用，不进固定资产台账。领用/维修由资产中心自主发起并走审批中心，不依赖服务台工单。" />
        <div class="ad-grid-2">
          <a-card class="ad-card" size="small" title="资产分类分布">
            <div class="ad-bar-list">
              <div v-for="c in categoryStats" :key="c.category" class="ad-bar-row">
                <span class="ad-bar-name">{{ c.category }}</span>
                <span class="ad-bar-track"><i :style="{ width: (c.count / assetStats.total * 100) + '%', background: categoryColor[c.category] }" /></span>
                <span class="ad-bar-val">{{ c.count }} 台</span>
              </div>
            </div>
          </a-card>
          <a-card class="ad-card" size="small" title="快速入口">
            <div class="ad-quick">
              <a-button v-for="q in assetMenu.slice(2, 9)" :key="q.key" block @click="go(q.key)">{{ q.title }}</a-button>
            </div>
          </a-card>
        </div>
        <a-card class="ad-card" size="small" title="业务闭环速览">
          <div class="ad-loop-strip">
            <template v-for="(s, i) in closedLoopSteps" :key="s.key">
              <div class="ad-loop-node" @click="jumpLoop(s.to)">
                <span class="ad-loop-idx">{{ i + 1 }}</span>
                <span class="ad-loop-body"><b>{{ s.title }}</b><small>{{ s.owner }}</small><em>{{ s.detail }}</em></span>
              </div>
              <span v-if="i < closedLoopSteps.length - 1" class="ad-loop-arrow">→</span>
            </template>
          </div>
        </a-card>
      </section>
    </template>

    <!-- ============ 资产卡片台账 ============ -->
    <template v-else-if="props.section === 'asset-cards'">
      <section class="ft-head toolbar">
        <a-input v-model:value="cardKeyword" placeholder="卡片号 / 名称 / 序列号 / 保管人" style="width: 280px" allow-clear />
        <a-select v-model:value="cardStatus" :options="statusOptions" placeholder="状态" style="width: 120px" allow-clear />
        <a-select v-model:value="cardCategory" :options="categoryOptions" placeholder="分类" style="width: 130px" allow-clear />
        <a-select v-model:value="cardOrg" :options="orgOptions" placeholder="归属组织" style="width: 170px" allow-clear />
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button><a-button @click="exportCsv('资产台账.csv', assetCards, [{title:'资产编号',dataIndex:'cardNo'},{title:'资产名称',dataIndex:'name'},{title:'规格型号',dataIndex:'spec'},{title:'使用部门',dataIndex:'dept'},{title:'状态',dataIndex:'status'}])">导出</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table tbl-empty-mode" row-key="id" :columns="cardColumns" :data-source="filteredCards"
                 :pagination="{ pageSize: 10, showSizeChanger: true, showTotal: (t: number) => `共 ${t} 张卡片` }"
                 :scroll="scrollXOf(cardColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'name'">
              <div class="ad-cell-main">{{ record.name }}</div><div class="ad-cell-sub">{{ record.brand }} · {{ record.location }}</div>
            </template>
            <template v-else-if="column.key === 'category'"><a-tag :color="categoryColor[record.category as AssetCategory]">{{ record.category }}</a-tag></template>
            <template v-else-if="column.key === 'originalValue'">{{ yuan(record.originalValue) }}</template>
            <template v-else-if="column.key === 'netValue'">{{ yuan(netValueOf(record)) }}</template>
            <template v-else-if="column.key === 'costCenter'">{{ costCenters.find(c => c.code === record.costCenter)?.name || record.costCenter }}</template>
            <template v-else-if="column.key === 'status'"><a-tag :color="statusColor[record.status as AssetStatus]">{{ record.status }}</a-tag></template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="8" class="action-links">
                <a @click="openCard(record)">详情</a>
                <a v-if="record.status === '在库'" @click="go('asset-use')">领用</a>
                <a v-if="record.status === '在用'" @click="go('asset-transfer')">调拨</a>
                <a v-if="record.status === '在用'" @click="go('asset-repair')">报修</a>
                <a v-if="record.status === '维修中'" @click="message.info('催修通知已提交处理人')">催修</a>
                <a v-if="record.status === '在用'" @click="go('asset-dispose')">报废</a>
                <a v-if="record.status === '已报废'" @click="go('asset-dispose')">查看处置单</a>
              </a-space>
            </template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 入库管理 ============ -->
    <template v-else-if="props.section === 'asset-inbound'">
      <section v-if="DESIGN_DEMO" class="ft-head ad-alert-wrap">
        <a-alert type="info" show-icon message="闭环节点 1：合同验收 → 资产入库"
                 description="合同清单 deliveredQty 验收通过后生成入库单与资产卡片，同时向财务推应付单/凭证（PZ），保证「钱出去、物进来」同一笔业务。入库单号 RK 走 settings 编码规则统一取号。" />
      </section>
      <section class="ft-head toolbar">
        <a-input v-model:value="inboundList.keyword" placeholder="入库单号 / 合同 / 验收单 / 物品 / 凭证号" style="width: 320px" allow-clear />
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button><a-button type="primary" @click="openInboundCreate">＋ 新建入库单</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table tbl-empty-mode" row-key="id" :columns="inboundColumns" :data-source="inboundList.filtered"
                 :pagination="inboundList.pagination" :scroll="scrollXOf(inboundColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'amount'">{{ yuan(record.amount) }}</template>
            <template v-else-if="column.key === 'voucherNo'">
              <a v-if="record.voucherNo" @click="message.info('凭证 ' + record.voucherNo)">{{ record.voucherNo }}</a>
              <span v-else class="ad-muted">待生成</span>
            </template>
            <template v-else-if="column.key === 'status'"><a-tag :color="inboundStatusColor[record.status]">{{ record.status }}</a-tag></template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 领用归还 ============ -->
    <template v-else-if="props.section === 'asset-use'">
      <section class="ft-head">
        <a-tabs class="seg-tabs" v-model:activeKey="useTab">
          <a-tab-pane v-for="t in ['全部','审批中','已领用','逾期未还']" :key="t" :tab="t" />
        </a-tabs>
      </section>
      <section class="ft-head toolbar">
        <a-input v-model:value="useList.keyword" placeholder="领用单号 / 资产 / 申请人 / 审批实例" style="width: 280px" allow-clear />
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button><a-button type="primary" @click="openUseCreate">＋ 新建领用单</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table tbl-empty-mode" row-key="id" :columns="useColumns" :data-source="useList.filtered"
                 :pagination="useList.pagination" :scroll="scrollXOf(useColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'approvalInstanceId'"><a v-if="record.approvalInstanceId" @click="message.info('审批实例 ' + record.approvalInstanceId)">{{ record.approvalInstanceId }}</a><span v-else class="ad-muted">—</span></template>
            <template v-else-if="column.key === 'status'"><a-tag :color="record.status === '逾期未还' ? 'red' : record.status === '审批中' ? 'processing' : record.status === '已归还' ? 'default' : 'green'">{{ record.status }}</a-tag></template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="8">
                <a @click="openCard(record)">详情</a>
                <a v-if="record.status === '审批中'" @click="message.info('审批详情请在审批中心查看')">审批详情</a>
                <a v-if="record.status === '已领用'" @click="returnUse(record)">归还</a>
                <a v-if="record.status === '逾期未还'" @click="message.info('催办通知已提交')">催办</a>
              </a-space>
            </template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 调拨管理 ============ -->
    <template v-else-if="props.section === 'asset-transfer'">
      <section class="ft-head toolbar">
        <a-input v-model:value="transferList.keyword" placeholder="调拨单号 / 资产卡片 / 资产 / 组织 / 保管人" style="width: 340px" allow-clear />
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button><a-button type="primary" @click="openTransferCreate">＋ 新建调拨</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table tbl-empty-mode" row-key="id" :columns="transferColumns" :data-source="transferList.filtered"
                 :pagination="transferList.pagination" :scroll="scrollXOf(transferColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'cc'"><span class="ad-mono">{{ record.fromCostCenter }}</span> → <span class="ad-mono">{{ record.toCostCenter }}</span></template>
            <template v-else-if="column.key === 'status'"><a-tag :color="record.status === '已调拨' ? 'green' : record.status === '审批中' ? 'processing' : 'default'">{{ record.status }}</a-tag></template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 维修管理 ============ -->
    <template v-else-if="props.section === 'asset-repair'">
      <section class="ft-head toolbar">
        <a-input v-model:value="repairList.keyword" placeholder="维修单号 / 资产卡片 / 故障 / 维修商 / 审批实例" style="width: 340px" allow-clear />
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button><a-button type="primary" @click="openDocCreate('repair')">＋ 新建维修单</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table tbl-empty-mode" row-key="id" :columns="repairColumns" :data-source="repairList.filtered"
                 :pagination="repairList.pagination" :scroll="scrollXOf(repairColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'approvalInstanceId'"><a v-if="record.approvalInstanceId" @click="message.info('审批实例 ' + record.approvalInstanceId)">{{ record.approvalInstanceId }}</a><span v-else class="ad-muted">—</span></template>
            <template v-else-if="column.key === 'cost'">{{ record.cost ? yuan(record.cost) : '—' }}</template>
            <template v-else-if="column.key === 'status'"><a-tag :color="record.status === '维修中' ? 'processing' : record.status === '已返还' ? 'green' : 'default'">{{ record.status }}</a-tag></template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 盘点管理 ============ -->
    <template v-else-if="props.section === 'asset-check'">
      <section class="ft-head toolbar">
        <a-input v-model:value="checkList.keyword" placeholder="盘点单号 / 盘点范围 / 组织 / 盘点人" style="width: 340px" allow-clear />
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button><a-button type="primary" @click="openDocCreate('check')">＋ 新建盘点</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table tbl-empty-mode" row-key="id" :columns="checkColumns" :data-source="checkList.filtered"
                 :pagination="checkList.pagination" :scroll="scrollXOf(checkColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'status'"><a-tag :color="record.status === '已完成' ? 'green' : record.status === '待复盘' ? 'orange' : 'processing'">{{ record.status }}</a-tag></template>
            <template v-else-if="column.key === 'lossCount'"><span :class="record.lossCount > 0 ? 'ad-up' : ''">{{ record.lossCount }}</span></template>
            <template v-else-if="column.key === 'disposeNo'"><a v-if="record.disposeNo" @click="go('asset-dispose')">{{ record.disposeNo }}</a><span v-else class="ad-muted">—</span></template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 折旧管理 ============ -->
    <template v-else-if="props.section === 'asset-depreciation'">
      <section v-if="DESIGN_DEMO" class="ft-head ad-alert-wrap">
        <a-alert type="info" show-icon message="闭环节点 2：资产卡片 → 折旧凭证"
                 description="折旧规则只在财务埋点配置（asset.depreciation.method / 年限平均法），资产中心按卡片算折旧明细，财务据明细生成凭证（PZ），避免两处算折旧口径不一致。成本中心复用 EHR 公司主体。" />
      </section>
      <section class="ft-head toolbar">
        <a-input v-model:value="depList.keyword" placeholder="资产卡片 / 资产 / 期间 / 科目 / 凭证号" style="width: 340px" allow-clear />
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button><a-tag class="ad-range">期间：2026-11</a-tag><a-button @click="openDepCreate">＋ 新建折旧</a-button><a-button @click="message.info('财务凭证由推送任务生成，请稍后在财务中心查看')">推送财务</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table tbl-empty-mode" row-key="id" :columns="depColumns" :data-source="depList.filtered"
                 :pagination="depList.pagination" :scroll="scrollXOf(depColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'originalValue' || column.key === 'monthDep' || column.key === 'accumDep' || column.key === 'netValue'">{{ yuan(record[column.key as keyof typeof record] as number) }}</template>
            <template v-else-if="column.key === 'residualRate'">{{ record.residualRate }}%</template>
            <template v-else-if="column.key === 'depMonths'">{{ record.depMonths }} 月</template>
            <template v-else-if="column.key === 'costCenter'">{{ costCenters.find(c => c.code === record.costCenter)?.name || record.costCenter }}</template>
            <template v-else-if="column.key === 'voucherNo'"><a @click="message.info('凭证 ' + record.voucherNo)">{{ record.voucherNo }}</a></template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 报废处置 ============ -->
    <template v-else-if="props.section === 'asset-dispose'">
      <section v-if="DESIGN_DEMO" class="ft-head ad-alert-wrap">
        <a-alert type="warning" show-icon message="闭环节点 3：报废处置 → 清理凭证"
                 description="报废审批通过，资产卡片转清理并推财务凭证；同时释放预算与成本中心占用。审批走 settings 引擎 + 账号中心审批中心，详情复用同款抽屉；消息走 NoticeApi，待办进门户统一待办。" />
      </section>
      <section class="ft-head toolbar">
        <a-input v-model:value="disposeList.keyword" placeholder="处置单号 / 资产卡片 / 资产 / 原因 / 凭证号" style="width: 340px" allow-clear />
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button><a-button type="primary" @click="openDocCreate('dispose')">＋ 报废申请</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table tbl-empty-mode" row-key="id" :columns="disposeColumns" :data-source="disposeList.filtered"
                 :pagination="disposeList.pagination" :scroll="scrollXOf(disposeColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'originalValue' || column.key === 'writeOffAmount' || column.key === 'netValue'">{{ yuan(record[column.key as keyof typeof record] as number) }}</template>
            <template v-else-if="column.key === 'clearVoucherNo'"><a v-if="record.clearVoucherNo" @click="message.info('凭证 ' + record.clearVoucherNo)">{{ record.clearVoucherNo }}</a><span v-else class="ad-muted">待生成</span></template>
            <template v-else-if="column.key === 'releasedBudget'">{{ record.releasedBudget ? yuan(record.releasedBudget) : '—' }}</template>
            <template v-else-if="column.key === 'status'"><a-tag :color="record.status === '已处置' ? 'green' : record.status === '审批中' ? 'processing' : 'default'">{{ record.status }}</a-tag></template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 低值易耗品 ============ -->
    <template v-else-if="props.section === 'asset-consumable'">
      <section v-if="DESIGN_DEMO" class="ft-head ad-alert-wrap">
        <a-alert type="info" show-icon message="台账边界：低值易耗品不建资产卡片"
                 description="办公用品、鼠标键盘等消耗品领用后直接走费用（财务中心费用报销/其他费用单），不进固定资产台账、不参与折旧。资产中心领用出库审批通过后扣减库存并推费用单。" />
      </section>
      <section class="ft-head toolbar">
        <a-input v-model:value="consumableList.keyword" placeholder="物品名称 / 单位" style="width: 280px" allow-clear />
        <span class="grow" /><a-button @click="bootstrapAssetData">刷新</a-button><a-button type="primary" @click="openConsumableCreate">＋ 新建物品</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table tbl-empty-mode" row-key="id" :columns="consumableColumns" :data-source="consumableList.filtered"
                 :pagination="consumableList.pagination" :scroll="scrollXOf(consumableColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'stock'"><span :class="record.stock < record.threshold ? 'ad-up' : ''">{{ record.stock }}</span></template>
            <template v-else-if="column.key === 'amount'">{{ yuan(record.amount) }}</template>
            <template v-else-if="column.key === 'expenseNo'"><span class="ad-mono">{{ record.expenseNo }}</span></template>
            <template v-else-if="column.key === 'voucherNo'"><a @click="message.info('凭证 ' + record.voucherNo)">{{ record.voucherNo }}</a></template>
            <template v-else-if="column.key === 'action'">
              <a v-if="record.stock > 0" @click="openConsumableOut(record)">领用出库</a>
              <a-tooltip v-else title="库存为 0，无法领用出库"><span class="ad-muted">库存不足</span></a-tooltip>
            </template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 业务闭环 ============ -->
    <template v-else-if="props.section === 'asset-loop'">
      <section class="ft-scroll ft-bottom">
        <a-card class="ad-card" size="small" title="端到端闭环链路（点击节点定位）">
          <div class="ad-loop-vertical">
            <div v-for="(s, i) in closedLoopSteps" :key="s.key" class="ad-loop-step" :class="{ active: loopActive === s.key }" @click="loopActive = s.key; jumpLoop(s.to)">
              <span class="ad-loop-num">{{ i + 1 }}</span>
              <div class="ad-loop-info"><b>{{ s.title }}</b><span class="ad-loop-owner">{{ s.owner }}</span><span class="ad-loop-detail">{{ s.detail }}</span></div>
            </div>
          </div>
        </a-card>
        <a-card class="ad-card ad-mt" size="small" title="闭环单据追溯示例">
          <a-descriptions :column="2" size="small" bordered>
            <a-descriptions-item label="采购合同">HT-CG-2026-001015 · 办公设备集中采购</a-descriptions-item>
            <a-descriptions-item label="验收单">JD-20261105-000015</a-descriptions-item>
            <a-descriptions-item label="入库单">RK-2026-000031 · 台式计算机 ×2 / 打印机 ×1</a-descriptions-item>
            <a-descriptions-item label="资产卡片">ZC-2026-000201 / 000202 / 000203</a-descriptions-item>
            <a-descriptions-item label="应付单">YF-20261130-000056 · 到货验收款</a-descriptions-item>
            <a-descriptions-item label="入账凭证">PZ-20261130-000226</a-descriptions-item>
            <a-descriptions-item label="折旧凭证">PZ-20261101-000231（每月汇总）</a-descriptions-item>
            <a-descriptions-item label="审批实例">{{ (useRows.find(r => r.approvalInstanceId) || repairRows.find(r => r.approvalInstanceId))?.approvalInstanceId || '—' }}</a-descriptions-item>
          </a-descriptions>
          <a-table class="ft-table ad-mt" row-key="no" size="small" :pagination="false"
                   :columns="[{ title: '验收单', dataIndex: 'no', width: 170 }, { title: '合同', dataIndex: 'contractNo', width: 170 }, { title: '物料', dataIndex: 'itemName', width: 140 }, { title: '验收数量', dataIndex: 'qty', width: 100, align: 'right' as const }, { title: '金额', key: 'amount', width: 120, align: 'right' as const }, { title: '应付单', dataIndex: 'apNo', width: 170 }, { title: '凭证号', dataIndex: 'voucherNo', width: 170 }]"
                   :data-source="acceptanceRows">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'amount'">{{ yuan(record.amount) }}</template>
            </template>
          </a-table>
          <div class="ad-note">同一笔业务：合同清单 deliveredQty > 0 → JD 验收单 → RK 入库单 + ZC 资产卡片 + 到货验收款 YF 应付单 + PZ 固定资产凭证同步生成；折旧由资产中心算明细、财务出 PZ 凭证；报废时卡片转清理、推清理凭证并释放预算。单号分别走 settings 编码规则（HT-CG/JD/RK/ZC/YF/PZ），不自行拼号。</div>
        </a-card>
      </section>
    </template>

    <!-- ============ 账实核对 ============ -->
    <template v-else-if="props.section === 'asset-reconcile'">
      <section class="ft-scroll ft-bottom">
        <div class="ad-stats">
          <div class="ad-stat"><span class="ad-stat-label">在账原值</span><strong class="ad-stat-value">{{ (assetStats.inBookOriginalValue / 10000).toFixed(1) }}<span>万元</span></strong><span class="ad-stat-foot">资产中心 · 排除已报废/盘亏核销卡片</span></div>
          <div class="ad-stat"><span class="ad-stat-label">财务固定资产科目（核销后）</span><strong class="ad-stat-value">{{ reconcileStats.hasData ? (reconcileStats.financeGross / 10000).toFixed(1) : '—' }}<span>万元</span></strong><span class="ad-stat-foot">财务中心 · 原值对原值，折旧单列</span></div>
          <div class="ad-stat"><span class="ad-stat-label">差异</span><strong class="ad-stat-value" :class="reconcileStats.hasData && Math.abs(reconcileDiff) > 0.01 ? 'ad-up' : ''">{{ reconcileStats.hasData ? ((reconcileDiff >= 0 ? '+' : '') + (reconcileDiff / 10000).toFixed(1)) : '—' }}<span>万元</span></strong><span class="ad-stat-foot">{{ reconcileStats.hasData ? (Math.abs(reconcileDiff) <= 0.01 ? '账实相符（容差 0.01 元）' : '需逐卡追溯，不阻断结账') : '尚未执行核对' }}</span></div>
          <div class="ad-stat"><span class="ad-stat-label">原值核销 / 预算释放</span><strong class="ad-stat-value">{{ (releasedBudget / 10000).toFixed(2) }}<span>万元</span></strong><span class="ad-stat-foot">固定资产核销 {{ (reconcileStats.financeWriteOff / 10000).toFixed(2) }} 万 · 清理净值 {{ (reconcileStats.clearingNet / 10000).toFixed(2) }} 万</span></div>
        </div>
        <a-card class="ad-card ad-mt" size="small" title="按成本中心对账">
          <a-table class="ft-table tbl-empty-mode" row-key="code" size="small"
                   :columns="[{ title: '成本中心', dataIndex: 'name', width: 240 }, { title: '编码', dataIndex: 'code', width: 150 }, { title: '在账卡片数', key: 'cards', width: 130, align: 'right' as const }, { title: '在账原值', key: 'value', width: 140, align: 'right' as const }, { title: '状态', key: 'status', width: 110 }]"
                   :data-source="costCenters.map(c => { const inBook = assetCards.filter(a => a.costCenter === c.code && a.status !== '已报废'); return { ...c, cards: inBook.length, value: inBook.reduce((s, a) => s + a.originalValue, 0), status: '相符' } })"
                   :pagination="false">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'value'">{{ yuan(record.value) }}</template>
              <template v-else-if="column.key === 'status'"><a-tag color="green">{{ record.status }}</a-tag></template>
            </template>
          </a-table>
        </a-card>
        <div class="ad-note">成本中心复用 EHR 公司主体（不单独建 CC 表）。月末按成本中心核对在账原值与财务核销后固定资产科目，原值对原值、累计折旧单列；容差 0.01 元，差异非 0 仅出待核查清单并告警，不阻断结账。清理凭证按净值单列，固定资产核销与预算释放按原值。</div>
      </section>
    </template>

    <!-- ============ 平台能力复用 ============ -->
    <template v-else-if="props.section === 'asset-reuse'">
      <section class="ft-scroll ft-bottom">
        <div class="ad-reuse-grid">
          <a-card v-for="r in reuseCards" :key="r.title" class="ad-card" size="small" :title="r.title">
            <div class="ad-reuse-body"><b>{{ r.entry }}</b><span>{{ r.detail }}</span><code>{{ r.api }}</code></div>
          </a-card>
        </div>
        <a-alert class="ad-alert ad-mt" type="info" show-icon message="口径"
                 description="组织/人员复用 EHR（org_code），成本中心复用 EHR 公司主体，附件复用统一文件服务（file_ids）；审批详情复用审批中心同款抽屉（两段式取数），不放宽参与者校验。" />
      </section>
    </template>

    <!-- ============ 卡片详情抽屉 ============ -->
    <a-drawer :width="isMobile ? '100%' : 720" v-model:open="detailOpen" title="资产卡片详情" placement="right" :footer="null" destroy-on-close>
      <template v-if="detailRow">
        <a-descriptions :column="2" size="small" bordered>
          <a-descriptions-item label="卡片号"><span class="ad-mono">{{ detailRow.cardNo }}</span></a-descriptions-item>
          <a-descriptions-item label="状态"><a-tag :color="statusColor[detailRow.status]">{{ detailRow.status }}</a-tag></a-descriptions-item>
          <a-descriptions-item label="资产名称">{{ detailRow.name }}</a-descriptions-item>
          <a-descriptions-item label="分类">{{ detailRow.category }}</a-descriptions-item>
          <a-descriptions-item label="规格型号" :span="2">{{ detailRow.spec }}</a-descriptions-item>
          <a-descriptions-item label="序列号">{{ detailRow.sn }}</a-descriptions-item>
          <a-descriptions-item label="品牌">{{ detailRow.brand }}</a-descriptions-item>
          <a-descriptions-item label="原值">{{ yuan(detailRow.originalValue) }}</a-descriptions-item>
          <a-descriptions-item label="净值">{{ yuan(netValueOf(detailRow)) }}</a-descriptions-item>
          <a-descriptions-item label="归属组织">{{ detailRow.org }}</a-descriptions-item>
          <a-descriptions-item label="成本中心">{{ costCenters.find(c => c.code === detailRow!.costCenter)?.name || detailRow.costCenter }}</a-descriptions-item>
          <a-descriptions-item label="使用部门">{{ detailRow.dept }}</a-descriptions-item>
          <a-descriptions-item label="保管人">{{ detailRow.custodian }}</a-descriptions-item>
          <a-descriptions-item label="存放地点" :span="2">{{ detailRow.location }}</a-descriptions-item>
          <a-descriptions-item label="采购合同">{{ detailRow.contractNo || '历史迁移' }}</a-descriptions-item>
          <a-descriptions-item label="验收单">{{ detailRow.acceptNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="应付单">{{ detailRow.apNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="入账凭证">{{ detailRow.voucherNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="最近折旧凭证">{{ detailRow.depVoucherNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="审批实例">{{ detailRow.approvalInstanceId || '—' }}</a-descriptions-item>
          <a-descriptions-item label="预算占用">{{ detailRow.budgetOccupied ? yuan(detailRow.budgetOccupied) : '—' }}</a-descriptions-item>
          <a-descriptions-item label="已释放预算">{{ detailRow.budgetReleased ? yuan(detailRow.budgetReleased) : '—' }}</a-descriptions-item>
        </a-descriptions>
        <div class="ad-note">折旧：{{ detailRow.depMethod }} · 残值率 {{ detailRow.residualRate }}% · 折旧 {{ detailRow.depMonths }} 月 · 已计提 {{ detailRow.depTaken }} 月。折旧明细由资产中心计算，财务生成凭证。</div>
      </template>
    </a-drawer>

    <!-- 新建入库单：验收单从合同域选择，合同号/供应商/物料规格自动带出 -->
    <a-drawer v-model:open="inboundFormOpen" title="新建入库单" :width="560" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form layout="vertical">
        <a-form-item label="验收单号" required>
          <a-input v-model:value="inboundForm.acceptNo" readonly class="pick-input"
                   placeholder="点击选择采购合同资产类验收单" @click="inboundPickerOpen = true" />
        </a-form-item>
        <a-form-item label="合同号" required>
          <a-input v-model:value="inboundForm.contractNo" readonly placeholder="选择验收单后自动带出，不可修改" />
        </a-form-item>
        <a-form-item label="入库物品" required>
          <a-input v-model:value="inboundForm.itemName" placeholder="选择验收单后自动带出，可修改" />
        </a-form-item>
        <a-form-item label="规格型号" required>
          <a-input v-model:value="inboundForm.spec" placeholder="选择验收单后自动带出，可修改" />
        </a-form-item>
        <a-form-item label="单位" required>
          <a-input v-model:value="inboundForm.unit" placeholder="选择验收单后自动带出，可修改" />
        </a-form-item>
        <a-form-item label="数量" required>
          <a-input-number v-model:value="inboundForm.qty" :min="1" class="ad-full" placeholder="选择验收单后自动带出，可修改" />
        </a-form-item>
        <a-form-item label="到货金额" required>
          <a-input-number v-model:value="inboundForm.amount" :min="0" class="ad-full" readonly placeholder="选择验收单后自动带出" />
        </a-form-item>
        <a-form-item label="供应商" required>
          <a-input v-model:value="inboundForm.supplierName" placeholder="选择验收单后自动带出，可修改" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="inboundFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="inboundSaving" @click="submitInbound">确定</a-button>
        </a-space>
      </template>
    </a-drawer>
    <EntityPickerModal v-model:open="inboundPickerOpen" title="选择验收单" :columns="acceptanceColumns"
                       row-key="no" :initial-value="inboundForm.acceptNo" initial-match-key="no"
                       disabled-key="inboundDisabled" placeholder="验收单号 / 合同号 / 供应商 / 物料"
                       :load="loadAcceptancePicker" @confirm="onAcceptancePicked" />

    <!-- 新建领用单：资产编号弹窗选择 + 领用日期选择器 -->
    <a-drawer v-model:open="useFormOpen" title="新建" :width="560" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form layout="vertical">
        <a-form-item label="资产编号" required>
          <a-input v-model:value="useForm.cardNo" readonly class="pick-input"
                   placeholder="点击选择资产编号" @click="useAssetPickerOpen = true" />
        </a-form-item>
        <a-form-item label="领用人" required>
          <a-input v-model:value="useForm.applicantName" readonly class="pick-input"
                   placeholder="点击选择人员" @click="usePersonPickerOpen = true" />
        </a-form-item>
        <a-form-item label="使用部门">
          <a-input v-model:value="useForm.deptName" readonly placeholder="选择领用人后自动带出，不可修改" />
        </a-form-item>
        <a-form-item label="领用日期" required>
          <a-date-picker v-model:value="useForm.useDate" value-format="YYYY-MM-DD" class="ad-full"
                         placeholder="YYYY-MM-DD" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="useFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="useSaving" @click="submitUse">确定</a-button>
        </a-space>
      </template>
    </a-drawer>
    <EntityPickerModal v-model:open="useAssetPickerOpen" title="选择资产编号" :columns="useAssetColumns"
                       row-key="cardNo" :initial-value="useForm.cardNo" initial-match-key="cardNo"
                       placeholder="资产编号 / 资产名称 / 规格型号" :load="loadUseAssetPicker"
                       @confirm="onUseAssetPicked" />
    <EntityPickerModal v-model:open="usePersonPickerOpen" title="选择人员" :columns="usePersonColumns"
                       row-key="empNo" :initial-value="useForm.applicantName" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadUsePersonPicker"
                       @confirm="onUsePersonPicked" />

    <!-- 新建低值易耗品：规格必填 -->
    <a-drawer v-model:open="consumableFormOpen" title="新建" :width="560" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form layout="vertical">
        <a-form-item label="物品名称" required>
          <a-input v-model:value="consumableForm.name" placeholder="请输入物品名称" />
        </a-form-item>
        <a-form-item label="分类" required>
          <a-select v-model:value="consumableForm.category" :options="consumableCategories" placeholder="请选择分类" />
        </a-form-item>
        <a-form-item label="规格" required>
          <a-input v-model:value="consumableForm.spec" placeholder="请输入规格型号" />
        </a-form-item>
        <a-form-item label="单位" required>
          <a-input v-model:value="consumableForm.unit" placeholder="请输入单位" />
        </a-form-item>
        <a-form-item label="库存" required>
          <a-input-number v-model:value="consumableForm.stock" :min="0" class="ad-full" />
        </a-form-item>
        <a-form-item label="预警阈值">
          <a-input-number v-model:value="consumableForm.threshold" :min="0" class="ad-full" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="consumableFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="consumableSaving" @click="submitConsumable">确定</a-button>
        </a-space>
      </template>
    </a-drawer>

    <!-- 低值易耗品领用出库：物品名称弹窗选择，领用人弹窗带出部门 -->
    <a-drawer v-model:open="consumableOutFormOpen" title="领用出库" :width="560" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form layout="vertical">
        <a-form-item label="物品名称" required>
          <a-input v-model:value="consumableOutForm.itemName" readonly class="pick-input"
                   placeholder="点击选择物品" @click="consumableOutItemPickerOpen = true" />
        </a-form-item>
        <a-form-item label="数量" required>
          <a-input-number v-model:value="consumableOutForm.qty" :min="1" class="ad-full" />
        </a-form-item>
        <a-form-item label="领用人" required>
          <a-input v-model:value="consumableOutForm.applicantName" readonly class="pick-input"
                   placeholder="点击选择人员" @click="consumableOutPersonPickerOpen = true" />
        </a-form-item>
        <a-form-item label="使用部门">
          <a-input v-model:value="consumableOutForm.deptName" readonly placeholder="选择领用人后自动带出，不可修改" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="consumableOutFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="consumableOutSaving" @click="submitConsumableOut">确定</a-button>
        </a-space>
      </template>
    </a-drawer>
    <EntityPickerModal v-model:open="consumableOutItemPickerOpen" title="选择物品" :columns="consumableOutPickerColumns"
                       row-key="id" :initial-value="consumableOutForm.itemId" initial-match-key="id"
                       placeholder="物品名称 / 规格" :load="loadConsumableOutItemPicker"
                       @confirm="onConsumableOutItemPicked" />
    <EntityPickerModal v-model:open="consumableOutPersonPickerOpen" title="选择人员" :columns="usePersonColumns"
                       row-key="empNo" :initial-value="consumableOutForm.applicantName" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadUsePersonPicker"
                       @confirm="onConsumableOutPersonPicked" />

    <!-- 新建调拨：资产编号弹窗选择（仅「在用」资产） -->
    <a-drawer v-model:open="transferFormOpen" title="新建" :width="560" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form layout="vertical">
        <a-form-item label="资产编号" required>
          <a-input v-model:value="transferForm.cardNo" readonly class="pick-input"
                   placeholder="点击选择资产编号" @click="transferAssetPickerOpen = true" />
        </a-form-item>
        <a-form-item label="接收保管人" required>
          <a-input v-model:value="transferForm.custodian" readonly class="pick-input"
                   placeholder="点击选择人员" @click="transferPersonPickerOpen = true" />
        </a-form-item>
        <a-form-item label="新部门">
          <a-input v-model:value="transferForm.toDept" readonly placeholder="选择接收保管人后自动带出，不可修改" />
        </a-form-item>
        <a-form-item label="原部门" required>
          <a-input v-model:value="transferForm.fromDept" readonly class="pick-input"
                   placeholder="点击选择组织" @click="transferOrgPickerOpen = true" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="transferFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="transferSaving" @click="submitTransfer">确定</a-button>
        </a-space>
      </template>
    </a-drawer>
    <EntityPickerModal v-model:open="transferAssetPickerOpen" title="选择资产编号" :columns="transferAssetColumns"
                       row-key="cardNo" :initial-value="transferForm.cardNo" initial-match-key="cardNo"
                       placeholder="资产编号 / 资产名称 / 规格型号" :load="loadTransferAssetPicker"
                       @confirm="onTransferAssetPicked" />
    <EntityPickerModal v-model:open="transferPersonPickerOpen" title="选择人员" :columns="usePersonColumns"
                       row-key="empNo" :initial-value="transferForm.custodian" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadUsePersonPicker"
                       @confirm="onTransferPersonPicked" />
    <EntityPickerModal v-model:open="transferOrgPickerOpen" title="选择组织" :columns="transferOrgColumns"
                       row-key="id" :initial-value="transferForm.fromDept" initial-match-key="name"
                       placeholder="组织名称" :load="loadTransferOrgPicker"
                       @confirm="onTransferOrgPicked" />

    <!-- 新建折旧：资产编号弹窗选择 + 会计期间月份选择器 -->
    <a-drawer v-model:open="depFormOpen" title="新建" :width="560" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form layout="vertical">
        <a-form-item label="资产编号" required>
          <a-input v-model:value="depForm.cardNo" readonly class="pick-input"
                   placeholder="点击选择资产编号" @click="depAssetPickerOpen = true" />
        </a-form-item>
        <a-form-item label="会计期间" required>
          <a-date-picker v-model:value="depForm.period" picker="month" value-format="YYYY-MM" class="ad-full"
                         placeholder="YYYY-MM" />
        </a-form-item>
        <a-form-item label="折旧额" required>
          <a-input-number v-model:value="depForm.amount" :min="0" class="ad-full" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="depFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="depSaving" @click="submitDep">确定</a-button>
        </a-space>
      </template>
    </a-drawer>
    <EntityPickerModal v-model:open="depAssetPickerOpen" title="选择资产编号" :columns="depAssetColumns"
                       row-key="cardNo" :initial-value="depForm.cardNo" initial-match-key="cardNo"
                       placeholder="资产编号 / 资产名称 / 规格型号" :load="loadDepAssetPicker"
                       @confirm="onDepAssetPicked" />
    <a-modal centered v-model:open="docFormOpen" :title="docForm.kind === 'repair' ? '新建维修单' : docForm.kind === 'check' ? '新建盘点单' : '报废申请'"
             ok-text="保存" @ok="submitDoc">
      <a-form layout="vertical">
        <template v-if="docForm.kind === 'check'">
          <a-form-item label="盘点名称" required><a-input v-model:value="docForm.checkName" /></a-form-item>
          <a-form-item label="盘点日期" required><a-date-picker v-model:value="docForm.checkDate" value-format="YYYY-MM-DD" style="width:100%" /></a-form-item>
        </template>
        <template v-else>
          <a-form-item label="资产编号" required>
            <a-input v-model:value="docForm.cardNo" readonly class="pick-input" placeholder="点击选择资产编号" @click="docAssetPickerOpen = true" />
          </a-form-item>
          <template v-if="docForm.kind === 'repair'">
            <a-form-item label="审批实例号"><a-input v-model:value="docForm.approvalInstanceId" /></a-form-item>
            <a-form-item label="故障描述" required><a-textarea v-model:value="docForm.fault" :rows="3" /></a-form-item>
            <a-form-item label="维修供应商"><a-input v-model:value="docForm.vendor" /></a-form-item>
          </template>
          <template v-else>
            <a-form-item label="处置方式" required><a-input v-model:value="docForm.method" placeholder="报废 / 变卖 / 调拨" /></a-form-item>
          </template>
          <a-form-item label="金额"><a-input-number v-model:value="docForm.amount" :min="0" style="width:100%" /></a-form-item>
        </template>
      </a-form>
    </a-modal>
    <EntityPickerModal v-model:open="docAssetPickerOpen" title="选择资产编号" :columns="useAssetColumns"
                       row-key="cardNo" :initial-value="docForm.cardNo" initial-match-key="cardNo"
                       placeholder="资产编号 / 资产名称 / 规格型号" :load="loadUseAssetPicker"
                       @confirm="onDocAssetPicked" />
  </div>
</template>

<style scoped>
.asset-design { padding-bottom: 12px; }
/* 标题/工具栏行与下方卡片、表格之间留白，避免按钮贴住内容 */
.asset-design > .ft-head { margin-bottom: 12px; }
.toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.ad-mt { margin-top: 12px; }
.grow { flex: 1 1 auto; }
.ad-muted { color: var(--muted); }
.ad-mono { font-family: 'JetBrains Mono', monospace; font-size: .92em; }
.ad-full { width: 100%; }
.pick-input { cursor: pointer; }
.pick-input :deep(input) { cursor: pointer; }
.ad-up { color: #f5222d; }
.ad-alert { margin-bottom: 12px; }
.ad-alert-wrap { padding-top: 0; padding-bottom: 0; }
.ad-range { margin: 0; }
.ad-stats { display: grid; grid-template-columns: repeat(4, minmax(0,1fr)); gap: 12px; margin-bottom: 12px; }
.ad-stat { display: flex; flex-direction: column; gap: 5px; padding: 14px 16px; border: 1px solid var(--border-subtle); border-radius: 10px; background: var(--panel-bg); }
.ad-stat.clickable { cursor: pointer; }
.ad-stat.clickable:hover { border-color: var(--brand); }
.ad-stat-label { font-size: 12px; color: var(--muted); }
.ad-stat-value { font-size: 24px; line-height: 30px; color: var(--text-base); }
.ad-stat-value span { font-size: 12px; font-weight: 400; color: var(--muted); margin-left: 4px; }
.ad-stat-foot { font-size: 11px; color: var(--muted); }
.ad-grid-2 { display: grid; grid-template-columns: 1.3fr 1fr; gap: 12px; margin-bottom: 12px; }
.ad-card :deep(.ant-card-body) { padding: 12px 16px; }
.ad-bar-list { display: flex; flex-direction: column; gap: 8px; }
.ad-bar-row { display: flex; align-items: center; gap: 10px; }
.ad-bar-name { flex: 0 0 76px; font-size: 12px; }
.ad-bar-track { flex: 1 1 auto; height: 8px; background: var(--code-bg); border-radius: 4px; overflow: hidden; }
.ad-bar-track i { display: block; height: 100%; border-radius: 4px; }
.ad-bar-val { flex: 0 0 60px; text-align: right; font-size: 12px; color: var(--muted); }
.ad-quick { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
.ad-cell-main { font-size: 12px; font-weight: 500; color: var(--text-base); }
.ad-cell-sub { font-size: 11px; color: var(--muted); margin-top: 2px; }
.action-links { flex-wrap: nowrap; white-space: nowrap; }
.ad-loop-strip { display: flex; align-items: stretch; gap: 6px; flex-wrap: wrap; }
.ad-loop-node { display: flex; align-items: flex-start; gap: 8px; flex: 1 1 160px; padding: 10px; border: 1px solid var(--border-subtle); border-radius: 8px; cursor: pointer; }
.ad-loop-node:hover { border-color: var(--brand); }
.ad-loop-idx { flex: 0 0 22px; height: 22px; line-height: 22px; text-align: center; border-radius: 50%; background: var(--brand); color: #fff; font-size: 11px; }
.ad-loop-body { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.ad-loop-body b { font-size: 13px; }
.ad-loop-body small { font-size: 11px; color: var(--brand); }
.ad-loop-body em { font-size: 11px; color: var(--muted); font-style: normal; }
.ad-loop-arrow { align-self: center; color: var(--muted); }
/* 资产概览铺满剩余高度：统计卡自然高度，分类/快捷入口区拉伸，闭环卡片收尾 */
.ad-fill.ft-scroll { display: flex; flex-direction: column; }
.ad-fill > .ad-stats { flex: 0 0 auto; }
.ad-fill > .ad-grid-2 { flex: 1 1 0; min-height: 220px; }
.ad-fill > .ad-grid-2 > :deep(.ant-card) { height: 100%; }
.ad-fill > .ad-grid-2 :deep(.ant-card-body) { display: flex; flex-direction: column; height: calc(100% - 38px); min-height: 0; overflow: auto; }
.ad-fill .ad-bar-list { flex: 1 1 auto; justify-content: space-evenly; }
.ad-fill .ad-quick { flex: 1 1 auto; align-content: stretch; grid-auto-rows: 1fr; }
.ad-fill .ad-quick :deep(.ant-btn) { min-height: 44px; height: 100%; }
.ad-fill > :deep(.ant-card:last-child) { flex: 0 0 auto; }
.ad-loop-vertical { display: flex; flex-direction: column; gap: 8px; }
.ad-loop-step { display: flex; align-items: flex-start; gap: 12px; padding: 12px; border: 1px solid var(--border-subtle); border-radius: 8px; cursor: pointer; }
.ad-loop-step:hover, .ad-loop-step.active { border-color: var(--brand); background: rgba(47,84,235,.04); }
.ad-loop-num { flex: 0 0 26px; height: 26px; line-height: 26px; text-align: center; border-radius: 50%; background: rgba(47,84,235,.12); color: var(--brand); font-weight: 600; }
.ad-loop-info { display: flex; flex-direction: column; gap: 3px; }
.ad-loop-info b { font-size: 14px; }
.ad-loop-owner { font-size: 11px; color: var(--brand); }
.ad-loop-detail { font-size: 12px; color: var(--muted); }
.ad-note { margin-top: 12px; padding: 10px 12px; background: var(--code-bg); border-radius: 6px; font-size: 12px; color: var(--muted); line-height: 1.6; }
.ad-reuse-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; }
.ad-reuse-body { display: flex; flex-direction: column; gap: 6px; }
.ad-reuse-body b { font-size: 13px; color: var(--brand); }
.ad-reuse-body span { font-size: 12px; color: var(--text-base); line-height: 1.6; }
.ad-reuse-body code { font-size: 11px; color: var(--muted); background: var(--code-bg); padding: 3px 6px; border-radius: 4px; }
/* 空态铺满内容区 + 分页固定右下角（设计视图所有列表统一口径）。
   列表 section 走 .ft-bottom 弹性铺满；空态用 height:100% 填满表格容器，不再用固定
   calc(100vh - 250px)——后者叠加 tabs/toolbar 后会超出 .ft-page 可用高度产生整页滚动条。 */
.asset-design .ft-scroll.ft-bottom :deep(.ant-table-placeholder) { min-height: 0; }
.asset-design .ft-scroll.ft-bottom :deep(.ant-table-placeholder > td) { height: 100%; min-height: 200px; padding: 0; vertical-align: middle; }
.asset-design :deep(.ant-table-placeholder .ant-empty) { margin: 0; }
.asset-design :deep(.ant-table-pagination.ant-pagination) { position: sticky; bottom: 0; z-index: 5; margin: 8px 0 0; padding: 10px 0 0; background: var(--panel-bg); }

@media (max-width: 1200px) { .ad-stats { grid-template-columns: repeat(2, 1fr); } .ad-grid-2, .ad-reuse-grid { grid-template-columns: 1fr; } }
</style>
