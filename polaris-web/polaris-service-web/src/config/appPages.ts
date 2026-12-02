import type { PageConfig } from './pages'

const statusLabels: Record<string, string> = {
  DRAFT: '草稿', WAITING: '待接单', PROCESSING: '处理中', RESOLVED: '已解决',
  CLOSED: '已关闭', REJECTED: '已驳回', CANCELLED: '已取消'
}
const urgencyLabels: Record<string, string> = { LOW: '低', NORMAL: '普通', HIGH: '紧急' }
const statusOptions = Object.entries(statusLabels).map(([value, label]) => ({ value, label }))
const urgencyOptions = Object.entries(urgencyLabels).map(([value, label]) => ({ value, label }))

const ticketFields = [
  { key: 'title', label: '标题', required: true, placeholder: '请输入工单标题' },
  { key: 'category', label: '服务分类', type: 'select' as const, required: true, options: [
    { value: 'IT', label: 'IT 服务' }, { value: 'AD', label: '行政服务' }, { value: 'HR', label: 'HR 服务' }
  ] },
  { key: 'itemCode', label: '服务事项', required: true, placeholder: '如 IT-01' },
  { key: 'itemName', label: '事项名称', placeholder: '选择事项后自动带出' },
  { key: 'kind', label: '事项类型', type: 'select' as const, required: true, options: [
    { value: 'service', label: '标准服务' }, { value: 'consumable', label: '低值易耗品' },
    { value: 'asset-use', label: '资产领用' }, { value: 'asset-repair', label: '资产维修' }, { value: 'purchase', label: '采购申请' }
  ] },
  { key: 'urgency', label: '紧急程度', type: 'select' as const, required: true, options: urgencyOptions },
  { key: 'applicantName', label: '申请人', type: 'person' as const, required: true, linkOrg: 'deptName' },
  { key: 'deptName', label: '申请部门', readonly: true, placeholder: '选择申请人后自动带出，不可修改' },
  { key: 'description', label: '问题描述', type: 'textarea' as const, required: true }
]

export const servicePages: Record<string, PageConfig> = {
  tickets: {
    key: 'tickets', path: 'tickets', title: '我的工单', appCode: 'service', searchPlaceholder: '单号/标题/事项',
    columns: [
      { title: '工单号', dataIndex: 'no', width: 190 },
      { title: '标题', dataIndex: 'title', width: 220, ellipsis: true },
      { title: '服务事项', dataIndex: 'itemName', width: 150 },
      { title: '紧急程度', dataIndex: 'urgency', width: 100, labels: urgencyLabels },
      { title: '状态', dataIndex: 'status', width: 100, labels: statusLabels },
      { title: '处理人', dataIndex: 'handlerName', width: 110 },
      { title: '创建时间', dataIndex: 'createdAt', width: 170 }
    ],
    fields: ticketFields, statusOptions, editableStatuses: ['DRAFT', 'WAITING', 'PROCESSING'],
    editPerm: 'service:ticket:edit',
    rowActions: [
      { label: '详情', path: '', perm: 'service:ticket:list', detail: true },
      { label: '提交', path: 'tickets/{id}/submit', perm: 'service:ticket:submit', visibleStatuses: ['DRAFT'] },
      { label: '删除', path: 'tickets/{id}', perm: 'service:ticket:delete', method: 'delete', visibleStatuses: ['DRAFT'], danger: true }
    ],
    minWidth: 1120
  },
  pool: {
    key: 'pool', path: 'tickets', title: '工单池', appCode: 'service', searchPlaceholder: '单号/标题/申请人',
    columns: [
      { title: '工单号', dataIndex: 'no', width: 190 },
      { title: '标题', dataIndex: 'title', width: 240, ellipsis: true },
      { title: '申请人', dataIndex: 'applicantName', width: 110 },
      { title: '申请部门', dataIndex: 'deptName', width: 140 },
      { title: '紧急程度', dataIndex: 'urgency', width: 100, labels: urgencyLabels },
      { title: '状态', dataIndex: 'status', width: 100, labels: statusLabels },
      { title: '创建时间', dataIndex: 'createdAt', width: 170 }
    ],
    fields: ticketFields, statusOptions,
    rowActions: [
      { label: '详情', path: '', perm: 'service:pool:list', detail: true },
      { label: '认领', path: 'tickets/{id}/claim', perm: 'service:ticket:claim', visibleStatuses: ['WAITING'] }
    ],
    minWidth: 1050
  },
  handle: {
    key: 'handle', path: 'tickets', title: '接单处理', appCode: 'service', searchPlaceholder: '单号/标题/处理人',
    columns: [
      { title: '工单号', dataIndex: 'no', width: 190 },
      { title: '标题', dataIndex: 'title', width: 240, ellipsis: true },
      { title: '处理人', dataIndex: 'handlerName', width: 110 },
      { title: '状态', dataIndex: 'status', width: 110, labels: statusLabels },
      { title: '期望完成', dataIndex: 'expectDate', width: 130 },
      { title: '创建时间', dataIndex: 'createdAt', width: 170 }
    ],
    fields: ticketFields, statusOptions,
    rowActions: [
      { label: '详情', path: '', perm: 'service:handle:list', detail: true },
      { label: '处理完成', path: 'tickets/{id}/resolve', perm: 'service:ticket:resolve', visibleStatuses: ['PROCESSING'] },
      { label: '关闭', path: 'tickets/{id}/close', perm: 'service:ticket:close', visibleStatuses: ['RESOLVED'] }
    ],
    minWidth: 950
  },
  rules: {
    key: 'rules', path: 'assignment-rules', title: '分派规则', appCode: 'service', searchPlaceholder: '规则名称/事项编码',
    columns: [
      { title: '规则名称', dataIndex: 'name', width: 200 },
      { title: '服务事项', dataIndex: 'itemCode', width: 120 },
      { title: '处理人', dataIndex: 'handlerName', width: 140 },
      { title: '优先级', dataIndex: 'priority', width: 100 },
      { title: '状态', dataIndex: 'status', width: 100, labels: { ENABLED: '启用', DISABLED: '停用' } }
    ],
    fields: [
      { key: 'name', label: '规则名称', required: true },
      { key: 'itemCode', label: '服务事项编码', placeholder: '留空表示全部分类' },
      { key: 'handlerName', label: '默认处理人', type: 'person' as const, required: true },
      { key: 'priority', label: '优先级', type: 'number' as const, required: true }
    ],
    createPerm: 'service:rule:edit', editPerm: 'service:rule:edit', minWidth: 660
  },
  duties: {
    key: 'duties', path: 'duties', title: '值班配置', appCode: 'service', searchPlaceholder: '值班人/团队',
    columns: [
      { title: '值班日期', dataIndex: 'dutyDate', width: 130 },
      { title: '值班人', dataIndex: 'handlerName', width: 130 },
      { title: '备份人', dataIndex: 'backupName', width: 130 },
      { title: '值班组', dataIndex: 'teamName', width: 160 }
    ],
    fields: [
      { key: 'dutyDate', label: '值班日期', type: 'date' as const, required: true, placeholder: 'yyyy-MM-dd' },
      { key: 'handlerName', label: '值班人', type: 'person' as const, required: true },
      { key: 'backupName', label: '备份人', type: 'person' as const },
      { key: 'teamName', label: '值班组' }
    ],
    createPerm: 'service:schedule:edit', editPerm: 'service:schedule:edit', minWidth: 550
  },
  satisfaction: {
    key: 'satisfaction', path: 'satisfactions', title: '满意度评价', appCode: 'service', searchPlaceholder: '工单号/评价人',
    columns: [
      { title: '工单号', dataIndex: 'ticketNo', width: 190 },
      { title: '评分', dataIndex: 'score', width: 90 },
      { title: '评价人', dataIndex: 'raterName', width: 120 },
      { title: '评价内容', dataIndex: 'comment', width: 300, ellipsis: true }
    ],
    fields: [
      { key: 'ticketId', label: '工单ID', required: true },
      { key: 'score', label: '评分', type: 'number' as const, required: true },
      { key: 'comment', label: '评价内容', type: 'textarea' as const }
    ],
    minWidth: 700
  },
  todos: {
    key: 'todos', path: 'todos', title: '统一待办', appCode: 'service', searchPlaceholder: '标题/来源',
    columns: [
      { title: '标题', dataIndex: 'title', width: 280, ellipsis: true },
      { title: '来源', dataIndex: 'source', width: 140 },
      { title: '状态', dataIndex: 'status', width: 100, labels: { WAITING: '待处理', DONE: '已完成' } },
      { title: '创建时间', dataIndex: 'createdAt', width: 170 }
    ],
    fields: [{ key: 'title', label: '标题', required: true }, { key: 'source', label: '来源' }],
    minWidth: 700
  },
  faqs: {
    key: 'faqs', path: 'faqs', title: 'FAQ 知识', appCode: 'service', searchPlaceholder: '问题/事项编码',
    columns: [
      { title: '问题', dataIndex: 'question', width: 320, ellipsis: true },
      { title: '服务事项', dataIndex: 'itemCode', width: 120 },
      { title: '帮助次数', dataIndex: 'helpCount', width: 110 },
      { title: '状态', dataIndex: 'status', width: 100, labels: { ENABLED: '启用', DISABLED: '停用' } }
    ],
    fields: [
      { key: 'question', label: '问题', required: true },
      { key: 'answer', label: '答案', type: 'textarea' as const, required: true },
      { key: 'itemCode', label: '服务事项编码' }
    ],
    createPerm: 'service:faq:edit', editPerm: 'service:faq:edit', minWidth: 650
  }
}
