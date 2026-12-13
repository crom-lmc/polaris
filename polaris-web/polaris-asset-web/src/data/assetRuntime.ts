// 资产中心设计稿同款视图的线上数据适配层。
// 只保留设计稿需要的导出形状，数据全部来自资产中心真实接口，不内置演示数据。
import { reactive } from 'vue'
import { get } from '@/api/app'

export const DESIGN_DEMO = false

export type AssetStatus = '在库' | '在用' | '维修中' | '已报废'
export type AssetCategory = '电子设备' | '办公设备' | '网络设备' | '专用设备'
export type SourceType = '采购入库' | '历史迁移'

export interface AssetCard {
  id: string
  cardNo: string
  name: string
  category: AssetCategory
  spec: string
  brand: string
  status: AssetStatus
  qty: number
  unit: string
  originalValue: number
  residualRate: number
  depMonths: number
  depMethod: string
  useStartDate: string
  depTaken: number
  org: string
  costCenter: string
  dept: string
  custodian: string
  location: string
  sourceType: SourceType
  sourceNo?: string
  contractNo?: string
  acceptNo?: string
  supplier?: string
  apNo?: string
  voucherNo?: string
  depVoucherNo?: string
  approvalInstanceId?: string
  budgetOccupied?: number
  budgetReleased?: number
  fileIds?: string
}

export const statusColor: Record<string, string> = {
  '在库': 'blue', '在用': 'green', '维修中': 'orange', '已报废': 'default'
}
export const categoryColor: Record<string, string> = {
  '电子设备': '#2f54eb', '办公设备': '#13a8a8', '网络设备': '#7c5cff', '专用设备': '#e8a33d'
}
export const assetCategories: AssetCategory[] = ['电子设备', '办公设备', '网络设备', '专用设备']
// 成本中心复用 EHR 公司主体（GROUP/COMPANY 节点），不另建成本中心表。
export const costCenters = [
  { code: 'XC00010001', name: '星辰科技（西安）有限公司' },
  { code: 'XC00010002', name: '星辰科技（北京）有限公司' },
  { code: 'XC00010006', name: '星辰科技（上海）有限公司' },
  { code: 'XC00010007', name: '星辰科技（广州）有限公司' },
  { code: 'XC0001', name: '晨星科技集团' }
]
export const orgs: string[] = []

// 兼容原有导出：列表页数据由 serverList 从后端真分页拉取后写入这些数组，
// 仅作为「详情/联动」的当前页缓存；概览统计不再依赖它们，改由 dashboard 全量聚合。
export const assetCards = reactive<any[]>([])
export const acceptanceRows = reactive<any[]>([])
export const inboundRows = reactive<any[]>([])
export const useRows = reactive<any[]>([])
export const transferRows = reactive<any[]>([])
export const checkRows = reactive<any[]>([])
export const depRows = reactive<any[]>([])
export const disposeRows = reactive<any[]>([])
export const consumables = reactive<any[]>([])
export const categoryStats = reactive<any[]>([])
export const costCenterRows = reactive<any[]>([])

export const closedLoopSteps = [
  { key: 'accept', title: '合同验收', owner: '北极星契·合同平台', detail: '验收单是资产入库的唯一来源', to: 'contract' },
  { key: 'inbound', title: '资产入库', owner: '北极星仓·资产中心', detail: '验收单生成入库单与资产卡片', to: 'asset-inbound' },
  { key: 'dep', title: '折旧凭证', owner: '北极星账·财务中心', detail: '资产中心计算折旧明细，财务生成凭证', to: 'asset-depreciation' },
  { key: 'dispose', title: '报废清理', owner: '北极星仓·资产中心', detail: '报废审批通过后转清理并释放预算', to: 'asset-dispose' },
  { key: 'reconcile', title: '账实核对', owner: '北极星账·财务中心', detail: '在账原值对核销后固定资产科目，容差 0.01 元、不阻断结账', to: 'asset-reconcile' }
]

export const assetStats = reactive({
  total: 0, originalValue: 0, inBookOriginalValue: 0, netValue: 0, inUse: 0, inStock: 0,
  repairing: 0, toDispose: 0, lowStock: 0, releasedBudget: 0
})
export const reconcileStats = reactive({
  period: '', ledgerGross: 0, financeGross: 0, financeWriteOff: 0,
  clearingNet: 0, diffAmount: 0, status: '', remark: '', hasData: false
})

const CATEGORY: Record<string, AssetCategory> = {
  IT_EQUIPMENT: '电子设备', 'IT设备': '电子设备', '电子设备': '电子设备',
  OFFICE: '办公设备', '办公设备': '办公设备', FURNITURE: '办公设备',
  NETWORK: '网络设备', NETWORK_EQUIPMENT: '网络设备', '网络设备': '网络设备',
  SPECIAL: '专用设备', '专用设备': '专用设备'
}
const STATUS: Record<string, AssetStatus> = {
  IDLE: '在库', IN_USE: '在用', REPAIR: '维修中', DISPOSED: '已报废'
}
const DOC_STATUS: Record<string, string> = {
  INBOUNDED: '已入库', IN_USE: '已领用', RETURNED: '已归还', DONE: '完成',
  WAITING: '待处理', DRAFT: '草稿', DISPOSED: '已处置', REPAIRING: '维修中',
  APPROVING: '审批中', APPROVED: '已通过', REJECTED: '已驳回', CANCELLED: '已取消',
  PROCESSING: '处理中', COMPLETED: '完成', EDITING: '编辑中',
  FINANCE_PROCESSING: '凭证处理中', FINANCE_FAILED: '财务处理失败',
  POSTED: '已过账'
}
const CHECK_STATUS: Record<string, string> = {
  PROCESSING: '进行中', RECHECK: '待复盘', DONE: '已完成',
  DRAFT: '草稿', EDITING: '编辑中', APPROVING: '审批中', REJECTED: '已驳回',
  FINANCE_PROCESSING: '盘点处理中', FINANCE_FAILED: '处理失败'
}
const TRANSFER_STATUS: Record<string, string> = {
  WAITING: '待接收', CONFIRMED: '已接收'
}
/** 报废方式：历史造数写 SCRAP，后端实体口径为中文「报废/变卖」，展示时统一归一。 */
const DISPOSE_METHOD: Record<string, string> = {
  SCRAP: '报废', SELL: '变卖', SALE: '变卖', '报废': '报废', '变卖': '变卖'
}
function disposeMethodOf(code?: string): string {
  const raw = String(code || '')
  return DISPOSE_METHOD[raw] || raw
}

function checkStatusOf(code?: string): string { return CHECK_STATUS[String(code || '')] || docStatusOf(code) }
function transferStatusOf(code?: string): string { return TRANSFER_STATUS[String(code || '')] || docStatusOf(code) }
function categoryOf(code?: string): AssetCategory { return CATEGORY[String(code || '')] || '专用设备' }
function statusOf(code?: string): AssetStatus { return STATUS[String(code || '')] || '在库' }
function docStatusOf(code?: string): string { return DOC_STATUS[String(code || '')] || '待处理' }
/** 组织编码向上归到最近的公司主体，作为成本中心。 */
export function costCenterOf(code?: string): string {
  const org = String(code || '')
  if (!org) return ''
  const company = costCenters.find(c => c.code !== 'XC0001' && (org === c.code || org.startsWith(c.code + '0')))
  return company ? company.code : (org.startsWith('XC0001') ? 'XC0001' : '')
}
function orgNameOf(code?: string): string {
  const center = costCenters.find(c => c.code === costCenterOf(code))
  return center ? center.name : ''
}
function yuanNumber(v: unknown): number {
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}

// ---------- 后端行 -> 视图行映射（供 serverList 复用） ----------
export function mapCard(row: any) {
  const original = yuanNumber(row.originalValue)
  return {
    id: row.id,
    cardNo: row.assetNo || row.cardNo || '',
    name: row.name || '',
    category: categoryOf(row.category),
    spec: row.spec || '',
    brand: row.brand || '',
    status: statusOf(row.status),
    qty: Number(row.qty || 1),
    unit: row.unit || '台',
    originalValue: original,
    residualRate: Number(row.residualRate || 5),
    depMonths: Number(row.depMonths || 60),
    depMethod: '年限平均法',
    useStartDate: row.useStartDate || '',
    depTaken: Number(row.depTaken || 0),
    org: row.orgName || row.deptName || orgNameOf(row.orgCode),
    costCenter: row.costCenter || costCenterOf(row.orgCode),
    dept: row.deptName || '',
    custodian: row.custodian || '',
    location: row.location || '',
    sourceType: (row.acceptNo ? '采购入库' : '历史迁移') as SourceType,
    sourceNo: row.sourceNo || '',
    contractNo: row.contractNo,
    acceptNo: row.acceptNo,
    apNo: row.apNo,
    voucherNo: row.voucherNo,
    depVoucherNo: row.depVoucherNo,
    approvalInstanceId: row.approvalInstanceId,
    budgetOccupied: original,
    budgetReleased: yuanNumber(row.releasedBudget)
  }
}

export function mapInbound(row: any) {
  return {
    id: row.id,
    inboundNo: row.no || '',
    date: row.inboundDate || row.createdAt || '',
    sourceType: (row.acceptNo ? '采购入库' : '历史迁移') as SourceType,
    contractNo: row.contractNo,
    acceptNo: row.acceptNo,
    supplier: row.supplierName,
    itemName: row.itemName || '',
    category: categoryOf(row.category),
    qty: Number(row.qty || 0),
    amount: yuanNumber(row.amount),
    cardNos: row.cardNos || row.cardNo || '',
    apNo: row.apNo,
    voucherNo: row.voucherNo || '',
    operator: row.operatorName || '',
    status: docStatusOf(row.status)
  }
}

export function mapUse(row: any) {
  return {
    id: row.id,
    useNo: row.no || '',
    kind: row.kind || (row.returnDate ? '归还' : '领用'),
    cardNo: row.cardNo || '',
    assetName: row.assetName || '',
    applicant: row.applicantName || '',
    dept: row.deptName || '',
    org: row.orgName || row.deptName || '',
    useDate: row.useDate || '',
    expectReturn: row.expectReturnDate || row.expectReturn || '',
    approvalInstanceId: row.approvalInstanceId || '',
    purpose: row.purpose || '',
    remark: row.remark || '',
    status: docStatusOf(row.status)
  }
}

export function mapTransfer(row: any) {
  return {
    id: row.id,
    transferNo: row.no || '',
    date: row.transferDate || row.createdAt || '',
    cardNo: row.cardNo || '',
    assetName: row.assetName || '',
    fromOrg: row.fromDept || '',
    fromCustodian: row.fromCustodian || '',
    toOrg: row.toDept || '',
    toCustodian: row.custodian || '',
    fromCostCenter: row.fromCostCenter || '',
    toCostCenter: row.toCostCenter || '',
    orgName: row.orgName || '',
    status: transferStatusOf(row.status),
    raw: row
  }
}

export function mapCheck(row: any) {
  return {
    id: row.id,
    checkNo: row.no || '',
    date: row.checkDate || '',
    scope: row.scope || row.checkName || '',
    org: row.orgName || (row.orgCode ? (costCenters.find(c => c.code === row.orgCode)?.name || row.orgCode) : ''),
    planCount: Number(row.planCount || 0),
    actualCount: Number(row.actualCount || 0),
    profitCount: Number(row.profitCount || 0),
    lossCount: Number(row.lossCount || 0),
    checker: row.checker || '',
    disposeNo: row.disposeNo || '',
    status: checkStatusOf(row.status),
    financeStatus: row.financeStatus || 'NONE',
    financeError: row.financeError || '',
    financeRetryCount: Number(row.financeRetryCount || 0),
    lossTodo: row.lossTodo || 'NONE',
    approvalInstanceId: row.approvalInstanceId || '',
    applicantId: row.applicantId || '',
    applicantName: row.applicantName || row.checker || '',
    canDelete: row.canDelete === true,
    _raw: row
  }
}

export function mapDepreciation(row: any) {
  const original = yuanNumber(row.originalValue)
  const monthDep = yuanNumber(row.amount)
  const rate = Number(row.residualRate || 5)
  // 明细表只存本月折旧；累计按「期间距 2022-01 的月数 × 月折旧」推导，
  // 残值上限 5%，与一期 60 月/残值 5% 口径一致（造数按月连续计提）。
  const m = /^(\d{4})-(\d{2})/.exec(String(row.period || ''))
  const takenMonths = m ? Math.max(0, (Number(m[1]) - 2022) * 12 + Number(m[2])) : 0
  const accumDep = Math.round(Math.min(takenMonths * monthDep, original * (1 - rate / 100)) * 100) / 100
  const netValue = Math.max(0, Math.round((original - accumDep) * 100) / 100)
  return {
    id: row.id,
    cardNo: row.cardNo || '',
    assetName: row.assetName || '',
    period: row.period || '',
    originalValue: original,
    residualRate: rate,
    depMonths: Number(row.depMonths || 60),
    monthDep,
    accumDep,
    netValue,
    costCenter: row.costCenter || '',
    subject: row.subject || '固定资产',
    voucherNo: row.voucherNo || '',
    status: docStatusOf(row.status || 'POSTED'),
    financeStatus: row.financeStatus || 'NONE',
    financeError: row.financeError || '',
    financeRetryCount: Number(row.financeRetryCount || 0),
    approvalInstanceId: row.approvalInstanceId || '',
    applicantId: row.applicantId || '',
    applicantName: row.applicantName || '',
    canDelete: row.canDelete === true,
    _raw: row
  }
}

export function mapDispose(row: any) {
  const original = yuanNumber(row.originalValue)
  const net = yuanNumber(row.netValue ?? row.amount ?? original)
  return {
    id: row.id,
    disposeNo: row.no || '',
    cardNo: row.cardNo || '',
    assetName: row.assetName || '',
    spec: row.spec || '',
    originalValue: original,
    accumDep: yuanNumber(row.accumDep),
    writeOffAmount: yuanNumber(row.writeOffAmount ?? row.releasedBudget),
    netValue: net,
    method: disposeMethodOf(row.method),
    reason: row.reason || '',
    applyDate: row.applyDate || row.createdAt || '',
    checkNo: row.sourceCheckNo || '',
    clearVoucherNo: row.voucherNo || '',
    releasedBudget: yuanNumber(row.releasedBudget),
    status: docStatusOf(row.status),
    rawStatus: row.status || '',
    financeStatus: row.financeStatus || 'NONE',
    financeError: row.financeError || '',
    financeRetryCount: Number(row.financeRetryCount || 0),
    writeOffVoucherNo: row.writeOffVoucherNo || '',
    clearingVoucherNo: row.clearingVoucherNo || '',
    budgetYear: row.budgetYear || 0,
    dept: row.dept || '',
    approvalInstanceId: row.approvalInstanceId || '',
    canDelete: row.canDelete === true
  }
}

export function mapConsumable(row: any) {
  const consumableCategory: Record<string, string> = { OFFICE_SUPPLY: '办公用品', IT_SUPPLY: 'IT 耗材' }
  return {
    id: row.id,
    name: row.name || '',
    category: consumableCategory[String(row.category || '')] || row.category || '',
    spec: row.spec || '',
    unit: row.unit || '',
    stock: Number(row.stock || 0),
    threshold: Number(row.threshold || 0)
  }
}

/** 概览统计 + 账实核对：全部走后端聚合，不受列表分页 size 影响。 */
export async function bootstrapAssetData(): Promise<void> {
  const [stats, reconcile, inboundSample] = await Promise.all([
    safeGet<any>('/api/asset/dashboard'),
    safeGet<any>('/api/asset/reconcile', { current: 1, size: 1 }),
    safeGet<any>('/api/asset/inbounds', { current: 1, size: 20 })
  ])
  if (stats) {
    Object.assign(assetStats, {
      total: Number(stats.cardCount || 0),
      originalValue: yuanNumber(stats.gross),
      inBookOriginalValue: yuanNumber(stats.inBookOriginalValue),
      netValue: yuanNumber(stats.netValue),
      inUse: Number(stats.inUse || 0),
      inStock: Number(stats.idle || 0),
      repairing: Number(stats.repairing || 0),
      toDispose: Number(stats.toDispose || 0),
      lowStock: Number(stats.lowStock || 0),
      releasedBudget: yuanNumber(stats.releasedBudget)
    })
    if (Array.isArray(stats.categoryStats)) {
      categoryStats.splice(0, categoryStats.length, ...stats.categoryStats.map((c: any) => ({
        category: c.category, count: Number(c.count || 0), value: yuanNumber(c.value)
      })))
    }
    if (Array.isArray(stats.costCenterStats)) {
      costCenterRows.splice(0, costCenterRows.length, ...stats.costCenterStats.map((c: any) => ({
        code: c.code, name: c.name, cards: Number(c.cards || 0), value: yuanNumber(c.value)
      })))
    }
  }
  // 概览「闭环单据追溯示例」：取带验收单号的入库单（一页样本即可，非分页列表）。
  if (inboundSample?.records) {
    const sample = (inboundSample.records as any[])
      .filter((r) => !!r.acceptNo)
      .map((r) => ({
        no: r.acceptNo, contractNo: r.contractNo || '', itemName: r.itemName || '',
        qty: Number(r.qty || 0), amount: yuanNumber(r.amount), apNo: r.apNo || '', voucherNo: r.voucherNo || ''
      }))
    acceptanceRows.splice(0, acceptanceRows.length, ...sample)
  }
  const rec = (reconcile?.records as any[] | undefined)?.[0]
  Object.assign(reconcileStats, rec ? {
    period: rec.period || '',
    ledgerGross: yuanNumber(rec.ledgerGross ?? rec.ledgerTotal),
    financeGross: yuanNumber(rec.financeGross),
    financeWriteOff: yuanNumber(rec.financeWriteOff),
    clearingNet: yuanNumber(rec.clearingNet),
    diffAmount: yuanNumber(rec.diffAmount),
    status: rec.status || '',
    remark: rec.remark || '',
    hasData: true
  } : {
    period: '', ledgerGross: 0, financeGross: 0, financeWriteOff: 0,
    clearingNet: 0, diffAmount: 0, status: '', remark: '', hasData: false
  })
}

async function safeGet<T>(path: string, params?: Record<string, unknown>): Promise<T | null> {
  try { return await get<T>(path, params) as unknown as T } catch { return null }
}
