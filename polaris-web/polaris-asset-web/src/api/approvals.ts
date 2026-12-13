import request from './request'

/**
 * 审批中心详情接口（与 sso-web 审批中心同一套）。
 * 资产侧做「查看审批过程」：领用/调拨/报废单据详情直接带 instanceId，
 * 用这里取详情 + 渲染上下文，展示表单快照 / 流程进度 / 审批人；
 * 另提供撤回接口，供发起人撤回尚未结束的审批单（与审批中心同款口径）。
 * 雪花 ID 均为字符串，前端不做精度转换。
 */

/** 0 进行中 / 1 已通过 / 2 已驳回 / 3 已撤回 / 4 已终止 */
export type ApprovalStatus = 0 | 1 | 2 | 3 | 4

export interface ApprovalStep {
  seq: number
  name: string
  state: 'DONE' | 'CURRENT' | 'TODO' | 'SKIPPED'
  conditionDesc?: string
}

export interface ApprovalTask {
  id: string
  instanceId: string
  stepSeq: number
  stepName: string
  nodeSeq?: number
  nodeName?: string
  approverId: string
  approverName: string
  approverSource?: string
  delegateOwnerName?: string
  taskKind?: string
  status: number
  statusName?: string
  approveMode?: string
  opinion?: string
  actedAt?: string
  createdAt?: string
}

export interface ApprovalInstance {
  id: string
  bizType: string
  bizName?: string
  bizId: string
  bizNo?: string
  title: string
  applicantId?: string | number
  applicantName?: string
  orgPath?: string
  status: ApprovalStatus
  statusName?: string
  currentStep?: number
  totalStep?: number
  createdAt?: string
  finishedAt?: string
  formData?: Record<string, unknown>
  steps?: ApprovalStep[]
  tasks?: ApprovalTask[]
}

export interface ApprovalPageField {
  key: string
  label: string
  source?: string
  format?: 'text' | 'date' | 'datetime' | 'money' | 'enum' | 'tag' | 'tags' | 'progress' | 'duration' | 'link' | 'richText' | 'json' | 'attachment' | 'table'
  tableColumns?: { key: string; label: string; code?: string }[]
  path?: string
  span?: number
}

export interface ApprovalPageSection {
  key: string
  title?: string
  columns?: number
  emphasis?: boolean
  fields: ApprovalPageField[]
}

export interface ApprovalContext {
  instanceId: string
  bizType: string
  bizName?: string
  title?: string
  applicantName?: string
  status: ApprovalStatus
  statusName?: string
  values: Record<string, unknown>
  tableModes?: Record<string, string>
  /** 字段 key → 中文展示名（字典 / 主数据编码翻译） */
  labels?: Record<string, string>
  /** 表格 key → 行下标 → 列 key → 中文展示名（表格行内字典 / 主数据翻译） */
  rowLabels?: Record<string, Record<string, Record<string, string>>[]>
  /** 字段 key → 附件链接（file_id 签名 URL） */
  attachmentUrls?: Record<string, { fileId: string; name: string; url?: string | null }[]>
  page?: { titleTpl?: string; sections?: ApprovalPageSection[] } | null
}

/** 单据详情：步骤条 + 审批人 + 表单快照 */
export function fetchApprovalDetail(id: string) {
  return request.get<never, ApprovalInstance>(`/api/accounts/approvals/${id}`)
}

/** 渲染上下文：版式 + 已算好的字段值（未配置版式时 page 为 null，走默认铺开） */
export function fetchApprovalContext(id: string) {
  return request.get<never, ApprovalContext>(`/api/accounts/approvals/${id}/context`, {
    params: { view: 'APPROVAL' }
  })
}

/**
 * 业务单据追溯详情/上下文：资产侧「查看审批」专用。
 * 与审批中心的详情不同，这里只要持有资产审批查看权限码即可，
 * 不要求当前登录人是该单的申请人或审批人（服务端按业务权限码放行）。
 */
export function fetchApprovalDetailBiz(id: string) {
  return request.get<never, ApprovalInstance>(`/api/accounts/approvals/biz/${id}`)
}

export function fetchApprovalContextBiz(id: string) {
  return request.get<never, ApprovalContext>(`/api/accounts/approvals/biz/${id}/context`, {
    params: { view: 'APPROVAL' }
  })
}

/** 撤回：仅发起人、流程进行中可撤回；账号中心透传到审批中心校验身份 */
export function withdrawApproval(id: string, note?: string) {
  return request.post<never, ApprovalInstance>(`/api/accounts/approvals/${id}/withdraw`, { note })
}
