import type { PageConfig } from './pages'

const cardStatus: Record<string, string> = { IDLE: '闲置', IN_USE: '使用中', REPAIR: '维修中', DISPOSED: '已处置' }
const docStatus: Record<string, string> = { INBOUNDED: '已入库', IN_USE: '领用中', RETURNED: '已归还', DRAFT: '草稿', DONE: '完成', WAITING: '待处理' }
const statusOptions = Object.entries(docStatus).map(([value, label]) => ({ value, label }))

export const assetPages: Record<string, PageConfig> = {
  cards: {
    key: 'cards', path: 'cards', title: '资产卡片', appCode: 'asset', searchPlaceholder: '资产编号/名称/保管人',
    columns: [
      { title: '资产编号', dataIndex: 'assetNo', width: 190 },
      { title: '资产名称', dataIndex: 'name', width: 180, ellipsis: true },
      { title: '分类', dataIndex: 'category', width: 120 },
      { title: '规格', dataIndex: 'spec', width: 160, ellipsis: true },
      { title: '原值', dataIndex: 'originalValue', width: 120 },
      { title: '使用部门', dataIndex: 'deptName', width: 130 },
      { title: '保管人', dataIndex: 'custodian', width: 110 },
      { title: '状态', dataIndex: 'status', width: 100, labels: cardStatus },
      { title: '来源验收单', dataIndex: 'acceptNo', width: 190 }
    ],
    fields: [
      { key: 'name', label: '资产名称', required: true },
      { key: 'category', label: '资产分类', type: 'select' as const, required: true, options: [
        { value: 'IT_EQUIPMENT', label: 'IT 设备' }, { value: 'OFFICE', label: '办公设备' }, { value: 'FURNITURE', label: '家具用具' }
      ] },
      { key: 'spec', label: '规格型号', required: true }, { key: 'unit', label: '单位', required: true },
      { key: 'originalValue', label: '原值', type: 'number' as const, required: true },
      { key: 'custodian', label: '保管人', type: 'person' as const, required: true, linkOrg: 'deptName' },
      { key: 'deptName', label: '使用部门', readonly: true, placeholder: '选择保管人后自动带出，不可修改' },
      { key: 'voucherNo', label: '固定资产凭证' }
    ],
    statusOptions: Object.entries(cardStatus).map(([value, label]) => ({ value, label })),
    createPerm: 'asset:card:edit', editPerm: 'asset:card:edit', editableStatuses: ['IDLE', 'IN_USE', 'REPAIR'],
    rowActions: [{ label: '详情', path: '', perm: 'asset:card:list', detail: true }],
    minWidth: 1300
  },
  inbounds: {
    key: 'inbounds', path: 'inbounds', title: '入库管理', appCode: 'asset', searchPlaceholder: '入库单/验收单/物品',
    columns: [
      { title: '入库单号', dataIndex: 'no', width: 190 },
      { title: '验收单号', dataIndex: 'acceptNo', width: 190 },
      { title: '合同号', dataIndex: 'contractNo', width: 170 },
      { title: '物品名称', dataIndex: 'itemName', width: 180, ellipsis: true },
      { title: '数量', dataIndex: 'qty', width: 90 },
      { title: '金额', dataIndex: 'amount', width: 120 },
      { title: '状态', dataIndex: 'status', width: 100, labels: docStatus }
    ],
    fields: [
      { key: 'acceptNo', label: '验收单号', required: true, placeholder: 'JD-yyyyMMdd-XXXXXX' },
      { key: 'contractNo', label: '合同号' },
      { key: 'itemName', label: '入库物品', required: true },
      { key: 'spec', label: '规格', required: true }, { key: 'unit', label: '单位', required: true },
      { key: 'qty', label: '数量', type: 'number' as const, required: true }, { key: 'amount', label: '金额', type: 'number' as const, required: true },
      { key: 'supplierName', label: '供应商' }
    ],
    createPerm: 'asset:inbound:edit', minWidth: 1040
  },
  uses: {
    key: 'uses', path: 'uses', title: '领用归还', appCode: 'asset', searchPlaceholder: '领用单/资产编号/领用人',
    columns: [
      { title: '领用单号', dataIndex: 'no', width: 190 },
      { title: '资产编号', dataIndex: 'cardNo', width: 190 },
      { title: '资产名称', dataIndex: 'assetName', width: 180, ellipsis: true },
      { title: '领用人', dataIndex: 'applicantName', width: 110 },
      { title: '使用部门', dataIndex: 'deptName', width: 130 },
      { title: '领用日期', dataIndex: 'useDate', width: 120 },
      { title: '归还日期', dataIndex: 'returnDate', width: 120 },
      { title: '状态', dataIndex: 'status', width: 100, labels: docStatus }
    ],
    fields: [
      { key: 'cardNo', label: '资产编号', type: 'asset' as const, required: true, placeholder: '点击选择资产编号' },
      { key: 'applicantName', label: '领用人', type: 'person' as const, required: true, linkOrg: 'deptName' },
      { key: 'deptName', label: '使用部门', readonly: true, placeholder: '选择领用人后自动带出，不可修改' },
      { key: 'useDate', label: '领用日期', type: 'date' as const, required: true, placeholder: 'yyyy-MM-dd' }
    ],
    statusOptions, createPerm: 'asset:use:edit', minWidth: 1140,
    rowActions: [
      { label: '归还', path: 'uses/{id}/return', perm: 'asset:use:edit', visibleStatuses: ['IN_USE'] }
    ]
  },
  consumables: {
    key: 'consumables', path: 'consumables', title: '低值易耗品', appCode: 'asset', searchPlaceholder: '物品名称/分类',
    columns: [
      { title: '物品名称', dataIndex: 'name', width: 180, ellipsis: true },
      { title: '分类', dataIndex: 'category', width: 130 },
      { title: '规格', dataIndex: 'spec', width: 150, ellipsis: true },
      { title: '单位', dataIndex: 'unit', width: 80 },
      { title: '库存', dataIndex: 'stock', width: 90 },
      { title: '预警阈值', dataIndex: 'threshold', width: 100 }
    ],
    fields: [
      { key: 'name', label: '物品名称', required: true },
      { key: 'category', label: '分类', type: 'select' as const, required: true, options: [
        { value: 'OFFICE_SUPPLY', label: '办公用品' }, { value: 'IT_SUPPLY', label: 'IT 耗材' }
      ] },
      { key: 'spec', label: '规格', required: true }, { key: 'unit', label: '单位', required: true },
      { key: 'stock', label: '库存', type: 'number' as const, required: true }, { key: 'threshold', label: '预警阈值', type: 'number' as const }
    ],
    createPerm: 'asset:consumable:edit', editPerm: 'asset:consumable:edit', minWidth: 730
  },
  consumableOuts: {
    key: 'consumableOuts', path: 'consumable-outs', title: '领用出库', appCode: 'asset', searchPlaceholder: '出库单/物品/费用单',
    columns: [
      { title: '出库单号', dataIndex: 'no', width: 190 },
      { title: '物品', dataIndex: 'itemName', width: 180, ellipsis: true },
      { title: '数量', dataIndex: 'qty', width: 90 },
      { title: '领用人', dataIndex: 'applicantName', width: 110 },
      { title: '费用单号', dataIndex: 'expenseNo', width: 190 },
      { title: '费用凭证', dataIndex: 'voucherNo', width: 190 }
    ],
    fields: [
      { key: 'itemId', label: '物品名称', type: 'consumable' as const, required: true, placeholder: '点击选择物品' },
      { key: 'qty', label: '数量', type: 'number' as const, required: true },
      { key: 'applicantName', label: '领用人', type: 'person' as const, required: true, linkOrg: 'deptName' },
      { key: 'deptName', label: '使用部门', readonly: true, placeholder: '选择领用人后自动带出，不可修改' }
    ],
    createPerm: 'asset:consumable:edit', minWidth: 850
  },
  transfers: {
    key: 'transfers', path: 'transfers', title: '调拨管理', appCode: 'asset', searchPlaceholder: '调拨单/资产编号',
    columns: [
      { title: '调拨单号', dataIndex: 'no', width: 190 }, { title: '资产编号', dataIndex: 'cardNo', width: 190 },
      { title: '原部门', dataIndex: 'fromDept', width: 130 }, { title: '新部门', dataIndex: 'toDept', width: 130 },
      { title: '保管人', dataIndex: 'custodian', width: 110 }, { title: '状态', dataIndex: 'status', width: 100, labels: docStatus }
    ],
    fields: [
      { key: 'cardNo', label: '资产编号', type: 'asset' as const, required: true, placeholder: '点击选择资产编号', assetStatuses: ['IN_USE'] },
      { key: 'custodian', label: '接收保管人', type: 'person' as const, required: true, linkOrg: 'toDept' },
      { key: 'toDept', label: '新部门', readonly: true, placeholder: '选择接收保管人后自动带出，不可修改' },
      { key: 'fromDept', label: '原部门', type: 'org' as const, required: true }
    ],
    createPerm: 'asset:transfer:edit', editPerm: 'asset:transfer:edit', minWidth: 850
  },
  repairs: {
    key: 'repairs', path: 'repairs', title: '维修管理', appCode: 'asset', searchPlaceholder: '维修单/资产编号/审批实例',
    columns: [
      { title: '维修单号', dataIndex: 'no', width: 190 }, { title: '资产编号', dataIndex: 'cardNo', width: 190 },
      { title: '审批实例', dataIndex: 'approvalInstanceId', width: 190 }, { title: '故障描述', dataIndex: 'fault', width: 240, ellipsis: true },
      { title: '维修方', dataIndex: 'vendor', width: 140 }, { title: '金额', dataIndex: 'amount', width: 110 },
      { title: '状态', dataIndex: 'status', width: 100, labels: docStatus }
    ],
    fields: [{ key: 'cardNo', label: '资产编号', type: 'asset' as const, required: true, placeholder: '点击选择资产编号' }, { key: 'approvalInstanceId', label: '审批实例号' }, { key: 'fault', label: '故障描述', type: 'textarea' as const, required: true }, { key: 'vendor', label: '维修方' }, { key: 'amount', label: '金额', type: 'number' as const, required: true }],
    createPerm: 'asset:repair:edit', editPerm: 'asset:repair:edit', minWidth: 1060
  },
  checks: {
    key: 'checks', path: 'checks', title: '盘点管理', appCode: 'asset', searchPlaceholder: '盘点单/盘点名称',
    columns: [
      { title: '盘点单号', dataIndex: 'no', width: 190 }, { title: '盘点名称', dataIndex: 'checkName', width: 200 },
      { title: '盘点日期', dataIndex: 'checkDate', width: 130 }, { title: '状态', dataIndex: 'status', width: 100, labels: docStatus }
    ],
    fields: [{ key: 'checkName', label: '盘点名称', required: true }, { key: 'checkDate', label: '盘点日期', type: 'date' as const, required: true, placeholder: 'yyyy-MM-dd' }],
    createPerm: 'asset:check:edit', editPerm: 'asset:check:edit', minWidth: 620
  },
  depreciations: {
    key: 'depreciations', path: 'depreciations', title: '折旧管理', appCode: 'asset', searchPlaceholder: '资产编号/会计期间',
    columns: [
      { title: '资产编号', dataIndex: 'cardNo', width: 190 }, { title: '会计期间', dataIndex: 'period', width: 120 },
      { title: '折旧额', dataIndex: 'amount', width: 120 }, { title: '凭证号', dataIndex: 'voucherNo', width: 190 }
    ],
    fields: [{ key: 'cardNo', label: '资产编号', type: 'asset' as const, required: true, placeholder: '点击选择资产编号' }, { key: 'period', label: '会计期间', type: 'month' as const, required: true, placeholder: 'YYYY-MM' }, { key: 'amount', label: '折旧额', type: 'number' as const, required: true }],
    createPerm: 'asset:depreciation:edit', minWidth: 620
  },
  disposes: {
    key: 'disposes', path: 'disposes', title: '报废处置', appCode: 'asset', searchPlaceholder: '处置单/资产编号',
    columns: [
      { title: '处置单号', dataIndex: 'no', width: 190 }, { title: '资产编号', dataIndex: 'cardNo', width: 190 },
      { title: '来源盘点单', dataIndex: 'sourceCheckNo', width: 190 }, { title: '处置方式', dataIndex: 'method', width: 110 },
      { title: '释放预算', dataIndex: 'releasedBudget', width: 120 }, { title: '凭证', dataIndex: 'voucherNo', width: 190 },
      { title: '状态', dataIndex: 'status', width: 100, labels: docStatus }
    ],
    fields: [{ key: 'cardNo', label: '资产编号', type: 'asset' as const, required: true, placeholder: '点击选择资产编号' }, { key: 'sourceCheckNo', label: '来源盘点单' }, { key: 'method', label: '处置方式', type: 'select' as const, options: [{ value: 'SCRAP', label: '报废' }, { value: 'TRANSFER', label: '调拨处置' }, { value: 'SALE', label: '变卖' }] }, { key: 'amount', label: '处置金额', type: 'number' as const }, { key: 'releasedBudget', label: '释放预算', type: 'number' as const }],
    createPerm: 'asset:dispose:edit', editPerm: 'asset:dispose:edit', minWidth: 1090
  },
  reconcile: {
    key: 'reconcile', path: 'reconcile', title: '账实核对', appCode: 'asset', searchPlaceholder: '会计期间',
    columns: [
      { title: '会计期间', dataIndex: 'period', width: 120 }, { title: '台账原值', dataIndex: 'ledgerGross', width: 140 },
      { title: '财务原值', dataIndex: 'financeGross', width: 140 }, { title: '差异', dataIndex: 'diffAmount', width: 120 },
      { title: '状态', dataIndex: 'status', width: 100, labels: docStatus }
    ],
    fields: [{ key: 'period', label: '会计期间', type: 'month' as const, required: true, placeholder: 'YYYY-MM' }],
    minWidth: 620
  }
}
