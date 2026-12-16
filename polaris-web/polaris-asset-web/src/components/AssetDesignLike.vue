<script setup lang="ts">
import { computed, defineComponent, h, reactive, ref, onMounted, onBeforeUnmount, watch } from 'vue'
import { message, Modal, Tooltip } from 'ant-design-vue'
import { useRoute } from 'vue-router'
import { fetchPublicDict, get, post, del, type DictOption, type PageShell } from '@/api/app'
import { withdrawApproval } from '@/api/approvals'
import EntityPickerModal, { type PickerColumn, type PickerLoadParams, type PickerResult, type PickerRow } from '@shared/components/EntityPickerModal.vue'
import ApprovalDetailDrawer from './ApprovalDetailDrawer.vue'
import { bootstrapAssetData } from '@/data/assetRuntime'
import {
  assetCards, acceptanceRows, inboundRows, depRows, disposeRows,
  assetCategories, categoryStats, costCenterRows, statusColor, categoryColor, costCenters,
  closedLoopSteps, assetStats, reconcileStats, DESIGN_DEMO,
  mapCard, mapInbound, mapUse, mapTransfer, mapCheck, mapDepreciation, mapDispose, mapConsumable,
  costCenterOf, type AssetCard, type AssetStatus, type AssetCategory
} from '@/data/assetRuntime'
import { scrollXOf, serverList } from '@/utils/table'
import { useUserStore } from '@/stores/user'

/** 列表长文本单元格：列宽内省略，鼠标悬浮用 a-tooltip 展示完整值，避免文字溢出压到相邻列。 */
const EllipsisText = defineComponent({
  name: 'EllipsisText',
  props: { value: { type: [String, Number], default: '' } },
  setup(props) {
    return () => {
      const text = props.value === undefined || props.value === null || props.value === '' ? '—' : String(props.value)
      return h(Tooltip, { title: text }, { default: () => h('span', { class: 'cell-ellipsis' }, text) })
    }
  }
})

const userStore = useUserStore()
const props = defineProps<{ section: string }>()
const emit = defineEmits<{ (e: 'navigate', section: string): void }>()
const go = (s: string) => emit('navigate', s)

/** 各台账的「刷新」按钮权限码：名称取 sso_permission.name，码不存在时保留内置文案。 */
const SECTION_REFRESH_PERMS: Record<string, string> = {
  'asset-cards': 'asset:card:list:refresh',
  'asset-inbound': 'asset:inbound:list:refresh',
  'asset-use': 'asset:use:list:refresh',
  'asset-transfer': 'asset:transfer:list:refresh',
  'asset-check': 'asset:check:list:refresh',
  'asset-depreciation': 'asset:depreciation:list:refresh',
  'asset-dispose': 'asset:dispose:list:refresh',
  'asset-consumable': 'asset:consumable:list:refresh'
}
function sectionRefreshPerm(): string | undefined {
  return SECTION_REFRESH_PERMS[props.section]
}
function canRefreshSection(): boolean {
  const code = sectionRefreshPerm()
  return !code || userStore.can(code)
}
function sectionRefreshLabel(): string {
  const code = sectionRefreshPerm()
  return code ? userStore.permName(code, '刷新') : '刷新'
}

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
    // 后端已分页并keyword搜索，且只返回可转固入库的资产类验收单（耗材/服务不建卡片）；
    // 前端不再 filter + slice，inboundEligible 的兜底校验保留在 onAcceptancePicked。
    const res = await get<PageShell<any>>('/api/asset/inbound-acceptances', {
      page: params.page,
      size: params.size,
      keyword: params.keyword
    })
    return { records: res?.records || [], total: res?.total || 0 }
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
    await refreshCurrentSection()
  } catch (e: any) {
    message.error(e?.message || '入库单创建失败')
  } finally {
    inboundSaving.value = false
  }
}

/** 后端卡片状态编码 → 中文，与 assetRuntime.STATUS 口径一致（IDLE 在库 / IN_USE 在用 / REPAIR 维修中 / DISPOSED 已报废） */
const CARD_STATUS_TEXT: Record<string, string> = {
  IDLE: '在库', IN_USE: '在用', REPAIR: '维修中', DISPOSED: '已报废'
}
/** 成本中心对外一律显示 EHR 公司主体名称，内部仍保存编码。
 *  兼容业务表里的 `CC-XC...` 前缀与组织叶子编码：先去前缀，再向上归到最近公司主体。 */
function costCenterName(code?: string): string {
  const raw = String(code || '').trim()
  if (!raw) return '—'
  const normalized = raw.replace(/^CC-/i, '')
  const center = costCenters.find(c => c.code === normalized)
    || costCenters.find(c => c.code === costCenterOf(normalized))
  return center ? center.name : normalized
}

/** /api/asset/cards 返回 assetNo/deptName/status，统一映射成弹窗列字段，避免取 cardNo/dept 得到空值 */
function toCardPickerRow(r: any) {
  const runtime = assetCards.find((c) => c.cardNo === r.assetNo)
  return {
    assetNo: r.assetNo, name: r.name, spec: r.spec, deptName: r.deptName,
    custodian: r.custodian || runtime?.custodian || '',
    status: r.status, statusText: CARD_STATUS_TEXT[String(r.status || '')] || '在库',
    originalValue: Number(r.originalValue ?? runtime?.originalValue ?? 0),
    originalValueText: `¥ ${Number(r.originalValue ?? runtime?.originalValue ?? 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`,
    residualRate: Number(r.residualRate ?? runtime?.residualRate ?? 5),
    depMonths: Number(r.depMonths ?? runtime?.depMonths ?? 60),
    costCenter: r.costCenter || runtime?.costCenter || '',
    costCenterText: costCenterName(r.costCenter || runtime?.costCenter || ''),
    orgCode: r.orgCode || ''
  }
}

// ---------- 领用归还：资产编号弹窗选择 + 领用日期选择器 ----------
const useFormOpen = ref(false)
const useAssetPickerOpen = ref(false)
const usePersonPickerOpen = ref(false)
const useSaving = ref(false)
const useForm = reactive({ cardNo: '', applicantName: '', deptName: '', useDate: '', kind: '领用', expectReturnDate: '', purpose: '', purposeOther: '', remark: '' })
const useKindOptions = [{ label: '领用', value: '领用' }, { label: '借用', value: '借用' }]
// 用途走 settings 字典 asset.use.purpose；「其他」时展开补充说明，提交时拼成「其他：说明」
const usePurposeOptions = ref<DictOption[]>([])
async function loadUsePurposeOptions() {
  try { usePurposeOptions.value = await fetchPublicDict('asset.use.purpose') } catch { usePurposeOptions.value = [] }
}
const useAssetColumns: PickerColumn[] = [
  { title: '资产编号', dataIndex: 'assetNo', width: 165 },
  { title: '资产名称', dataIndex: 'name', ellipsis: true },
  { title: '规格型号', dataIndex: 'spec', ellipsis: true },
  { title: '使用部门', dataIndex: 'deptName', width: 140 },
  { title: '状态', dataIndex: 'statusText', width: 80 }
]
const usePersonColumns: PickerColumn[] = [
  { title: '姓名', dataIndex: 'name', width: 110 },
  { title: '工号', dataIndex: 'empNo', width: 130 },
  { title: '所属组织', dataIndex: 'orgName', ellipsis: true }
]
const useOrgNodes = ref<Array<{ id: string; name: string; code?: string; typeName?: string }>>([])
async function loadUseAssetPicker(params: PickerLoadParams): Promise<PickerResult> {
  // 后端 /api/asset/cards 支持 current/size/keyword/status 真分页；不能再对本地快照 slice。
  const res = await get<PageShell<any>>('/api/asset/cards', {
    current: params.page, size: params.size, keyword: params.keyword, status: 'IDLE'
  })
  return { records: (res?.records || []).map(toCardPickerRow), total: res?.total || 0 }
}
/** 报废候选：后端按 DISPOSED 单值过滤只能查已报废，这里排除报废卡片，仅对单页做展示兜底。 */
async function loadDisposeAssetPicker(params: PickerLoadParams): Promise<PickerResult> {
  const res = await get<PageShell<any>>('/api/asset/cards', {
    current: params.page, size: params.size, keyword: params.keyword
  })
  return {
    records: (res?.records || []).filter((r) => r.status !== 'DISPOSED').map(toCardPickerRow),
    total: res?.total || 0
  }
}
async function loadUsePersonPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    if (!useOrgNodes.value.length) {
      useOrgNodes.value = await get<Array<{ id: string; name: string }>>('/api/contract/orgs/tree') || []
    }
    const res = await get<PageShell<{ id: string; name: string; empNo: string; orgId: string }>>(
      '/api/contract/orgs/employees/active/page',
      { keyword: params.keyword, page: params.page, size: params.size })
    const orgNameOf = (orgId?: string) => orgId ? (useOrgNodes.value.find((n) => n.id === orgId)?.name || '') : ''
    return {
      records: (res?.records || []).map((e) => ({
        name: e.name, empNo: e.empNo, orgName: orgNameOf(e.orgId)
      })),
      total: res?.total || 0
    }
  } catch { return { records: [], total: 0 } }
}
function openUseCreate() {
  Object.assign(useForm, { cardNo: '', applicantName: '', deptName: '', useDate: '', kind: '领用', expectReturnDate: '', purpose: '', purposeOther: '', remark: '' })
  useFormOpen.value = true
}
function onUseAssetPicked(row: PickerRow) {
  useForm.cardNo = String(row.assetNo || '')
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
  if (!useForm.purpose) missing.push('用途')
  if (useForm.kind === '借用' && !useForm.expectReturnDate) missing.push('预计归还日期')
  if (missing.length) { message.warning(`请填写：${missing.join('、')}`); return }
  const purpose = useForm.purpose === '其他' && useForm.purposeOther.trim()
    ? `其他：${useForm.purposeOther.trim()}` : useForm.purpose
  useSaving.value = true
  try {
    await post('/api/asset/uses', {
      cardNo: useForm.cardNo, applicantName: useForm.applicantName,
      deptName: useForm.deptName, useDate: useForm.useDate,
      kind: useForm.kind, expectReturnDate: useForm.expectReturnDate,
      purpose, remark: useForm.remark
    })
    message.success('领用单创建成功')
    useFormOpen.value = false
    await refreshCurrentSection()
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
    await refreshCurrentSection()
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
    const res = await get<PageShell<Record<string, any>>>('/api/asset/consumables', {
      current: params.page, size: params.size, keyword: params.keyword
    })
    return { records: res?.records || [], total: res?.total || 0 }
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
    await refreshCurrentSection()
  } catch (e: any) {
    message.error(e?.message || '领用出库失败')
  } finally {
    consumableOutSaving.value = false
  }
}

// ---------- 低值易耗品：按物品查看真实领用出库记录（后端真分页） ----------
const consumableOutHistoryOpen = ref(false)
const consumableOutHistoryItem = ref<Record<string, any> | null>(null)
const consumableOutList = serverList({
  path: '/api/asset/consumable-outs', unit: '条',
  map: (r: any) => r,
  extra: () => ({ itemId: consumableOutHistoryItem.value?.id })
})
const consumableOutHistoryColumns = [
  { title: '出库单号', dataIndex: 'no', width: 170 },
  { title: '领用时间', key: 'createdAt', width: 165 },
  { title: '数量', dataIndex: 'qty', width: 80, align: 'right' as const },
  { title: '领用人', dataIndex: 'applicantName', width: 110 },
  { title: '领用部门', dataIndex: 'deptName', ellipsis: true },
  { title: '费用单号', dataIndex: 'expenseNo', width: 170 }
]
const fmtTime = (v?: string) => v ? String(v).replace('T', ' ').slice(0, 19) : '—'
function openConsumableOutHistory(row: Record<string, any>) {
  consumableOutHistoryItem.value = row
  consumableOutHistoryOpen.value = true
  void consumableOutList.reload()
}

// ---------- 低值易耗品：补充库存（不新建物品）+ 补充记录（后端真分页） ----------
const consumableRestockFormOpen = ref(false)
const consumableRestockItem = ref<Record<string, any> | null>(null)
const consumableRestockSaving = ref(false)
const consumableRestockForm = reactive({
  qty: undefined as number | undefined, supplier: '', remark: ''
})
const consumableRestockHistoryOpen = ref(false)
const consumableRestockList = serverList({
  path: '/api/asset/consumable-restock', unit: '条',
  map: (r: any) => r,
  extra: () => ({ itemId: consumableRestockItem.value?.id })
})
const consumableRestockColumns = [
  { title: '补充单号', dataIndex: 'no', width: 170 },
  { title: '补充时间', key: 'createdAt', width: 165 },
  { title: '数量', dataIndex: 'qty', width: 80, align: 'right' as const },
  { title: '供应商', dataIndex: 'supplier', ellipsis: true },
  { title: '操作人', dataIndex: 'operatorName', width: 110 },
  { title: '备注', dataIndex: 'remark', ellipsis: true }
]
function openConsumableRestock(row: Record<string, any>) {
  consumableRestockItem.value = row
  Object.assign(consumableRestockForm, { qty: undefined, supplier: '', remark: '' })
  consumableRestockFormOpen.value = true
}
async function submitConsumableRestock() {
  if (!consumableRestockForm.qty || consumableRestockForm.qty <= 0) {
    message.warning('请填写正确的补充数量'); return
  }
  consumableRestockSaving.value = true
  try {
    await post('/api/asset/consumable-restock', {
      itemId: Number(consumableRestockItem.value?.id), qty: consumableRestockForm.qty,
      supplier: consumableRestockForm.supplier, remark: consumableRestockForm.remark
    })
    message.success('库存补充成功')
    consumableRestockFormOpen.value = false
    await refreshCurrentSection()
  } catch (e: any) {
    message.error(e?.message || '库存补充失败')
  } finally {
    consumableRestockSaving.value = false
  }
}
function openConsumableRestockHistory(row: Record<string, any>) {
  consumableRestockItem.value = row
  consumableRestockHistoryOpen.value = true
  void consumableRestockList.reload()
}

// ---------- 调拨管理：选原保管人 → 勾选其名下在用资产（多选）→ 选接收人 → 批量建单 ----------
const transferFormOpen = ref(false)
const transferAssetPickerOpen = ref(false)
const transferFromPersonPickerOpen = ref(false)
const transferPersonPickerOpen = ref(false)
const transferOrgPickerOpen = ref(false)
const transferSaving = ref(false)
const transferConfirming = ref<string | null>(null)
const transferForm = reactive({
  fromCustodian: '', transferDate: '',
  toDept: '', toCostCenter: '', custodian: '', orgName: ''
})
/** 勾选待调拨资产（多选），每张保存单张详情所需快照 */
const transferPickedAssets = ref<Array<PickerRow & { assetNo: string; name?: string; spec?: string; deptName?: string; custodian?: string; costCenter?: string }>>([])
const transferAssetColumns: PickerColumn[] = [
  { title: '资产编号', dataIndex: 'assetNo', width: 165 },
  { title: '资产名称', dataIndex: 'name', ellipsis: true },
  { title: '规格型号', dataIndex: 'spec', ellipsis: true },
  { title: '当前保管人', dataIndex: 'custodian', width: 110 },
  { title: '使用部门', dataIndex: 'deptName', width: 140 }
]
/** 表单内已勾选资产列表：在资产列基础上追加移除操作列 */
const transferPickedColumns = [
  ...transferAssetColumns,
  { title: '操作', key: 'action', width: 70 }
]
const transferOrgColumns: PickerColumn[] = [
  { title: '组织名称', dataIndex: 'name', ellipsis: true },
  { title: '组织ID', dataIndex: 'id', width: 180 }
]
async function loadTransferAssetPicker(params: PickerLoadParams): Promise<PickerResult> {
  // 必须先选原保管人，按 custodian 精确下推后端真分页，避免前端过滤/假分页漏单。
  if (!transferForm.fromCustodian) return { records: [], total: 0 }
  const res = await get<PageShell<any>>('/api/asset/cards', {
    current: params.page, size: params.size, keyword: params.keyword,
    status: 'IN_USE', custodian: transferForm.fromCustodian
  })
  return { records: (res?.records || []).map(toCardPickerRow), total: res?.total || 0 }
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
/** 组织名称 → 成本中心编码（与 assetRuntime.costCenterOf 同口径：归到最近公司主体） */
function costCenterCodeOf(orgName: string): string {
  if (!orgName) return ''
  const hit = costCenters.find(c => c.name === orgName || orgName.includes(c.name))
  if (hit && hit.code !== 'XC0001') return hit.code
  return orgName.includes('集团') ? 'XC0001' : ''
}
function openTransferCreate() {
  Object.assign(transferForm, {
    fromCustodian: '', transferDate: new Date().toISOString().slice(0, 10),
    toDept: '', toCostCenter: '', custodian: '', orgName: ''
  })
  transferPickedAssets.value = []
  transferFormOpen.value = true
}
/** 选原保管人：切换人时清空已勾资产，避免把 A 的资产划到 B 名下 */
function onTransferFromPersonPicked(row: PickerRow) {
  const name = String(row.name || '')
  if (name !== transferForm.fromCustodian) transferPickedAssets.value = []
  transferForm.fromCustodian = name
}
function onTransferAssetsPicked(rows: PickerRow[]) {
  // 弹窗重开只回填首页勾选项，按资产编号合并去重，避免丢失上一页已勾的资产。
  const merged = new Map(transferPickedAssets.value.map(a => [a.assetNo, a]))
  rows.forEach((r) => {
    const no = String(r.assetNo || '')
    if (no) merged.set(no, { ...r, assetNo: no })
  })
  transferPickedAssets.value = [...merged.values()]
}
function onTransferPersonPicked(row: PickerRow) {
  transferForm.custodian = String(row.name || '')
  transferForm.toDept = String((row as any).orgName || '')
  transferForm.toCostCenter = costCenterCodeOf(transferForm.toDept)
}
function onTransferOrgPicked(row: PickerRow) {
  transferForm.orgName = String(row.name || '')
}
/** 接收人本人在列表确认调拨：确认后服务端才变更卡片归属。 */
async function confirmTransfer(row: any) {
  transferConfirming.value = String(row.id)
  try {
    await post(`/api/asset/transfers/${row.id}/confirm`)
    message.success('已确认接收，资产归属已更新')
    await refreshCurrentSection()
  } catch (e: any) {
    message.error(e?.message || '确认接收失败')
  } finally {
    transferConfirming.value = null
  }
}
/** 调拨人本人撤回待接收调拨单：撤回后单据 CANCELLED，资产恢复原保管人。 */
async function withdrawTransfer(row: any) {
  transferWithdrawing.value = String(row.id)
  try {
    await post(`/api/asset/transfers/${row.id}/withdraw`)
    message.success('已撤回，资产已恢复原状')
    await afterTransferDone()
  } catch (e: any) {
    message.error(e?.message || '撤回失败')
  } finally {
    transferWithdrawing.value = null
  }
}
const transferWithdrawing = ref<string | null>(null)
/** 撤回/确认后刷新列表，并同步刷新已打开的详情抽屉，避免停留在过期状态。 */
async function afterTransferDone() {
  await refreshCurrentSection()
  if (transferDetailOpen.value && transferDetailRow.value) {
    const fresh = transferList.rows.find((r: any) => String(r.id) === String(transferDetailRow.value?.id))
    if (fresh) transferDetailRow.value = fresh
    else transferDetailOpen.value = false
  }
}
/** 调拨单详情：列表行已带全量字段，抽屉直接展示，不额外请求避免翻页后丢失上下文。 */
const transferDetailOpen = ref(false)
const transferDetailRow = ref<any>(null)
function openTransferDetail(row: any) {
  transferDetailRow.value = row
  transferDetailOpen.value = true
}
/** 只有接收保管人本人、且单据处于待接收状态，才显示「确认接收」入口。 */
function canConfirmTransfer(row: any): boolean {
  if (row.status !== '待接收') return false
  const receiver = String(row.toCustodian || '')
  const me = [userStore.displayName, userStore.username].filter(Boolean).map(String)
  return !!receiver && me.includes(receiver)
}
/** 只有调拨人（原保管人）本人、且单据处于待接收状态，才显示「撤回」入口。 */
function canWithdrawTransfer(row: any): boolean {
  if (row.status !== '待接收') return false
  const from = String(row.fromCustodian || '')
  const me = [userStore.displayName, userStore.username, userStore.me?.name].filter(Boolean).map(String)
  return !!from && me.includes(from)
}
async function submitTransfer() {
  const missing: string[] = []
  if (!transferForm.fromCustodian) missing.push('原保管人')
  if (!transferPickedAssets.value.length) missing.push('待调拨资产')
  if (!transferForm.custodian) missing.push('接收保管人')
  if (transferForm.fromCustodian && transferForm.custodian && transferForm.fromCustodian === transferForm.custodian) {
    message.warning('原保管人与接收保管人不能是同一人'); return
  }
  if (missing.length) { message.warning(`请选择：${missing.join('、')}`); return }
  transferSaving.value = true
  try {
    const res = await post<unknown[]>('/api/asset/transfers/batch', {
      cardNos: transferPickedAssets.value.map(a => a.assetNo),
      fromCustodian: transferForm.fromCustodian,
      toCustodian: transferForm.custodian,
      toDept: transferForm.toDept, toCostCenter: transferForm.toCostCenter,
      transferDate: transferForm.transferDate, orgName: transferForm.orgName
    })
    message.success(`已生成 ${Array.isArray(res) ? res.length : transferPickedAssets.value.length} 张调拨单，待接收人确认`)
    transferFormOpen.value = false
    await refreshCurrentSection()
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
const depForm = reactive({
  cardNo: '', assetName: '', spec: '', period: '',
  originalValue: undefined as number | undefined,
  residualRate: 5, depMonths: 60,
  amount: undefined as number | undefined,
  costCenter: '', subject: '', subjectLocked: false, voucherNo: ''
})
/**
 * 折旧科目下拉选项：优先取财务中心会计科目主数据（/api/finance/subjects/options），
 * 无权限或接口异常时退回固定资产类常用科目，保证表单始终可用、不阻断折旧录入。
 */
const subjectOptions = ref<Array<{ label: string; value: string }>>([])
const FALLBACK_SUBJECTS = ['固定资产', '累计折旧', '固定资产清理', '固定资产减值准备', '在建工程', '无形资产']
async function loadSubjectOptions() {
  try {
    const rows = await get<Array<{ name: string }>>('/api/finance/subjects/options')
    const names = (rows || []).map(s => String(s.name || '')).filter(Boolean)
    subjectOptions.value = (names.length ? names : FALLBACK_SUBJECTS).map(n => ({ label: n, value: n }))
  } catch {
    subjectOptions.value = FALLBACK_SUBJECTS.map(n => ({ label: n, value: n }))
  }
}
/** 累计折旧/净值为派生预览：已入账的本卡折旧 + 本次录入额，不落库。 */
const depPreview = computed(() => {
  const before = depRows
    .filter((r) => r.cardNo === depForm.cardNo && (r.period || '') < (depForm.period || ''))
    .reduce((sum, r) => sum + Number(r.monthDep || 0), 0)
  const accum = Math.round((before + Number(depForm.amount || 0)) * 100) / 100
  const net = Math.max(0, Math.round((Number(depForm.originalValue || 0) - accum) * 100) / 100)
  return { accum, net }
})
const depAssetColumns: PickerColumn[] = [
  { title: '资产编号', dataIndex: 'assetNo', width: 165 },
  { title: '资产名称', dataIndex: 'name', ellipsis: true },
  { title: '规格型号', dataIndex: 'spec', ellipsis: true },
  { title: '原值', dataIndex: 'originalValueText', width: 120 },
  { title: '成本中心', dataIndex: 'costCenterText', width: 180 },
  { title: '状态', dataIndex: 'statusText', width: 80 }
]
async function loadDepAssetPicker(params: PickerLoadParams): Promise<PickerResult> {
  const res = await get<PageShell<any>>('/api/asset/cards', {
    current: params.page, size: params.size, keyword: params.keyword
  })
  // 折旧候选排除已报废卡片：后端 status 为单值过滤，DISPOSED 无法用「非」表达，
  // 这里仅对单页结果做展示兜底，total 仍以后端为准（报废卡片占比极小时可忽略页内空缺）。
  return { records: (res?.records || []).filter((r) => r.status !== 'DISPOSED').map(toCardPickerRow), total: res?.total || 0 }
}
function resetDepForm() {
  Object.assign(depForm, {
    cardNo: '', assetName: '', spec: '', period: '', originalValue: undefined,
    residualRate: 5, depMonths: 60, amount: undefined, costCenter: '',
    subject: '固定资产', subjectLocked: false, voucherNo: ''
  })
}
function openDepCreate() {
  resetDepForm()
  depFormOpen.value = true
}
/** 按年限平均法自动算本期折旧额，仍允许人工微调。 */
function recalcDepAmount() {
  const original = Number(depForm.originalValue || 0)
  const months = Number(depForm.depMonths || 0)
  const rate = Number(depForm.residualRate || 0)
  depForm.amount = months > 0
    ? Math.round(original * (1 - rate / 100) / months * 100) / 100
    : undefined
}
function onDepAssetPicked(row: PickerRow) {
  depForm.cardNo = String(row.assetNo || '')
  depForm.assetName = String((row as any).name || '')
  depForm.spec = String((row as any).spec || '')
  depForm.originalValue = Number((row as any).originalValue || 0)
  depForm.residualRate = Number((row as any).residualRate || 5)
  depForm.depMonths = Number((row as any).depMonths || 60)
  depForm.costCenter = String((row as any).costCenter || '')
  // 科目仅当资产卡片明确带出时才回填并锁定（不允许修改）；
  // 卡片未带科目时保持下拉可选，由用户从财务科目主数据中选定。
  const carriedSubject = String((row as any).subject || '')
  if (carriedSubject) {
    depForm.subject = carriedSubject
    depForm.subjectLocked = true
  }
  recalcDepAmount()
}
async function submitDep() {
  const missing: string[] = []
  if (!depForm.cardNo) missing.push('资产编号')
  if (!depForm.assetName) missing.push('资产名称')
  if (!depForm.period) missing.push('会计期间')
  if (!depForm.originalValue) missing.push('原值')
  if (!depForm.depMonths || depForm.depMonths <= 0) missing.push('折旧年限')
  if (depForm.amount === undefined || depForm.amount < 0) missing.push('本期折旧额')
  if (missing.length) { message.warning(`请选择或填写：${missing.join('、')}`); return }
  if (depRows.some((r) => r.cardNo === depForm.cardNo && r.period === depForm.period)) {
    message.warning('该资产在所选期间已存在折旧明细'); return
  }
  depSaving.value = true
  try {
    await post('/api/asset/depreciations', {
      cardNo: depForm.cardNo, assetName: depForm.assetName, spec: depForm.spec,
      period: depForm.period, originalValue: depForm.originalValue,
      residualRate: depForm.residualRate, depMonths: depForm.depMonths,
      amount: depForm.amount, costCenter: depForm.costCenter,
      subject: depForm.subject, voucherNo: depForm.voucherNo
    })
    message.success('折旧明细创建成功')
    depFormOpen.value = false
    await refreshCurrentSection()
  } catch (e: any) {
    message.error(e?.message || '折旧明细创建失败')
  } finally {
    depSaving.value = false
  }
}

// ---------- 资产管理（我的资产 / 全部资产） ----------
const cardTab = ref<'我的资产' | '全部资产'>(
  userStore.can('asset:card:list:my-asset') ? '我的资产'
    : userStore.can('asset:card:list:all-asset') ? '全部资产' : '我的资产'
)
const cardKeyword = ref('')
const cardStatus = ref<AssetStatus | undefined>()
const cardCategory = ref<AssetCategory | undefined>()
const cardOrg = ref<string | undefined>()
const cardColumns = [
  { title: '资产编号', dataIndex: 'cardNo', key: 'cardNo', width: 155 },
  { title: '资产名称', key: 'name', width: 190 },
  { title: '分类', key: 'category', width: 100 },
  { title: '规格型号', dataIndex: 'spec', width: 190 },
  { title: '原值', key: 'originalValue', width: 100, align: 'right' as const },
  { title: '净值', key: 'netValue', width: 100, align: 'right' as const },
  { title: '归属组织', dataIndex: 'org', key: 'org', width: 140 },
  { title: '成本中心', key: 'costCenter', width: 130 },
  { title: '保管人', dataIndex: 'custodian', key: 'custodian', width: 90 },
  { title: '状态', key: 'status', width: 95 },
  { title: '操作', key: 'action', width: 180, fixed: 'right' as const }
]
/** 净值派生预览：字段缺失/折旧年限为 0 时不得算出 NaN，回退到原值或 0。 */
const netValueOf = (a: AssetCard) => {
  if (!a || a.status === '已报废') return 0
  const original = Number(a.originalValue)
  const months = Number(a.depMonths)
  const rate = Number(a.residualRate)
  const taken = Number(a.depTaken)
  if (!Number.isFinite(original)) return 0
  if (!Number.isFinite(months) || months <= 0 || !Number.isFinite(rate) || !Number.isFinite(taken)) return original
  return Math.round((original - original * (1 - rate / 100) / months * taken) * 100) / 100
}
const statusOptions = (['在库', '在用', '维修中', '已报废'] as AssetStatus[]).map(v => ({ label: v, value: v }))
const categoryOptions = assetCategories.map(v => ({ label: v, value: v }))

// 详情抽屉
const detailOpen = ref(false)
const detailRow = ref<AssetCard | null>(null)
function openCard(row: AssetCard) { detailRow.value = row; detailOpen.value = true }

// ---------- 领用单详情：只显示单据自身字段（不复用资产卡片抽屉，不展示审批实例/当前审批块） ----------
const useDetailOpen = ref(false)
const useDetailRow = ref<any>(null)
const approvalOpen = ref(false)
const approvalInstanceId = ref<string | null>(null)

async function openUseDetail(row: any) {
  useDetailRow.value = row
  useDetailOpen.value = true
}
function openApproval(row: any) {
  const id = String(row?.approvalInstanceId || '')
  if (!id) { message.warning('该单据没有关联审批单'); return }
  approvalInstanceId.value = id
  approvalOpen.value = true
}
/** 撤回后刷新列表与详情，避免继续显示过期的审批中状态 */
async function afterApprovalDone() {
  await refreshCurrentSection()
  if (useDetailOpen.value && useDetailRow.value) openUseDetail(useDetailRow.value)
  if (checkDetailOpen.value && checkDetailRow.value) openCheckDetail(checkDetailRow.value)
  if (depDetailOpen.value && depDetailRow.value) openDepDetail(depDetailRow.value)
  if (disposeDetailOpen.value && disposeDetailRow.value) openDisposeDetail(disposeDetailRow.value)
}

/** 审批中且由当前登录人发起才显示撤回入口；雪花ID用字符串精确比对，姓名仅作旧数据兜底。 */
function canWithdrawApproval(row: any): boolean {
  if (!row?.approvalInstanceId || row.status !== '审批中') return false
  const raw = row._raw || {}
  const aid = String(row.applicantId ?? raw.applicantId ?? '')
  const mid = String(userStore.accountId || '')
  const sameId = !!aid && aid !== '0' && !!mid && aid === mid
  const names = [row.applicantName, row.checker, raw.applicantName, userStore.displayName,
    userStore.me?.username, userStore.me?.name].map((v: any) => String(v || '').trim()).filter(Boolean)
  const ownerName = String(row.applicantName || row.checker || raw.applicantName || '').trim()
  const sameName = !!ownerName && names.slice(3).includes(ownerName)
  return sameId || sameName
}

/** 列表/详情撤回：复用审批中心的撤回接口，服务端二次校验发起人 + 进行中。 */
function withdrawDocApproval(row: any, reload: () => Promise<void>) {
  if (!canWithdrawApproval(row)) return
  Modal.confirm({
    title: '撤回这张审批单？',
    content: '撤回后流程立即结束，单据回到可编辑/驳回状态，可以修改后重新提交。',
    okText: '撤回',
    okType: 'danger',
    onOk: async () => {
      try {
        await withdrawApproval(String(row.approvalInstanceId))
        message.success('已撤回审批')
        checkDetailOpen.value = false
        depDetailOpen.value = false
        await reload()
      } catch (e: any) {
        message.error(e?.message || '撤回失败')
        throw e
      }
    }
  })
}

// ---------- 入库 ----------
const inboundColumns = [
  { title: '入库单号', dataIndex: 'inboundNo', width: 220 },
  { title: '日期', dataIndex: 'date', width: 180 },
  { title: '来源', dataIndex: 'sourceType', width: 110 },
  { title: '采购合同', dataIndex: 'contractNo', width: 165 },
  { title: '验收单', dataIndex: 'acceptNo', width: 150 },
  { title: '物品', dataIndex: 'itemName', width: 170 },
  { title: '数量', dataIndex: 'qty', width: 70, align: 'right' as const },
  { title: '金额', key: 'amount', width: 100, align: 'right' as const },
  { title: '应付单', dataIndex: 'apNo', width: 165 },
  { title: '凭证号', dataIndex: 'voucherNo', width: 200 },
  { title: '状态', dataIndex: 'status', width: 95 },
  { title: '操作', key: 'action', width: 180, fixed: 'right' as const }
]
const inboundStatusColor: Record<string, string> = { '已入库': 'green', '待入库': 'processing', '已冲销': 'default' }

// 入库单「查看资产」：cardNos 是逗号拼接的卡号，回填资产卡片台账里的完整详情
const inboundAssetOpen = ref(false)
const inboundAssetRows = ref<AssetCard[]>([])
const inboundAssetTitle = ref('查看资产')
function viewInboundAssets(record: any) {
  const nos = String(record.cardNos || '').split(',').map(s => s.trim()).filter(Boolean)
  let matched = nos.map(no => assetCards.find(c => c.cardNo === no)).filter(Boolean) as AssetCard[]
  // 兼容旧后端未下发 cardNos：用当前已加载卡片的来源单号兜底
  if (!matched.length && record.inboundNo) {
    matched = assetCards.filter(c => c.sourceNo === record.inboundNo
      || (record.acceptNo && c.acceptNo === record.acceptNo)) as AssetCard[]
  }
  inboundAssetRows.value = matched
  inboundAssetTitle.value = `查看资产 · ${record.inboundNo || ''}`
  inboundAssetOpen.value = true
}

// 入库单「查看凭证号」：凭证号可能是逗号拼接的多个号，弹窗逐条展示并带业务上下文
const inboundVoucherOpen = ref(false)
const inboundVoucherRecord = ref<any>(null)
const inboundVoucherNos = computed(() => String(inboundVoucherRecord.value?.voucherNo || '').split(',').map(s => s.trim()).filter(Boolean))
function viewInboundVoucher(record: any) {
  inboundVoucherRecord.value = record
  inboundVoucherOpen.value = true
}

// ---------- 领用归还 ----------
const useTabs = [
  { key: '全部', perm: 'asset:use:list:all' },
  { key: '审批中', perm: 'asset:use:list:approving' },
  { key: '已领用', perm: 'asset:use:list:received' },
  { key: '逾期未还', perm: 'asset:use:list:overdue' }
]
const useTab = ref(useTabs.find((t) => userStore.can(t.perm))?.key || '全部')
const useColumns = [
  { title: '领用单号', dataIndex: 'useNo', width: 155 },
  { title: '类型', dataIndex: 'kind', width: 80 },
  { title: '资产编号', dataIndex: 'cardNo', width: 155 },
  { title: '资产名称', dataIndex: 'assetName', width: 180 },
  { title: '申请人', dataIndex: 'applicant', width: 90 },
  { title: '组织', dataIndex: 'org', width: 140 },
  { title: '领用日期', dataIndex: 'useDate', width: 115 },
  { title: '预计归还', dataIndex: 'expectReturn', width: 115 },
  { title: '用途', dataIndex: 'purpose', width: 180 },
  { title: '状态', dataIndex: 'status', width: 110 },
  { title: '操作', key: 'action', width: 150, fixed: 'right' as const }
]

// ---------- 调拨 ----------
const transferColumns = [
  { title: '调拨单号', dataIndex: 'transferNo', width: 155 },
  { title: '日期', dataIndex: 'date', width: 125 },
  { title: '资产编号', dataIndex: 'cardNo', width: 155 },
  { title: '资产', dataIndex: 'assetName', width: 170 },
  { title: '原组织', dataIndex: 'fromOrg', width: 130 },
  { title: '原保管人', dataIndex: 'fromCustodian', width: 100 },
  { title: '新组织', dataIndex: 'toOrg', width: 130 },
  { title: '新保管人', dataIndex: 'toCustodian', width: 100 },
  { title: '成本中心变化', key: 'cc', width: 240 },
  { title: '状态', dataIndex: 'status', width: 100 },
  { title: '操作', key: 'action', width: 160, fixed: 'right' as const }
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
  { title: '状态', dataIndex: 'status', width: 120 },
  { title: '操作', key: 'action', width: 280, fixed: 'right' as const }
]

// ---------- 折旧 ----------
const depColumns = [
  { title: '资产编号', dataIndex: 'cardNo', width: 155 },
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
  { title: '折旧凭证', dataIndex: 'voucherNo', width: 170 },
  { title: '状态', dataIndex: 'status', width: 110 },
  { title: '操作', key: 'action', width: 280, fixed: 'right' as const }
]
const yuan = (n: number) => `¥ ${n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
const FINANCE_STATUS_NAME: Record<string, string> = {
  NONE: '未开始', PENDING: '处理中', SUCCESS: '已完成', FAILED: '处理中', HISTORICAL: '历史数据'
}
const financeStatusName = (code?: string) => FINANCE_STATUS_NAME[String(code || 'NONE')] || '未开始'
/** 账实核对：在账原值对财务核销后固定资产科目，容差 0.01 元，差异非 0 仅告警不阻断结账 */
const reconcileDiff = computed(() => reconcileStats.hasData
  ? reconcileStats.diffAmount
  : Math.round((assetStats.inBookOriginalValue - reconcileStats.financeGross) * 100) / 100)
const releasedBudget = computed(() => assetStats.releasedBudget)

// ---------- 报废 ----------
const disposeColumns = [
  { title: '处置单号', dataIndex: 'disposeNo', width: 155 },
  { title: '资产编号', dataIndex: 'cardNo', width: 155 },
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
  { title: '状态', dataIndex: 'status', width: 120 },
  { title: '操作', key: 'action', width: 220, fixed: 'right' as const }
]

// ---------- 低值易耗品 ----------
const consumableColumns = [
  { title: '物品名称', dataIndex: 'name', width: 220 },
  { title: '分类', dataIndex: 'category', width: 110 },
  { title: '规格', dataIndex: 'spec', width: 170 },
  { title: '单位', dataIndex: 'unit', width: 80 },
  { title: '库存', dataIndex: 'stock', width: 90, align: 'right' as const },
  { title: '预警阈值', dataIndex: 'threshold', width: 100, align: 'right' as const },
  { title: '操作', key: 'action', width: 280 }
]

// ---------- 闭环链路 ----------
const loopActive = ref('accept')
function jumpLoop(to: string) {
  // 合同平台属于另一设计域，用 @domain:section 协议跨域跳转
  if (to === 'contract') { go('@contract:contract-overview'); return }
  go(to)
}

// ---------- 各台账列表：后端真分页（keyword/current/size 下推，total 用后端返回）----------
// 禁止固定 LIMIT 截断 + 前端 slice 假分页；tab/筛选条件作为固定 extra 参数下推后端。
const cardList = serverList<AssetCard>({
  path: '/api/asset/cards', unit: '项资产', map: mapCard, syncTo: assetCards,
  extra: () => {
    const statusMap: Record<string, string> = { '在库': 'IDLE', '在用': 'IN_USE', '维修中': 'REPAIR', '已报废': 'DISPOSED' }
    const categoryMap: Record<string, string> = { '电子设备': 'IT_EQUIPMENT', '办公设备': 'OFFICE', '网络设备': 'NETWORK', '专用设备': 'SPECIAL' }
    return {
      status: cardStatus.value ? statusMap[cardStatus.value] : undefined,
      category: cardCategory.value ? categoryMap[cardCategory.value] : undefined,
      // 线上资产服务仍按 custodian 精确等值过滤（未部署逗号多值版本），
      // 这里只传一个值：优先中文姓名（与业务表 custodian 一致），否则回退登录名。
      custodian: cardTab.value === '我的资产'
        ? (String(userStore.displayName || userStore.username || '').trim() || undefined)
        : undefined
    }
  }
})
const inboundList = serverList({ path: '/api/asset/inbounds', unit: '单', map: mapInbound, syncTo: inboundRows })
const useList = serverList({
  path: '/api/asset/uses', unit: '单', map: mapUse,
  extra: () => {
    const statusMap: Record<string, string> = { '审批中': 'APPROVING', '已领用': 'IN_USE', '已归还': 'RETURNED' }
    return {
      status: statusMap[useTab.value],
      overdue: useTab.value === '逾期未还'
    }
  }
})
const transferList = serverList({ path: '/api/asset/transfers', unit: '单', map: mapTransfer })
const checkList = serverList({ path: '/api/asset/checks', unit: '单', map: mapCheck })
const depList = serverList({ path: '/api/asset/depreciations', unit: '条', map: mapDepreciation, syncTo: depRows })
const disposeList = serverList({ path: '/api/asset/disposes', unit: '单', map: mapDispose, syncTo: disposeRows })
const consumableList = serverList({ path: '/api/asset/consumables', unit: '项', map: mapConsumable })

// ---------- 盘点/折旧详情抽屉 + 闭环操作 ----------
const checkDetailOpen = ref(false)
const checkDetailRow = ref<any>(null)
const depDetailOpen = ref(false)
const depDetailRow = ref<any>(null)
function openCheckDetail(row: any) { checkDetailRow.value = row; checkDetailOpen.value = true }
function openDepDetail(row: any) { depDetailRow.value = row; depDetailOpen.value = true }
async function removeCheck(row: any) {
  if (!row?.canDelete) { message.warning('仅制单人可删除草稿、编辑中或已驳回的盘点单'); return }
  try {
    await del(`/api/asset/checks/${row.id}`)
    message.success('盘点单已删除'); checkDetailOpen.value = false; await checkList.reload()
  } catch (e: any) { message.error(e?.message || '删除失败') }
}
async function removeDep(row: any) {
  if (!row?.canDelete) { message.warning('仅制单人可删除草稿、编辑中或已驳回的折旧单'); return }
  try {
    await del(`/api/asset/depreciations/${row.id}`)
    message.success('折旧单已删除'); depDetailOpen.value = false; await depList.reload()
  } catch (e: any) { message.error(e?.message || '删除失败') }
}
async function retryCheck(row: any) {
  try {
    await post(`/api/asset/checks/${row.id}/retry-finance`, {})
    message.success('已重新提交盘点处理'); checkDetailOpen.value = false; await checkList.reload()
  } catch (e: any) { message.error(e?.message || '重试失败') }
}
async function retryDep(row: any) {
  try {
    await post(`/api/asset/depreciations/${row.id}/retry-finance`, {})
    message.success('已重新提交凭证生成'); depDetailOpen.value = false; await depList.reload()
  } catch (e: any) { message.error(e?.message || '重试失败') }
}
async function resubmitCheck(row: any) {
  const raw = row._raw || {}
  try {
    await post(`/api/asset/checks/${row.id}/resubmit`, {
      checkName: raw.checkName || row.scope, checkDate: raw.checkDate || row.date,
      scope: raw.scope || row.scope, checker: raw.checker || row.checker,
      planCount: row.planCount, actualCount: row.actualCount,
      disposeNo: row.disposeNo || '', orgCode: raw.orgCode || '', orgName: row.org || ''
    })
    message.success('已重新发起审批'); checkDetailOpen.value = false; await checkList.reload()
  } catch (e: any) { message.error(e?.message || '重提失败') }
}
async function resubmitDep(row: any) {
  const raw = row._raw || {}
  try {
    await post(`/api/asset/depreciations/${row.id}/resubmit`, {
      cardNo: row.cardNo, period: row.period,
      originalValue: Number(raw.originalValue || 0), residualRate: row.residualRate,
      depMonths: row.depMonths, amount: Number(raw.amount || 0),
      costCenter: raw.costCenter || '', subject: row.subject, voucherNo: ''
    })
    message.success('已重新发起审批'); depDetailOpen.value = false; await depList.reload()
  } catch (e: any) { message.error(e?.message || '重提失败') }
}

// ---------- 报废单详情抽屉 + 闭环操作 ----------
const disposeDetailOpen = ref(false)
const disposeDetailRow = ref<any>(null)
function openDisposeDetail(row: any) { disposeDetailRow.value = row; disposeDetailOpen.value = true }
async function removeDispose(row: any) {
  if (!row?.canDelete) { message.warning('仅制单人可删除草稿、编辑中或已驳回的报废单'); return }
  try {
    await del(`/api/asset/disposes/${row.id}`)
    message.success('报废单已删除')
    disposeDetailOpen.value = false
    await disposeList.reload()
  } catch (e: any) { message.error(e?.message || '删除失败') }
}
async function retryDisposeFinance(row: any) {
  try {
    await post(`/api/asset/disposes/${row.id}/retry-finance`, {})
    message.success('已重新提交财务处理')
    disposeDetailOpen.value = false
    await disposeList.reload()
  } catch (e: any) { message.error(e?.message || '重试失败') }
}
function resubmitDispose(row: any) {
  // 复用录入抽屉：带出原单字段，提交时改走 resubmit 接口
  docForm.kind = 'dispose'
  docForm.cardNo = row.cardNo || ''
  docForm.assetName = row.assetName || ''
  docForm.spec = row.spec || ''
  docForm.costCenter = row.costCenter || ''
  docForm.originalValue = row.originalValue
  docForm.accumDep = row.accumDep
  docForm.method = row.method || ''
  docForm.reason = row.reason || ''
  docForm.applyDate = row.applyDate || ''
  docForm.sourceCheckNo = row.checkNo || ''
  docForm.voucherNo = row.clearVoucherNo || ''
  docForm.amount = row.netValue
  resubmitId.value = row.id
  disposeDetailOpen.value = false
  docFormOpen.value = true
}
const resubmitId = ref<string | null>(null)
// 卡片搜索框（单号/名称/规格/保管人 + 归属组织）合并为后端 keyword；tab/状态/分类变化走 extra 下推。
watch([cardKeyword, cardOrg], () => {
  cardList.keyword = [cardKeyword.value, cardOrg.value].filter(Boolean).join(' ').trim()
})
watch([cardTab, cardStatus, cardCategory], () => { void cardList.reload() })
// 领用 tab 下推：逾期未还走后端 overdue 过滤，其余映射 status。
watch(useTab, () => { void useList.reload() })
/** 刷新当前 section 对应的真分页列表（CRUD 后调用）。 */
function reloadCurrentList() {
  const map: Record<string, () => unknown> = {
    'asset-cards': () => cardList.reload(), 'asset-inbound': () => inboundList.reload(),
    'asset-use': () => useList.reload(), 'asset-transfer': () => transferList.reload(),
    'asset-check': () => checkList.reload(), 'asset-depreciation': () => depList.reload(),
    'asset-dispose': () => disposeList.reload(), 'asset-consumable': () => consumableList.reload()
  }
  void map[props.section]?.()
}
/** 刷新按钮：统计 + 当前列表一起刷新。 */
async function refreshCurrentSection() {
  await bootstrapAssetData()
  reloadCurrentList()
}

// 空态铺满类只在真正没有数据时添加：常驻会让 table{height:100%} 把每行拉伸到 70px，
// 与其他模块列表的 54px 行高不一致。
const emptyTableClass = computed(() => {
  const count: Record<string, () => number> = {
    'asset-cards': () => cardList.rows.length,
    'asset-inbound': () => inboundList.rows.length,
    'asset-use': () => useList.rows.length,
    'asset-transfer': () => transferList.rows.length,
    'asset-check': () => checkList.rows.length,
    'asset-depreciation': () => depList.rows.length,
    'asset-dispose': () => disposeList.rows.length,
    'asset-consumable': () => consumableList.rows.length
  }
  return count[props.section]?.() === 0 ? 'tbl-empty-mode' : ''
})

// ---------- 通用入口选择 ----------
const assetMenu = [
  { key: 'asset-overview', title: '资产概览', perm: 'asset:dashboard:view' }, { key: 'asset-cards', title: '资产管理', perm: 'asset:card:list:asset' },
  { key: 'asset-inbound', title: '入库管理', perm: 'asset:inbound:list:inbound' }, { key: 'asset-use', title: '领用归还', perm: 'asset:return:list' },
  { key: 'asset-transfer', title: '调拨管理', perm: 'asset:transfer:list:transfer' },
  { key: 'asset-check', title: '盘点管理', perm: 'asset:check:list:inventory' }, { key: 'asset-depreciation', title: '折旧管理', perm: 'asset:depreciation:manage' },
  { key: 'asset-dispose', title: '报废处置', perm: 'asset:dispose:list:dispose' }, { key: 'asset-consumable', title: '低值易耗品', perm: 'asset:consumable:list:low-value' },
  { key: 'asset-loop', title: '业务闭环', perm: '' }, { key: 'asset-reconcile', title: '账实核对', perm: 'asset:reconcile:list' },
  { key: 'asset-reuse', title: '平台能力复用', perm: '' }
]
const isMobile = ref(false)
function onResize() { isMobile.value = window.innerWidth < 768 }
onMounted(() => {
  onResize(); window.addEventListener('resize', onResize)
  void loadUsePurposeOptions(); void loadSubjectOptions()
  reloadCurrentList()
  void openFromTodoLink()
})
// 同一组件实例按路由切换 section：进入某个台账页时加载对应列表。
watch(() => props.section, () => { reloadCurrentList(); void openFromTodoLink() })

/**
 * 待办深链：?no=单号 → 按单号定位三类单据并弹出查看抽屉。
 * 与合同/财务一致：点待办跳到本应用对应台账菜单，自动打开详情。
 */
const route = useRoute()
let todoLinkHandled = ''
async function openFromTodoLink() {
  const no = typeof route.query.no === 'string' ? route.query.no.trim() : ''
  if (!no) return
  const section = props.section
  if (section !== 'asset-check' && section !== 'asset-depreciation' && section !== 'asset-dispose') return
  const key = section + '|' + no
  if (todoLinkHandled === key) return
  let list: any = null
  let match: (r: any) => boolean = () => false
  let open: (r: any) => void = () => {}
  if (section === 'asset-check') {
    list = checkList; match = (r) => r.checkNo === no; open = openCheckDetail
  } else if (section === 'asset-depreciation') {
    // 折旧单号 = cardNo|period
    list = depList; match = (r) => `${r.cardNo}|${r.period}` === no; open = openDepDetail
  } else {
    list = disposeList; match = (r) => r.disposeNo === no; open = openDisposeDetail
  }
  if (!list) return
  await list.reload()
  const hit = (list.rows || []).find(match)
  if (hit) {
    todoLinkHandled = key
    open(hit)
  } else {
    // 首屏默认分页未命中（单据较旧）：把单号作为关键词再查一次，确保待办一定能定位到单据
    list.keyword = no
    await list.reload()
    const hit2 = (list.rows || []).find(match)
    if (hit2) { todoLinkHandled = key; open(hit2) }
  }
}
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
const docSaving = ref(false)
const docAssetPickerOpen = ref(false)
const checkPersonPickerOpen = ref(false)
const checkOrgPickerOpen = ref(false)
const docForm = reactive({
  kind: 'check', cardNo: '',
  // 盘点字段
  checkName: '', checkDate: '', scope: '', checker: '', checkOrgCode: '', checkOrgName: '',
  planCount: undefined as number | undefined, actualCount: undefined as number | undefined,
  disposeNo: '',
  // 报废字段
  assetName: '', spec: '', costCenter: '', originalValue: undefined as number | undefined,
  accumDep: undefined as number | undefined, method: '', reason: '', applyDate: '',
  sourceCheckNo: '', voucherNo: '', amount: undefined as number | undefined
})
const disposeMethodOptions = [
  { label: '报废', value: '报废' }, { label: '变卖', value: '变卖' }
]
/** 报废净值 = 原值 − 累计折旧，供表单预览；提交以服务端快照核算为准。 */
const disposeNetPreview = computed(() => {
  const original = Number(docForm.originalValue || 0)
  const dep = Number(docForm.accumDep || 0)
  return Math.max(0, Math.round((original - dep) * 100) / 100)
})
/** 盘点盈亏 = 应盘数/实盘数差值，前端只读预览；提交以服务端重算为准。 */
const checkProfitPreview = computed(() => Math.max(Number(docForm.actualCount || 0) - Number(docForm.planCount || 0), 0))
const checkLossPreview = computed(() => Math.max(Number(docForm.planCount || 0) - Number(docForm.actualCount || 0), 0))
/** 盘点状态随账实结果自动变化：未录入→进行中，账实相符→已完成，有盘盈/盘亏→待复盘。只读，不接受手工选择。 */
const checkStatusPreview = computed(() => {
  const plan = Number(docForm.planCount || 0)
  const actual = Number(docForm.actualCount || 0)
  if (plan === 0 && actual === 0) return '进行中'
  return plan === actual ? '已完成' : '待复盘'
})
function openDocCreate(kind: string) {
  Object.assign(docForm, {
    kind, cardNo: '',
    checkName: '', checkDate: new Date().toISOString().slice(0, 10), scope: '',
    checker: userStore.displayName || '', checkOrgCode: '', checkOrgName: '',
    planCount: undefined, actualCount: undefined, disposeNo: '',
    assetName: '', spec: '', costCenter: '', originalValue: undefined, accumDep: undefined,
    method: '', reason: '', applyDate: new Date().toISOString().slice(0, 10),
    sourceCheckNo: '', voucherNo: '', amount: undefined
  })
  resubmitId.value = null
  docFormOpen.value = true
}
// 盘点单：人员/组织各自独立弹窗选择。此处组织是「盘点目标」，与盘点人的所属部门无关，故不联动。
const checkOrgColumns: PickerColumn[] = [
  { title: '组织编码', dataIndex: 'code', width: 140 },
  { title: '组织名称', dataIndex: 'name', ellipsis: true },
  { title: '类型', dataIndex: 'typeName', width: 100 }
]
async function loadCheckOrgPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    if (!useOrgNodes.value.length) {
      useOrgNodes.value = await get<Array<{ id: string; name: string; code?: string; typeName?: string }>>('/api/contract/orgs/tree') || []
    }
    const kw = params.keyword.trim().toLowerCase()
    const filtered = useOrgNodes.value.filter((n) => !kw || n.name.toLowerCase().includes(kw) || (n.code || '').toLowerCase().includes(kw))
    const start = (params.page - 1) * params.size
    return { records: filtered.slice(start, start + params.size), total: filtered.length }
  } catch { return { records: [], total: 0 } }
}
function onCheckPersonPicked(row: PickerRow) {
  docForm.checker = String(row.name || '')
}
function onCheckOrgPicked(row: PickerRow) {
  docForm.checkOrgCode = String((row as any).code || '')
  docForm.checkOrgName = String(row.name || '')
}
function onDocAssetPicked(row: PickerRow) {
  docForm.cardNo = String(row.assetNo || '')
  if (docForm.kind !== 'dispose') return
  docForm.assetName = String((row as any).name || '')
  docForm.spec = String((row as any).spec || '')
  docForm.costCenter = String((row as any).costCenter || '')
  docForm.originalValue = Number((row as any).originalValue || 0)
  // 累计折旧取卡片已入账折旧明细合计（与后端 sumDepreciation 同口径）。
  docForm.accumDep = Math.round(depRows
    .filter((r) => r.cardNo === docForm.cardNo)
    .reduce((sum, r) => sum + Number(r.monthDep || 0), 0) * 100) / 100
}
async function submitDoc() {
  docSaving.value = true
  try {
    if (docForm.kind === 'check') {
      const missing: string[] = []
      if (!docForm.checkName.trim()) missing.push('盘点名称')
      if (!docForm.checkDate) missing.push('盘点日期')
      if (!docForm.scope.trim()) missing.push('盘点范围')
      if (!docForm.checker.trim()) missing.push('盘点人')
      if (docForm.planCount === undefined || docForm.planCount < 0) missing.push('应盘数')
      if (docForm.actualCount === undefined || docForm.actualCount < 0) missing.push('实盘数')
      if (missing.length) { message.warning(`请填写：${missing.join('、')}`); return }
      await post('/api/asset/checks', {
        checkName: docForm.checkName.trim(), checkDate: docForm.checkDate,
        scope: docForm.scope.trim(), checker: docForm.checker.trim(),
        planCount: docForm.planCount, actualCount: docForm.actualCount,
        disposeNo: docForm.disposeNo.trim(), orgCode: docForm.checkOrgCode,
        orgName: docForm.checkOrgName
      })
    } else {
      const missing: string[] = []
      if (!docForm.cardNo) missing.push('资产编号')
      if (!docForm.method) missing.push('处置方式')
      if (!docForm.reason.trim()) missing.push('报废原因')
      if (missing.length) { message.warning(`请选择或填写：${missing.join('、')}`); return }
      const body = {
        cardNo: docForm.cardNo, assetName: docForm.assetName, spec: docForm.spec,
        originalValue: docForm.originalValue, accumDep: docForm.accumDep,
        method: docForm.method, reason: docForm.reason.trim(), applyDate: docForm.applyDate,
        costCenter: docForm.costCenter, sourceCheckNo: docForm.sourceCheckNo,
        voucherNo: docForm.voucherNo, amount: disposeNetPreview.value
      }
      if (resubmitId.value) {
        await post(`/api/asset/disposes/${resubmitId.value}/resubmit`, body)
      } else {
        await post('/api/asset/disposes', body)
      }
    }
    message.success('已保存到后端')
    docFormOpen.value = false
    resubmitId.value = null
    await refreshCurrentSection()
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  } finally {
    docSaving.value = false
  }
}
/** 归还只允许领用人本人：列表申请人是姓名，兼容昵称/登录名两种口径。 */
function canReturn(row: any): boolean {
  const applicant = String(row?.applicant || '').trim()
  if (!applicant) return false
  const me = [userStore.displayName, userStore.username].map((v) => String(v || '').trim()).filter(Boolean)
  return me.includes(applicant)
}
async function returnUse(row: any) {
  try {
    await post(`/api/asset/uses/${row.id}/return`)
    message.success('归还已登记')
    await refreshCurrentSection()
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
      <section class="ft-scroll ad-fill">
        <div class="ad-stats">
          <div v-if="userStore.can('asset:dashboard:stat:card')" class="ad-stat clickable" @click="go('asset-cards')">
            <span class="ad-stat-label">{{ userStore.permName('asset:dashboard:stat:card', '资产卡片') }}</span><strong class="ad-stat-value">{{ assetStats.total }}<span>台</span></strong>
            <span class="ad-stat-foot">一物一卡 · 台账真相源</span>
          </div>
          <div v-if="userStore.can('asset:dashboard:stat:original')" class="ad-stat clickable" @click="go('asset-cards')">
            <span class="ad-stat-label">{{ userStore.permName('asset:dashboard:stat:original', '资产原值') }}</span><strong class="ad-stat-value">{{ (assetStats.originalValue / 10000).toFixed(1) }}<span>万元</span></strong>
            <span class="ad-stat-foot">来源均可追溯到合同验收</span>
          </div>
          <div v-if="userStore.can('asset:dashboard:stat:net')" class="ad-stat clickable" @click="go('asset-depreciation')">
            <span class="ad-stat-label">{{ userStore.permName('asset:dashboard:stat:net', '资产净值') }}</span><strong class="ad-stat-value">{{ (assetStats.netValue / 10000).toFixed(1) }}<span>万元</span></strong>
            <span class="ad-stat-foot">资产中心算明细 · 财务出凭证</span>
          </div>
          <div v-if="userStore.can('asset:dashboard:stat:use')" class="ad-stat clickable" @click="go('asset-use')">
            <span class="ad-stat-label">{{ userStore.permName('asset:dashboard:stat:use', '在用 / 在库') }}</span><strong class="ad-stat-value">{{ assetStats.inUse }}<span>/ {{ assetStats.inStock }}</span></strong>
            <span class="ad-stat-foot">维修 {{ assetStats.repairing }} · 处置审批中 {{ assetStats.toDispose }}</span>
          </div>
        </div>
        <a-alert v-if="DESIGN_DEMO" class="ad-alert" type="info" show-icon message="台账边界"
                 description="只有需要管到报废的实物（电脑、投影、门禁设备）才建资产卡片；办公用品等低值易耗品领用后直接走费用，不进固定资产台账。领用由资产中心自主发起并走审批中心，不依赖服务台工单。" />
        <div class="ad-grid-2">
          <a-card v-if="userStore.can('asset:dashboard:category-dist')" class="ad-card" size="small"
                  :title="userStore.permName('asset:dashboard:category-dist','资产分类分布')">
            <div class="ad-bar-list">
              <div v-for="c in categoryStats" :key="c.category" class="ad-bar-row">
                <span class="ad-bar-name">{{ c.category }}</span>
                <span class="ad-bar-track"><i :style="{ width: (c.count / assetStats.total * 100) + '%', background: categoryColor[c.category] }" /></span>
                <span class="ad-bar-val">{{ c.count }} 台</span>
              </div>
            </div>
          </a-card>
          <a-card v-if="userStore.can('asset:dashboard:quick:view')" class="ad-card" size="small" :title="userStore.permName('asset:dashboard:quick:view','快速入口')">
            <div class="ad-quick">
              <template v-for="q in assetMenu.slice(2, 9)" :key="q.key">
                <a-button v-if="!q.perm || userStore.can(q.perm)" block @click="go(q.key)">{{ q.perm ? userStore.permName(q.perm, q.title) : q.title }}</a-button>
              </template>
            </div>
          </a-card>
        </div>
        <a-card v-if="userStore.can('asset:dashboard:closed-loop')" class="ad-card" size="small"
                :title="userStore.permName('asset:dashboard:closed-loop','业务闭环速览')">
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

    <!-- ============ 资产管理：我的资产 / 全部资产 ============ -->
    <template v-else-if="props.section === 'asset-cards'">
      <section class="ft-head">
        <a-tabs class="seg-tabs" v-model:activeKey="cardTab">
          <a-tab-pane v-if="userStore.can('asset:card:list:my-asset')" key="我的资产" :tab="userStore.permName('asset:card:list:my-asset', '我的资产')" />
          <a-tab-pane v-if="userStore.can('asset:card:list:all-asset')" key="全部资产" :tab="userStore.permName('asset:card:list:all-asset', '全部资产')" />
        </a-tabs>
      </section>
      <section class="ft-head toolbar">
        <a-input v-model:value="cardKeyword" placeholder="资产编号 / 名称 / 规格 / 保管人" style="width: 280px" allow-clear />
        <a-select v-model:value="cardStatus" :options="statusOptions" placeholder="状态" style="width: 120px" allow-clear />
        <a-select v-model:value="cardCategory" :options="categoryOptions" placeholder="分类" style="width: 130px" allow-clear />
        <a-input v-model:value="cardOrg" placeholder="归属组织" style="width: 170px" allow-clear />
        <a-button v-if="canRefreshSection()" @click="refreshCurrentSection">{{ sectionRefreshLabel() }}</a-button>
        <span class="grow" />
        <a-button @click="exportCsv('资产台账.csv', cardList.rows, [{title:'资产编号',dataIndex:'cardNo'},{title:'资产名称',dataIndex:'name'},{title:'规格型号',dataIndex:'spec'},{title:'使用部门',dataIndex:'dept'},{title:'保管人',dataIndex:'custodian'},{title:'状态',dataIndex:'status'}])">{{ userStore.permName('asset:card:list:export','导出') }}</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table" :class="emptyTableClass" row-key="id" :columns="cardColumns" :data-source="cardList.rows"
                 :pagination="cardList.pagination"
                 :scroll="scrollXOf(cardColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'name'">
              <a-tooltip :title="[record.name, [record.brand, record.location].filter(Boolean).join(' / ')].filter(Boolean).join(' · ')">
                <span class="cell-ellipsis"><span class="ad-cell-main">{{ record.name }}</span><span v-if="record.brand || record.location" class="ad-cell-sub"> · {{ [record.brand, record.location].filter(Boolean).join(' / ') }}</span></span>
              </a-tooltip>
            </template>
            <template v-else-if="column.key === 'spec'"><EllipsisText :value="record.spec" /></template>
            <template v-else-if="column.key === 'category'"><a-tag :color="categoryColor[record.category as AssetCategory]">{{ record.category }}</a-tag></template>
            <template v-else-if="column.key === 'originalValue'">{{ yuan(record.originalValue) }}</template>
            <template v-else-if="column.key === 'netValue'">{{ yuan(netValueOf(record)) }}</template>
            <template v-else-if="column.key === 'org'"><EllipsisText :value="record.org" /></template>
            <template v-else-if="column.key === 'costCenter'"><EllipsisText :value="costCenterName(record.costCenter)" /></template>
            <template v-else-if="column.key === 'custodian'"><EllipsisText :value="record.custodian" /></template>
            <template v-else-if="column.key === 'status'"><a-tag :color="statusColor[record.status as AssetStatus]">{{ record.status }}</a-tag></template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="8" class="action-links">
                <a v-if="userStore.can('asset:card:list:detail')" @click="openCard(record)">{{ userStore.permName('asset:card:list:detail', '详情') }}</a>
                <a v-if="userStore.can('asset:card:list:receive') && record.status === '在库'" @click="go('asset-use')">{{ userStore.permName('asset:card:list:receive', '领用') }}</a>
                <a v-if="userStore.can('asset:card:list:transfer') && record.status === '在用'" @click="go('asset-transfer')">{{ userStore.permName('asset:card:list:transfer', '调拨') }}</a>
                <a v-if="userStore.can('asset:card:list:scrap') && record.status === '在用'" @click="go('asset-dispose')">{{ userStore.permName('asset:card:list:scrap', '报废') }}</a>
                <a v-if="userStore.can('asset:card:list:dispose') && record.status === '已报废'" @click="go('asset-dispose')">{{ userStore.permName('asset:card:list:dispose', '查看处置单') }}</a>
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
        <a-button v-if="canRefreshSection()" @click="refreshCurrentSection">{{ sectionRefreshLabel() }}</a-button>
        <span class="grow" />
        <a-button v-if="userStore.can('asset:inbound:edit')" type="primary" @click="openInboundCreate">{{ userStore.permName('asset:inbound:edit', '＋ 新建入库单') }}</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table" :class="emptyTableClass" row-key="id" :columns="inboundColumns" :data-source="inboundList.rows"
                 :pagination="inboundList.pagination" :scroll="scrollXOf(inboundColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'inboundNo'"><EllipsisText :value="record.inboundNo" /></template>
            <template v-else-if="column.key === 'contractNo'"><EllipsisText :value="record.contractNo" /></template>
            <template v-else-if="column.key === 'acceptNo'"><EllipsisText :value="record.acceptNo" /></template>
            <template v-else-if="column.key === 'itemName'"><EllipsisText :value="record.itemName" /></template>
            <template v-else-if="column.key === 'apNo'"><EllipsisText :value="record.apNo" /></template>
            <template v-else-if="column.key === 'amount'">{{ yuan(record.amount) }}</template>
            <template v-else-if="column.key === 'voucherNo'">
              <a-tooltip v-if="record.voucherNo && userStore.can('asset:inbound:list:voucher')" :title="record.voucherNo">
                <a class="cell-ellipsis" @click="message.info('凭证 ' + record.voucherNo)">{{ record.voucherNo }}</a>
              </a-tooltip>
              <span v-else-if="record.voucherNo" class="cell-ellipsis">{{ record.voucherNo }}</span>
              <span v-else class="ad-muted">待生成</span>
            </template>
            <template v-else-if="column.key === 'status'"><a-tag :color="inboundStatusColor[record.status]">{{ record.status }}</a-tag></template>
            <template v-else-if="column.key === 'action'">
              <a v-if="userStore.can('asset:inbound:list:asset-view')" @click="viewInboundAssets(record)">{{ userStore.permName('asset:inbound:list:asset-view', '查看资产') }}</a>
              <a v-if="userStore.can('asset:inbound:list:voucher')" style="margin-left:12px" @click="viewInboundVoucher(record)">{{ userStore.permName('asset:inbound:list:voucher', '查看凭证号') }}</a>
            </template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 领用归还 ============ -->
    <template v-else-if="props.section === 'asset-use'">
      <section class="ft-head">
        <a-tabs class="seg-tabs" v-model:activeKey="useTab">
          <template v-for="t in useTabs" :key="t.key">
            <a-tab-pane v-if="userStore.can(t.perm)" :key="t.key" :tab="userStore.permName(t.perm, t.key)" />
          </template>
        </a-tabs>
      </section>
      <section class="ft-head toolbar">
        <a-input v-model:value="useList.keyword" placeholder="领用单号 / 资产 / 申请人 / 用途" style="width: 280px" allow-clear />
        <a-button v-if="canRefreshSection()" @click="refreshCurrentSection">{{ sectionRefreshLabel() }}</a-button>
        <span class="grow" />
        <a-button v-if="userStore.can('asset:use:edit')" type="primary" @click="openUseCreate">{{ userStore.permName('asset:use:edit', '＋ 新建领用单') }}</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table" :class="emptyTableClass" row-key="id" :columns="useColumns" :data-source="useList.rows"
                 :pagination="useList.pagination" :scroll="scrollXOf(useColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'useNo'"><EllipsisText :value="record.useNo" /></template>
            <template v-else-if="column.key === 'cardNo'"><EllipsisText :value="record.cardNo" /></template>
            <template v-else-if="column.key === 'assetName'"><EllipsisText :value="record.assetName" /></template>
            <template v-else-if="column.key === 'org'"><EllipsisText :value="record.org" /></template>
            <template v-else-if="column.key === 'purpose'"><EllipsisText :value="record.purpose" /></template>
            <template v-else-if="column.key === 'status'"><a-tag :color="record.status === '逾期未还' ? 'red' : record.status === '审批中' ? 'processing' : record.status === '已归还' ? 'default' : 'green'">{{ record.status }}</a-tag></template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="8">
                <a v-if="userStore.can('asset:use:list:detail')" @click="openUseDetail(record)">{{ userStore.permName('asset:use:list:detail', '详情') }}</a>
                <a v-if="userStore.can('asset:use:list:approval-detail') && record.approvalInstanceId" @click="openApproval(record)">{{ userStore.permName('asset:use:list:approval-detail', '审批详情') }}</a>
                <a v-if="userStore.can('asset:use:list:return:return') && record.status === '已领用' && canReturn(record)" @click="returnUse(record)">{{ userStore.permName('asset:use:list:return:return', '归还') }}</a>
                <a v-if="userStore.can('asset:use:list:urge') && record.status === '逾期未还'" @click="message.info('催办通知已提交')">{{ userStore.permName('asset:use:list:urge', '催办') }}</a>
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
        <a-button v-if="canRefreshSection()" @click="refreshCurrentSection">{{ sectionRefreshLabel() }}</a-button>
        <span class="grow" />
        <a-button v-if="userStore.can('asset:transfer:edit')" type="primary" @click="openTransferCreate">{{ userStore.permName('asset:transfer:edit', '＋ 新建调拨') }}</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table" :class="emptyTableClass" row-key="id" :columns="transferColumns" :data-source="transferList.rows"
                 :pagination="transferList.pagination" :scroll="scrollXOf(transferColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'transferNo'"><EllipsisText :value="record.transferNo" /></template>
            <template v-else-if="column.key === 'cardNo'"><EllipsisText :value="record.cardNo" /></template>
            <template v-else-if="column.key === 'assetName'"><EllipsisText :value="record.assetName" /></template>
            <template v-else-if="column.key === 'fromOrg'"><EllipsisText :value="record.fromOrg" /></template>
            <template v-else-if="column.key === 'fromCustodian'"><EllipsisText :value="record.fromCustodian" /></template>
            <template v-else-if="column.key === 'toOrg'"><EllipsisText :value="record.toOrg" /></template>
            <template v-else-if="column.key === 'toCustodian'"><EllipsisText :value="record.toCustodian" /></template>
            <template v-else-if="column.key === 'cc'"><EllipsisText :value="`${costCenterName(record.fromCostCenter)} → ${costCenterName(record.toCostCenter)}`" /></template>
            <template v-else-if="column.key === 'status'"><a-tag :color="record.status === '已接收' ? 'green' : record.status === '待接收' ? 'processing' : 'default'">{{ record.status }}</a-tag></template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="8">
                <a v-if="userStore.can('asset:transfer:list:view')" @click="openTransferDetail(record)">{{ userStore.permName('asset:transfer:list:view', '查看') }}</a>
                <a v-if="userStore.can('asset:transfer:list:confirm-receive') && canConfirmTransfer(record)" @click="confirmTransfer(record)">{{ transferConfirming === String(record.id) ? '确认中…' : userStore.permName('asset:transfer:list:confirm-receive', '确认接收') }}</a>
                <a v-if="userStore.can('asset:transfer:withdraw') && canWithdrawTransfer(record)" @click="withdrawTransfer(record)">{{ transferWithdrawing === String(record.id) ? '撤回中…' : userStore.permName('asset:transfer:withdraw', '撤回') }}</a>
              </a-space>
            </template>
          </template>
        </a-table>
      </section>
    </template>

    <!-- ============ 盘点管理 ============ -->
    <template v-else-if="props.section === 'asset-check'">
      <section class="ft-head toolbar">
        <a-input v-model:value="checkList.keyword" placeholder="盘点单号 / 盘点范围 / 组织 / 盘点人" style="width: 340px" allow-clear />
        <a-button v-if="canRefreshSection()" @click="refreshCurrentSection">{{ sectionRefreshLabel() }}</a-button>
        <span class="grow" />
        <a-button v-if="userStore.can('asset:check:edit')" type="primary" @click="openDocCreate('check')">{{ userStore.permName('asset:check:edit', '＋ 新建盘点') }}</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table" :class="emptyTableClass" row-key="id" :columns="checkColumns" :data-source="checkList.rows"
                 :pagination="checkList.pagination" :scroll="scrollXOf(checkColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'checkNo'"><EllipsisText :value="record.checkNo" /></template>
            <template v-else-if="column.key === 'scope'"><EllipsisText :value="record.scope" /></template>
            <template v-else-if="column.key === 'org'"><EllipsisText :value="record.org" /></template>
            <template v-else-if="column.key === 'checker'"><EllipsisText :value="record.checker" /></template>
            <template v-else-if="column.key === 'status'"><a-tag :color="record.status === '已完成' ? 'green' : record.status === '待复盘' ? 'orange' : 'processing'">{{ record.status }}</a-tag></template>
            <template v-else-if="column.key === 'lossCount'"><span :class="record.lossCount > 0 ? 'ad-up' : ''">{{ record.lossCount }}</span></template>
            <template v-else-if="column.key === 'disposeNo'"><a v-if="record.disposeNo && userStore.can('asset:check:list:dispose')" @click="go('asset-dispose')">{{ record.disposeNo }}</a><span v-else-if="record.disposeNo">{{ record.disposeNo }}</span><span v-else class="ad-muted">—</span></template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="8">
                <a v-if="userStore.can('asset:check:list:view')" @click="openCheckDetail(record)">{{ userStore.permName('asset:check:list:view', '查看') }}</a>
                <a v-if="userStore.can('asset:check:list:approval-detail') && record.approvalInstanceId" @click="openApproval(record)">{{ userStore.permName('asset:check:list:approval-detail', '查看审批') }}</a>
                <a v-if="userStore.can('asset:check:withdraw') && canWithdrawApproval(record)" @click="withdrawDocApproval(record, checkList.reload)">{{ userStore.permName('asset:check:withdraw', '撤回') }}</a>
                <a v-if="userStore.can('asset:check:delete') && record.canDelete" @click="removeCheck(record)">{{ userStore.permName('asset:check:delete', '删除') }}</a>
                <a v-if="userStore.can('asset:check:finance-retry') && record.status === '处理失败'" @click="retryCheck(record)">{{ userStore.permName('asset:check:finance-retry', '重试') }}</a>
              </a-space>
            </template>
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
        <a-button v-if="canRefreshSection()" @click="refreshCurrentSection">{{ sectionRefreshLabel() }}</a-button>
        <span class="grow" />
        <a-button v-if="userStore.can('asset:depreciation:edit')" @click="openDepCreate">{{ userStore.permName('asset:depreciation:edit', '＋ 新建折旧') }}</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table" :class="emptyTableClass" row-key="id" :columns="depColumns" :data-source="depList.rows"
                 :pagination="depList.pagination" :scroll="scrollXOf(depColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'cardNo'"><EllipsisText :value="record.cardNo" /></template>
            <template v-else-if="column.key === 'assetName'"><EllipsisText :value="record.assetName" /></template>
            <template v-else-if="column.key === 'originalValue' || column.key === 'monthDep' || column.key === 'accumDep' || column.key === 'netValue'">{{ yuan(record[column.key as keyof typeof record] as number) }}</template>
            <template v-else-if="column.key === 'residualRate'">{{ record.residualRate }}%</template>
            <template v-else-if="column.key === 'depMonths'">{{ record.depMonths }} 月</template>
            <template v-else-if="column.key === 'costCenter'"><EllipsisText :value="costCenterName(record.costCenter)" /></template>
            <template v-else-if="column.key === 'subject'"><EllipsisText :value="record.subject" /></template>
            <template v-else-if="column.key === 'voucherNo'">
              <a-tooltip v-if="record.voucherNo && userStore.can('asset:depreciation:list:voucher')" :title="record.voucherNo">
                <a class="cell-ellipsis" @click="message.info('凭证 ' + record.voucherNo)">{{ record.voucherNo }}</a>
              </a-tooltip>
              <span v-else-if="record.voucherNo" class="cell-ellipsis">{{ record.voucherNo }}</span>
              <span v-else class="ad-muted">—</span>
            </template>
            <template v-else-if="column.key === 'status'"><a-tag :color="record.status === '已过账' ? 'green' : record.status === '财务处理失败' ? 'red' : 'processing'">{{ record.status }}</a-tag></template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="8">
                <a v-if="userStore.can('asset:depreciation:list:view')" @click="openDepDetail(record)">{{ userStore.permName('asset:depreciation:list:view', '查看') }}</a>
                <a v-if="userStore.can('asset:depreciation:list:approval-detail') && record.approvalInstanceId" @click="openApproval(record)">{{ userStore.permName('asset:depreciation:list:approval-detail', '查看审批') }}</a>
                <a v-if="userStore.can('asset:depreciation:withdraw') && canWithdrawApproval(record)" @click="withdrawDocApproval(record, depList.reload)">{{ userStore.permName('asset:depreciation:withdraw', '撤回') }}</a>
                <a v-if="userStore.can('asset:depreciation:delete') && record.canDelete" @click="removeDep(record)">{{ userStore.permName('asset:depreciation:delete', '删除') }}</a>
                <a v-if="userStore.can('asset:depreciation:finance-retry') && record.status === '财务处理失败'" @click="retryDep(record)">{{ userStore.permName('asset:depreciation:finance-retry', '重试') }}</a>
              </a-space>
            </template>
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
        <a-button v-if="canRefreshSection()" @click="refreshCurrentSection">{{ sectionRefreshLabel() }}</a-button>
        <span class="grow" />
        <a-button v-if="userStore.can('asset:dispose:edit')" type="primary" @click="openDocCreate('dispose')">{{ userStore.permName('asset:dispose:edit', '＋ 报废申请') }}</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table" :class="emptyTableClass" row-key="id" :columns="disposeColumns" :data-source="disposeList.rows"
                 :pagination="disposeList.pagination" :scroll="scrollXOf(disposeColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'disposeNo'"><EllipsisText :value="record.disposeNo" /></template>
            <template v-else-if="column.key === 'cardNo'"><EllipsisText :value="record.cardNo" /></template>
            <template v-else-if="column.key === 'assetName'"><EllipsisText :value="record.assetName" /></template>
            <template v-else-if="column.key === 'originalValue' || column.key === 'writeOffAmount' || column.key === 'netValue'">{{ yuan(record[column.key as keyof typeof record] as number) }}</template>
            <template v-else-if="column.key === 'costCenter'"><EllipsisText :value="costCenterName(record.costCenter)" /></template>
            <template v-else-if="column.key === 'reason'"><EllipsisText :value="record.reason" /></template>
            <template v-else-if="column.key === 'checkNo'"><EllipsisText :value="record.checkNo" /></template>
            <template v-else-if="column.key === 'clearVoucherNo'">
              <a-tooltip v-if="record.clearVoucherNo && userStore.can('asset:dispose:list:clear-voucher')" :title="record.clearVoucherNo">
                <a class="cell-ellipsis" @click="message.info('凭证 ' + record.clearVoucherNo)">{{ record.clearVoucherNo }}</a>
              </a-tooltip>
              <span v-else-if="record.clearVoucherNo" class="cell-ellipsis">{{ record.clearVoucherNo }}</span>
              <span v-else class="ad-muted">待生成</span>
            </template>
            <template v-else-if="column.key === 'releasedBudget'">{{ record.releasedBudget ? yuan(record.releasedBudget) : '—' }}</template>
            <template v-else-if="column.key === 'status'">
              <a-tag :color="record.status === '已处置' ? 'green' : record.status === '财务处理失败' ? 'red' : record.status === '凭证处理中' || record.status === '审批中' ? 'processing' : 'default'">{{ record.status }}</a-tag>
            </template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="8">
                <a v-if="userStore.can('asset:dispose:list:view')" @click="openDisposeDetail(record)">{{ userStore.permName('asset:dispose:list:view', '查看') }}</a>
                <a v-if="userStore.can('asset:dispose:list:approval-detail') && record.approvalInstanceId" @click="openApproval(record)">{{ userStore.permName('asset:dispose:list:approval-detail', '查看审批') }}</a>
                <a v-if="userStore.can('asset:dispose:delete') && record.canDelete" @click="removeDispose(record)">{{ userStore.permName('asset:dispose:delete', '删除') }}</a>
                <a v-if="userStore.can('asset:dispose:finance-retry') && record.rawStatus === 'FINANCE_FAILED'" @click="retryDisposeFinance(record)">{{ userStore.permName('asset:dispose:finance-retry', '重试财务') }}</a>
                <a v-if="record.rawStatus === 'REJECTED' && record.canDelete" @click="resubmitDispose(record)">修改重提</a>
              </a-space>
            </template>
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
        <a-input v-model:value="consumableList.keyword" placeholder="物品名称 / 分类 / 规格 / 单位" style="width: 280px" allow-clear />
        <a-button v-if="canRefreshSection()" @click="refreshCurrentSection">{{ sectionRefreshLabel() }}</a-button>
        <span class="grow" />
        <a-button v-if="userStore.can('asset:consumable:edit')" type="primary" @click="openConsumableCreate">{{ userStore.permName('asset:consumable:edit', '＋ 新建物品') }}</a-button>
      </section>
      <section class="ft-scroll ft-bottom">
        <a-table class="ft-table" :class="emptyTableClass" row-key="id" :columns="consumableColumns" :data-source="consumableList.rows"
                 :pagination="consumableList.pagination" :scroll="scrollXOf(consumableColumns)">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'name'"><EllipsisText :value="record.name" /></template>
            <template v-else-if="column.key === 'spec'"><EllipsisText :value="record.spec" /></template>
            <template v-else-if="column.key === 'stock'"><span :class="record.stock < record.threshold ? 'ad-up' : ''">{{ record.stock }}</span></template>
            <template v-else-if="column.key === 'action'">
              <a-space :size="8">
                <template v-if="userStore.can('asset:consumable:list:receive-out')">
                  <a v-if="record.stock > 0" @click="openConsumableOut(record)">{{ userStore.permName('asset:consumable:list:receive-out', '领用出库') }}</a>
                  <a-tooltip v-else title="库存为 0，无法领用出库"><span class="ad-muted">库存不足</span></a-tooltip>
                </template>
                <a v-if="userStore.can('asset:consumable:list:receive-record')" @click="openConsumableOutHistory(record)">{{ userStore.permName('asset:consumable:list:receive-record', '领用记录') }}</a>
                <a v-if="userStore.can('asset:consumable:list:replenish')" @click="openConsumableRestock(record)">{{ userStore.permName('asset:consumable:list:replenish', '补充库存') }}</a>
                <a v-if="userStore.can('asset:consumable:list:replenish-record')" @click="openConsumableRestockHistory(record)">{{ userStore.permName('asset:consumable:list:replenish-record', '补充记录') }}</a>
              </a-space>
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
        <a-card class="ad-card ad-mt" size="small" title="按成本中心台账分布">
          <a-table class="ft-table" :class="emptyTableClass" row-key="code" size="small"
                   :columns="[{ title: '成本中心', dataIndex: 'name', width: 240 }, { title: '编码', dataIndex: 'code', width: 150 }, { title: '在账卡片数', dataIndex: 'cards', key: 'cards', width: 130, align: 'right' as const }, { title: '在账原值', key: 'value', width: 140, align: 'right' as const }]"
                   :data-source="costCenterRows.length ? costCenterRows.map(c => ({ code: c.code, name: c.name || costCenters.find(x => x.code === c.code)?.name || c.code, cards: c.cards, value: c.value })) : costCenters.map(c => ({ ...c, cards: 0, value: 0 }))"
                   :pagination="false">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'value'">{{ yuan(record.value) }}</template>
            </template>
          </a-table>
        </a-card>
        <div class="ad-note">成本中心复用 EHR 公司主体（不单独建 CC 表）。服务端按账号数据范围根执行总额对账：台账在账原值对财务核销后固定资产科目，原值对原值、累计折旧单列；容差 0.01 元，差异非 0 仅告警不阻断结账。上表仅展示台账按成本中心分布，未逐中心读取财务余额。清理凭证按净值单列，固定资产核销与预算释放按原值。</div>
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
    <a-drawer :width="isMobile ? '100%' : 720" v-model:open="detailOpen" title="资产详情" placement="right" :footer="null" destroy-on-close>
      <template v-if="detailRow">
        <a-descriptions :column="2" size="small" bordered>
          <a-descriptions-item label="资产编号"><span class="ad-mono">{{ detailRow.cardNo }}</span></a-descriptions-item>
          <a-descriptions-item label="状态"><a-tag :color="statusColor[detailRow.status]">{{ detailRow.status }}</a-tag></a-descriptions-item>
          <a-descriptions-item label="资产名称">{{ detailRow.name }}</a-descriptions-item>
          <a-descriptions-item label="分类">{{ detailRow.category }}</a-descriptions-item>
          <a-descriptions-item label="规格型号" :span="2">{{ detailRow.spec }}</a-descriptions-item>
          <a-descriptions-item label="品牌">{{ detailRow.brand }}</a-descriptions-item>
          <a-descriptions-item label="原值">{{ yuan(detailRow.originalValue) }}</a-descriptions-item>
          <a-descriptions-item label="净值">{{ yuan(netValueOf(detailRow)) }}</a-descriptions-item>
          <a-descriptions-item label="归属组织">{{ detailRow.org }}</a-descriptions-item>
          <a-descriptions-item label="成本中心">{{ costCenterName(detailRow!.costCenter) }}</a-descriptions-item>
          <a-descriptions-item label="使用部门">{{ detailRow.dept }}</a-descriptions-item>
          <a-descriptions-item label="保管人">{{ detailRow.custodian }}</a-descriptions-item>
          <a-descriptions-item label="存放地点" :span="2">{{ detailRow.location }}</a-descriptions-item>
          <a-descriptions-item label="采购合同">{{ detailRow.contractNo || '历史迁移' }}</a-descriptions-item>
          <a-descriptions-item label="验收单">{{ detailRow.acceptNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="应付单">{{ detailRow.apNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="入账凭证">{{ detailRow.voucherNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="最近折旧凭证">{{ detailRow.depVoucherNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="预算占用">{{ detailRow.budgetOccupied ? yuan(detailRow.budgetOccupied) : '—' }}</a-descriptions-item>
          <a-descriptions-item label="已释放预算">{{ detailRow.budgetReleased ? yuan(detailRow.budgetReleased) : '—' }}</a-descriptions-item>
        </a-descriptions>
        <div class="ad-note">折旧：{{ detailRow.depMethod }} · 残值率 {{ detailRow.residualRate }}% · 折旧 {{ detailRow.depMonths }} 月 · 已计提 {{ detailRow.depTaken }} 月。折旧明细由资产中心计算，财务生成凭证。</div>
      </template>
    </a-drawer>

    <!-- ============ 领用单详情抽屉：显示单据本身 + 当前审批节点/待处理人 ============ -->
    <a-drawer :width="isMobile ? '100%' : 720" v-model:open="useDetailOpen" title="领用单详情" placement="right" :footer="null" destroy-on-close>
      <template v-if="useDetailRow">
        <a-descriptions :column="2" size="small" bordered>
          <a-descriptions-item label="领用单号"><span class="ad-mono">{{ useDetailRow.useNo }}</span></a-descriptions-item>
          <a-descriptions-item label="类型">{{ useDetailRow.kind }}</a-descriptions-item>
          <a-descriptions-item label="资产卡片"><span class="ad-mono">{{ useDetailRow.cardNo }}</span></a-descriptions-item>
          <a-descriptions-item label="资产名称">{{ useDetailRow.assetName }}</a-descriptions-item>
          <a-descriptions-item label="申请人">{{ useDetailRow.applicant }}</a-descriptions-item>
          <a-descriptions-item label="组织/部门">{{ useDetailRow.dept || useDetailRow.org }}</a-descriptions-item>
          <a-descriptions-item label="领用日期">{{ useDetailRow.useDate || '—' }}</a-descriptions-item>
          <a-descriptions-item label="预计归还">{{ useDetailRow.expectReturn || '—' }}</a-descriptions-item>
          <a-descriptions-item label="用途" :span="2">{{ useDetailRow.purpose || '—' }}</a-descriptions-item>
          <a-descriptions-item label="状态">
            <a-tag :color="useDetailRow.status === '逾期未还' ? 'red' : useDetailRow.status === '审批中' ? 'processing' : 'green'">{{ useDetailRow.status }}</a-tag>
          </a-descriptions-item>
          <a-descriptions-item label="业务单号">{{ useDetailRow.useNo }}</a-descriptions-item>
        </a-descriptions>
        <div v-if="useDetailRow.approvalInstanceId" class="ad-approval-action">
          <a-button type="primary" size="small" @click="openApproval(useDetailRow)">查看审批详情</a-button>
        </div>
      </template>
    </a-drawer>

    <!-- 与审批中心「我发起的 / 待我审批」同款详情（表单快照 + 流程进度 + 每步审批人） -->
    <ApprovalDetailDrawer v-model:open="approvalOpen" :instance-id="approvalInstanceId" :biz-mode="true" @done="afterApprovalDone" />

    <!-- 入库单查看资产：列出该单生成的资产卡片，可打开卡片详情 -->
    <a-modal v-model:open="inboundAssetOpen" :title="inboundAssetTitle" :width="860" :footer="null" centered>
      <a-table row-key="cardNo" size="small" :data-source="inboundAssetRows" :pagination="false"
               :scroll="{ x: 'max-content', y: 360 }"
               :columns="[
                 { title: '资产编号', dataIndex: 'cardNo', key: 'cardNo', width: 160 },
                 { title: '资产名称', dataIndex: 'name', key: 'name', width: 170 },
                 { title: '规格型号', dataIndex: 'spec', key: 'spec', width: 170 },
                 { title: '使用部门', dataIndex: 'dept', key: 'dept', width: 140 },
                 { title: '状态', dataIndex: 'status', key: 'status', width: 90 },
                 { title: '操作', key: 'action', width: 80 }
               ]">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'status'"><a-tag :color="statusColor[record.status as AssetStatus]">{{ record.status }}</a-tag></template>
          <template v-else-if="column.key === 'action'"><a @click="openCard(record)">详情</a></template>
        </template>
        <template #emptyText><div class="ad-muted" style="padding:24px 0;text-align:center">该入库单暂无关联资产卡片</div></template>
      </a-table>
    </a-modal>

    <!-- 入库单查看凭证号：逐条展示该单过账凭证，带业务上下文 -->
    <a-modal v-model:open="inboundVoucherOpen" :title="'查看凭证号 · ' + (inboundVoucherRecord?.inboundNo || '')" :width="640" :footer="null" centered>
      <a-descriptions :column="2" size="small" bordered>
        <a-descriptions-item label="入库单号">{{ inboundVoucherRecord?.inboundNo || '—' }}</a-descriptions-item>
        <a-descriptions-item label="入库日期">{{ inboundVoucherRecord?.date || '—' }}</a-descriptions-item>
        <a-descriptions-item label="采购合同">{{ inboundVoucherRecord?.contractNo || '—' }}</a-descriptions-item>
        <a-descriptions-item label="验收单">{{ inboundVoucherRecord?.acceptNo || '—' }}</a-descriptions-item>
        <a-descriptions-item label="应付单">{{ inboundVoucherRecord?.apNo || '—' }}</a-descriptions-item>
        <a-descriptions-item label="入库金额">{{ yuan(inboundVoucherRecord?.amount) }}</a-descriptions-item>
      </a-descriptions>
      <div class="ad-voucher-head">凭证号（共 {{ inboundVoucherNos.length }} 条）</div>
      <div v-if="inboundVoucherNos.length" class="ad-voucher-list">
        <div v-for="(no, i) in inboundVoucherNos" :key="i" class="ad-voucher-item">
          <span class="ad-voucher-idx">{{ i + 1 }}</span>
          <span class="ad-voucher-no">{{ no }}</span>
        </div>
      </div>
      <a-empty v-else description="该入库单暂无凭证号" />
    </a-modal>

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
          <a-input v-model:value="inboundForm.itemName" readonly placeholder="选择验收单后自动带出，不可修改" />
        </a-form-item>
        <a-form-item label="规格型号" required>
          <a-input v-model:value="inboundForm.spec" readonly placeholder="选择验收单后自动带出，不可修改" />
        </a-form-item>
        <a-form-item label="单位" required>
          <a-input v-model:value="inboundForm.unit" readonly placeholder="选择验收单后自动带出，不可修改" />
        </a-form-item>
        <a-form-item label="数量" required>
          <a-input-number v-model:value="inboundForm.qty" :min="1" class="ad-full" readonly placeholder="选择验收单后自动带出，不可修改" />
        </a-form-item>
        <a-form-item label="到货金额" required>
          <a-input-number v-model:value="inboundForm.amount" :min="0" class="ad-full" readonly placeholder="选择验收单后自动带出" />
        </a-form-item>
        <a-form-item label="供应商" required>
          <a-input v-model:value="inboundForm.supplierName" readonly placeholder="选择验收单后自动带出，不可修改" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="inboundFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="inboundSaving" @click="submitInbound">提交</a-button>
        </a-space>
      </template>
    </a-drawer>
    <EntityPickerModal v-model:open="inboundPickerOpen" title="选择验收单" :columns="acceptanceColumns"
                       row-key="no" :initial-value="inboundForm.acceptNo" initial-match-key="no"
                       disabled-key="inboundDisabled" placeholder="验收单号 / 合同号 / 供应商 / 物料"
                       :load="loadAcceptancePicker" @confirm="onAcceptancePicked" />

    <!-- 新建领用单：资产编号弹窗选择 + 领用日期选择器 -->
    <a-drawer v-model:open="useFormOpen" title="新建领用单" :width="560" :mask-closable="false"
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
        <a-form-item label="领用类型" required>
          <a-select v-model:value="useForm.kind" :options="useKindOptions" class="ad-full" placeholder="请选择领用类型" />
        </a-form-item>
        <a-form-item :label="useForm.kind === '借用' ? '预计归还日期' : '预计归还日期（借用必填）'">
          <a-date-picker v-model:value="useForm.expectReturnDate" value-format="YYYY-MM-DD" class="ad-full"
                         placeholder="YYYY-MM-DD" />
        </a-form-item>
        <a-form-item label="用途" required>
          <a-select v-model:value="useForm.purpose" :options="usePurposeOptions" class="ad-full" placeholder="请选择领用用途" />
          <a-textarea v-if="useForm.purpose === '其他'" v-model:value="useForm.purposeOther" :rows="2" maxlength="200"
                      style="margin-top: 8px" placeholder="补充说明（选填），提交后拼接到用途，例如：其他：展会设备携带" />
        </a-form-item>
        <a-form-item label="备注">
          <a-textarea v-model:value="useForm.remark" :rows="2" maxlength="500" placeholder="选填" />
        </a-form-item>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="useFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="useSaving" @click="submitUse">提交</a-button>
        </a-space>
      </template>
    </a-drawer>
    <EntityPickerModal v-model:open="useAssetPickerOpen" title="选择资产编号" :columns="useAssetColumns"
                       row-key="assetNo" :initial-value="useForm.cardNo" initial-match-key="assetNo"
                       placeholder="资产编号 / 资产名称 / 规格型号" :load="loadUseAssetPicker"
                       @confirm="onUseAssetPicked" />
    <EntityPickerModal v-model:open="usePersonPickerOpen" title="选择人员" :columns="usePersonColumns"
                       row-key="empNo" :initial-value="useForm.applicantName" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadUsePersonPicker"
                       @confirm="onUsePersonPicked" />

    <!-- 新建低值易耗品：规格必填 -->
    <a-drawer v-model:open="consumableFormOpen" title="新建低值易耗品" :width="560" :mask-closable="false"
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
          <a-button type="primary" :loading="consumableSaving" @click="submitConsumable">提交</a-button>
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
          <a-button type="primary" :loading="consumableOutSaving" @click="submitConsumableOut">提交</a-button>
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

    <!-- 低值易耗品领用记录：按物品过滤真实出库单 -->
    <a-drawer v-model:open="consumableOutHistoryOpen" :title="`领用记录 - ${consumableOutHistoryItem?.name || ''}`"
              :width="760" :mask-closable="false" :footer-style="{ textAlign: 'right' }">
      <a-table class="ft-table drawer-empty-table" size="small" row-key="id" :columns="consumableOutHistoryColumns"
               :data-source="consumableOutList.rows" :pagination="consumableOutList.pagination"
               :loading="consumableOutList.loading"
               :scroll="consumableOutList.rows.length ? scrollXOf(consumableOutHistoryColumns) : undefined"
               :class="{ 'tbl-empty-mode': !consumableOutList.loading && !consumableOutList.rows.length }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'createdAt'">{{ fmtTime(record.createdAt) }}</template>
          <template v-else-if="column.key === 'expenseNo' && !record.expenseNo">—</template>
        </template>
        <template #emptyText><div class="tbl-empty"><a-empty v-if="!consumableOutList.loading" description="暂无领用记录" /></div></template>
      </a-table>
      <template #footer>
        <a-space :size="8"><a-button @click="consumableOutHistoryOpen = false">关闭</a-button></a-space>
      </template>
    </a-drawer>

    <!-- 低值易耗品补充库存：只补充既有物品，不新建 -->
    <a-modal v-model:open="consumableRestockFormOpen" :title="`补充库存 - ${consumableRestockItem?.name || ''}`"
             :width="520" :confirm-loading="consumableRestockSaving" centered @ok="submitConsumableRestock">
      <a-form layout="vertical" class="ad-mt">
        <a-form-item label="补充数量" required>
          <a-input-number v-model:value="consumableRestockForm.qty" :min="1" class="ad-full" placeholder="请输入补充数量" />
        </a-form-item>
        <a-form-item label="供应商">
          <a-input v-model:value="consumableRestockForm.supplier" placeholder="选填，如：得力集团西安分公司" allow-clear />
        </a-form-item>
        <a-form-item label="备注">
          <a-input v-model:value="consumableRestockForm.remark" placeholder="选填，如：月度常规补货" allow-clear />
        </a-form-item>
      </a-form>
    </a-modal>

    <!-- 低值易耗品补充记录：按物品过滤真实补充单 -->
    <a-drawer v-model:open="consumableRestockHistoryOpen" :title="`补充记录 - ${consumableRestockItem?.name || ''}`"
              :width="820" :mask-closable="false" :footer-style="{ textAlign: 'right' }">
      <a-table class="ft-table drawer-empty-table" size="small" row-key="id" :columns="consumableRestockColumns"
               :data-source="consumableRestockList.rows" :pagination="consumableRestockList.pagination"
               :loading="consumableRestockList.loading"
               :scroll="consumableRestockList.rows.length ? scrollXOf(consumableRestockColumns) : undefined"
               :class="{ 'tbl-empty-mode': !consumableRestockList.loading && !consumableRestockList.rows.length }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'createdAt'">{{ fmtTime(record.createdAt) }}</template>
          <template v-else-if="column.key === 'supplier' && !record.supplier">—</template>
          <template v-else-if="column.key === 'remark' && !record.remark">—</template>
        </template>
        <template #emptyText><div class="tbl-empty"><a-empty v-if="!consumableRestockList.loading" description="暂无补充记录" /></div></template>
      </a-table>
      <template #footer>
        <a-space :size="8"><a-button @click="consumableRestockHistoryOpen = false">关闭</a-button></a-space>
      </template>
    </a-drawer>

    <!-- 调拨单详情：列表操作列「查看」进入，展示单据全量字段；待接收时原保管人可撤回、接收人可确认 -->
    <a-drawer :width="isMobile ? '100%' : 720" v-model:open="transferDetailOpen" title="调拨单详情" placement="right" destroy-on-close>
      <template #footer>
        <a-space :size="8">
          <a-button @click="transferDetailOpen = false">关闭</a-button>
          <a-button v-if="userStore.can('asset:transfer:withdraw') && canWithdrawTransfer(transferDetailRow)" danger
                    :loading="transferWithdrawing === String(transferDetailRow?.id)" @click="withdrawTransfer(transferDetailRow)">撤回</a-button>
          <a-button v-if="userStore.can('asset:transfer:list:confirm-receive') && canConfirmTransfer(transferDetailRow)" type="primary"
                    :loading="transferConfirming === String(transferDetailRow?.id)" @click="confirmTransfer(transferDetailRow)">确认接收</a-button>
        </a-space>
      </template>
      <template v-if="transferDetailRow">
        <a-descriptions :column="2" size="small" bordered>
          <a-descriptions-item label="调拨单号"><span class="ad-mono">{{ transferDetailRow.transferNo || '—' }}</span></a-descriptions-item>
          <a-descriptions-item label="调拨日期">{{ transferDetailRow.date || '—' }}</a-descriptions-item>
          <a-descriptions-item label="资产卡片"><span class="ad-mono">{{ transferDetailRow.cardNo || '—' }}</span></a-descriptions-item>
          <a-descriptions-item label="资产名称">{{ transferDetailRow.assetName || '—' }}</a-descriptions-item>
          <a-descriptions-item label="原组织/部门">{{ transferDetailRow.fromOrg || '—' }}</a-descriptions-item>
          <a-descriptions-item label="原保管人">{{ transferDetailRow.fromCustodian || '—' }}</a-descriptions-item>
          <a-descriptions-item label="新组织/部门">{{ transferDetailRow.toOrg || '—' }}</a-descriptions-item>
          <a-descriptions-item label="新保管人">{{ transferDetailRow.toCustodian || '—' }}</a-descriptions-item>
          <a-descriptions-item label="原成本中心">{{ costCenterName(transferDetailRow.fromCostCenter) }}</a-descriptions-item>
          <a-descriptions-item label="新成本中心">{{ costCenterName(transferDetailRow.toCostCenter) }}</a-descriptions-item>
          <a-descriptions-item label="所属组织">{{ transferDetailRow.orgName || '—' }}</a-descriptions-item>
          <a-descriptions-item label="状态">
            <a-tag :color="transferDetailRow.status === '已接收' ? 'green' : transferDetailRow.status === '待接收' ? 'processing' : 'default'">{{ transferDetailRow.status }}</a-tag>
          </a-descriptions-item>
          <a-descriptions-item label="创建时间">{{ transferDetailRow.raw?.createdAt || '—' }}</a-descriptions-item>
          <a-descriptions-item label="更新时间">{{ transferDetailRow.raw?.updatedAt || '—' }}</a-descriptions-item>
        </a-descriptions>
      </template>
    </a-drawer>

    <!-- 新建调拨：选原保管人 → 勾选其名下在用资产（多选）→ 选接收人 → 批量建单；接收人本人在列表确认后改卡片归属 -->
    <a-drawer v-model:open="transferFormOpen" title="新建调拨单" :width="720" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form layout="vertical">
        <div class="dep-form-grid">
          <a-form-item label="原保管人" required>
            <a-input :value="transferForm.fromCustodian" readonly class="pick-input"
                     placeholder="① 点击选择原保管人" @click="transferFromPersonPickerOpen = true" />
          </a-form-item>
          <a-form-item label="调拨日期" required><a-input v-model:value="transferForm.transferDate" type="date" /></a-form-item>
          <a-form-item label="接收保管人" required>
            <a-input v-model:value="transferForm.custodian" readonly class="pick-input"
                     placeholder="③ 点击选择接收保管人" @click="transferPersonPickerOpen = true" />
          </a-form-item>
          <a-form-item label="新组织 / 部门">
            <a-input :value="transferForm.toDept" readonly placeholder="选择接收保管人后自动带出" />
          </a-form-item>
          <a-form-item label="新成本中心">
            <a-input :value="costCenterName(transferForm.toCostCenter)" readonly placeholder="随接收人组织带出" />
          </a-form-item>
          <a-form-item label="所属组织">
            <a-input v-model:value="transferForm.orgName" readonly class="pick-input"
                     placeholder="点击选择组织（可选）" @click="transferOrgPickerOpen = true" />
          </a-form-item>
        </div>
        <a-form-item label="待调拨资产" required>
          <div v-if="transferForm.fromCustodian" class="transfer-assets">
            <div class="transfer-assets-bar">
              <span class="ad-muted">② 原保管人「{{ transferForm.fromCustodian }}」名下在用资产，可多选</span>
              <a-button size="small" type="primary" @click="transferAssetPickerOpen = true">＋ 选择资产</a-button>
            </div>
            <a-table v-if="transferPickedAssets.length" class="ft-table" size="small" row-key="assetNo"
                     :columns="transferPickedColumns" :data-source="transferPickedAssets" :pagination="false">
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'action'">
                  <a @click="transferPickedAssets = transferPickedAssets.filter(a => a.assetNo !== record.assetNo)">移除</a>
                </template>
              </template>
            </a-table>
            <div v-else class="ad-muted transfer-assets-empty">尚未选择资产，点「选择资产」勾选要划转的卡片</div>
          </div>
          <div v-else class="ad-muted transfer-assets-empty">请先选择原保管人，再列出其名下资产</div>
        </a-form-item>
        <div class="ad-note">调拨 = 把原保管人名下的在用资产划给另一名保管人。一次可勾选多张资产生成多张调拨单；提交后均为「待接收」，由接收保管人本人在调拨列表逐单点「确认接收」后，卡片部门与保管人才正式变更。</div>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="transferFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="transferSaving" @click="submitTransfer">提交</a-button>
        </a-space>
      </template>
    </a-drawer>
    <EntityPickerModal v-model:open="transferFromPersonPickerOpen" title="选择原保管人" :columns="usePersonColumns"
                       row-key="empNo" :initial-value="transferForm.fromCustodian" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadUsePersonPicker"
                       @confirm="onTransferFromPersonPicked" />
    <EntityPickerModal v-model:open="transferAssetPickerOpen" title="选择待调拨资产" multiple
                       :columns="transferAssetColumns" row-key="assetNo"
                       :initial-values="transferPickedAssets.map(a => a.assetNo)" initial-match-key="assetNo"
                       placeholder="资产编号 / 资产名称 / 规格型号" :load="loadTransferAssetPicker"
                       @confirmMulti="onTransferAssetsPicked" />
    <EntityPickerModal v-model:open="transferPersonPickerOpen" title="选择接收保管人" :columns="usePersonColumns"
                       row-key="empNo" :initial-value="transferForm.custodian" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadUsePersonPicker"
                       @confirm="onTransferPersonPicked" />
    <EntityPickerModal v-model:open="transferOrgPickerOpen" title="选择组织" :columns="transferOrgColumns"
                       row-key="id" :initial-value="transferForm.orgName" initial-match-key="name"
                       placeholder="组织名称" :load="loadTransferOrgPicker"
                       @confirm="onTransferOrgPicked" />

    <!-- 新建折旧：资产编号弹窗选择 + 列表字段同口径录入/自动带出 -->
    <a-drawer v-model:open="depFormOpen" title="新建折旧单" :width="720" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form layout="vertical" class="dep-form">
        <div class="dep-form-grid">
          <a-form-item label="资产编号" required>
            <a-input v-model:value="depForm.cardNo" readonly class="pick-input"
                     placeholder="点击选择资产编号" @click="depAssetPickerOpen = true" />
          </a-form-item>
          <a-form-item label="资产名称">
            <a-input :value="depForm.assetName" readonly />
          </a-form-item>
          <a-form-item label="规格型号">
            <a-input :value="depForm.spec" readonly />
          </a-form-item>
          <a-form-item label="会计期间" required>
            <a-date-picker v-model:value="depForm.period" picker="month" value-format="YYYY-MM" class="ad-full"
                           placeholder="YYYY-MM" />
          </a-form-item>
          <a-form-item label="原值" required>
            <a-input :value="yuan(Number(depForm.originalValue || 0))" readonly />
          </a-form-item>
          <a-form-item label="残值率">
            <a-input-number v-model:value="depForm.residualRate" :min="0" :max="100" :precision="2"
                            class="ad-full" addon-after="%" @change="recalcDepAmount" />
          </a-form-item>
          <a-form-item label="折旧年限" required>
            <a-input-number v-model:value="depForm.depMonths" :min="1" :precision="0"
                            class="ad-full" addon-after="月" @change="recalcDepAmount" />
          </a-form-item>
          <a-form-item label="成本中心">
            <a-input :value="costCenterName(depForm.costCenter)" readonly />
          </a-form-item>
          <a-form-item label="本期折旧额" required>
            <a-input-number v-model:value="depForm.amount" :min="0" :precision="2" class="ad-full" />
          </a-form-item>
          <a-form-item label="科目">
            <a-select v-model:value="depForm.subject" :options="subjectOptions" :disabled="depForm.subjectLocked"
                      show-search option-filter-prop="label" placeholder="请选择折旧科目" class="ad-full" />
            <div v-if="depForm.subjectLocked" class="ad-note" style="margin-top:4px">科目由资产卡片带出，不可修改。</div>
          </a-form-item>
          <a-form-item label="累计折旧">
            <a-input :value="yuan(depPreview.accum)" readonly />
          </a-form-item>
          <a-form-item label="净值">
            <a-input :value="yuan(depPreview.net)" readonly />
          </a-form-item>
          <a-form-item label="折旧凭证">
            <a-input v-model:value="depForm.voucherNo" placeholder="财务记账后手工补录（不自动推送）" />
          </a-form-item>
        </div>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="depFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="depSaving" @click="submitDep">提交</a-button>
        </a-space>
      </template>
    </a-drawer>
    <EntityPickerModal v-model:open="depAssetPickerOpen" title="选择资产编号" :columns="depAssetColumns"
                       row-key="assetNo" :initial-value="depForm.cardNo" initial-match-key="assetNo"
                       placeholder="资产编号 / 资产名称 / 规格型号" :load="loadDepAssetPicker"
                       @confirm="onDepAssetPicked" />
    <!-- 录入单据（盘点 / 报废）统一用右侧抽屉 -->
    <a-drawer v-model:open="docFormOpen" :title="docForm.kind === 'check' ? '新建盘点单' : '报废申请'"
              :width="isMobile ? '100%' : 720" placement="right" :mask-closable="false"
              :footer-style="{ textAlign: 'right' }">
      <a-form layout="vertical">
        <template v-if="docForm.kind === 'check'">
          <a-row :gutter="12">
            <a-col :span="12"><a-form-item label="盘点名称" required><a-input v-model:value="docForm.checkName" placeholder="如：总部 A 座固定资产盘点" /></a-form-item></a-col>
            <a-col :span="12"><a-form-item label="盘点日期" required><a-date-picker v-model:value="docForm.checkDate" value-format="YYYY-MM-DD" class="ad-full" /></a-form-item></a-col>
            <a-col :span="24"><a-form-item label="盘点范围" required><a-input v-model:value="docForm.scope" placeholder="如：总部 A 座固定资产 / 网络设备专项" /></a-form-item></a-col>
            <a-col :span="12">
              <a-form-item label="组织（盘点目标）">
                <a-input v-model:value="docForm.checkOrgName" readonly class="pick-input"
                         placeholder="点击选择组织" @click="checkOrgPickerOpen = true" />
              </a-form-item>
            </a-col>
            <a-col :span="12">
              <a-form-item label="盘点人" required>
                <a-input v-model:value="docForm.checker" readonly class="pick-input"
                         placeholder="点击选择盘点人" @click="checkPersonPickerOpen = true" />
              </a-form-item>
            </a-col>
            <a-col :span="12"><a-form-item label="应盘数" required><a-input-number v-model:value="docForm.planCount" :min="0" class="ad-full" /></a-form-item></a-col>
            <a-col :span="12"><a-form-item label="实盘数" required><a-input-number v-model:value="docForm.actualCount" :min="0" class="ad-full" /></a-form-item></a-col>
            <a-col :span="12"><a-form-item label="盘盈（自动）"><a-input :value="checkProfitPreview" readonly /></a-form-item></a-col>
            <a-col :span="12"><a-form-item label="盘亏（自动）"><a-input :value="checkLossPreview" readonly /></a-form-item></a-col>
            <a-col :span="12">
              <a-form-item label="状态（自动）">
                <a-input :value="checkStatusPreview" readonly />
              </a-form-item>
            </a-col>
            <a-col :span="12"><a-form-item label="关联处置单"><a-input v-model:value="docForm.disposeNo" placeholder="选填，手工登记盘亏后续处置单号（不自动关联）" /></a-form-item></a-col>
          </a-row>
          <div class="ad-note">组织是本次盘点的目标范围（与盘点人无关联，各自选择）；组织留空则取当前账号数据范围根组织；盘盈盘亏与状态按应盘数/实盘数自动计算（未录入为进行中，账实相符为已完成，有差异为待复盘），以服务端结果为准。</div>
        </template>
        <template v-else>
          <a-form-item label="资产编号" required>
            <a-input v-model:value="docForm.cardNo" readonly class="pick-input" placeholder="点击选择资产编号" @click="docAssetPickerOpen = true" />
          </a-form-item>
          <a-row :gutter="12">
            <a-col :span="12"><a-form-item label="资产名称"><a-input :value="docForm.assetName" readonly /></a-form-item></a-col>
            <a-col :span="12"><a-form-item label="规格型号"><a-input :value="docForm.spec" readonly /></a-form-item></a-col>
            </a-row>
            <a-row :gutter="12">
              <a-col :span="12"><a-form-item label="原值"><a-input :value="docForm.originalValue !== undefined ? `¥ ${docForm.originalValue.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}` : '—'" readonly /></a-form-item></a-col>
              <a-col :span="12"><a-form-item label="累计折旧"><a-input :value="docForm.accumDep !== undefined ? `¥ ${docForm.accumDep.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}` : '—'" readonly /></a-form-item></a-col>
            </a-row>
            <a-row :gutter="12">
              <a-col :span="12"><a-form-item label="净值"><a-input :value="`¥ ${disposeNetPreview.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`" readonly /></a-form-item></a-col>
              <a-col :span="12"><a-form-item label="成本中心"><a-input :value="costCenterName(docForm.costCenter)" readonly /></a-form-item></a-col>
            </a-row>
            <a-form-item label="处置方式" required>
              <a-select v-model:value="docForm.method" :options="disposeMethodOptions" placeholder="请选择处置方式" style="width:100%" />
            </a-form-item>
            <a-form-item label="报废原因" required><a-textarea v-model:value="docForm.reason" :rows="3" placeholder="如：设备达到使用年限，无法继续正常使用" /></a-form-item>
            <a-row :gutter="12">
              <a-col :span="12"><a-form-item label="申请日期" required><a-date-picker v-model:value="docForm.applyDate" value-format="YYYY-MM-DD" class="ad-full" /></a-form-item></a-col>
              <a-col :span="12"><a-form-item label="来源盘点单"><a-input v-model:value="docForm.sourceCheckNo" placeholder="选填，手工登记来源盘点单号（不自动关联）" /></a-form-item></a-col>
            </a-row>
            <a-form-item label="清理凭证号"><a-input v-model:value="docForm.voucherNo" placeholder="选填，财务记账后手工补录（不自动推送）" /></a-form-item>
        </template>
      </a-form>
      <template #footer>
        <a-space :size="8">
          <a-button @click="docFormOpen = false">取消</a-button>
          <a-button type="primary" :loading="docSaving" @click="submitDoc">提交</a-button>
        </a-space>
      </template>
    </a-drawer>

    <!-- 盘点单详情抽屉：基本信息 + 业务闭环 -->
    <a-drawer v-model:open="checkDetailOpen" title="盘点单详情" placement="right"
              :width="isMobile ? '100%' : 640" :footer="null" destroy-on-close>
      <template v-if="checkDetailRow">
        <a-descriptions :column="2" bordered size="small" title="基本信息">
          <a-descriptions-item label="盘点单号">{{ checkDetailRow.checkNo }}</a-descriptions-item>
          <a-descriptions-item label="状态"><a-tag :color="checkDetailRow.status === '已完成' ? 'green' : checkDetailRow.status === '处理失败' ? 'red' : 'processing'">{{ checkDetailRow.status }}</a-tag></a-descriptions-item>
          <a-descriptions-item label="盘点名称">{{ checkDetailRow.scope }}</a-descriptions-item>
          <a-descriptions-item label="盘点日期">{{ checkDetailRow.date || '—' }}</a-descriptions-item>
          <a-descriptions-item label="盘点范围">{{ checkDetailRow.scope }}</a-descriptions-item>
          <a-descriptions-item label="盘点人">{{ checkDetailRow.checker || '—' }}</a-descriptions-item>
          <a-descriptions-item label="应盘数">{{ checkDetailRow.planCount }}</a-descriptions-item>
          <a-descriptions-item label="实盘数">{{ checkDetailRow.actualCount }}</a-descriptions-item>
          <a-descriptions-item label="盘盈">{{ checkDetailRow.profitCount }}</a-descriptions-item>
          <a-descriptions-item label="盘亏">{{ checkDetailRow.lossCount }}</a-descriptions-item>
          <a-descriptions-item label="关联处置单">{{ checkDetailRow.disposeNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="组织">{{ checkDetailRow.org || '—' }}</a-descriptions-item>
        </a-descriptions>
        <a-divider orientation="left">业务闭环</a-divider>
        <a-descriptions :column="2" bordered size="small">
          <a-descriptions-item label="处理状态">{{ financeStatusName(checkDetailRow.financeStatus) }}</a-descriptions-item>
          <a-descriptions-item label="盘亏待处置">{{ checkDetailRow.lossTodo === 'PENDING' ? '待处置' : '无' }}</a-descriptions-item>
          <a-descriptions-item label="重试次数">{{ checkDetailRow.financeRetryCount }}</a-descriptions-item>
          <a-descriptions-item label="失败原因" :span="2">{{ checkDetailRow.financeError || '—' }}</a-descriptions-item>
        </a-descriptions>
        <div class="ad-note" v-if="checkDetailRow.lossTodo === 'PENDING'">盘亏项已生成待处置待办，请核实后在列表补充关联处置单号；盘亏明细未绑定具体资产卡片，系统不自动伪造报废单。</div>
        <a-space :size="8" style="margin-top:12px">
          <a-button v-if="userStore.can('asset:check:edit') && checkDetailRow.status === '已驳回'" @click="resubmitCheck(checkDetailRow)">修改重提</a-button>
          <a-button v-if="userStore.can('asset:check:finance-retry') && checkDetailRow.status === '处理失败'" @click="retryCheck(checkDetailRow)">{{ userStore.permName('asset:check:finance-retry', '重试处理') }}</a-button>
          <a-button v-if="userStore.can('asset:check:delete') && checkDetailRow.canDelete" danger @click="removeCheck(checkDetailRow)">{{ userStore.permName('asset:check:delete', '删除') }}</a-button>
        </a-space>
      </template>
    </a-drawer>

    <!-- 折旧单详情抽屉：基本信息 + 凭证闭环 -->
    <a-drawer v-model:open="depDetailOpen" title="折旧单详情" placement="right"
              :width="isMobile ? '100%' : 680" :footer="null" destroy-on-close>
      <template v-if="depDetailRow">
        <a-descriptions :column="2" bordered size="small" title="基本信息">
          <a-descriptions-item label="资产编号">{{ depDetailRow.cardNo }}</a-descriptions-item>
          <a-descriptions-item label="资产名称">{{ depDetailRow.assetName }}</a-descriptions-item>
          <a-descriptions-item label="规格型号">{{ depDetailRow.spec || '—' }}</a-descriptions-item>
          <a-descriptions-item label="会计期间">{{ depDetailRow.period }}</a-descriptions-item>
          <a-descriptions-item label="原值">{{ depDetailRow.originalValue }}</a-descriptions-item>
          <a-descriptions-item label="残值率">{{ depDetailRow.residualRate }}%</a-descriptions-item>
          <a-descriptions-item label="折旧年限">{{ depDetailRow.depMonths }} 月</a-descriptions-item>
          <a-descriptions-item label="本期折旧">{{ depDetailRow.monthDep }}</a-descriptions-item>
          <a-descriptions-item label="折旧科目">{{ depDetailRow.subject }}</a-descriptions-item>
          <a-descriptions-item label="成本中心">{{ costCenterName(depDetailRow.costCenter) }}</a-descriptions-item>
        </a-descriptions>

        <a-divider orientation="left">凭证闭环</a-divider>
        <a-descriptions :column="1" bordered size="small">
          <a-descriptions-item label="状态"><a-tag :color="depDetailRow.status === '已过账' ? 'green' : depDetailRow.status === '财务处理失败' ? 'red' : 'processing'">{{ depDetailRow.status }}</a-tag></a-descriptions-item>
          <a-descriptions-item label="计提凭证">{{ depDetailRow.voucherNo || '—' }}</a-descriptions-item>
          <a-descriptions-item label="处理状态">{{ financeStatusName(depDetailRow.financeStatus) }}</a-descriptions-item>
          <a-descriptions-item label="重试次数">{{ depDetailRow.financeRetryCount }}</a-descriptions-item>
          <a-descriptions-item label="失败原因"><span class="ad-error">{{ depDetailRow.financeError || '—' }}</span></a-descriptions-item>
        </a-descriptions>
        <div class="ad-note">计提凭证按「累计折旧」科目入账，不进财务固定资产原值口径，避免重复计提污染原值。</div>
        <a-space :size="8" style="margin-top:12px">
          <a-button v-if="userStore.can('asset:depreciation:edit') && depDetailRow.status === '已驳回'" @click="resubmitDep(depDetailRow)">修改重提</a-button>
          <a-button v-if="userStore.can('asset:depreciation:finance-retry') && depDetailRow.status === '财务处理失败'" @click="retryDep(depDetailRow)">{{ userStore.permName('asset:depreciation:finance-retry', '重试凭证') }}</a-button>
          <a-button v-if="userStore.can('asset:depreciation:delete') && depDetailRow.canDelete" danger @click="removeDep(depDetailRow)">{{ userStore.permName('asset:depreciation:delete', '删除') }}</a-button>
        </a-space>
      </template>
    </a-drawer>

    <!-- 报废单详情抽屉：基本信息 + 财务闭环 -->
    <a-drawer v-model:open="disposeDetailOpen" title="报废单详情" placement="right"
              :width="isMobile ? '100%' : 680" :footer="null" destroy-on-close>
      <template v-if="disposeDetailRow">
        <a-descriptions :column="2" bordered size="small" title="基本信息">
          <a-descriptions-item label="处置单号">{{ disposeDetailRow.disposeNo }}</a-descriptions-item>
          <a-descriptions-item label="状态"><a-tag :color="disposeDetailRow.status === '已处置' ? 'green' : disposeDetailRow.status === '财务处理失败' ? 'red' : 'processing'">{{ disposeDetailRow.status }}</a-tag></a-descriptions-item>
          <a-descriptions-item label="资产编号">{{ disposeDetailRow.cardNo }}</a-descriptions-item>
          <a-descriptions-item label="资产名称">{{ disposeDetailRow.assetName }}</a-descriptions-item>
          <a-descriptions-item label="规格型号">{{ disposeDetailRow.spec || '—' }}</a-descriptions-item>
          <a-descriptions-item label="处置方式">{{ disposeDetailRow.method }}</a-descriptions-item>
          <a-descriptions-item label="原值">{{ yuan(disposeDetailRow.originalValue) }}</a-descriptions-item>
          <a-descriptions-item label="累计折旧">{{ yuan(disposeDetailRow.accumDep) }}</a-descriptions-item>
          <a-descriptions-item label="净值">{{ yuan(disposeDetailRow.netValue) }}</a-descriptions-item>
          <a-descriptions-item label="成本中心">{{ costCenterName(disposeDetailRow.costCenter) }}</a-descriptions-item>
          <a-descriptions-item label="报废原因" :span="2">{{ disposeDetailRow.reason }}</a-descriptions-item>
          <a-descriptions-item label="申请日期">{{ disposeDetailRow.applyDate }}</a-descriptions-item>
          <a-descriptions-item label="来源盘点单">{{ disposeDetailRow.checkNo || '—' }}</a-descriptions-item>
        </a-descriptions>

        <a-divider orientation="left">财务闭环</a-divider>
        <a-descriptions :column="2" bordered size="small">
          <a-descriptions-item label="财务状态">
            <a-tag :color="disposeDetailRow.financeStatus === 'SUCCESS' || disposeDetailRow.financeStatus === 'HISTORICAL' ? 'green' : disposeDetailRow.financeStatus === 'FAILED' ? 'red' : 'processing'">
              {{ ({ NONE: '未开始', PENDING: '处理中', SUCCESS: '已完成', FAILED: '处理失败', HISTORICAL: '历史数据' } as Record<string,string>)[disposeDetailRow.financeStatus] || disposeDetailRow.financeStatus }}
            </a-tag>
          </a-descriptions-item>
          <a-descriptions-item label="预算年度">{{ disposeDetailRow.budgetYear || '—' }}</a-descriptions-item>
          <a-descriptions-item label="核销凭证">
            <a v-if="disposeDetailRow.writeOffVoucherNo && userStore.can('asset:dispose:list:writeoff-voucher')" @click="message.info('核销凭证 ' + disposeDetailRow.writeOffVoucherNo)">{{ disposeDetailRow.writeOffVoucherNo }}</a>
            <span v-else>{{ disposeDetailRow.writeOffVoucherNo || '待生成' }}</span>
          </a-descriptions-item>
          <a-descriptions-item label="清理凭证">{{ disposeDetailRow.clearingVoucherNo || disposeDetailRow.clearVoucherNo || '待生成' }}</a-descriptions-item>
          <a-descriptions-item label="固定资产核销">{{ yuan(disposeDetailRow.writeOffAmount) }}</a-descriptions-item>
          <a-descriptions-item label="释放预算">{{ yuan(disposeDetailRow.releasedBudget) }}</a-descriptions-item>
          <a-descriptions-item v-if="disposeDetailRow.financeError" label="失败原因" :span="2">
            <span class="ad-error">{{ disposeDetailRow.financeError }}</span>
          </a-descriptions-item>
        </a-descriptions>
        <a-space style="margin-top:16px">
          <a-popconfirm v-if="userStore.can('asset:dispose:delete') && disposeDetailRow.canDelete" title="确定删除该报废单？" @confirm="removeDispose(disposeDetailRow)">
            <a-button danger size="small">删除</a-button>
          </a-popconfirm>
          <a-button v-if="userStore.can('asset:dispose:finance-retry') && disposeDetailRow.rawStatus === 'FINANCE_FAILED'"
                    type="primary" size="small" @click="retryDisposeFinance(disposeDetailRow)">重试财务</a-button>
          <a-button v-if="disposeDetailRow.rawStatus === 'REJECTED' && disposeDetailRow.canDelete"
                    type="primary" size="small" @click="resubmitDispose(disposeDetailRow)">修改重提</a-button>
        </a-space>
      </template>
    </a-drawer>

    <EntityPickerModal v-model:open="docAssetPickerOpen" title="选择资产编号" :columns="useAssetColumns"
                       row-key="assetNo" :initial-value="docForm.cardNo" initial-match-key="assetNo"
                       placeholder="资产编号 / 资产名称 / 规格型号" :load="loadDisposeAssetPicker"
                       @confirm="onDocAssetPicked" />
    <EntityPickerModal v-model:open="checkPersonPickerOpen" title="选择盘点人" :columns="usePersonColumns"
                       row-key="empNo" :initial-value="docForm.checker" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadUsePersonPicker"
                       @confirm="onCheckPersonPicked" />
    <EntityPickerModal v-model:open="checkOrgPickerOpen" title="选择盘点目标组织" :columns="checkOrgColumns"
                       row-key="id" :initial-value="docForm.checkOrgName" initial-match-key="name"
                       placeholder="组织编码 / 组织名称" :load="loadCheckOrgPicker"
                       @confirm="onCheckOrgPicked" />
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
.ad-error { color: var(--danger, #cf1322); }
.ad-mono { font-family: 'JetBrains Mono', monospace; font-size: .92em; }
.ad-full { width: 100%; }
.dep-form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); column-gap: 16px; }
.pick-input { cursor: pointer; }
.pick-input :deep(input) { cursor: pointer; }
.ad-up { color: #f5222d; }
.ad-alert { margin-bottom: 12px; }
.ad-alert-wrap { padding-top: 0; padding-bottom: 0; }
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
/* 资产名称与副信息同排展示，空副信息不占位，保证表格行高与平台其他模块一致（54px） */
.ad-cell-main { font-size: 12px; font-weight: 500; color: var(--text-base); }
.ad-cell-sub { font-size: 11px; color: var(--muted); }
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
.ad-approval-action { margin-top: 14px; display: flex; justify-content: flex-end; }
/* 调拨：原保管人名下资产多选区 */
.transfer-assets { border: 1px solid var(--border-subtle); border-radius: 8px; padding: 12px; background: var(--panel-bg); }
.transfer-assets-bar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 10px; }
.transfer-assets-empty { padding: 20px 12px; text-align: center; border: 1px dashed var(--border-subtle); border-radius: 8px; font-size: 12px; }
.ad-reuse-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; }
.ad-reuse-body { display: flex; flex-direction: column; gap: 6px; }
.ad-reuse-body b { font-size: 13px; color: var(--brand); }
.ad-reuse-body span { font-size: 12px; color: var(--text-base); line-height: 1.6; }
.ad-reuse-body code { font-size: 11px; color: var(--muted); background: var(--code-bg); padding: 3px 6px; border-radius: 4px; }
.ad-voucher-head { margin: 16px 0 8px; font-size: 13px; font-weight: 600; }
.ad-voucher-list { display: flex; flex-direction: column; gap: 8px; max-height: 260px; overflow: auto; }
.ad-voucher-item { display: flex; align-items: center; gap: 10px; padding: 8px 12px; background: var(--code-bg); border: 1px solid var(--border-subtle); border-radius: 6px; }
.ad-voucher-idx { flex: 0 0 22px; height: 22px; line-height: 22px; text-align: center; border-radius: 50%; background: rgba(47,84,235,.12); color: var(--brand); font-size: 12px; font-weight: 600; }
.ad-voucher-no { font-size: 13px; word-break: break-all; }
/* 空态铺满内容区 + 分页固定右下角（设计视图所有列表统一口径）。
   列表 section 走 .ft-bottom 弹性铺满；空态用 height:100% 填满表格容器，不再用固定
   calc(100vh - 250px)——后者叠加 tabs/toolbar 后会超出 .ft-page 可用高度产生整页滚动条。 */
.asset-design .ft-scroll.ft-bottom :deep(.ant-table-placeholder) { min-height: 0; }
.asset-design .ft-scroll.ft-bottom :deep(.ant-table-placeholder > td) { height: 100%; min-height: 200px; padding: 0; vertical-align: middle; }
.asset-design :deep(.ant-table-placeholder .ant-empty) { margin: 0; }
.asset-design :deep(.ant-table-pagination.ant-pagination) { position: sticky; bottom: 0; z-index: 5; margin: 8px 0 0; padding: 10px 0 0; background: var(--panel-bg); }

@media (max-width: 1200px) { .ad-stats { grid-template-columns: repeat(2, 1fr); } .ad-grid-2, .ad-reuse-grid { grid-template-columns: 1fr; } }
</style>
