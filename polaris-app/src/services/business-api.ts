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
  title: string
  applicantName?: string
  status: number
  statusName?: string
  currentStep?: number
  totalStep?: number
  createdAt?: string
  finishedAt?: string
  formData?: Record<string, unknown>
  steps?: Array<{ seq: number; name: string; state: string; conditionDesc?: string }>
  tasks?: Array<{
    id: string
    stepSeq: number
    stepName: string
    approverName: string
    delegateOwnerName?: string
    status: number
    statusName?: string
    opinion?: string
    actedAt?: string
  }>
}

/** 审批渲染上下文：字段值已由服务端翻译，前端只负责展示 */
export interface ApprovalContext {
  instanceId: string
  status: number
  statusName?: string
  values?: Record<string, unknown>
  labels?: Record<string, string>
}

/** 与 Web 同源的 bizType；同一业务可能走普通/高级两条模板，都要反查 */
const APPROVAL_BIZ_TYPES: Record<string, string[]> = {
  leave: ['ehr.leave'],
  overtime: ['ehr.overtime', 'ehr.overtime.hr'],
  expense: ['finance.expense', 'finance.expense.senior'],
  ticket: ['service.ticket.approve', 'service.ticket.approve.senior'],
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
  if (code === 'leave' || code === 'overtime') return Number(rawStatus) === 9
  return String(rawStatus).toUpperCase() === 'DRAFT'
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

/** 审批详情 + 渲染上下文，两个接口都走统一账号中心代理。 */
export async function fetchApprovalDetail(instanceId: string): Promise<ApprovalInstance> {
  return apiRequest<ApprovalInstance>({
    appCode: APP_CODE.account,
    url: `/api/accounts/approvals/${instanceId}`,
  })
}

export async function fetchApprovalContext(instanceId: string): Promise<ApprovalContext> {
  return apiRequest<ApprovalContext>({
    appCode: APP_CODE.account,
    url: `/api/accounts/approvals/${instanceId}/context`,
    data: { view: 'APPROVAL' },
  })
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

/** 删除本人草稿：EHR 用新增端点，报销/服务台复用后端已有的 DRAFT 删除。 */
export async function deleteFeatureRecord(code: string, id: string): Promise<boolean> {
  const urlByCode: Record<string, string> = {
    leave: `/api/ehr/leaves/${id}`,
    overtime: `/api/ehr/attendance/overtimes/${id}`,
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
  urgency?: string
  description?: string
  status: string
  deptName?: string
  createdAt?: string
  sourceNo?: string
}

function timeText(value?: string): string {
  return value || ''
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
    })), rows.map((r) => r.status)),
    total: params.type || kw ? rows.length : pageOf(raw).total,
  }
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
    })), rows.map((r) => r.status)),
    total: params.type || kw ? rows.length : pageOf(raw).total,
  }
}

/** 报销列表：keyword/status 下推后端，类型过滤按 expenseType 本地归类 */
export async function fetchExpenseRecords(params: PageParams): Promise<PageData<FeatureRecord>> {
  const raw = await apiRequest<RawPage<ExpenseVO>>({
    appCode: APP_CODE.finance,
    url: '/api/finance/expenses',
    data: { page: params.page, size: params.size, keyword: params.keyword || undefined },
  })
  let rows = pageOf(raw).list
  if (params.type) rows = rows.filter((r) => r.expenseType === params.type)
  return {
    list: await withApprovalRefs('expense', rows.map((r) => ({
      id: String(r.id),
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
      category: r.category || '',
      categoryName: r.itemName || r.itemCode || '工单',
      title: r.title,
      summary: r.description || '',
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
    })), page.list.map((r) => r.status)),
    total: page.total,
  }
}

/** 统一记录查询分发 */
export function fetchFeatureRecords(code: string, params: PageParams): Promise<PageData<FeatureRecord>> {
  switch (code) {
    case 'leave': return fetchLeaveRecords(params)
    case 'overtime': return fetchOvertimeRecords(params)
    case 'expense': return fetchExpenseRecords(params)
    case 'ticket': return fetchTicketRecords(params)
    default: return Promise.resolve({ list: [], total: 0 })
  }
}

// ---------------------------------------------------------------------------
// 提交：表单值 -> 后端 DTO（字段名与 PC 完全一致）
// ---------------------------------------------------------------------------

/** 请假：天数由服务端算，不传 days；时段/附件为可选。draft=true 只存草稿不发起审批。 */
export async function submitLeave(values: Record<string, string>, draft = false): Promise<void> {
  const body: Record<string, unknown> = {
    leaveType: values.leaveType,
    startDate: values.startDate,
    endDate: values.endDate,
    reason: values.reason,
  }
  if (values.startTime) body.startTime = values.startTime
  if (values.endTime) body.endTime = values.endTime
  if (draft) body.draft = true
  await apiRequest({ appCode: APP_CODE.ehr, url: '/api/ehr/leaves', method: 'POST', data: body })
}

/** 加班：startTime/endTime 为 HH:mm，type/hours 由服务端判定，不传。draft=true 只存草稿不发起审批。 */
export async function submitOvertime(values: Record<string, string>, draft = false): Promise<void> {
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
    },
  })
}

/** 报销：建单落 DRAFT，draft=false 再调 submit 提交审批（与 PC 端一致）。 */
export async function submitExpense(values: Record<string, string>, profile: ExpenseProfile, draft = false): Promise<void> {
  const created = await apiRequest<{ id: string }>({
    appCode: APP_CODE.finance,
    url: '/api/finance/expenses',
    method: 'POST',
    data: {
      applicant: profile.applicant,
      dept: profile.dept,
      expenseType: values.expenseType,
      reason: values.reason,
      amount: Number(values.amount),
      date: values.date,
      fileIds: [],
    },
  })
  if (!draft) {
    await apiRequest({
      appCode: APP_CODE.finance,
      url: `/api/finance/expenses/${created.id}/submit`,
      method: 'POST',
      data: {},
    })
  }
}

/** 服务工单：建单落 DRAFT，draft=false 再调 submit（与 PC 端一致）。 */
export async function submitTicket(values: Record<string, string>, catalog: ServiceCatalog, draft = false): Promise<void> {
  const item = catalog.items.find((i) => i.value === values.itemCode)
  let kind = 'service'
  // category 用事项编码（IT/AD/HR），与 PC 端 CATEGORY_CODE 一致；remark 里的中文 category 仅展示用
  let category = item?.category || values.itemCode?.split('-')[0] || values.category || ''
  if (item?.remark) {
    try {
      const meta = JSON.parse(item.remark) as { kind?: string }
      if (meta.kind) kind = meta.kind
    } catch { /* 容错：remark 非 JSON 时用默认值 */ }
  }
  const created = await apiRequest<{ id: string }>({
    appCode: APP_CODE.service,
    url: '/api/service/tickets',
    method: 'POST',
    data: {
      title: values.title,
      category,
      itemCode: values.itemCode,
      itemName: item?.label || values.itemCode,
      kind,
      urgency: values.urgency || 'NORMAL',
      description: values.description,
    },
  })
  if (!draft) {
    await apiRequest({
      appCode: APP_CODE.service,
      url: `/api/service/tickets/${created.id}/submit`,
      method: 'POST',
      data: {},
    })
  }
}

/** 统一提交分发：返回 void，成功即视为进入审批/工单池。 */
export async function submitFeatureRecord(
  code: string,
  values: Record<string, string>,
  context?: { expenseProfile?: ExpenseProfile; serviceCatalog?: ServiceCatalog },
): Promise<boolean> {
  switch (code) {
    case 'leave': await submitLeave(values); return true
    case 'overtime': await submitOvertime(values); return true
    case 'expense':
      if (!context?.expenseProfile) return false
      await submitExpense(values, context.expenseProfile); return true
    case 'ticket':
      if (!context?.serviceCatalog) return false
      await submitTicket(values, context.serviceCatalog); return true
    default: return false
  }
}

/** 统一保存草稿分发：只落草稿态，不发起审批/不进工单池。 */
export async function saveDraftFeatureRecord(
  code: string,
  values: Record<string, string>,
  context?: { expenseProfile?: ExpenseProfile; serviceCatalog?: ServiceCatalog },
): Promise<boolean> {
  switch (code) {
    case 'leave': await submitLeave(values, true); return true
    case 'overtime': await submitOvertime(values, true); return true
    case 'expense':
      if (!context?.expenseProfile) return false
      await submitExpense(values, context.expenseProfile, true); return true
    case 'ticket':
      if (!context?.serviceCatalog) return false
      await submitTicket(values, context.serviceCatalog, true); return true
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

/** 工资条列表：年份为本地前缀过滤（后端 period 是 yyyy-MM，不支持按年） */
export async function fetchPayslips(params: PageParams): Promise<PageData<InfoRow>> {
  const raw = await apiRequest<RawPage<PayrollSelfVO>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/payroll/self',
    data: { page: params.page, size: params.size },
  })
  const page = pageOf(raw)
  const rows = params.type
    ? page.list.filter((r) => (r.period || '').startsWith(params.type))
    : page.list
  return {
    list: rows.map((r) => ({
      id: String(r.id),
      title: `${r.period} 工资条`,
      subtitle: r.title || `薪资核算单 ${r.no || ''}`,
      badge: r.confirmStatus === 'CONFIRMED' ? '已确认' : '待确认',
      time: (r.paidAt || '').slice(0, 10),
      category: (r.period || '').slice(0, 4),
      fields: [],
    })),
    total: params.type ? rows.length : page.total,
  }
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
  status?: number
  statusName?: string
}

/** 通讯录列表：关键字/组织筛选下推后端，真分页；敏感手机号后端已按权限掩码。 */
export async function fetchContacts(params: PageParams): Promise<PageData<InfoRow>> {
  const raw = await apiRequest<RawPage<EmployeeVO>>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/employees',
    data: { page: params.page, size: params.size, keyword: params.keyword || undefined, status: 40 },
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
        fields: [
          { label: '姓名', value: r.name },
          { label: '部门', value: r.orgPathName || r.orgName || '—' },
          { label: '岗位', value: position || '—' },
          { label: '手机', value: r.mobile || '—' },
          { label: '邮箱', value: r.email || '—' },
          { label: '工号', value: r.empNo || '—' },
        ],
      }
    }),
    total: pageOf(raw).total,
  }
}

// ---------------------------------------------------------------------------
// 我的资产：资产中心卡片分页（appCode=asset，/api/asset/cards）
// ---------------------------------------------------------------------------

interface AssetCardVO {
  id: string
  assetNo?: string
  name: string
  category?: string
  spec?: string
  originalValue?: string | number
  deptName?: string
  custodian?: string
  status?: string
  createdAt?: string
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

export function fetchInfoRows(kind: string, params: PageParams): Promise<PageData<InfoRow>> {
  if (kind === 'payslip') return fetchPayslips(params)
  if (kind === 'contacts') return fetchContacts(params)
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

function monthNow(): string {
  const d = new Date()
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  return `${y}-${m}`
}

/** 我的月考勤：本周记录由后端日结果映射，异常数按 statusName/迟到早退统计。 */
export async function fetchAttendanceSnapshot(): Promise<AttendanceSnapshot> {
  const month = monthNow()
  const rows = await apiRequest<AttendanceDailyVO[]>({
    appCode: APP_CODE.ehr,
    url: '/api/ehr/attendance/my',
    data: { month },
  })
  const list = rows || []
  const week: AttendanceDay[] = list.slice(-7).map((r) => {
    const date = r.workDate || ''
    const status = r.statusName || r.status || ''
    return {
      day: date ? date.slice(5) : '',
      date: date,
      clockIn: hhmm(r.firstIn),
      clockOut: hhmm(r.lastOut),
      hours: r.workMinutes ? (Number(r.workMinutes) / 60).toFixed(1) : '--',
      status: status || '正常',
    }
  })
  const exceptionCount = list.filter(
    (r) => (r.lateMinutes || 0) > 0 || (r.earlyMinutes || 0) > 0 || !r.firstIn,
  ).length
  const today = list[list.length - 1]
  return {
    date: month,
    clockIn: hhmm(today?.firstIn),
    clockOut: hhmm(today?.lastOut),
    clockedOut: !!today?.lastOut,
    exceptionCount,
    week,
  }
}

/** 下班打卡：服务端补卡，punchType=OUT，employeeId 由服务端按登录人推导。 */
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
