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
  sn: string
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
export const costCenters = [
  { code: 'polaris', name: '北极星科技（集团总部）' },
  { code: 'manufacture', name: '北极星智造（子公司）' }
]
export const orgs: string[] = []

export const assetCards = reactive<any[]>([])
export const acceptanceRows = reactive<any[]>([])
export const inboundRows = reactive<any[]>([])
export const useRows = reactive<any[]>([])
export const transferRows = reactive<any[]>([])
export const repairRows = reactive<any[]>([])
export const checkRows = reactive<any[]>([])
export const depRows = reactive<any[]>([])
export const disposeRows = reactive<any[]>([])
export const consumables = reactive<any[]>([])
export const categoryStats = reactive<any[]>([])

export const closedLoopSteps = [
  { key: 'accept', title: '合同验收', owner: '北极星契·合同平台', detail: '验收单是资产入库的唯一来源', to: 'contract' },
  { key: 'inbound', title: '资产入库', owner: '北极星仓·资产中心', detail: '验收单生成入库单与资产卡片', to: 'asset-inbound' },
  { key: 'dep', title: '折旧凭证', owner: '北极星账·财务中心', detail: '资产中心计算折旧明细，财务生成凭证', to: 'asset-depreciation' },
  { key: 'dispose', title: '报废清理', owner: '北极星仓·资产中心', detail: '报废审批通过后转清理并释放预算', to: 'asset-dispose' },
  { key: 'reconcile', title: '账实核对', owner: '北极星账·财务中心', detail: '在账原值对核销后固定资产科目，容差 0.01 元、不阻断结账', to: 'asset-reconcile' }
]

export const assetStats = reactive({
  total: 0, originalValue: 0, inBookOriginalValue: 0, netValue: 0, inUse: 0, inStock: 0,
  repairing: 0, toDispose: 0, lowStock: 0
})
export const reconcileStats = reactive({
  period: '', ledgerGross: 0, financeGross: 0, financeWriteOff: 0,
  clearingNet: 0, diffAmount: 0, status: '', remark: '', hasData: false
})

const CATEGORY: Record<string, AssetCategory> = {
  IT_EQUIPMENT: '电子设备', OFFICE: '办公设备', FURNITURE: '办公设备',
  NETWORK: '网络设备', NETWORK_EQUIPMENT: '网络设备', SPECIAL: '专用设备'
}
const STATUS: Record<string, AssetStatus> = {
  IDLE: '在库', IN_USE: '在用', REPAIR: '维修中', DISPOSED: '已报废'
}
const DOC_STATUS: Record<string, string> = {
  INBOUNDED: '已入库', IN_USE: '领用中', RETURNED: '已归还', DONE: '完成',
  WAITING: '待处理', DRAFT: '草稿', DISPOSED: '已处置', REPAIRING: '维修中'
}

function categoryOf(code?: string): AssetCategory {
  return CATEGORY[String(code || '')] || '专用设备'
}
function statusOf(code?: string): AssetStatus {
  return STATUS[String(code || '')] || '在库'
}
function docStatusOf(code?: string): string {
  return DOC_STATUS[String(code || '')] || '待处理'
}
function replace(list: any[], rows: any[]) {
  list.splice(0, list.length, ...rows)
}
async function safeGet<T>(path: string, params?: Record<string, unknown>): Promise<T | null> {
  try { return await get<T>(path, params) as unknown as T } catch { return null }
}
function yuanNumber(v: unknown): number {
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}

/** 拉取真实台账数据并写入设计稿同款视图的数据源。 */
export async function bootstrapAssetData(): Promise<void> {
  const [cardPage, inboundPage, usePage, transferPage, repairPage, checkPage, depPage, disposePage, consumablePage, reconcilePage] = await Promise.all([
    safeGet<any>('/api/asset/cards', { current: 1, size: 200 }),
    safeGet<any>('/api/asset/inbounds', { current: 1, size: 200 }),
    safeGet<any>('/api/asset/uses', { current: 1, size: 200 }),
    safeGet<any>('/api/asset/transfers', { current: 1, size: 200 }),
    safeGet<any>('/api/asset/repairs', { current: 1, size: 200 }),
    safeGet<any>('/api/asset/checks', { current: 1, size: 200 }),
    safeGet<any>('/api/asset/depreciations', { current: 1, size: 200 }),
    safeGet<any>('/api/asset/disposes', { current: 1, size: 200 }),
    safeGet<any>('/api/asset/consumables', { current: 1, size: 200 }),
    safeGet<any>('/api/asset/reconcile', { current: 1, size: 1 })
  ])

  if (cardPage?.records) {
    const rows = (cardPage.records as any[]).map((row) => {
      const original = yuanNumber(row.originalValue)
      const status = statusOf(row.status)
      return {
        id: row.id,
        cardNo: row.assetNo || row.cardNo || '',
        name: row.name || '',
        category: categoryOf(row.category),
        spec: row.spec || '',
        brand: row.brand || '',
        sn: row.serialNo || row.sn || '',
        status,
        qty: Number(row.qty || 1),
        unit: row.unit || '台',
        originalValue: original,
        residualRate: Number(row.residualRate || 5),
        depMonths: Number(row.depMonths || 60),
        depMethod: '年限平均法',
        useStartDate: row.useStartDate || '',
        depTaken: Number(row.depTaken || 0),
        org: row.orgName || row.deptName || '',
        costCenter: row.costCenter || '',
        dept: row.deptName || '',
        custodian: row.custodian || '',
        location: row.location || '',
        sourceType: row.acceptNo ? '采购入库' : '历史迁移',
        contractNo: row.contractNo,
        acceptNo: row.acceptNo,
        supplier: row.supplierName,
        apNo: row.apNo,
        voucherNo: row.voucherNo,
        depVoucherNo: row.depVoucherNo,
        approvalInstanceId: row.approvalInstanceId,
        budgetOccupied: original,
        budgetReleased: yuanNumber(row.releasedBudget)
      }
    })
    replace(assetCards, rows)
    replace(acceptanceRows, rows.filter((r) => r.acceptNo).map((r) => ({
      no: r.acceptNo, contractNo: r.contractNo, contractName: r.contractNo || '',
      itemId: r.id, itemName: r.name, spec: r.spec, unit: r.unit,
      qty: r.qty, amount: r.originalValue, acceptDate: r.useStartDate,
      apNo: r.apNo || '', voucherNo: r.voucherNo || ''
    })))
    Object.assign(assetStats, {
      total: rows.length,
      originalValue: rows.reduce((s, r) => s + r.originalValue, 0),
      inBookOriginalValue: rows.filter((r) => r.status !== '已报废').reduce((s, r) => s + r.originalValue, 0),
      netValue: rows.filter((r) => r.status !== '已报废').reduce((s, r) => {
        const months = r.depMonths > 0 ? r.depMonths : 60
        const net = r.originalValue - r.originalValue * (1 - r.residualRate / 100) / months * r.depTaken
        return s + Math.max(0, Math.round(net * 100) / 100)
      }, 0),
      inUse: rows.filter((r) => r.status === '在用').length,
      inStock: rows.filter((r) => r.status === '在库').length,
      repairing: rows.filter((r) => r.status === '维修中').length,
      toDispose: ((disposePage?.records as any[]) || []).filter(
        (r) => ['WAITING', 'PENDING', 'APPROVING'].includes(String(r.status || ''))
      ).length
    })
    replace(categoryStats, assetCategories.map((cat) => ({
      category: cat,
      count: rows.filter((r) => r.category === cat).length,
      value: rows.filter((r) => r.category === cat).reduce((s, r) => s + r.originalValue, 0)
    })))
  }

  if (inboundPage?.records) {
    replace(inboundRows, (inboundPage.records as any[]).map((row) => ({
      id: row.id,
      inboundNo: row.no || '',
      date: row.inboundDate || row.createdAt || '',
      sourceType: row.acceptNo ? '采购入库' : '历史迁移',
      contractNo: row.contractNo,
      acceptNo: row.acceptNo,
      supplier: row.supplierName,
      itemName: row.itemName || '',
      category: categoryOf(row.category),
      qty: Number(row.qty || 0),
      amount: yuanNumber(row.amount),
      cardNos: row.cardNos || row.cardNo || '',
      apNo: row.apNo,
      voucherNo: row.voucherNo,
      operator: row.operatorName || '',
      status: docStatusOf(row.status)
    })))
  }

  if (usePage?.records) {
    replace(useRows, (usePage.records as any[]).map((row) => ({
      id: row.id,
      useNo: row.no || '',
      kind: row.returnDate ? '归还' : '领用',
      cardNo: row.cardNo || '',
      assetName: row.assetName || '',
      applicant: row.applicantName || '',
      dept: row.deptName || '',
      org: row.orgName || row.deptName || '',
      useDate: row.useDate || '',
      expectReturn: row.expectReturn || '',
      approvalInstanceId: row.approvalInstanceId || '',
      purpose: row.purpose || '',
      status: docStatusOf(row.status)
    })))
  }

  if (transferPage?.records) {
    replace(transferRows, (transferPage.records as any[]).map((row) => ({
      id: row.id,
      transferNo: row.no || '',
      date: row.transferDate || row.createdAt || '',
      cardNo: row.cardNo || '',
      assetName: row.assetName || '',
      fromOrg: row.fromDept || '',
      fromCustodian: row.fromCustodian || '',
      toOrg: row.toDept || '',
      toCustodian: row.custodian || '',
      cc: `${row.fromCostCenter || '—'} → ${row.toCostCenter || '—'}`,
      status: docStatusOf(row.status)
    })))
  }

  if (repairPage?.records) {
    replace(repairRows, (repairPage.records as any[]).map((row) => ({
      id: row.id,
      repairNo: row.no || '',
      cardNo: row.cardNo || '',
      assetName: row.assetName || '',
      approvalInstanceId: row.approvalInstanceId || '',
      fault: row.fault || '',
      vendor: row.vendor || '',
      sendDate: row.sendDate || row.createdAt || '',
      expectBack: row.expectBack || '',
      cost: yuanNumber(row.amount),
      status: docStatusOf(row.status)
    })))
  }

  if (checkPage?.records) {
    replace(checkRows, (checkPage.records as any[]).map((row) => ({
      id: row.id,
      checkNo: row.no || '',
      date: row.checkDate || '',
      scope: row.scope || row.checkName || '',
      org: row.orgName || '',
      planCount: Number(row.planCount || 0),
      actualCount: Number(row.actualCount || 0),
      profitCount: Number(row.profitCount || 0),
      lossCount: Number(row.lossCount || 0),
      checker: row.checker || '',
      disposeNo: row.disposeNo || '',
      status: docStatusOf(row.status)
    })))
  }

  if (depPage?.records) {
    replace(depRows, (depPage.records as any[]).map((row) => ({
      id: row.id,
      cardNo: row.cardNo || '',
      assetName: row.assetName || '',
      period: row.period || '',
      originalValue: yuanNumber(row.originalValue),
      residualRate: Number(row.residualRate || 5),
      depMonths: Number(row.depMonths || 60),
      monthDep: yuanNumber(row.amount),
      accumDep: yuanNumber(row.accumDep),
      netValue: yuanNumber(row.netValue),
      costCenter: row.costCenter || '',
      subject: row.subject || '固定资产',
      voucherNo: row.voucherNo || ''
    })))
  }

  if (disposePage?.records) {
    replace(disposeRows, (disposePage.records as any[]).map((row) => ({
      id: row.id,
      disposeNo: row.no || '',
      cardNo: row.cardNo || '',
      assetName: row.assetName || '',
      originalValue: yuanNumber(row.originalValue),
      writeOffAmount: yuanNumber(row.writeOffAmount ?? row.releasedBudget),
      netValue: yuanNumber(row.netValue),
      method: row.method || '',
      reason: row.reason || '',
      applyDate: row.applyDate || row.createdAt || '',
      checkNo: row.sourceCheckNo || '',
      clearVoucherNo: row.voucherNo || '',
      releasedBudget: yuanNumber(row.releasedBudget),
      status: docStatusOf(row.status)
    })))
  }

  if (consumablePage?.records) {
    replace(consumables, (consumablePage.records as any[]).map((row) => ({
      id: row.id,
      name: row.name || '',
      unit: row.unit || '',
      stock: Number(row.stock || 0),
      threshold: Number(row.threshold || 0),
      amount: yuanNumber(row.amount),
      expenseNo: row.expenseNo || '',
      voucherNo: row.voucherNo || ''
    })))
    assetStats.lowStock = (consumablePage.records as any[]).filter(
      (row) => Number(row.stock || 0) < Number(row.threshold || 0)
    ).length
  }

  const rec = (reconcilePage?.records as any[] | undefined)?.[0]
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
