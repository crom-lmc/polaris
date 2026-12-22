/**
 * 业务接口层：6 个自助功能（请假/加班/考勤/工资条/报销/服务台）真实后端对接。
 *
 * 设计约束：
 * - 全部走 apiRequest，按 appCode 静默换票（scope-exchange），不建平行 API。
 * - 字段名与 PC 端后端 DTO 严格一致：LeaveApplyRequest / OvertimeRequest /
 *   ExpenseSave / TicketSaveRequest / AttendancePunchRequest / payroll self VO。
 * - 字典 value 用后端编码（ANNUAL/TRAVEL/IT-01…），label 用后端中文，不写死。
 * - 列表分页、类型过滤、关键字下推后端；响应统一归一为 PageData<list/total>。
 * - 字典/详情请求失败时向上抛错，由组件展示错误态；不静默塞演示数据。
 */
import { apiRequest } from '@/core/network/api-client'
import { withQuery } from '@/core/network/http'
import { config } from '@/config'
import type { PageData, PageParams } from '@/shared/use-paged-list'
import type { AttendanceSnapshot, AttendanceDay, FeatureRecord, InfoRow } from './demo-features'

/** 业务应用编码：决定 scope-exchange 目标令牌，与 sso_application.code 一致。 */
export const APP_CODE = {
  ehr: 'ehr',
  finance: 'finance',
  service: 'service',
  /** 审批中心 thin proxy：详情/撤回走 /api/accounts/**，换票目标为 sso-center */
  account: 'sso-center',
  /** 会议室管理（北极星会）/api/meetingroom/** */
  meeting: 'meeting',
  /** 资产中心 /api/asset/** */
  asset: 'asset',
  /** 消息中心 /api/settings/notices/**（待办/消息统一 feed） */
  settings: 'settings',
  /** 知识库 /api/wiki/**（北极星卷：知识浏览 / 我的收藏） */
  wiki: 'wiki',
} as const

export interface DictOption {
  value: string
  label: string
  remark?: string | null
}

interface RawPage<T> {
  list?: T[]
  records?: T[]
  total: number
}

function pageOf<T>(raw: RawPage<T> | null | undefined): PageData<T> {
  if (!raw) return { list: [], total: 0 }
  const rows = raw.list ?? raw.records ?? []
  return { list: rows, total: Number(raw.total || 0) }
}

// ---------------------------------------------------------------------------
// 组织树：通讯录下拉选择用（后端 /api/ehr/orgs/directory-tree，登录即可访问）
// ---------------------------------------------------------------------------

export interface OrgTreeNode {
  id: string
  parentId?: string | null
  name: string
  typeName?: string
  employeeCount?: number
  children?: OrgTreeNode[]
}

/** 通讯录下拉树：拉取完整组织树，供按 orgId 过滤员工列表。 */
export async function fetchOrgTree(): Promise<OrgTreeNode[]> {
  const raw = await apiRequest<OrgTreeNode[] | null>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/orgs/directory-tree',
  })
  if (!Array.isArray(raw)) return []
  const normalize = (nodes: OrgTreeNode[]): OrgTreeNode[] =>
    nodes.map((n) => ({
      id: String(n.id),
      parentId: n.parentId ? String(n.parentId) : null,
      name: n.name,
      typeName: n.typeName,
      employeeCount: n.employeeCount,
      children: Array.isArray(n.children) ? normalize(n.children) : [],
    }))
  return normalize(raw)
}

// ---------------------------------------------------------------------------
// 审批中心：批量反查 / 详情 / 撤回（雪花 ID 一律字符串，前端不转数字）
// ---------------------------------------------------------------------------

/** latest-batch 反查结果，只取列表展示需要的字段 */
export interface ApprovalBrief {
  id: string
  bizId: string
  bizType: string
  /** 0 进行中 / 1 已通过 / 2 已驳回 / 3 已撤回 / 4 已终止 */
  status: number
  statusName?: string
  title?: string
  finishedAt?: string | null
}

/** 审批详情：步骤 + 每个节点的审批人 + 表单快照 */
export interface ApprovalInstance {
  id: string
  bizType: string
  bizName?: string
  bizId: string
  bizNo?: string
  /** 审批单自己的单号（SP-...），与业务单据号 bizNo 区分 */
  apprNo?: string
  title: string
  applicantName?: string
  status: number
  statusName?: string
  currentStep?: number
  totalStep?: number
  /** 当前登录人在该单上的待办任务 ID；有值时可审批 */
  myTaskId?: string | null
  createdAt?: string
  finishedAt?: string
  formData?: Record<string, unknown>
  steps?: Array<{
    seq: number
    name: string
    state: string
    conditionDesc?: string
    branchPath?: string
    branchName?: string
    depth?: number
    waitingJoin?: boolean
  }>
  tasks?: Array<{
    id: string
    stepSeq: number
    stepName: string
    approverName: string
    approverSource?: string
    delegateOwnerName?: string
    branchPath?: string
    branchName?: string
    depth?: number
    approveMode?: string
    status: number
    statusName?: string
    opinion?: string
    actedAt?: string
  }>
}

/** 审批页面配置里的一个字段（与 PC 端 ApprovalPageField 一致） */
export interface ApprovalPageField {
  key: string
  label: string
  source?: string
  format?: string
  span?: number
  tableColumns?: Array<{ key: string; label: string; code?: string }>
}

/** 审批页面配置里的一个分组 */
export interface ApprovalPageSection {
  key: string
  title?: string
  columns?: number
  emphasis?: boolean
  fields: ApprovalPageField[]
}

/** 审批页面版式配置；未配置时前端走默认版式（与 PC 端一致） */
export interface ApprovalPageConfig {
  renderMode?: string
  titleTpl?: string
  sections?: ApprovalPageSection[]
  actions?: string[]
}

/** 附件签名链接：key 为表单字段名 */
export interface ApprovalAttachmentLink {
  fileId: string
  name?: string
  url?: string | null
}

/**
 * 审批渲染上下文：与 PC 端 ApprovalContextVO 同源。
 * 服务端算好值与中文标签，前端只按 page 版式铺开，口径与 PC 一致。
 */
export interface ApprovalContext {
  instanceId: string
  bizType?: string
  bizName?: string
  title?: string
  applicantName?: string
  status: number
  statusName?: string
  /** 字段 key → 展示值（字典/主数据已由服务端翻译好放 labels，不覆盖 values） */
  values?: Record<string, unknown>
  /** 字段 key → 中文展示名（翻译编码，取不到回退 key） */
  labels?: Record<string, string>
  /** 表格 key → 行下标 → 列 key → 中文展示名 */
  rowLabels?: Record<string, Array<Record<string, string>>>
  /** 字段 key → 附件链接列表 */
  attachmentUrls?: Record<string, ApprovalAttachmentLink[]>
  /** 表名 → MAIN_ROW / BIZ_ROW / FK_LIST，决定「表名.列名」缺值能否取首行 */
  tableModes?: Record<string, string>
  page?: ApprovalPageConfig | null
  renderMode?: string
  actions?: string[]
  myTaskId?: string | null
}

/** 与 Web 同源的 bizType；同一业务可能走普通/高级两条模板，都要反查 */
const APPROVAL_BIZ_TYPES: Record<string, string[]> = {
  leave: ['ehr.leave'],
  overtime: ['ehr.overtime', 'ehr.overtime.hr'],
  regularize: ['ehr.regularize'],
  resign: ['ehr.resign'],
  correction: ['ehr.correction'],
  expense: ['finance.expense', 'finance.expense.senior'],
  ticket: ['service.ticket.approve', 'service.ticket.approve.senior'],
  'asset-use': ['asset.use.approve', 'asset.use.approve.senior'],
}

/**
 * 该审批业务是否已接入移动端单据详情（请假/加班/报销/服务台）。
 * 待办点击分流用：命中的跳审批详情全屏页（可查看+审批），未命中继续提示「即将接入」。
 */
export function isMobileApprovalBiz(bizType?: string): boolean {
  if (!bizType) return false
  return Object.values(APPROVAL_BIZ_TYPES).some((types) => types.includes(bizType))
}

/** 当前登录账号信息：与后端 AccountVO 对齐，用于「我的」页与个人信息页展示。 */
export interface CurrentAccount {
  id?: string
  username?: string
  nickname?: string
  email?: string
  phone?: string
  status?: number
  statusDesc?: string
  source?: string
  pwdResetRequired?: number
  lastLoginAt?: string
  createdAt?: string
  roles?: string[]
  dataScopeOrgCode?: string
  /** 头像：builtin:N（内置卡通）或公开直链 URL */
  avatarUrl?: string
}

/** 设置当前账号头像：'' 清除 / builtin:N 内置卡通 / 已上传直链 */
export async function updateAccountAvatar(avatarUrl: string): Promise<void> {
  await apiRequest<void>({
    appCode: APP_CODE.account,
    url: '/api/accounts/me/avatar',
    method: 'PUT',
    data: { avatarUrl },
  })
}

/** 上传头像图片（base64），返回稳定公开直链 */
export async function uploadAccountAvatar(file: { name: string; type: string; base64: string }): Promise<string> {
  return apiRequest<string>({
    appCode: APP_CODE.account,
    url: '/api/accounts/me/avatar/upload',
    method: 'POST',
    data: { content: file.base64, originalName: file.name, contentType: file.type || 'image/png' },
  })
}
export async function fetchCurrentAccount(): Promise<CurrentAccount> {
  return apiRequest<CurrentAccount>({
    appCode: APP_CODE.account,
    url: '/api/accounts/me',
    offline: false,
  })
}

/** 修改当前账号密码：成功后本地令牌必须清除并要求用新密码重新登录。 */
export async function changeMyPassword(oldPassword: string, newPassword: string): Promise<void> {
  await apiRequest<void>({
    appCode: APP_CODE.account,
    url: '/api/accounts/me/password',
    method: 'POST',
    data: { oldPassword, newPassword },
    offline: false,
  })
}

/** 一次请求反查当前页所有单据的审批实例；失败不阻塞业务列表，只隐藏操作按钮。 */
async function fetchApprovalBriefs(code: string, ids: string[]): Promise<Map<string, ApprovalBrief>> {
  const types = APPROVAL_BIZ_TYPES[code] || []
  const out = new Map<string, ApprovalBrief>()
  if (!ids.length || !types.length) return out
  try {
    const refs = ids.flatMap((id) => types.map((bizType) => ({ bizType, bizId: id })))
    const rows = await apiRequest<ApprovalBrief[]>({
      appCode: APP_CODE.account,
      url: '/api/accounts/approvals/latest-batch',
      method: 'POST',
      data: refs,
      offline: false,
    })
    for (const raw of rows || []) {
      if (!raw?.bizId || !raw?.id) continue
      const id = String(raw.bizId)
      const prev = out.get(id)
      // 同一业务命中两条模板时，优先展示仍在审批中的那条
      if (!prev || (prev.status !== 0 && raw.status === 0)) {
        out.set(id, { ...raw, id: String(raw.id), bizId: id })
      }
    }
  } catch {
    // 审批中心不可用时业务列表照常展示，操作区退化为「查看详情」
  }
  return out
}

function isDraftStatus(code: string, rawStatus: string | number | undefined): boolean {
  if (rawStatus === undefined) return false
  if (code === 'leave' || code === 'overtime' || code === 'regularize' || code === 'resign') {
    return Number(rawStatus) === 9
  }
  return String(rawStatus).toUpperCase() === 'DRAFT'
}

/**
 * 单据是否可重新编辑：草稿态，或已撤销（请假/加班 status=3）。
 * 已撤销单据编辑后按新单提交（后端草稿续提交只认 status=9，不能带 draftId）。
 */
export function isEditableRecord(
  code: string,
  rawStatus: string | number | undefined,
  draft: boolean | undefined,
): boolean {
  if (draft) return true
  if (rawStatus === undefined) return false
  if (code === 'leave' || code === 'overtime') return Number(rawStatus) === 3
  if (code === 'regularize' || code === 'resign') return Number(rawStatus) === 2 || Number(rawStatus) === 3
  return false
}

/** 把审批实例号/状态/草稿标记附加到当前页数据，供列表操作区判定展示。 */
async function withApprovalRefs(
  code: string,
  rows: FeatureRecord[],
  rawStatuses: Array<string | number | undefined>,
): Promise<FeatureRecord[]> {
  const briefs = await fetchApprovalBriefs(code, rows.map((r) => r.id))
  return rows.map((row, i) => {
    const brief = briefs.get(row.id)
    const rawStatus = rawStatuses[i]
    return {
      ...row,
      rawStatus,
      draft: isDraftStatus(code, rawStatus),
      approvalInstanceId: brief ? brief.id : undefined,
      approvalStatus: brief?.status,
    }
  })
}

/** 业务单据查看页的附件项：名称来自服务端原始文件名，不展示 file_id。 */
export interface RecordAttachment {
  fileId: string
  name: string
  url?: string | null
}

/**
 * 业务单据附件（供「记录详情」页展示，与「查看审批」同口径）：
 * - 已发起审批：读审批上下文的 attachmentUrls，带中文原始文件名；
 * - 草稿/未发起：按业务详情接口兜底（报销详情带签名链接）。
 * 任一来源失败不影响单据主体展示，统一降级为空数组。
 */
export async function fetchRecordAttachments(
  code: string,
  id: string,
  approvalInstanceId?: string | null,
): Promise<RecordAttachment[]> {
  if (approvalInstanceId) {
    try {
      const ctx = await fetchApprovalContext(approvalInstanceId)
      const out: RecordAttachment[] = []
      const seen = new Set<string>()
      for (const links of Object.values(ctx?.attachmentUrls || {})) {
        for (const link of links || []) {
          if (!link?.url) continue
          const key = link.fileId || link.url
          if (seen.has(key)) continue
          seen.add(key)
          out.push({ fileId: link.fileId || '', name: link.name || '附件', url: link.url })
        }
      }
      if (out.length) return out
    } catch { /* 审批上下文不可用则走业务详情兜底 */ }
  }

  // 草稿/未发起审批：报销详情接口带 fileIds + attachmentUrls（顺序一致）
  if (code !== 'expense' || !id) return []
  try {
    const d = await apiRequest<{ fileIds?: string[]; attachmentUrls?: string[] }>({
      appCode: APP_CODE.finance,
      url: `/api/finance/expenses/${id}`,
      offline: false,
    })
    const urls = d?.attachmentUrls || []
    const ids = d?.fileIds || []
    return urls.map((url, i) => ({
      fileId: ids[i] || '',
      name: `报销凭证 ${i + 1}`,
      url,
    })).filter((a) => !!a.url)
  } catch {
    return []
  }
}

/** 审批详情 + 渲染上下文，两个接口都走统一账号中心代理。 */
export async function fetchApprovalDetail(instanceId: string): Promise<ApprovalInstance> {
  return apiRequest<ApprovalInstance>({
    appCode: APP_CODE.account,
    url: `/api/accounts/approvals/${instanceId}`,
    // 审批详情必须实时：快照修复 / 撤回 / 通过后会变，不能吃 5 分钟 GET 缓存
    offline: false,
  })
}

export async function fetchApprovalContext(instanceId: string): Promise<ApprovalContext> {
  return apiRequest<ApprovalContext>({
    appCode: APP_CODE.account,
    // view 明确拼到 query：与 PC 端 request.get(params) 完全同口径，避免 GET data 的序列化差异
    url: withQuery(`/api/accounts/approvals/${instanceId}/context`, { view: 'APPROVAL' }),
    offline: false,
  })
}

/** 常用审批意见：通过/驳回弹窗快捷选用（返回体是 R 壳里的 data 数组） */
export interface ApprovalOpinion {
  id: string
  groupType: 'APPROVE' | 'REJECT'
  appCode?: string | null
  content: string
  sort?: number
}

export async function fetchApprovalOpinions(groupType: 'APPROVE' | 'REJECT', bizType?: string): Promise<ApprovalOpinion[]> {
  const res = await apiRequest<{ data?: ApprovalOpinion[] } | ApprovalOpinion[]>({
    appCode: APP_CODE.account,
    url: withQuery('/api/accounts/approvals/opinions', { groupType, bizType }),
    offline: false,
  })
  if (Array.isArray(res)) return res
  return res?.data || []
}

/** 发起人撤回在途审批：各业务域的终审回调负责同步本地单据状态。 */
export async function withdrawApproval(instanceId: string): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.account,
    url: `/api/accounts/approvals/${instanceId}/withdraw`,
    method: 'POST',
    data: { note: '移动端撤回' },
    offline: false,
  })
}

/** 审批视图：待我审批 / 已审批 / 我发起的（与 PC 端 scope 一致） */
export type ApprovalScope = 'pending' | 'approved' | 'mine'

/** 审批列表项：后端 ApprovalInstanceVO 的展示字段，雪花 ID 一律字符串 */
export interface ApprovalListItem {
  id: string
  bizType: string
  bizName?: string
  bizId?: string
  bizNo?: string
  apprNo?: string
  title?: string
  applicantName?: string
  status: number
  statusName?: string
  currentStep?: number
  totalStep?: number
  myTaskId?: string | null
  myApprovalStatus?: number
  createdAt?: string
}

/** 审批列表：走账号中心代理，scope 决定数据范围；分页/关键字下推后端 */
export async function fetchApprovalList(
  scope: ApprovalScope,
  params: { page: number; size: number; keyword?: string },
): Promise<{ list: ApprovalListItem[]; total: number }> {
  const raw = await apiRequest<
    ApprovalListItem[] | { records?: ApprovalListItem[]; list?: ApprovalListItem[]; total?: number }
  >({
    appCode: APP_CODE.account,
    url: '/api/accounts/approvals',
    data: { scope, page: params.page, size: params.size, keyword: params.keyword || undefined },
    offline: false,
  })
  // 后端返回分页对象 {records,total}；某些代理会直接透传数组，两种都兼容
  const paged = raw && !Array.isArray(raw) ? raw : null
  const rows = Array.isArray(raw) ? raw : (paged?.records || paged?.list || [])
  const list = rows.map((r) => ({ ...r, id: String(r.id), myTaskId: r.myTaskId ? String(r.myTaskId) : null }))
  return { list, total: Number(paged?.total || list.length) }
}

/** 消息中心统一 feed 行：站内待办/消息与审批合成项共用结构（与 PC NoticeFeedItem 一致） */
export interface NoticeFeedItem {
  id: string
  kind: number
  title?: string
  content?: string
  bizType?: string
  bizId?: string
  bizNo?: string
  applicantName?: string
  link?: string
  module?: string
  todoType?: string
  groupApp?: string
  groupName?: string
  readAt?: string | null
  createdAt?: string
  attachments?: unknown[]
}

/**
 * 消息中心待办/消息统一 feed（与 PC「待办信息」同口径）：
 * kind=1 待办（站内待办 + 审批待我审批合并去重），kind=2 消息。
 * 四列筛选（主题/应用/业务编码/发起人）下推服务端，真分页。
 */
export async function fetchNoticeFeed(params: {
  kind: number
  subject?: string
  app?: string
  bizNo?: string
  applicant?: string
  page: number
  size: number
}): Promise<{ list: NoticeFeedItem[]; total: number }> {
  const data = await apiRequest<{ records?: NoticeFeedItem[]; list?: NoticeFeedItem[]; total?: number }>({
    appCode: APP_CODE.settings,
    url: '/api/settings/notices/my/feed',
    data: {
      kind: params.kind,
      subject: params.subject || undefined,
      app: params.app || undefined,
      bizNo: params.bizNo || undefined,
      applicant: params.applicant || undefined,
      current: params.page,
      size: params.size,
    },
    offline: false,
  })
  const rows = data?.records || data?.list || []
  return { list: rows.map((r) => ({ ...r, id: String(r.id) })), total: Number(data?.total || rows.length) }
}

/** 消息标已读：与 PC「消息中心」同口径，后端按当前账号校验归属 */
export async function markNoticesRead(ids: string[]): Promise<void> {
  if (!ids.length) return
  await apiRequest({
    appCode: APP_CODE.settings,
    url: '/api/settings/notices/my/read',
    method: 'POST',
    data: { ids },
    offline: false,
  })
}

/** 审批通过 / 驳回：当前登录人必须是任务分派的审批人（后端按任务归属校验） */
export async function approveApprovalTask(taskId: string, pass: boolean, note?: string): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.account,
    url: `/api/accounts/approvals/tasks/${taskId}/approve`,
    method: 'POST',
    data: { pass, note },
    offline: false,
  })
}

/** 删除本人草稿：EHR 用新增端点，报销/服务台复用后端已有的 DRAFT 删除。 */
export async function deleteFeatureRecord(code: string, id: string): Promise<boolean> {
  const urlByCode: Record<string, string> = {
    leave: `/api/ehr/leaves/${id}`,
    overtime: `/api/ehr/attendance/overtimes/${id}`,
    regularize: `/api/ehr/approvals/regularizes/${id}`,
    resign: `/api/ehr/approvals/resigns/${id}`,
    expense: `/api/finance/expenses/${id}`,
    ticket: `/api/service/tickets/${id}`,
  }
  const url = urlByCode[code]
  if (!url) return false
  const appCode = code === 'expense' ? APP_CODE.finance
    : code === 'ticket' ? APP_CODE.service : APP_CODE.ehr
  await apiRequest({ appCode, url, method: 'DELETE', offline: false })
  return true
}

// ---------------------------------------------------------------------------
// 字典下拉（PC 端同源）
// ---------------------------------------------------------------------------

/** 请假类型：/api/ehr/leaves/type-options */
export async function loadLeaveTypes(): Promise<DictOption[]> {
  const rows = await apiRequest<Array<{ value: string; label: string }>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/leaves/type-options',
  })
  return (rows || []).map((r) => ({ value: String(r.value), label: r.label }))
}

/** 报销类型：settings 公共字典 finance.expense_type */
export async function loadExpenseTypes(): Promise<DictOption[]> {
  const rows = await apiRequest<DictOption[]>({
    appCode: APP_CODE.finance,
    url: '/api/settings/public/dicts/finance.expense_type',
  })
  return rows || []
}

/** 服务事项目录：/api/service/catalog，返回分类 + 事项（remark 带 category/kind） */
export interface ServiceItemOption extends DictOption {
  /** 事项所属分类编码（IT/AD/HR），与 PC 端 CATEGORY_CODE 一致 */
  category?: string
}
export interface ServiceCatalog {
  categories: DictOption[]
  items: ServiceItemOption[]
}
export async function loadServiceCatalog(): Promise<ServiceCatalog> {
  const raw = await apiRequest<ServiceCatalog>({
    appCode: APP_CODE.service,
    url: '/api/service/catalog',
  })
  return { categories: raw?.categories || [], items: raw?.items || [] }
}

// ---------------------------------------------------------------------------
// 服务台 FAQ 知识：/api/service/faqs，与 PC 端共用后端，只展示启用条目
// ---------------------------------------------------------------------------

/** 单条知识：字段对齐后端 ServiceResponses.FaqResponse */
export interface FaqVO {
  id: string
  question: string
  answer: string
  /** 关联服务事项编码，仅用于匹配目录名称，不在界面展示编码 */
  itemCode?: string
  helpCount?: number
  /** 1=常见问题，0=长尾问题 */
  featured?: number
}

/**
 * FAQ 列表：默认展示常见问题，搜索时覆盖全部条目。
 * PageParams.type 用 'featured' 表示只看常见问题，空串表示全部。
 */
export async function fetchFaqs(params: PageParams): Promise<PageData<FaqVO>> {
  const raw = await apiRequest<RawPage<FaqVO>>({
    appCode: APP_CODE.service,
    url: withQuery('/api/service/faqs', {
      keyword: params.keyword,
      featured: params.type === 'featured' ? '1' : undefined,
      current: String(params.page),
      size: String(params.size),
    }),
  })
  return pageOf(raw)
}

/** 标记知识「有帮助」：后端按 SQL 自增 help_count，避免并发覆盖 */
export async function markFaqHelp(id: string): Promise<void> {
  await apiRequest<void>({
    appCode: APP_CODE.service,
    url: `/api/service/faqs/${id}/help`,
    method: 'POST',
  })
}

/** 报销申请人/归属部门：服务端按 EHR 反查，避免雪花 ID 精度丢失 */
export interface ExpenseProfile {
  applicant: string
  dept: string
}
export async function loadExpenseProfile(): Promise<ExpenseProfile> {
  const raw = await apiRequest<ExpenseProfile>({
    appCode: APP_CODE.finance,
    url: '/api/finance/expenses/my-profile',
  })
  return { applicant: raw?.applicant || '', dept: raw?.dept || '' }
}

// ---------------------------------------------------------------------------
// 记录列表映射：后端 VO -> 前端 FeatureRecord
// ---------------------------------------------------------------------------

interface LeaveVO {
  id: string
  leaveNo?: string
  leaveType: string
  leaveTypeName?: string
  startDate: string
  endDate: string
  startTime?: string
  endTime?: string
  days?: number | string
  reason?: string
  status: number
  statusName?: string
  createdAt?: string
  applicantName?: string
}

interface OvertimeVO {
  id: string
  overtimeNo?: string
  workDate: string
  startTime?: string
  endTime?: string
  hours?: number | string
  type?: string
  typeName?: string
  reason?: string
  status: number
  statusName?: string
  createdAt?: string
}

/** 转正申请 VO：后端 RegularizeApplyVO，雪花 ID 一律字符串。 */
interface RegularizeVO {
  id: string
  applyNo?: string
  employeeName?: string
  regularizeDate?: string
  selfReview?: string
  workSummary?: string
  reason?: string
  nextPlan?: string
  status: number
  statusName?: string
  createdAt?: string
  approvalInstanceId?: string
}

/** 离职申请 VO：后端 ResignApplyVO，雪花 ID 一律字符串。 */
interface ResignVO {
  id: string
  applyNo?: string
  employeeName?: string
  resignDate?: string
  reason?: string
  handover?: string
  handoverEmployeeId?: string
  handoverName?: string
  handoverStatus?: number
  handoverItems?: Array<{ id: string; content: string; confirmed?: boolean }>
  status: number
  statusName?: string
  createdAt?: string
  approvalInstanceId?: string
}

/** 补卡申请 VO：后端 AttendanceCorrectionVO，雪花 ID 一律字符串。 */
interface CorrectionVO {
  id: string
  workDate: string
  type?: string
  punchType?: string
  punchTime?: string
  reason?: string
  status: number
  statusName?: string
  approveNote?: string
  applicantName?: string
  createdAt?: string
  approvalInstanceId?: string
  approvalBizType?: string
}

interface ExpenseVO {
  id: string
  no?: string
  expenseType: string
  expenseTypeName?: string
  reason?: string
  amount: number | string
  date: string
  status: string
  applicant?: string
  dept?: string
  createdAt?: string
}

interface TicketVO {
  id: string
  no?: string
  title: string
  category?: string
  itemCode?: string
  itemName?: string
  kind?: string
  urgency?: string
  description?: string
  fileIds?: string
  applicantName?: string
  deptName?: string
  handlerName?: string
  status: string
  slaText?: string
  expectDate?: string
  createdAt?: string
  updatedAt?: string
  rating?: TicketRatingVO
  sourceNo?: string
}

/**
 * 工单对话分边：与 PC ServiceConversationCard 同口径。
 * - 只有 role=SYSTEM 居中为系统留痕；创建/提交/完成/关闭等带人名的操作同样进对话分左右，不再被当成系统消息。
 * - operatorName 命中当前用户名（不区分大小写/首尾空格）即为自己 → 靠右，否则别人 → 靠左。
 */
export function ticketChatSide(
  log: Pick<TicketLogVO, 'role' | 'operatorName'> | null | undefined,
  myNames: string[] = [],
): { system: boolean; self: boolean } {
  const system = String(log?.role || '').toUpperCase() === 'SYSTEM'
  if (system) return { system: true, self: false }
  const role = String(log?.role || '').toUpperCase()
  // App 是「我的工单」视角，拿不到账号名时用 role=APPLICANT 兜底判自己
  if (!myNames.length) return { system: false, self: role === 'APPLICANT' }
  const who = String(log?.operatorName || '').trim().toLowerCase()
  const self = myNames.some((n) => String(n || '').trim().toLowerCase() === who)
  return { system: false, self }
}

/** 工单评价摘要（后端随工单详情/列表带出，仅本单一条） */
export interface TicketRatingVO {
  score?: number
  comment?: string
  tags?: string[]
  raterName?: string
  createdAt?: string
}

/** 工单附件：图片为长期直链（fileId 为空），文档为 file_id + 临时签名 URL */
export interface TicketAttachmentVO {
  fileId: string
  name: string
  url?: string
}

/** 工单处理记录（对话）：NOTE 为用户消息，其余为系统流转留痕 */
export interface TicketLogVO {
  id: string
  action?: string
  operatorName?: string
  /** APPLICANT / AGENT / SYSTEM */
  role?: string
  note?: string
  /** 随本条记录保存的附件（服务端按 file_id 实时签名） */
  attachments?: TicketAttachmentVO[]
  createdAt?: string
}

/** 工单详情：字段口径对齐 PC 的 TicketResponse */
export interface TicketDetailVO extends TicketVO {
  orgCode?: string
  applicantId?: string
  slaOverdue?: boolean
}

function timeText(value?: string): string {
  return value || ''
}

/**
 * 富文本转纯文本：App 端无 DOMParser，用轻量规则去标签、还原常见实体与换行。
 * 用于工单列表摘要、对话气泡正文，避免把 <p>…</p> 原样显示给用户。
 */
export function plainTextOf(value?: string | null): string {
  const raw = String(value || '')
  if (!raw) return ''
  return raw
    .replace(/<br\s*\/?\s*>/gi, '\n')
    .replace(/<\/(p|div|li|tr)>/gi, '\n')
    .replace(/<[^>]+>/g, '')
    .replace(/&nbsp;/gi, ' ')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;/gi, "'")
    .replace(/&amp;/gi, '&')
    .replace(/\n{2,}/g, '\n')
    .trim()
}

/**
 * 对话正文 rich-text：保留安全图片与换行，其余标签降级为文本节点。
 * 只放行 http(s) 图片源，避免富文本注入；供 uni-app <rich-text> 渲染。
 */
export function chatHtmlOf(value?: string | null): string {
  const raw = String(value || '')
  if (!raw) return ''
  const imgs: string[] = []
  let text = raw
    .replace(/<img\b[^>]*src=["']([^"']+)["'][^>]*\/?>/gi, (_m, src: string) => {
      if (/^https?:\/\//i.test(src)) imgs.push(`<img src="${src}" style="max-width:100%;"/>`)
      return ''
    })
    .replace(/<br\s*\/?\s*>/gi, '\n')
    .replace(/<\/(p|div|li|tr)>/gi, '\n')
    .replace(/<[^>]+>/g, '')
    .replace(/&nbsp;/gi, ' ')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;/gi, "'")
    .replace(/&amp;/gi, '&')
  // 重新转义文本里的尖括号/&，再拼回图片节点，避免 rich-text 把正文当标签解析
  const safe = text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  return `${safe.replace(/\n/g, '<br/>')}${imgs.join('')}`
}

/** 请假列表：scope=mine 分页，status 下推（类型过滤映射为后端 leaveType 不在 page 参数内，按 type 本地归类展示） */
export async function fetchLeaveRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  const raw = await apiRequest<RawPage<LeaveVO>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/leaves',
    data: { scope: 'mine', page: params.page, size: params.size },
  })
  let rows = pageOf(raw).list
  if (params.type) rows = rows.filter((r) => r.leaveType === params.type)
  const kw = params.keyword.trim().toLowerCase()
  if (kw) rows = rows.filter((r) => (r.reason || '').toLowerCase().includes(kw))
  return {
    list: await withApprovalRefs('leave', rows.map((r) => ({
      id: String(r.id),
      no: r.leaveNo || '',
      category: r.leaveType,
      categoryName: r.leaveTypeName || r.leaveType,
      title: `${r.leaveTypeName || '请假'} · ${r.startDate} 至 ${r.endDate}`,
      summary: r.reason || '',
      time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
      status: r.statusName || statusNameOf(r.status),
      values: {
        leaveType: r.leaveTypeName || r.leaveType,
        startDate: r.startDate,
        endDate: r.endDate,
        startTime: timeText(r.startTime),
        endTime: timeText(r.endTime),
        days: String(r.days ?? ''),
        reason: r.reason || '',
      },
      // 编辑回填用原始编码值；values 里的 leaveType 是中文，不能直接回填下拉
      rawValues: {
        leaveType: r.leaveType || '',
        startDate: r.startDate || '',
        endDate: r.endDate || '',
        startTime: timeText(r.startTime),
        endTime: timeText(r.endTime),
        reason: r.reason || '',
      },
    })), rows.map((r) => r.status)),
    total: params.type || kw ? rows.length : pageOf(raw).total,
  }
}

/** 转正记录：scope=mine 分页，status 由后端 statusName 下发（含草稿 9）。 */
export async function fetchRegularizeRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  const raw = await apiRequest<RawPage<RegularizeVO>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/approvals/regularizes',
    data: { scope: 'mine', page: params.page, size: params.size },
  })
  let rows = pageOf(raw).list
  const kw = params.keyword.trim().toLowerCase()
  if (kw) rows = rows.filter((r) => (r.reason || '').toLowerCase().includes(kw)
    || (r.selfReview || '').toLowerCase().includes(kw))
  const mapRow = (r: RegularizeVO): FeatureRecord => ({
    id: String(r.id),
    no: r.applyNo || '',
    category: 'regularize',
    categoryName: '转正申请',
    title: `转正申请 · ${r.regularizeDate || ''}`,
    summary: r.reason || r.selfReview || '',
    time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
    status: r.statusName || statusNameOf(r.status),
    values: {
      regularizeDate: r.regularizeDate || '',
      selfReview: r.selfReview || '',
      workSummary: r.workSummary || '',
      reason: r.reason || '',
      nextPlan: r.nextPlan || '',
    },
    rawValues: {
      regularizeDate: r.regularizeDate || '',
      selfReview: r.selfReview || '',
      workSummary: r.workSummary || '',
      reason: r.reason || '',
      nextPlan: r.nextPlan || '',
    },
  })
  const mapped = await withApprovalRefs('regularize', rows.map(mapRow), rows.map((r) => r.status))
  return { list: mapped, total: kw ? mapped.length : pageOf(raw).total }
}

/** 离职记录：scope=mine 分页，含交接信息。 */
export async function fetchResignRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  const raw = await apiRequest<RawPage<ResignVO>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/approvals/resigns',
    data: { scope: 'mine', page: params.page, size: params.size },
  })
  let rows = pageOf(raw).list
  const kw = params.keyword.trim().toLowerCase()
  if (kw) rows = rows.filter((r) => (r.reason || '').toLowerCase().includes(kw)
    || (r.handoverName || '').toLowerCase().includes(kw))
  const mapRow = (r: ResignVO): FeatureRecord => ({
    id: String(r.id),
    no: r.applyNo || '',
    category: 'resign',
    categoryName: '离职申请',
    title: `离职申请 · ${r.resignDate || ''}`,
    summary: r.reason || '',
    time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
    status: r.statusName || statusNameOf(r.status),
    values: {
      resignDate: r.resignDate || '',
      reason: r.reason || '',
      handover: r.handover || '',
      handoverName: r.handoverName || '',
      handoverItems: JSON.stringify(r.handoverItems || []),
    },
    rawValues: {
      resignDate: r.resignDate || '',
      reason: r.reason || '',
      handover: r.handover || '',
      handoverEmployeeId: r.handoverEmployeeId || '',
      items: JSON.stringify((r.handoverItems || []).map((i) => i.content)),
      noHandover: r.handoverStatus === 2 ? 'true' : '',
    },
  })
  const mapped = await withApprovalRefs('resign', rows.map(mapRow), rows.map((r) => r.status))
  return { list: mapped, total: kw ? mapped.length : pageOf(raw).total }
}

const STATUS_NAMES: Record<number, string> = {
  0: '审批中', 1: '已通过', 2: '已驳回', 3: '已撤销', 9: '草稿',
}
function statusNameOf(status?: number): string {
  return status === undefined ? '' : (STATUS_NAMES[status] || `状态${status}`)
}

/** 财务单据状态码（对齐 polaris-finance-web/src/utils/format.ts 的 STATUS） */
const FINANCE_STATUS: Record<string, string> = {
  DRAFT: '草稿', REVIEW: '待审核', PENDING: '待审批', APPROVED: '已通过',
  REJECTED: '已驳回', POSTED: '已入账', PAID: '已付款',
}
/** 服务台工单状态码（对齐 polaris-service-web/src/config/appPages.ts 的 statusLabels） */
const TICKET_STATUS: Record<string, string> = {
  DRAFT: '草稿', WAITING: '待接单', PROCESSING: '处理中', RESOLVED: '已解决',
  CLOSED: '已关闭', REJECTED: '已驳回', CANCELLED: '已取消',
}
function statusTextOf(status: string | undefined, dict: Record<string, string>): string {
  if (!status) return ''
  return dict[status] || status
}
/** 详情展示用的幂等状态映射：已是中文则原样返回，英文码按功能字典转换。 */
export function displayStatus(code: string, status: string | undefined): string {
  if (!status) return ''
  if (code === 'expense') return statusTextOf(status, FINANCE_STATUS)
  if (code === 'ticket') return statusTextOf(status, TICKET_STATUS)
  return status
}

/** 加班列表：scope=mine 分页 */
export async function fetchOvertimeRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  const raw = await apiRequest<RawPage<OvertimeVO>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/overtimes',
    data: { scope: 'mine', page: params.page, size: params.size },
  })
  let rows = pageOf(raw).list
  if (params.type) rows = rows.filter((r) => r.type === params.type)
  const kw = params.keyword.trim().toLowerCase()
  if (kw) rows = rows.filter((r) => (r.reason || '').toLowerCase().includes(kw))
  return {
    list: await withApprovalRefs('overtime', rows.map((r) => ({
      id: String(r.id),
      no: r.overtimeNo || '',
      category: r.type || '',
      categoryName: r.typeName || '加班',
      title: `${r.workDate} 加班 ${r.hours ?? ''} 小时`,
      summary: r.reason || '',
      time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
      status: r.statusName || statusNameOf(r.status),
      values: {
        workDate: r.workDate,
        startTime: timeText(r.startTime),
        endTime: timeText(r.endTime),
        hours: String(r.hours ?? ''),
        reason: r.reason || '',
      },
      rawValues: {
        workDate: r.workDate || '',
        startTime: timeText(r.startTime),
        endTime: timeText(r.endTime),
        reason: r.reason || '',
      },
    })), rows.map((r) => r.status)),
    total: params.type || kw ? rows.length : pageOf(raw).total,
  }
}

/** 补卡列表：后端按权限自动限定本人（员工）或全部（HR），前端只做类型/关键字过滤。 */
export async function fetchCorrectionRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  const raw = await apiRequest<RawPage<CorrectionVO>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/corrections',
    data: { page: params.page, size: params.size },
  })
  let rows = pageOf(raw).list
  if (params.type) rows = rows.filter((r) => r.type === params.type)
  const kw = params.keyword.trim().toLowerCase()
  if (kw) rows = rows.filter((r) => (r.reason || '').toLowerCase().includes(kw))
  const punchTypeName = (t?: string) => 'OUT' === t ? '下班卡' : '上班卡'
  const typeName = (t?: string) => 'OVERTIME_PUNCH' === t ? '加班补卡' : '缺卡补卡'
  const list = await withApprovalRefs('correction', rows.map((r) => ({
    id: String(r.id),
    no: '',
    category: r.type || 'MISSING_PUNCH',
    categoryName: typeName(r.type),
    title: `${r.workDate} 补卡 · ${punchTypeName(r.punchType)}`,
    summary: r.reason || '',
    time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
    status: r.statusName || statusNameOf(r.status),
    values: {
      workDate: r.workDate,
      punchType: r.punchType || 'IN',
      punchTime: (r.punchTime || '').slice(0, 16).replace('T', ' '),
      reason: r.reason || '',
    },
    rawValues: {
      workDate: r.workDate || '',
      punchType: r.punchType || 'IN',
      punchTime: (r.punchTime || '').slice(0, 16).replace('T', ' '),
      reason: r.reason || '',
    },
  })), rows.map((r) => r.status))
  // 后端 VO 已下发审批实例号：反查失败时兜底保留，至少能打开审批详情
  list.forEach((row, i) => {
    if (!row.approvalInstanceId && rows[i]?.approvalInstanceId) {
      row.approvalInstanceId = rows[i]!.approvalInstanceId
    }
  })
  return {
    list,
    total: params.type || kw ? rows.length : pageOf(raw).total,
  }
}

/** 报销列表：keyword/status 下推后端，类型过滤按 expenseType 本地归类 */
export async function fetchExpenseRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  const raw = await apiRequest<RawPage<ExpenseVO>>({
    appCode: APP_CODE.finance,
    url: '/api/finance/expenses',
    data: { page: params.page, size: params.size, keyword: params.keyword || undefined, scope: 'mine' },
  })
  let rows = pageOf(raw).list
  if (params.type) rows = rows.filter((r) => r.expenseType === params.type)
  return {
    list: await withApprovalRefs('expense', rows.map((r) => ({
      id: String(r.id),
      no: r.no || '',
      category: r.expenseType,
      categoryName: r.expenseTypeName || r.expenseType,
      title: `${r.expenseTypeName || '报销'} · ¥${r.amount}`,
      summary: r.reason || '',
      time: (r.createdAt || r.date || '').slice(0, 16).replace('T', ' '),
      status: displayStatus('expense', r.status),
      values: {
        expenseType: r.expenseTypeName || r.expenseType,
        amount: String(r.amount ?? ''),
        date: r.date,
        reason: r.reason || '',
        no: r.no || '',
      },
      rawValues: {
        expenseType: r.expenseType || '',
        amount: String(r.amount ?? ''),
        date: r.date || '',
        reason: r.reason || '',
      },
    })), rows.map((r) => r.status)),
    total: params.type ? rows.length : pageOf(raw).total,
  }
}

/** 服务台工单列表：view=mine，category/keyword 下推后端 */
export async function fetchTicketRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  const raw = await apiRequest<RawPage<TicketVO>>({
    appCode: APP_CODE.service,
    url: '/api/service/tickets',
    data: {
      view: 'mine',
      current: params.page,
      size: params.size,
      keyword: params.keyword || undefined,
      category: params.type || undefined,
    },
  })
  const page = pageOf(raw)
  return {
    list: await withApprovalRefs('ticket', page.list.map((r) => ({
      id: String(r.id),
      no: r.no || '',
      category: r.category || '',
      categoryName: r.itemName || r.itemCode || '工单',
      title: r.title,
      summary: plainTextOf(r.description),
      time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
      status: displayStatus('ticket', r.status),
      values: {
        title: r.title,
        itemCode: r.itemCode || '',
        itemName: r.itemName || '',
        urgency: r.urgency || '',
        description: r.description || '',
        deptName: r.deptName || '',
        no: r.no || '',
      },
      rawValues: {
        title: r.title || '',
        itemCode: r.itemCode || '',
        itemName: r.itemName || '',
        urgency: r.urgency || '',
        description: r.description || '',
      },
    })), page.list.map((r) => r.status)),
    total: page.total,
  }
}

/**
 * 资产领用单：映射成标准审批记录，使「我的领用」可复用 FeatureRecordList 的
 * 「查看审批 / 撤回审批 / 查看」按钮与记录详情全屏页，与请假/加班体验一致。
 * 后端 createUse 已走审批并发起 asset.use.approve 实例。
 */
export async function fetchAssetUseRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  const raw = await fetchAssetUses(params, 'mine')
  let rows = raw.list
  if (params.type) rows = rows.filter((r) => r.status === params.type)
  const kw = params.keyword.trim().toLowerCase()
  if (kw) {
    rows = rows.filter((r) => [r.no, r.assetName, r.cardNo, r.purpose]
      .some((v) => (v || '').toLowerCase().includes(kw)))
  }
  return {
    list: await withApprovalRefs('asset-use', rows.map((r) => ({
      id: String(r.id),
      no: r.no || '',
      category: r.kind || '领用',
      categoryName: r.kind || '领用',
      title: `${r.assetName || '资产领用'} · ${r.kind || '领用'}`,
      summary: [r.purpose, r.remark].filter(Boolean).join(' · '),
      time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
      status: ASSET_USE_STATUS_NAMES[r.status || ''] || r.status || '—',
      values: {
        领用单号: r.no || '',
        资产名称: r.assetName || '',
        资产编号: r.cardNo || '',
        领用人: r.applicantName || '',
        使用部门: r.deptName || '',
        领用日期: r.useDate || '',
        领用类型: r.kind || '',
        预计归还: r.expectReturnDate || '',
        用途: r.purpose || '',
        备注: r.remark || '',
        状态: ASSET_USE_STATUS_NAMES[r.status || ''] || r.status || '',
      },
      rawValues: {
        cardNo: r.cardNo || '',
        useDate: r.useDate || '',
        kind: r.kind || '',
        expectReturnDate: r.expectReturnDate || '',
        purpose: r.purpose || '',
        remark: r.remark || '',
      },
    })), rows.map((r) => r.status)),
    total: params.type || kw ? rows.length : raw.total,
  }
}

/** 统一记录查询分发 */
export function fetchFeatureRecords(code: string, params: PageParams): Promise<PageData<FeatureRecord>> {
  switch (code) {
    case 'leave': return fetchLeaveRecords(params)
    case 'overtime': return fetchOvertimeRecords(params)
    case 'regularize': return fetchRegularizeRecords(params)
    case 'resign': return fetchResignRecords(params)
    case 'correction': return fetchCorrectionRecords(params)
    case 'expense': return fetchExpenseRecords(params)
    case 'ticket': return fetchTicketRecords(params)
    case 'asset-use': return fetchAssetUseRecords(params)
    default: return Promise.resolve({ list: [], total: 0 })
  }
}

// ---------------------------------------------------------------------------
// 提交：表单值 -> 后端 DTO（字段名与 PC 完全一致）
// ---------------------------------------------------------------------------

/** 请假：天数由服务端算，不传 days；时段/附件为可选。draft=true 只存草稿不发起审批。
 *  draftId 非空表示编辑草稿：后端校验归属后删旧建新。 */
export async function submitLeave(values: Record<string, string>, draft = false, draftId?: string): Promise<void> {
  const body: Record<string, unknown> = {
    leaveType: values.leaveType,
    startDate: values.startDate,
    endDate: values.endDate,
    reason: values.reason,
  }
  if (values.startTime) body.startTime = values.startTime
  if (values.endTime) body.endTime = values.endTime
  if (draft) body.draft = true
  if (draftId) body.draftId = draftId
  await apiRequest({ appCode: APP_CODE.ehr, url: '/api/ehr/leaves', method: 'POST', data: body })
}

/** 加班：startTime/endTime 为 HH:mm，type/hours 由服务端判定，不传。draft=true 只存草稿不发起审批。 */
export async function submitOvertime(values: Record<string, string>, draft = false, draftId?: string): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/overtimes',
    method: 'POST',
    data: {
      workDate: values.workDate,
      startTime: values.startTime,
      endTime: values.endTime,
      reason: values.reason || undefined,
      ...(draft ? { draft: true } : {}),
      ...(draftId ? { draftId } : {}),
    },
  })
}

/** 转正申请：先取当前员工档案 ID，再提交。draft=只存草稿；draftId=草稿续提；resubmitId=驳回/撤销保号重提。 */
export async function submitRegularize(
  values: Record<string, string>,
  draft = false,
  editId?: string,
  resubmit = false,
): Promise<void> {
  const me = await fetchMyEmployeeProfile()
  if (!me?.id) throw new Error('当前账号未关联员工档案，无法提交转正申请')
  const body: Record<string, unknown> = {
    regularizeDate: values.regularizeDate,
    selfReview: values.selfReview,
    workSummary: values.workSummary,
    reason: values.reason,
    nextPlan: values.nextPlan,
  }
  if (draft) body.draft = true
  if (editId) body[resubmit ? 'resubmitId' : 'draftId'] = editId
  await apiRequest({
    appCode: APP_CODE.ehr,
    url: `/api/ehr/employees/${me.id}/regularize-apply`,
    method: 'POST',
    data: body,
  })
}

/** 离职申请：draft=只存草稿；draftId=草稿续提；resubmitId=驳回/撤销保号重提。 */
export async function submitResign(
  values: Record<string, string>,
  draft = false,
  editId?: string,
  resubmit = false,
): Promise<void> {
  const body: Record<string, unknown> = {
    resignDate: values.resignDate,
    reason: values.reason,
  }
  if (values.handoverEmployeeId) body.handoverEmployeeId = values.handoverEmployeeId
  if (values.items) {
    try { body.items = JSON.parse(values.items) } catch { body.items = [values.items] }
  }
  if (values.handover) body.handover = values.handover
  if (values.noHandover === 'true' || values.noHandover === '1') body.noHandover = true
  if (draft) body.draft = true
  if (editId) body[resubmit ? 'resubmitId' : 'draftId'] = editId
  await apiRequest({ appCode: APP_CODE.ehr, url: '/api/ehr/approvals/resigns', method: 'POST', data: body })
}

/** 补卡：workDate=yyyy-MM-dd，punchType=IN/OUT，punchTime=yyyy-MM-dd HH:mm；补卡无草稿，提交即进入审批。 */
export async function submitCorrection(values: Record<string, string>): Promise<void> {
  const punchTime = values.punchTime
    ? values.punchTime.replace(' ', 'T') + (values.punchTime.length === 16 ? ':00' : '')
    : ''
  await apiRequest({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/corrections',
    method: 'POST',
    data: {
      // 与 PC 端一致：补卡日期取补卡时间的日期部分，避免两处日期不一致
      workDate: punchTime.slice(0, 10) || values.workDate,
      punchType: values.punchType,
      punchTime,
      reason: values.reason,
      type: 'MISSING_PUNCH',
    },
  })
}

/** 报销：建单落 DRAFT，draft=false 再调 submit 提交审批（与 PC 端一致）。
 *  draftId 非空表示编辑草稿：走 PUT 更新原单，不再新建。 */
export async function submitExpense(values: Record<string, string>, profile: ExpenseProfile, draft = false, draftId?: string): Promise<void> {
  const body = {
    applicant: profile.applicant,
    dept: profile.dept,
    expenseType: values.expenseType,
    reason: values.reason,
    amount: Number(values.amount),
    date: values.date,
    fileIds: [],
  }
  let id = draftId
  if (draftId) {
    await apiRequest({ appCode: APP_CODE.finance, url: `/api/finance/expenses/${draftId}`, method: 'PUT', data: body })
  } else {
    const created = await apiRequest<{ id: string }>({
      appCode: APP_CODE.finance, url: '/api/finance/expenses', method: 'POST', data: body,
    })
    id = created.id
  }
  if (!draft && id) {
    await apiRequest({
      appCode: APP_CODE.finance,
      url: `/api/finance/expenses/${id}/submit`,
      method: 'POST',
      data: {},
    })
  }
}

/** 附件控件以 JSON 字符串存表单值，转化为后端逗号分隔的 file_id。 */
function attachmentFileIdsOf(raw?: string): string {
  if (!raw) return ''
  try {
    const rows = JSON.parse(raw) as Array<{ fileId?: string }>
    return (Array.isArray(rows) ? rows : [])
      .map((r) => String(r?.fileId || '').trim())
      .filter(Boolean)
      .join(',')
  } catch {
    return ''
  }
}

/** 服务工单：建单落 DRAFT，draft=false 再调 submit（与 PC 端一致）。
 *  draftId 非空表示编辑草稿：走 PUT 更新原单，不再新建。 */
export async function submitTicket(values: Record<string, string>, catalog: ServiceCatalog, draft = false, draftId?: string): Promise<void> {
  const item = catalog.items.find((i) => i.value === values.itemCode)
  let kind = 'service'
  // category 用编码（IT/AD/HR），与 PC 端 CATEGORY_CODE 一致：
  // 优先取表单显式选择的服务分类，其次从事项编码前缀派生，remark 里的中文 category 仅展示用
  let category = values.serviceCategory || item?.category || values.itemCode?.split('-')[0] || values.category || ''
  if (item?.remark) {
    try {
      const meta = JSON.parse(item.remark) as { kind?: string }
      if (meta.kind) kind = meta.kind
    } catch { /* 容错：remark 非 JSON 时用默认值 */ }
  }
  const body = {
    title: values.title,
    category,
    itemCode: values.itemCode,
    itemName: item?.label || values.itemCode,
    kind,
    urgency: values.urgency || 'NORMAL',
    description: values.description,
    // 附件控件以 JSON 存在表单里；图片已作为富文本插图写进 description，这里只传文档 file_id。
    fileIds: attachmentFileIdsOf(values.attachments),
    // 以下字段与 PC TicketSaveRequest 对齐；expectDate 留空时后端按优先级默认计算
    expectDate: values.expectDate || undefined,
    deptName: values.deptName || undefined,
    applicantName: values.applicantName || undefined,
  }
  let id = draftId
  if (draftId) {
    await apiRequest({ appCode: APP_CODE.service, url: `/api/service/tickets/${draftId}`, method: 'PUT', data: body })
  } else {
    const created = await apiRequest<{ id: string }>({
      appCode: APP_CODE.service, url: '/api/service/tickets', method: 'POST', data: body,
    })
    id = created.id
  }
  if (!draft && id) {
    await apiRequest({
      appCode: APP_CODE.service,
      url: `/api/service/tickets/${id}/submit`,
      method: 'POST',
      data: {},
    })
  }
}

/* ---------------- 服务台工单详情 / 处理记录 / 对话 / 评价 ---------------- */

/** 工单详情：字段口径对齐 PC TicketResponse */
export function fetchTicketDetail(id: string): Promise<TicketDetailVO> {
  return apiRequest<TicketDetailVO>({
    appCode: APP_CODE.service,
    url: `/api/service/tickets/${id}`,
    offline: false,
  })
}

/** 工单处理记录（对话）：NOTE 为用户消息，其余为系统留痕 */
export async function fetchTicketLogs(id: string): Promise<TicketLogVO[]> {
  const data = await apiRequest<TicketLogVO[] | { list?: TicketLogVO[] }>({
    appCode: APP_CODE.service,
    url: `/api/service/tickets/${id}/logs`,
    offline: false,
  })
  return Array.isArray(data) ? data : (data?.list || [])
}

/** 发送处理记录消息：与 PC 同一 notes 接口，正文允许富文本 HTML；fileIds 随日志落库。 */
export async function addTicketNote(id: string, note: string, fileIds = ''): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.service,
    url: `/api/service/tickets/${id}/notes`,
    method: 'POST',
    data: { note, fileIds },
    offline: false,
  })
}

/** 工单附件预览：按工单持有的 file_ids 实时签名，用于提单附件在处理记录顶部展示。 */
export function fetchTicketAttachments(id: string): Promise<TicketAttachmentVO[]> {
  return apiRequest<TicketAttachmentVO[] | { list?: TicketAttachmentVO[] }>({
    appCode: APP_CODE.service,
    url: `/api/service/tickets/${id}/attachments`,
    offline: false,
  }).then((data) => (Array.isArray(data) ? data : (data?.list || [])))
}

/** 申请人关单：与 PC「确认完成」同一 close 接口 */
export async function closeTicket(id: string, note = '申请人确认完成'): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.service,
    url: `/api/service/tickets/${id}/close`,
    method: 'POST',
    data: { note },
    offline: false,
  })
}

/** 提交满意度评价：与 PC 同一 satisfactions 接口 */
export async function submitTicketRating(input: {
  ticketId: string
  score: number
  comment?: string
  tags?: string[]
}): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.service,
    url: '/api/service/satisfactions',
    method: 'POST',
    data: {
      ticketId: input.ticketId,
      score: input.score,
      comment: input.comment || '',
      tags: input.tags || [],
    },
    offline: false,
  })
}

/**
 * 正文插图上传：走 files/inline-upload（放行建单/编辑/对话发言权限），返回长期可读的稳定直链。
 * 只接受图片；后端接收 base64，App 端把本地图片读成 base64。
 */
export async function uploadTicketAttachment(file: {
  name: string
  type: string
  base64: string
}): Promise<{ fileId: string; name: string; url?: string }> {
  const data = await apiRequest<{ fileId?: string; name?: string; url?: string }>({
    appCode: APP_CODE.service,
    url: '/api/service/files/inline-upload',
    method: 'POST',
    data: {
      originalName: file.name,
      contentType: file.type || 'application/octet-stream',
      content: file.base64,
    },
    offline: false,
  })
  const url = data?.url
    ? (/^https?:\/\//i.test(data.url) ? data.url : `${config.apiBase}${data.url.startsWith('/') ? '' : '/'}${data.url}`)
    : undefined
  return {
    fileId: String(data?.fileId || ''),
    name: data?.name || file.name,
    url,
  }
}

/**
 * 普通附件上传：走 files/upload（已放行建单/编辑/对话发言），返回 file_id 供工单或处理记录落库。
 * 文件本体由统一文件服务托管，读取时由后端按 file_id 实时签名，不把临时 URL 写进 HTML。
 */
export async function uploadTicketFile(file: {
  name: string
  type: string
  base64: string
}): Promise<TicketAttachmentVO> {
  const data = await apiRequest<{ fileId?: string; name?: string; url?: string }>({
    appCode: APP_CODE.service,
    url: '/api/service/files/upload',
    method: 'POST',
    data: {
      originalName: file.name,
      contentType: file.type || 'application/octet-stream',
      content: file.base64,
    },
    offline: false,
  })
  return {
    fileId: String(data?.fileId || ''),
    name: data?.name || file.name,
    url: data?.url || undefined,
  }
}

/** 统一提交分发：返回 void，成功即视为进入审批/工单池。 */
export async function submitFeatureRecord(
  code: string,
  values: Record<string, string>,
  context?: { expenseProfile?: ExpenseProfile; serviceCatalog?: ServiceCatalog },
  draftId?: string,
  resubmit = false,
): Promise<boolean> {
  switch (code) {
    case 'leave': await submitLeave(values, false, draftId); return true
    case 'overtime': await submitOvertime(values, false, draftId); return true
    case 'regularize': await submitRegularize(values, false, draftId, resubmit); return true
    case 'resign': await submitResign(values, false, draftId, resubmit); return true
    case 'correction': await submitCorrection(values); return true
    case 'expense':
      if (!context?.expenseProfile) return false
      await submitExpense(values, context.expenseProfile, false, draftId); return true
    case 'ticket':
      if (!context?.serviceCatalog) return false
      await submitTicket(values, context.serviceCatalog, false, draftId); return true
    default: return false
  }
}

/** 统一保存草稿分发：只落草稿态，不发起审批/不进工单池。draftId 非空表示编辑已有草稿。 */
export async function saveDraftFeatureRecord(
  code: string,
  values: Record<string, string>,
  context?: { expenseProfile?: ExpenseProfile; serviceCatalog?: ServiceCatalog },
  draftId?: string,
): Promise<boolean> {
  switch (code) {
    case 'leave': await submitLeave(values, true, draftId); return true
    case 'overtime': await submitOvertime(values, true, draftId); return true
    case 'regularize': await submitRegularize(values, true, draftId); return true
    case 'resign': await submitResign(values, true, draftId); return true
    case 'expense':
      if (!context?.expenseProfile) return false
      await submitExpense(values, context.expenseProfile, true, draftId); return true
    case 'ticket':
      if (!context?.serviceCatalog) return false
      await submitTicket(values, context.serviceCatalog, true, draftId); return true
    default: return false
  }
}

// ---------------------------------------------------------------------------
// 信息查询类：工资条自助
// ---------------------------------------------------------------------------

interface PayrollSelfVO {
  id: string
  period: string
  title: string
  no?: string
  paidAt?: string | null
  confirmStatus?: string
}

interface PayrollSelfDetail {
  period?: string
  no?: string
  base?: number
  position?: number
  allowance?: number
  performance?: number
  seniority?: number
  bonus?: number
  adjustment?: number
  gross?: number
  social?: number
  socialDetail?: string
  tax?: number
  otherDeduct?: number
  attendanceDeduct?: number
  net?: number
  paidAt?: string | null
  confirmStatus?: string
}

const money = (v: unknown): string => (v === null || v === undefined ? '—' : `${Number(v).toFixed(2)} 元`)

/** 工资条列表：年份与关键字均下推后端，后端按 period 年份过滤并真分页。 */
export async function fetchPayslips(params: PageParams): Promise<PageData<InfoRow>> {
  const raw = await apiRequest<RawPage<PayrollSelfVO>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/payroll/self',
    data: {
      page: params.page, size: params.size,
      year: params.type || undefined,
      keyword: params.keyword || undefined,
    },
  })
  const page = pageOf(raw)
  return {
    list: page.list.map((r) => ({
      id: String(r.id),
      title: `${r.period} 工资条`,
      subtitle: r.title || `薪资核算单 ${r.no || ''}`,
      badge: r.confirmStatus === 'CONFIRMED' ? '已确认' : '待确认',
      time: (r.paidAt || '').slice(0, 10),
      category: (r.period || '').slice(0, 4),
      fields: [],
    })),
    total: page.total,
  }
}

/** 工资条可见年份（倒序），供 App 年份选择器使用。 */
export function fetchPayslipYears(): Promise<string[]> {
  return apiRequest<string[]>({ appCode: APP_CODE.ehr, url: '/api/ehr/payroll/self/years', offline: false })
}

/** 工资条详情：点击时按 id 拉明细，避免列表接口不带金额。 */
export async function fetchPayslipDetail(id: string): Promise<Array<{ label: string; value: string }>> {
  const d = await apiRequest<PayrollSelfDetail>({
    appCode: APP_CODE.ehr,
    url: `/api/ehr/payroll/self/${id}`,
  })
  return [
    { label: '期间', value: d.period || '' },
    { label: '基本工资', value: money(d.base) },
    { label: '岗位工资', value: money(d.position) },
    { label: '津贴', value: money(d.allowance) },
    { label: '绩效', value: money(d.performance) },
    { label: '司龄工资', value: money(d.seniority) },
    { label: '奖金', value: money(d.bonus) },
    { label: '调整', value: money(d.adjustment) },
    { label: '应发合计', value: money(d.gross) },
    { label: '社保个人部分', value: money(d.social) },
    { label: '社保明细', value: d.socialDetail || '' },
    { label: '个人所得税', value: money(d.tax) },
    { label: '其他扣款', value: money(d.otherDeduct) },
    { label: '考勤扣款', value: money(d.attendanceDeduct) },
    { label: '实发工资', value: money(d.net) },
    { label: '发放日期', value: (d.paidAt || '').slice(0, 10) },
  ]
}

// ---------------------------------------------------------------------------
// 组织通讯录：EHR 员工分页（appCode=ehr，/api/ehr/employees）
// ---------------------------------------------------------------------------

interface EmployeeVO {
  id: string
  empNo?: string
  name: string
  mobile?: string | null
  email?: string | null
  orgName?: string
  orgPathName?: string
  position?: string
  gender?: number
  status?: number
  statusName?: string
  /** 员工档案补充字段：通讯录详情展示，均为非敏感项（敏感字段后端已掩码且不下发展示） */
  nationName?: string
  educationName?: string
  politicalStatusName?: string
  maritalStatusName?: string
  nativePlace?: string
  hireDate?: string
  seniorityYears?: string
  accountUsername?: string
}

/** 当前登录人的员工档案（无档案时后端返回 null），给表单回填姓名/所属部门。 */
export interface CurrentEmployeeProfile {
  /** 员工档案 ID（雪花，后端字符串下发）；转正申请提交需要 */
  id?: string
  name?: string
  orgName?: string
  orgPathName?: string
  /** 员工状态码：30=试用期；转正申请仅试用期可发起，复职后重置为试用期可再次提交 */
  status?: number
  /** 状态中文：试用期 / 在职 等 */
  statusName?: string
  /** 入职日期（YYYY-MM-DD）：入职前的月份不生成考勤行，避免误判缺卡 */
  hireDate?: string
}

/** 当前登录人所属部门：服务端按账号 ID 反查 EHR 档案，不靠前端雪花 ID 匹配。 */
export async function fetchMyEmployeeProfile(): Promise<CurrentEmployeeProfile | null> {
  return apiRequest<CurrentEmployeeProfile | null>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/employees/me',
    offline: false,
  })
}

/** 通讯录列表：关键字/组织筛选下推后端，真分页；敏感手机号后端已按权限掩码。 */
export async function fetchContacts(params: PageParams, orgId?: string | null): Promise<PageData<InfoRow>> {
  const raw = await apiRequest<RawPage<EmployeeVO>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/employees',
    data: {
      page: params.page, size: params.size,
      keyword: params.keyword || undefined,
      ...(orgId ? { orgId } : {}),
      status: 40, reveal: true,
    },
  })
  return {
    list: pageOf(raw).list.map((r) => {
      const org = r.orgPathName || r.orgName || ''
      const position = r.position || ''
      return {
        id: String(r.id),
        title: r.name,
        subtitle: [org, position].filter(Boolean).join(' · '),
        badge: r.orgName || '员工',
        time: r.mobile || '',
        category: r.orgName || '',
        empNo: r.empNo || '',
        mobile: r.mobile || '',
        fields: [
          { label: '姓名', value: r.name },
          { label: '性别', value: r.gender === 1 ? '男' : r.gender === 2 ? '女' : '—' },
          { label: '部门', value: r.orgPathName || r.orgName || '—' },
          { label: '岗位', value: position || '—' },
          { label: '在职状态', value: r.statusName || '—' },
          { label: '手机', value: r.mobile || '—' },
          { label: '邮箱', value: r.email || '—' },
          { label: '工号', value: r.empNo || '—' },
          { label: '民族', value: r.nationName || '—' },
          { label: '学历', value: r.educationName || '—' },
          { label: '政治面貌', value: r.politicalStatusName || '—' },
          { label: '婚姻状况', value: r.maritalStatusName || '—' },
          { label: '籍贯', value: r.nativePlace || '—' },
          { label: '入职日期', value: r.hireDate || '—' },
          { label: '司龄', value: r.seniorityYears ? `${r.seniorityYears} 年` : '—' },
          { label: '登录账号', value: r.accountUsername || '—' },
        ],
      }
    }),
    total: pageOf(raw).total,
  }
}

// ---------------------------------------------------------------------------
// 我的资产：资产中心卡片分页（appCode=asset，/api/asset/cards）
// ---------------------------------------------------------------------------

export interface AssetCardVO {
  id: string
  assetNo?: string
  name: string
  category?: string
  spec?: string
  unit?: string
  originalValue?: string | number
  deptName?: string
  costCenter?: string
  custodian?: string
  status?: string
  createdAt?: string
}

/** 资产卡片名称对齐（PC 资产中心口径）。 */
export const ASSET_CATEGORY_NAMES: Record<string, string> = {
  IT_EQUIPMENT: '电子设备', IT设备: '电子设备', 电子设备: '电子设备',
  OFFICE: '办公设备', 办公设备: '办公设备', FURNITURE: '办公设备',
  NETWORK: '网络设备', NETWORK_EQUIPMENT: '网络设备', 网络设备: '网络设备',
  SPECIAL: '专用设备', 专用设备: '专用设备', CONTRACT: '电子设备',
}

export function assetCategoryName(code?: string): string {
  return (code && ASSET_CATEGORY_NAMES[code]) || code || '资产'
}

export const ASSET_STATUS_NAMES: Record<string, string> = {
  IDLE: '在库', IN_USE: '在用', REPAIR: '维修中', DISPOSED: '已报废',
}

/** 我的资产列表：当前登录人作为保管人，状态筛选下推后端，真分页。 */
export async function fetchMyAssets(params: PageParams): Promise<PageData<InfoRow>> {
  const status = params.type ? ASSET_STATUS_CODE[params.type] || params.type : undefined
  const raw = await apiRequest<RawPage<AssetCardVO>>({
    appCode: APP_CODE.asset,
    url: '/api/asset/cards',
    data: {
      current: params.page, size: params.size,
      keyword: params.keyword || undefined,
      status,
      scope: 'mine',
    },
  })
  return {
    list: pageOf(raw).list.map((r) => ({
      id: String(r.id),
      title: r.name,
      subtitle: `${r.assetNo || '—'} · ${r.category || '资产'}`,
      badge: ASSET_STATUS_NAMES[r.status || ''] || r.status || '—',
      time: (r.createdAt || '').slice(0, 10),
      category: r.status || '',
      fields: [
        { label: '资产名称', value: r.name },
        { label: '资产编号', value: r.assetNo || '—' },
        { label: '资产类别', value: r.category || '—' },
        { label: '规格型号', value: r.spec || '—' },
        { label: '原值', value: r.originalValue == null ? '—' : `${Number(r.originalValue).toFixed(2)} 元` },
        { label: '使用部门', value: r.deptName || '—' },
        { label: '保管人', value: r.custodian || '—' },
        { label: '状态', value: ASSET_STATUS_NAMES[r.status || ''] || r.status || '—' },
      ],
    })),
    total: pageOf(raw).total,
  }
}

const ASSET_STATUS_CODE: Record<string, string> = {
  在库: 'IDLE', 闲置: 'IDLE', 在用: 'IN_USE', 使用中: 'IN_USE', 维修中: 'REPAIR', 已报废: 'DISPOSED',
}

// ---------------------------------------------------------------------------
// 领用归还 / 调拨管理：与 PC 资产中心共用 /api/asset/**，移动端只查本人相关单据
// ---------------------------------------------------------------------------

/** 可领用资产：在库卡片，供领用单选择资产编号。 */
export async function fetchAvailableAssets(keyword: string, page = 1, size = 20): Promise<PageData<AssetCardVO>> {
  const raw = await apiRequest<RawPage<AssetCardVO>>({
    appCode: APP_CODE.asset,
    url: '/api/asset/cards',
    data: { current: page, size, keyword: keyword || undefined, status: 'IDLE' },
  })
  return pageOf(raw)
}

/** 我的资产卡片：调拨发起时从本人保管资产中多选。 */
export async function fetchMyAssetCards(keyword: string, status: string, page = 1, size = 20): Promise<PageData<AssetCardVO>> {
  const raw = await apiRequest<RawPage<AssetCardVO>>({
    appCode: APP_CODE.asset,
    url: '/api/asset/cards',
    data: {
      current: page, size, keyword: keyword || undefined,
      status: status || undefined, scope: 'mine',
    },
  })
  return pageOf(raw)
}

/** 领用单字段对齐后端 UseResponse。 */
export interface AssetUseVO {
  id: string
  no?: string
  cardNo?: string
  assetName?: string
  applicantName?: string
  deptName?: string
  useDate?: string
  kind?: string
  expectReturnDate?: string
  purpose?: string
  remark?: string
  returnDate?: string
  /** IN_USE=已领用，RETURNED=已归还，APPROVING=审批中 */
  status?: string
  approvalInstanceId?: string
  createdAt?: string
}

export const ASSET_USE_STATUS_NAMES: Record<string, string> = {
  IN_USE: '已领用', RETURNED: '已归还', APPROVING: '审批中',
  REJECTED: '已驳回', CANCELLED: '已取消', DONE: '完成',
}

/** 我的领用单：scope=mine 下推后端，只返回当前登录人申请的记录。 */
export async function fetchAssetUses(params: PageParams, scope = 'mine'): Promise<PageData<AssetUseVO>> {
  const raw = await apiRequest<RawPage<AssetUseVO>>({
    appCode: APP_CODE.asset,
    url: '/api/asset/uses',
    data: {
      current: params.page, size: params.size,
      keyword: params.keyword || undefined,
      status: params.type || undefined,
      scope,
    },
  })
  return pageOf(raw)
}

/** 新建领用单：字段与后端 UseSaveRequest 一致，申请人留空时服务端按登录人补齐。 */
export async function createAssetUse(input: {
  cardNo: string
  applicantName?: string
  deptName?: string
  useDate: string
  kind: string
  expectReturnDate?: string
  purpose: string
  remark?: string
}): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.asset,
    url: '/api/asset/uses',
    method: 'POST',
    data: {
      cardNo: input.cardNo,
      applicantName: input.applicantName || undefined,
      deptName: input.deptName || undefined,
      useDate: input.useDate,
      kind: input.kind,
      expectReturnDate: input.expectReturnDate || undefined,
      purpose: input.purpose,
      remark: input.remark || undefined,
    },
  })
}

/** 领用人本人归还：服务端再次校验申请人身份。 */
export async function returnAssetUse(id: string): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.asset,
    url: `/api/asset/uses/${id}/return`,
    method: 'POST',
  })
}

/** 调拨单字段对齐后端 TransferResponse。 */
export interface AssetTransferVO {
  id: string
  no?: string
  cardNo?: string
  assetName?: string
  fromCustodian?: string
  transferDate?: string
  fromDept?: string
  fromCostCenter?: string
  toDept?: string
  custodian?: string
  toCostCenter?: string
  orgName?: string
  /** WAITING=待接收，CONFIRMED=已接收，CANCELLED=已撤回 */
  status?: string
  createdAt?: string
  updatedAt?: string
}

export const ASSET_TRANSFER_STATUS_NAMES: Record<string, string> = {
  WAITING: '待接收', CONFIRMED: '已接收', DONE: '完成', CANCELLED: '已撤回',
}

/**
 * 调拨列表：scope=out 我调出的（全部状态），scope=in 待我接收（只看 WAITING），scope=mine 两者都要。
 * 待我接收必须在服务端同时按接收人和 WAITING 过滤，否则会混入已接收的历史单。
 */
export async function fetchAssetTransfers(params: PageParams, scope: 'out' | 'in' | 'mine' = 'mine'): Promise<PageData<AssetTransferVO>> {
  const status = params.type || (scope === 'in' ? 'WAITING' : '')
  const raw = await apiRequest<RawPage<AssetTransferVO>>({
    appCode: APP_CODE.asset,
    url: '/api/asset/transfers',
    data: {
      current: params.page, size: params.size,
      keyword: params.keyword || undefined,
      ...(status ? { status } : {}),
      scope,
    },
  })
  return pageOf(raw)
}

/** 批量调拨：从我的资产中多选，一个事务生成多张待接收调拨单。 */
export async function createAssetTransferBatch(input: {
  cardNos: string[]
  fromCustodian?: string
  toCustodian: string
  toDept?: string
  toCostCenter?: string
  transferDate: string
  orgName?: string
}): Promise<number> {
  const raw = await apiRequest<AssetTransferVO[] | null>({
    appCode: APP_CODE.asset,
    url: '/api/asset/transfers/batch',
    method: 'POST',
    data: {
      cardNos: input.cardNos,
      fromCustodian: input.fromCustodian || undefined,
      toCustodian: input.toCustodian,
      toDept: input.toDept || undefined,
      toCostCenter: input.toCostCenter || undefined,
      transferDate: input.transferDate,
      orgName: input.orgName || undefined,
    },
  })
  return Array.isArray(raw) ? raw.length : input.cardNos.length
}

/** 接收人本人确认调拨：确认后卡片归属才变更。 */
export async function confirmAssetTransfer(id: string): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.asset,
    url: `/api/asset/transfers/${id}/confirm`,
    method: 'POST',
  })
}

/** 调拨人本人撤回待接收的调拨单：撤回后单据 CANCELLED，资产恢复调拨前状态。 */
export async function withdrawAssetTransfer(id: string): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.asset,
    url: `/api/asset/transfers/${id}/withdraw`,
    method: 'POST',
  })
}

export function fetchInfoRows(kind: string, params: PageParams, orgId?: string | null): Promise<PageData<InfoRow>> {
  if (kind === 'payslip') return fetchPayslips(params)
  if (kind === 'contacts') return fetchContacts(params, orgId)
  if (kind === 'asset') return fetchMyAssets(params)
  return Promise.resolve({ list: [], total: 0 })
}

// ---------------------------------------------------------------------------
// 考勤：我的月考勤 + 补卡（下班打卡走 punches/mine）
// ---------------------------------------------------------------------------

interface AttendanceDailyVO {
  workDate: string
  firstIn?: string | null
  lastOut?: string | null
  workMinutes?: number | null
  statusName?: string
  status?: string
  lateMinutes?: number | null
  earlyMinutes?: number | null
}

function hhmm(value?: string | null): string {
  if (!value) return '--'
  if (value.length >= 16) return value.slice(11, 16)
  return value.slice(0, 5)
}

function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

function dateNow(): string {
  const d = new Date()
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`
}

function monthNow(): string {
  return dateNow().slice(0, 7)
}

/** 当前月，供 App 月份选择器初始化。 */
export function currentMonth(): string {
  return monthNow()
}

function daysInMonth(month: string): number {
  const [year, mm] = month.split('-').map(Number)
  return new Date(year, mm, 0).getDate()
}

function isWeekend(date: string): boolean {
  const [year, mm, dd] = date.split('-').map(Number)
  const day = new Date(year, mm - 1, dd).getDay()
  return day === 0 || day === 6
}

function isExceptionRow(row: AttendanceDailyVO): boolean {
  const status = String(row.status || '').toUpperCase()
  if (status === 'REST' || status === 'NORMAL') return (row.lateMinutes || 0) > 0 || (row.earlyMinutes || 0) > 0
  if (status === 'LEAVE') return false
  return true
}

/**
 * 后端只返回已有日结果（当前月可能尚未生成到今天），这里按月份补齐完整日历：
 * 当前月展示 1 号至今天，历史月展示整月；无记录的周末标记「休息」，工作日标记「缺卡」；倒序输出。
 * 入职日期之前的日期不属于本人考勤周期，不补行也不计入缺卡。
 */
function toAttendanceDays(rows: AttendanceDailyVO[], month: string, hireDate?: string): AttendanceDay[] {
  const validHire = hireDate && /^\d{4}-\d{2}-\d{2}$/.test(hireDate) ? hireDate : ''
  if (validHire && month < validHire.slice(0, 7)) return []
  const startDay = validHire && month === validHire.slice(0, 7)
    ? Math.max(1, Number(validHire.slice(8, 10))) : 1
  const endDay = month === monthNow() ? Number(dateNow().slice(8, 10)) : daysInMonth(month)
  const byDate = new Map<string, AttendanceDailyVO>()
  for (const row of rows || []) {
    const date = String(row.workDate || '').slice(0, 10)
    if (date && (!validHire || date >= validHire)) byDate.set(date, row)
  }
  const days: AttendanceDay[] = []
  for (let day = startDay; day <= endDay; day++) {
    const date = `${month}-${pad2(day)}`
    const row = byDate.get(date)
    const status = row
      ? (row.statusName || row.status || '正常')
      : (isWeekend(date) ? '休息' : '缺卡')
    days.push({
      day: date.slice(5),
      date,
      clockIn: hhmm(row?.firstIn),
      clockOut: hhmm(row?.lastOut),
      hours: row?.workMinutes ? (Number(row.workMinutes) / 60).toFixed(1) : '--',
      status,
    })
  }
  return days.reverse()
}

/** 指定月份的打卡记录（倒序、含休息日）；本月只到今天，历史月为整月；入职前不生成缺卡。 */
export async function fetchAttendanceRecords(month: string, hireDate?: string): Promise<AttendanceDay[]> {
  const rows = await apiRequest<AttendanceDailyVO[]>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/my',
    data: { month },
    offline: false,
  })
  return toAttendanceDays(rows || [], month, hireDate)
}

/** 今日考勤卡片 + 当前月记录：顶部日期固定为今天，不受记录区选中月份影响。 */
export async function fetchAttendanceSnapshot(hireDate?: string): Promise<AttendanceSnapshot> {
  // 「今日」按配置中心考勤日切点由后端换算（如凌晨 6 点前算前一天），
  // 保证与打卡落库归日、日汇总口径一致；接口不可用时回退本地自然日。
  let today = dateNow()
  try {
    const businessDate = await apiRequest<string>({
      appCode: APP_CODE.ehr,
      url: '/api/ehr/attendance/today',
      offline: false,
    })
    if (/^\d{4}-\d{2}-\d{2}$/.test(String(businessDate || ''))) today = String(businessDate)
  } catch {
    // 配置中心/接口异常时按自然日兜底，不影响打卡页可用
  }
  const month = today.slice(0, 7)
  const rows = await apiRequest<AttendanceDailyVO[]>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/my',
    data: { month },
    offline: false,
  })
  const list = rows || []
  const todayRow = list.find((r) => String(r.workDate || '').slice(0, 10) === today)
  const monthStart = `${month}-01`
  const exceptionCount = list.filter((r) => {
    const date = String(r.workDate || '').slice(0, 10)
    return date >= monthStart && date <= today && (!hireDate || date >= hireDate) && isExceptionRow(r)
  }).length
  return {
    date: today,
    clockIn: hhmm(todayRow?.firstIn),
    clockOut: hhmm(todayRow?.lastOut),
    clockedOut: !!todayRow?.lastOut,
    exceptionCount,
    week: toAttendanceDays(list, month, hireDate),
  }
}

/** 当前登录人的移动打卡配置与定位判定：部门（含祖先）优先，未配置回退城市默认点。 */
export interface AttendancePunchConfig {
  city: string
  /** 命中的部门组织节点；空=城市默认点 */
  orgId?: string | null
  orgName?: string | null
  /** DEPT=部门配置 / CITY=城市默认点 */
  source?: string | null
  configured: boolean
  allowFieldwork: boolean
  withinRange: boolean
  distanceMeters: number
  locationName?: string | null
  address?: string | null
  longitude?: number | string | null
  latitude?: number | string | null
  radiusMeters?: number | null
}

export interface PunchCoordinate {
  longitude: number
  latitude: number
}

export interface PunchAction {
  label: string
  type: 'IN' | 'OUT'
  disabled: boolean
  reason: string
}

/** 打卡配置：传定位后由后端判定是否在范围内。 */
export function fetchAttendancePunchConfig(coord?: PunchCoordinate): Promise<AttendancePunchConfig> {
  return apiRequest<AttendancePunchConfig>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/locations/current',
    data: coord ? { longitude: coord.longitude, latitude: coord.latitude } : {},
    offline: false,
  })
}

/**
 * 打卡按钮文案与可用性：
 * - 未配置部门或城市打卡点 / 定位失败 / 范围外且未开外勤 → 置灰；
 * - 范围内且 12 点前未打上班卡 → 上班打卡，其余为下班打卡；
 * - 外勤开启时范围外统一显示「外勤打卡」，实际 IN/OUT 由服务端按 12 点规则判定。
 */
export function resolvePunchAction(
  config: AttendancePunchConfig | null,
  clockIn: string | null | undefined,
  now: Date = new Date(),
): PunchAction {
  const fieldworkMode = !!config && config.configured && !config.withinRange && config.allowFieldwork
  const beforeNoon = now.getHours() < 12
  // hhmm() 把无打卡记录归一为 '--'；占位符不是有效打卡，不能当成已打上班卡。
  const hasClockIn = !!clockIn && clockIn !== '--' && clockIn !== '--:--'
  const needIn = beforeNoon && !hasClockIn
  const type: 'IN' | 'OUT' = needIn ? 'IN' : 'OUT'
  if (!config || !config.configured) {
    return { label: '打卡', type, disabled: true, reason: '当前部门或城市未配置打卡地点' }
  }
  if (config.distanceMeters < 0) {
    return { label: fieldworkMode ? '外勤打卡' : '打卡', type, disabled: true, reason: '请先获取定位' }
  }
  if (!config.withinRange && !config.allowFieldwork) {
    return { label: '外勤打卡', type, disabled: true, reason: '不在打卡范围内，且未开启外勤打卡' }
  }
  if (fieldworkMode) return { label: '外勤打卡', type, disabled: false, reason: '' }
  return { label: needIn ? '上班打卡' : '下班打卡', type, disabled: false, reason: '' }
}

/** App 定位打卡：服务端落流水、判定上下班与外勤，并刷新当日结果。 */
export async function submitAttendancePunch(coord: PunchCoordinate, remark = ''): Promise<AttendanceSnapshot> {
  await apiRequest({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/punches/self',
    method: 'POST',
    data: { longitude: coord.longitude, latitude: coord.latitude, remark },
    offline: false,
  })
  return fetchAttendanceSnapshot()
}

/** 兼容旧调用：原下班补卡接口保留，App 打卡统一走 submitAttendancePunch。 */
export async function clockOut(): Promise<AttendanceSnapshot> {
  const now = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  const punchTime = `${pad(now.getHours())}:${pad(now.getMinutes())}`
  await apiRequest({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/punches/mine',
    method: 'POST',
    data: { punchTime, punchType: 'OUT', remark: '移动端下班打卡' },
  })
  return fetchAttendanceSnapshot()
}

// ---------------------------------------------------------------------------
// 知识库（北极星卷）：知识浏览 / 我的收藏
// 与 PC polaris-wiki-web 共用 /api/wiki/** 后端，appCode=wiki 静默换票。
// 雪花 ID 一律字符串，前端不转数字；字段与 ArticleVO / FavoriteVO 严格对齐。
// ---------------------------------------------------------------------------

/** 知识条目：对应后端 WikiVOs.ArticleVO，仅取移动端展示所需字段 */
export interface WikiArticle {
  id: string
  no: string
  title: string
  summary: string
  content: string
  contentType: string
  category: string
  tags: string[]
  visibility: string
  spaceName: string
  authorName: string
  status: string
  viewCount: number
  likeCount: number
  favoriteCount: number
  updatedAt: string
  publishedAt: string
  attachments: Array<{ fileId: string; name: string; url: string }>
}

/** 我的收藏条目：对应后端 FavoriteVO */
export interface WikiFavorite {
  id: string
  no: string
  title: string
  category?: string
  spaceName: string
  authorName: string
  visibility: string
  updatedAt: string
  kind: 'favorite' | 'like' | 'published'
}

const WIKI_CATEGORY_FALLBACK: DictOption[] = [
  { value: 'GENERAL', label: '通用知识' }, { value: 'POLICY', label: '制度规范' },
  { value: 'TECH', label: '技术文档' }, { value: 'PRODUCT', label: '产品资料' },
  { value: 'MANUAL', label: '操作手册' }, { value: 'PROCESS', label: '业务流程' },
  { value: 'FAQ', label: '常见问题' }, { value: 'CASE', label: '案例复盘' },
]

/** 知识分类字典：settings 公共字典 wiki.article.category，失败时用种子兜底 */
export async function loadWikiCategories(): Promise<DictOption[]> {
  try {
    const rows = await apiRequest<DictOption[]>({
      appCode: APP_CODE.settings,
      url: '/api/settings/public/dicts/wiki.article.category',
    })
    return rows && rows.length ? rows : WIKI_CATEGORY_FALLBACK
  } catch {
    return WIKI_CATEGORY_FALLBACK
  }
}

export interface WikiBrowseParams {
  /** public=公开知识 / scoped=授权知识 */
  view: 'public' | 'scoped'
  keyword?: string
  category?: string
  current: number
  size: number
}

/** 知识浏览列表：/api/wiki/browse/articles，固定只看已发布 */
export async function fetchWikiBrowseArticles(params: WikiBrowseParams): Promise<PageData<WikiArticle>> {
  const raw = await apiRequest<RawPage<WikiArticle> | null>({
    appCode: APP_CODE.wiki,
    url: withQuery('/api/wiki/browse/articles', {
      view: params.view,
      keyword: params.keyword || undefined,
      category: params.category || undefined,
      current: String(params.current),
      size: String(params.size),
    }),
  })
  return pageOf(raw)
}

/** 知识详情：/api/wiki/browse/articles/{id}，草稿被后端拒绝 */
export async function fetchWikiArticle(id: string): Promise<WikiArticle> {
  return apiRequest<WikiArticle>({
    appCode: APP_CODE.wiki,
    url: `/api/wiki/browse/articles/${encodeURIComponent(id)}`,
  })
}

export interface WikiFavoriteParams {
  kind: 'favorite' | 'like' | 'published'
  keyword?: string
}

/** 我的收藏/点赞/发布：/api/wiki/favorites，非分页接口返回数组 */
export async function fetchWikiFavorites(params: WikiFavoriteParams): Promise<WikiFavorite[]> {
  const raw = await apiRequest<WikiFavorite[] | null>({
    appCode: APP_CODE.wiki,
    url: withQuery('/api/wiki/favorites', {
      kind: params.kind,
      keyword: params.keyword || undefined,
    }),
  })
  return Array.isArray(raw) ? raw : []
}

/** 收藏/点赞状态：/api/wiki/articles/{id}/favorite */
export async function fetchWikiInteraction(id: string): Promise<{ favorite: boolean; like: boolean }> {
  const raw = await apiRequest<Record<string, boolean>>({
    appCode: APP_CODE.wiki,
    url: `/api/wiki/articles/${encodeURIComponent(id)}/favorite`,
  })
  return { favorite: !!raw?.favorite, like: !!raw?.like }
}

/** 收藏/点赞切换：返回切换后是否处于激活态 */
async function toggleWikiFlag(id: string, flag: 'favorite' | 'like'): Promise<boolean> {
  const raw = await apiRequest<{ active: boolean }>({
    appCode: APP_CODE.wiki,
    url: `/api/wiki/articles/${encodeURIComponent(id)}/${flag}`,
    method: 'POST',
    data: {},
    offline: false,
  })
  return !!raw?.active
}

export function toggleWikiFavorite(id: string): Promise<boolean> {
  return toggleWikiFlag(id, 'favorite')
}

export function toggleWikiLike(id: string): Promise<boolean> {
  return toggleWikiFlag(id, 'like')
}

/** 分类编码 → 中文，供列表/详情展示，未命中回退原值 */
export function wikiCategoryText(category: string | undefined, options: DictOption[]): string {
  if (!category) return '-'
  return options.find((o) => o.value === category)?.label || category
}

// ---------------------------------------------------------------------------
// 审批配置：转签 + 常用审批语（App 管理端，走 settings admin 接口，静默换 settings 票）
// ---------------------------------------------------------------------------

/** 转签配置（对应 settings ApprDelegate） */
export interface ApprDelegateConfig {
  id?: string
  ownerId: string
  ownerName?: string
  delegateId: string
  delegateName?: string
  appCode?: string | null
  bizType?: string | null
  startTime: string
  endTime: string
  enabled?: number
  remark?: string
  createdAt?: string
}

/** 审批配置权限码 */
export const APPROVAL_CFG_PERM = {
  delegateView: 'approval:delegate:view',
  delegateManage: 'approval:delegate:manage',
  opinionView: 'approval:opinion:view',
  opinionManage: 'approval:opinion:manage',
} as const

function cfgList<T>(raw: unknown): T[] {
  if (Array.isArray(raw)) return raw as T[]
  const box = raw as { data?: T[] } | null
  return box?.data || []
}

/** 启用中的应用清单（归属应用下拉用） */
export interface AppBrief { code: string; name: string }
export async function fetchApprovalApps(): Promise<AppBrief[]> {
  const raw = await apiRequest<unknown>({ appCode: APP_CODE.settings, url: '/api/settings/approval/apps', offline: false })
  return cfgList<AppBrief>(raw)
}

/** 审批类型（场景注册表投影）：bizType 编码 + bizName 名称 + appCode 归属应用 */
export interface ApprovalBizType { bizType: string; bizName: string; appCode?: string | null }
export async function fetchApprovalBizTypes(): Promise<ApprovalBizType[]> {
  const raw = await apiRequest<unknown>({ appCode: APP_CODE.settings, url: '/api/settings/approval/biz-types', offline: false })
  return cfgList<ApprovalBizType>(raw)
}

/** 转签配置列表 */
export async function fetchDelegates(): Promise<ApprDelegateConfig[]> {
  const raw = await apiRequest<unknown>({ appCode: APP_CODE.settings, url: '/api/settings/approval/delegates', offline: false })
  return cfgList<ApprDelegateConfig>(raw).map((d) => ({ ...d, id: String(d.id) }))
}

/** 新增/编辑转签；同维度时段重叠后端拒绝（8218） */
export async function saveDelegateConfig(body: ApprDelegateConfig): Promise<string> {
  const res = await apiRequest<unknown>({
    appCode: APP_CODE.settings, url: '/api/settings/approval/delegates', method: 'POST',
    data: { ...body }, offline: false,
  })
  return typeof res === 'string' ? res : String((res as { data?: unknown })?.data || '')
}

export async function deleteDelegateConfig(id: string): Promise<void> {
  await apiRequest({ appCode: APP_CODE.settings, url: `/api/settings/approval/delegates/${id}`, method: 'DELETE', offline: false })
}

/** 常用审批语（对应 settings ApprovalOpinion） */
export interface ApprovalOpinionConfig {
  id?: string
  groupType: 'APPROVE' | 'REJECT'
  appCode?: string | null
  content: string
  sort?: number
  enabled?: number
}

/** 常用审批语列表（管理端全量） */
export async function fetchOpinions(): Promise<ApprovalOpinionConfig[]> {
  const raw = await apiRequest<unknown>({ appCode: APP_CODE.settings, url: '/api/settings/approval/opinions', offline: false })
  return cfgList<ApprovalOpinionConfig>(raw).map((o) => ({ ...o, id: String(o.id) }))
}

export async function saveOpinionConfig(body: ApprovalOpinionConfig): Promise<string> {
  const res = await apiRequest<unknown>({
    appCode: APP_CODE.settings, url: '/api/settings/approval/opinions', method: 'POST',
    data: { ...body }, offline: false,
  })
  return typeof res === 'string' ? res : String((res as { data?: unknown })?.data || '')
}

export async function deleteOpinionConfig(id: string): Promise<void> {
  await apiRequest({ appCode: APP_CODE.settings, url: `/api/settings/approval/opinions/${id}`, method: 'DELETE', offline: false })
}

// ---------------------------------------------------------------------------
// 通知中心：EHR 公告（/api/ehr/announcements）+ 消息中心全部已读
// ---------------------------------------------------------------------------

/** 公告附件行（列表接口也带，供「有附件」标记与详情预览） */
export interface AnnouncementAttachmentItem {
  id: string
  fileName?: string
  size?: number
  mime?: string
  downloadUrl?: string
}

/** 通知公告行：列表接口 content 为 null，详情接口返回富文本正文 */
export interface AnnouncementItem {
  id: string
  announcementNo?: string
  title?: string
  summary?: string
  category?: string
  categoryName?: string
  content?: string | null
  targetOrgNames?: string
  publisherName?: string
  pinned?: number | boolean
  publishAt?: string
  read?: boolean
  attachments?: AnnouncementAttachmentItem[]
}

/**
 * 我的公告分页（已发布且对当前人可见）。后端 R.Page 壳为 {list,total}，
 * 兼容 records；带个人已读态，不走离线缓存。
 */
export async function fetchAnnouncements(params: {
  page: number
  size: number
  category?: string
  keyword?: string
  unreadOnly?: boolean
}): Promise<{ list: AnnouncementItem[]; total: number }> {
  const data = await apiRequest<{ list?: AnnouncementItem[]; records?: AnnouncementItem[]; total?: number } | null>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/announcements',
    data: {
      page: params.page,
      size: params.size,
      category: params.category || undefined,
      keyword: params.keyword || undefined,
      unreadOnly: params.unreadOnly ? true : undefined,
    },
    offline: false,
  })
  const rows = data?.list ?? data?.records ?? []
  return {
    list: rows.map((r) => ({ ...r, id: String(r.id), attachments: r.attachments || [] })),
    total: Number(data?.total || rows.length),
  }
}

/** 公告详情：后端打开即记读，返回富文本正文 content 与附件 */
export async function fetchAnnouncementDetail(id: string): Promise<AnnouncementItem> {
  const data = await apiRequest<AnnouncementItem>({
    appCode: APP_CODE.ehr,
    url: `/api/ehr/announcements/${id}`,
    offline: false,
  })
  return { ...data, id: String(data?.id ?? id) }
}

/** 公告未读数（用于 tab 角标） */
export async function fetchAnnouncementUnreadCount(): Promise<number> {
  try {
    const data = await apiRequest<unknown>({
      appCode: APP_CODE.ehr, url: '/api/ehr/announcements/unread-count', offline: false,
    })
    const n = typeof data === 'number' ? data : Number((data as { count?: number } | null)?.count || 0)
    return Number.isFinite(n) ? n : 0
  } catch {
    return 0
  }
}

/** 消息中心待办/消息全部已读（settings /my/read-all） */
export async function readAllNotices(): Promise<void> {
  await apiRequest({
    appCode: APP_CODE.settings, url: '/api/settings/notices/my/read-all', method: 'POST', offline: false,
  })
}

/** 消息中心待办/消息未读数（settings /my/unread-count），用于 tab 角标；kind=1 待办 / 2 消息，不传为全部 */
export async function fetchNoticeUnreadCount(kind?: 1 | 2): Promise<number> {
  try {
    const data = await apiRequest<unknown>({
      appCode: APP_CODE.settings, url: '/api/settings/notices/my/unread-count',
      data: { kind }, offline: false,
    })
    const n = typeof data === 'number' ? data : Number((data as { count?: number } | null)?.count || 0)
    return Number.isFinite(n) ? n : 0
  } catch {
    return 0
  }
}

/** 公告附件下载 URL（下载端点需鉴权，由详情页带 token 请求） */
export function announcementAttachmentUrl(id: string): string {
  return `${config.apiBase}/api/ehr/announcements/attachments/${id}/download`
}
