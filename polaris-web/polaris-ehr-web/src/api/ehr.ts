import request from './request'

/** 统一账号中心 sso-web 的 /authorize 页（授权码签发入口） */
export const SSO_AUTHORIZE_URL = import.meta.env.VITE_SSO_ORIGIN ||
  (import.meta.env.DEV ? 'http://localhost:5173' : 'https://polaris-sso.laimengchao.site')

/** 当前 ehr-web 的回调地址（必须与统一账号中心里 ehr 应用的 baseUrl 同 origin） */
export function callbackUrl(): string {
  return window.location.origin + '/callback'
}

/** 跳转统一账号中心签授权码 */
export function gotoAuthorize(redirect: string) {
  const state = Math.random().toString(36).slice(2) + Date.now().toString(36)
  try {
    sessionStorage.setItem('ehr_oauth_state', state)
    sessionStorage.setItem('ehr_oauth_redirect', redirect)
  } catch {
    /* ignore */
  }
  const url =
    `${SSO_AUTHORIZE_URL}/authorize?response_type=code` +
    `&client_id=ehr&redirect_uri=${encodeURIComponent(callbackUrl())}` +
    `&state=${encodeURIComponent(state)}`
  window.location.replace(url)
}

export function consumeState(): string | null {
  try {
    const s = sessionStorage.getItem('ehr_oauth_state')
    sessionStorage.removeItem('ehr_oauth_state')
    return s
  } catch {
    return null
  }
}

export function takeRedirect(): string {
  try {
    const r = sessionStorage.getItem('ehr_oauth_redirect') || '/'
    sessionStorage.removeItem('ehr_oauth_redirect')
    return r
  } catch {
    return '/'
  }
}

/** OAuth2 授权码换 ehr 令牌（appSecret 在 ehr 后端） */
export function exchangeCode(code: string, redirectUri: string) {
  return request.post('/api/ehr/sso/oauth/exchange', { code, redirectUri })
}

/**
 * 全局登出：作废中心会话，连带该会话下其它应用（settings/cms/portal…）的令牌一起失效。
 * <p>只清本地 localStorage 不够——HttpOnly cookie 还在，下一次 gotoAuthorize 会静默重登回来。
 */
export function logoutSso(refreshToken?: string) {
  return request.post<never, void>('/api/auth/logout', { refreshToken })
}

export interface MeInfo {
  accountId: number | string
  username: string
  superAdmin: boolean
  appCode: string
  permissions: string[]
  /** 权限码→展示名称（来自 sso_permission.name） */
  permissionNames?: Record<string, string>
}

export function fetchMe() {


  return request.get<never, MeInfo>('/api/ehr/me')
}
/** 后端下发的菜单元信息（名称/顺序/层级来自 sso_permission） */
export interface MenuMeta {
  code: string
  name: string
  sort: number
  parentCode?: string | null
}

/** 侧栏菜单：走 auth 实时查库，改授权/改名后立即生效 */
export function fetchMenus() {
  return request.get<never, { menus?: MenuMeta[]; permissionNames?: Record<string, string> }>('/api/auth/me', { params: { app: 'ehr' } })
}


// ---------------- 组织架构 ----------------

export interface ChildType {
  code: string
  label: string
}

export interface OrgNode {
  id: string
  parentId?: string | null
  type: string
  typeName: string
  code?: string
  name: string
  /** 组织简称 */
  shortName?: string
  /** 部门公用邮箱 */
  email?: string
  /** 办公地点 */
  address?: string
  /** 所在城市（字典 ehr.job_city）：二级单位配置，下级部门按直属二级单位继承 */
  city?: string
  /** 编制人数 */
  headcount?: number | null
  /** 成本中心 */
  costCenter?: string
  /** 成立日期 yyyy-MM-dd */
  establishDate?: string | null
  leader?: string
  leaderEmployeeId?: string | null
  leaderEmployeeName?: string
  phone?: string
  sort?: number
  status?: number
  depth?: number
  path?: string
  remark?: string
  employeeCount?: number
  /** 直属未归档员工数（含待入职/离职中，不含已离职）：删除/禁用的校验口径 */
  employeeCountAll?: number
  /** 上级节点名称 */
  parentName?: string
  /** 下级节点数 */
  childCount?: number
  /** 含下级在内的总人数 */
  totalEmployeeCount?: number
  /** 创建时间 */
  createdAt?: string
  /** 负责人在途变更审批单 ID；有值即显示「负责人变更审批中」并可点开详情 */
  approvalInstanceId?: string | null
  approvalBizType?: string | null
  /** 最近一次负责人变更状态：0 审批中 / 1 已生效 / 2 已驳回 / 3 已撤销 */
  leaderChangeStatus?: number | null
  leaderChangeStatusName?: string | null
  /** 最近一次变更的审批单 ID（含已结束的单，可点开看审批意见） */
  leaderChangeInstanceId?: string | null
  leaderChangeAt?: string | null
  leaderChangeReason?: string | null
  allowedChildTypes?: ChildType[]
  children?: OrgNode[]
}

export interface OrgSaveBody {
  parentId?: string | null
  type: string
  code?: string
  name: string
  /** 组织简称 */
  shortName?: string
  /** 部门公用邮箱 */
  email?: string
  /** 办公地点 */
  address?: string
  /** 所在城市（字典 ehr.job_city）：二级单位配置 */
  city?: string
  /** 编制人数 */
  headcount?: number | null
  /** 成本中心 */
  costCenter?: string
  /** 成立日期 yyyy-MM-dd */
  establishDate?: string | null
  leader?: string
  /** 负责人（员工档案ID），审批流据此找人；0 表示清空 */
  leaderEmployeeId?: string | number | null
  phone?: string
  sort?: number
  status?: number
  remark?: string
}

export function orgTree(keyword?: string) {
  return request.get<never, OrgNode[]>('/api/ehr/orgs/tree', { params: { keyword } })
}

export function orgFlatten(keyword?: string) {
  return request.get<never, OrgNode[]>('/api/ehr/orgs/flatten', { params: { keyword } })
}

export function createOrg(body: OrgSaveBody) {
  return request.post<never, OrgNode>('/api/ehr/orgs', body)
}

export function updateOrg(id: string, body: OrgSaveBody) {
  return request.put<never, OrgNode>(`/api/ehr/orgs/${id}`, body)
}

export function deleteOrg(id: string) {
  return request.delete(`/api/ehr/orgs/${id}`)
}

/**
 * 负责人变更记录：每一次「设置 / 更换 / 清除」各一行。
 * 它同时是变更审批的业务单据本体（approvalInstanceId 指向审批单）。
 */
export interface LeaderChange {
  id: string
  orgId: string
  orgName?: string
  orgPath?: string
  orgType?: string
  /** SET 首次设置 / CHANGE 更换 / CLEAR 清除 */
  changeType: string
  changeTypeName?: string
  oldLeaderId?: string | null
  oldLeaderName?: string
  newLeaderId?: string | null
  newLeaderName?: string
  newLeaderEmpNo?: string
  newLeaderPosition?: string
  /** 变更原因（必填） */
  reason?: string
  /** 0 审批中 / 1 已生效 / 2 已驳回 / 3 已撤销 */
  status?: number
  statusName?: string
  applicantName?: string
  /** 审批单 ID：有值即可打开审批详情 */
  approvalInstanceId?: string | null
  appliedAt?: string
  effectiveAt?: string
  remark?: string
}

/**
 * 设置 / 更换负责人：指定新负责人会发起审批（ehr.dept_leader），通过后才生效；
 * 传 0 表示清除（直接生效）。指定人选时 reason（变更原因）必填。
 */
export function setOrgLeader(id: string, leaderEmployeeId: string | number | null, reason?: string) {
  return request.put<never, OrgNode>(`/api/ehr/orgs/${id}/leader`, { leaderEmployeeId, reason })
}

/** 某部门的负责人变更记录（倒序） */
export function orgLeaderChanges(id: string) {
  return request.get<never, LeaderChange[]>(`/api/ehr/orgs/${id}/leader-changes`)
}

/** 启用(1) / 禁用(2)：有下级或有人时后端拒绝 */
export function setOrgStatus(id: string, status: number) {
  return request.put<never, OrgNode>(`/api/ehr/orgs/${id}/status`, null, { params: { status } })
}

// ---------------- 人员 ----------------

export interface AccountBrief {
  username: string
  initialPassword?: string | null
  created: boolean
  apps: string[]
  roles: string[]
}

export interface EmployeeItem {
  id: string
  empNo: string
  name: string
  gender?: number
  mobile?: string
  email?: string
  nativePlace?: string
  nativeProvince?: string
  nativeCity?: string
  nativeDistrict?: string
  nativeDetail?: string
  /** 参保城市（社保配置按此匹配） */
  socialCity?: string
  idCard?: string
  birthday?: string | null
  age?: number | null
  nation?: string
  nationName?: string
  maritalStatus?: string
  maritalStatusName?: string
  politicalStatus?: string
  politicalStatusName?: string
  education?: string
  educationName?: string
  emergencyContact?: string
  emergencyPhone?: string
  currentAddress?: string
  orgId: string
  orgName?: string
  orgPathName?: string
  position?: string
  hireDate?: string | null
  /** 司龄起算日 yyyy-MM-dd */
  seniorityStartDate?: string | null
  /** 首次参加工作日期（含前司，按社保核定） yyyy-MM-dd */
  firstWorkDate?: string | null
  /** 当前司龄（年，保留 1 位） */
  seniorityYears?: string | null
  /** 最近一次司龄核定时间；为空表示未核定，提交入职前必须先核定 */
  seniorityConfirmedAt?: string | null
  /** 试用期时长（月）：1-12；免试用期为 null */
  probationMonths?: number | null
  /** 是否免试用期 */
  exemptProbation?: boolean | null
  /** 预计转正时间 yyyy-MM-dd；免试用期/缺失为 null */
  expectedRegularizeDate?: string | null
  status?: number
  statusName?: string
  /** 入职审批进度：0 待用人部门 / 1 待人事主管 / 2 已通过 / -1 已驳回 */
  onboardStep?: number | null
  /** 入职审批记录（JSON 字符串） */
  onboardApprovals?: string | null
  /** 转正申请状态：1 待部门主管 / 2 待人事主管 / 3 已转正 / -1 已驳回 */
  regularizeStatus?: number | null
  /** 转正审批记录（JSON 字符串） */
  regularizeApprovals?: string | null
  resignDate?: string | null
  resignReason?: string
  accountId?: string | null
  accountUsername?: string
  remark?: string
  createdAt?: string
  account?: AccountBrief | null
  /** 本次返回的手机号/身份证/紧急联系电话是否为掩码值 */
  sensitiveMasked?: boolean
  /** 离职/复职时账号状态是否已同步 */
  accountDisabled?: boolean
  /** true=本次保存走了审批（信息变更已提交、尚未生效） */
  pendingApproval?: boolean
  /** 当前在途入职/离职审批单，用于打开审批详情 */
  approvalInstanceId?: string | null
  approvalBizType?: string | null
}

export interface PageData<T> {
  list: T[]
  total: number
}

export interface EmployeeSaveBody {
  /** 已废弃：工号由后端自动生成，传了也被忽略 */
  empNo?: string
  name: string
  gender?: number
  mobile?: string
  email?: string
  nativePlace?: string
  nativeProvince?: string
  nativeCity?: string
  nativeDistrict?: string
  nativeDetail?: string
  /** 参保城市（社保配置按此匹配） */
  socialCity?: string
  idCard?: string
  birthday?: string | null
  nation?: string
  maritalStatus?: string
  politicalStatus?: string
  education?: string
  emergencyContact?: string
  emergencyPhone?: string
  currentAddress?: string
  orgId: string
  position?: string
  hireDate?: string | null
  /** 司龄起算日 yyyy-MM-dd（必填） */
  seniorityStartDate?: string | null
  /** 首次参加工作日期（含前司，按社保核定，必填） yyyy-MM-dd */
  firstWorkDate?: string | null
  /** 试用期时长（月）：1-12；免试用期时无需传 */
  probationMonths?: number | null
  /** 是否免试用期：true 时入职审批通过后直接转正式 */
  exemptProbation?: boolean | null
  status?: number
  remark?: string
  openAccount?: boolean
}

/* ---------- 字典 / 业务主数据下拉（直连配置中心跨应用公开只读端点） ---------- */

export interface DictOption {
  value: string
  label: string
  /** 职位类别（管理类 / 技术类），仅职位主数据有值，用于下拉分组 */
  category?: string
  /** 职务族编码（DEV / TEST / ACC / MGMT …），同族 = 一条晋升通道 */
  jobFamily?: string
  /** 职务族展示名（开发工程师 / 会计 / 招聘专员 …），下拉按它分组 */
  jobFamilyName?: string
  /** M 管理序列 / P 专业序列 */
  series?: string
  /** 等级序号：P 1 助理 2 初级 3 中级 4 高级 5 资深；M 1 经理 2 总监 3 高管 */
  levelNo?: number
  /** 等级展示名 */
  levelName?: string
}

/** 纯枚举字典下拉（配置中心 general.nation / ehr.marital_status / ehr.political_status） */
export function dictOptions(typeCode: string) {
  return request.get<never, DictOption[]>(`/api/settings/public/dicts/${typeCode}`)
}

/** 业务主数据下拉（配置中心 biz_* 真表：银行/学历/职位/请假类型/离职原因/家庭成员关系） */
export function bizOptions(type: string) {
  return request.get<never, DictOption[]>(`/api/settings/public/biz/${type}`)
}

/* ---------- 人员子档案：银行卡 / 教育背景 / 工作经历 / 家庭成员 ---------- */

export interface BankItem {
  id: string
  employeeId: string
  bank: string
  bankName?: string
  accountNo: string
  /** 卡号是否已按权限掩码 */
  sensitiveMasked?: boolean
  holderName?: string
  branch?: string
  isPrimary?: number
  remark?: string
}

export interface EducationItem {
  id: string
  employeeId: string
  school: string
  major?: string
  degree: string
  degreeName?: string
  startDate?: string | null
  endDate?: string | null
  remark?: string
}

export interface WorkItem {
  id: string
  employeeId: string
  company: string
  position?: string
  startDate?: string | null
  endDate?: string | null
  leaveReason?: string
  remark?: string
}

export interface FamilyItem {
  id: string
  employeeId: string
  relation: string
  relationName?: string
  name: string
  company?: string
  phone?: string
  remark?: string
}

export interface EmployeeProfile {
  employee: EmployeeItem
  banks: BankItem[]
  educations: EducationItem[]
  works: WorkItem[]
  families: FamilyItem[]
}

export function employeeProfile(id: string) {
  return request.get<never, EmployeeProfile>(`/api/ehr/employees/${id}/profile`)
}

export type BankBody = Omit<BankItem, 'id' | 'employeeId' | 'bankName'>
export type EducationBody = Omit<EducationItem, 'id' | 'employeeId' | 'degreeName'>
export type WorkBody = Omit<WorkItem, 'id' | 'employeeId'>
export type FamilyBody = Omit<FamilyItem, 'id' | 'employeeId' | 'relationName'>

export const addBank = (employeeId: string, body: BankBody) =>
  request.post<never, BankItem>(`/api/ehr/employees/${employeeId}/banks`, body)
export const updateBank = (employeeId: string, id: string, body: BankBody) =>
  request.put<never, BankItem>(`/api/ehr/employees/${employeeId}/banks/${id}`, body)
export const deleteBank = (employeeId: string, id: string) =>
  request.delete(`/api/ehr/employees/${employeeId}/banks/${id}`)

export const addEducation = (employeeId: string, body: EducationBody) =>
  request.post<never, EducationItem>(`/api/ehr/employees/${employeeId}/educations`, body)
export const updateEducation = (employeeId: string, id: string, body: EducationBody) =>
  request.put<never, EducationItem>(`/api/ehr/employees/${employeeId}/educations/${id}`, body)
export const deleteEducation = (employeeId: string, id: string) =>
  request.delete(`/api/ehr/employees/${employeeId}/educations/${id}`)

export const addWork = (employeeId: string, body: WorkBody) =>
  request.post<never, WorkItem>(`/api/ehr/employees/${employeeId}/works`, body)
export const updateWork = (employeeId: string, id: string, body: WorkBody) =>
  request.put<never, WorkItem>(`/api/ehr/employees/${employeeId}/works/${id}`, body)
export const deleteWork = (employeeId: string, id: string) =>
  request.delete(`/api/ehr/employees/${employeeId}/works/${id}`)

export const addFamily = (employeeId: string, body: FamilyBody) =>
  request.post<never, FamilyItem>(`/api/ehr/employees/${employeeId}/families`, body)
export const updateFamily = (employeeId: string, id: string, body: FamilyBody) =>
  request.put<never, FamilyItem>(`/api/ehr/employees/${employeeId}/families/${id}`, body)
export const deleteFamily = (employeeId: string, id: string) =>
  request.delete(`/api/ehr/employees/${employeeId}/families/${id}`)

export function pageEmployees(params: Record<string, unknown>) {
  return request.get<never, PageData<EmployeeItem>>('/api/ehr/employees', { params })
}

/* ---------------- 人力看板 ---------------- */

/** 看板汇总：后端已按当前账号的数据范围过滤，前端不再二次裁剪 */
export interface DashboardSummary {
  overview: {
    active: number
    probation: number
    onboarding: number
    terminating: number
    onboardThisMonth: number
    resignThisMonth: number
    regularizedThisMonth: number
    contractExpiring30Days: number
  }
  orgDistribution: Array<{ orgId: string; orgName: string; type: string; employees: number }>
  headcount: Array<{
    orgId: string
    orgName: string
    type: string
    headcount: number
    actual: number
    /** 编制为 0 时为 null，页面显示「—」 */
    utilization: number | null
  }>
  headcountTotal: { headcount: number; actual: number; utilization: number | null }
  leaveTrend: Array<{ month: string; leaveType: string; leaveTypeName: string; days: number }>
}

export function dashboardSummary(params: { orgId?: string; from?: string; to?: string } = {}) {
  return request.get<never, DashboardSummary>('/api/ehr/dashboard/summary', { params })
}

/** 导出人员数据（CSV，后端按数据范围+敏感权限处理并记审计） */
export function exportEmployees(params: Record<string, unknown>) {
  return request.get<never, { data: Blob }>('/api/ehr/employees/export', {
    params,
    responseType: 'blob'
  })
}

/* ---------- 批量导入导出（P2-2） ---------- */

export interface ImportRowError {
  /** 工作表名，如「员工基础信息」 */
  sheet: string
  /** Excel 行号（含表头，从 1 开始） */
  row: number
  name?: string
  message: string
}

export interface ImportPreview {
  taskId: string
  fileName: string
  total: number
  validCount: number
  invalidCount: number
  errors: ImportRowError[]
}

export interface ImportResult {
  taskId: string
  /** DONE */
  status: string
  total: number
  success: number
  failed: number
  errorFileId?: string | null
  errors: ImportRowError[]
}

/** 下载四 sheet 员工导入模板 */
export function downloadImportTemplate() {
  return request.get<never, { data: Blob }>('/api/ehr/import-export/import/template', {
    responseType: 'blob'
  })
}

/** 上传并解析预览：只校验不落库 */
export function previewEmployeeImport(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post<never, ImportPreview>('/api/ehr/import-export/import', form)
}

/** 确认导入：失败行不写库，返回统计与错误文件ID */
export function confirmEmployeeImport(taskId: string) {
  return request.post<never, ImportResult>(`/api/ehr/import-export/import/${taskId}/confirm`)
}

/** 下载导入错误明细（服务端生成的 xlsx 附件） */
export function downloadImportError(errorFileId: string) {
  return request.get<never, { data: Blob }>(`/api/ehr/attachments/${errorFileId}/download`, {
    responseType: 'blob'
  })
}

/** 导出员工 xlsx（数据范围 + 敏感掩码 + 审计） */
export function exportEmployeesXlsx(params: Record<string, unknown>) {
  return request.get<never, { data: Blob }>('/api/ehr/import-export/export/employees', {
    params,
    responseType: 'blob'
  })
}

/** 导出合同 xlsx（仅数据范围内员工） */
export function exportContractsXlsx() {
  return request.get<never, { data: Blob }>('/api/ehr/import-export/export/contracts', {
    responseType: 'blob'
  })
}

/** 导出月度考勤 xlsx */
export function exportAttendanceXlsx(month?: string) {
  return request.get<never, { data: Blob }>('/api/ehr/import-export/export/attendance', {
    params: { month },
    responseType: 'blob'
  })
}

/** 查看手机号 / 身份证 / 紧急联系电话明文（需 employee:sensitive:view，留 PLAIN 审计） */
export function sensitiveEmployeeDetail(id: string) {
  return request.get<never, EmployeeItem>(`/api/ehr/employees/${id}/sensitive`)
}

/* ---------- 我的到期提醒 ---------- */

export interface ReminderItem {
  id: string
  employeeId: string
  receiverId: string
  type: string
  bizId?: string | null
  triggerDate?: string
  title: string
  content?: string
  readFlag?: number
  createdAt?: string
  employeeName?: string
}

export function pageMyReminders(params: Record<string, unknown>) {
  return request.get<never, PageData<ReminderItem>>('/api/ehr/reminders/my', { params })
}

export function myReminderUnreadCount(type?: string) {
  return request.get<never, number>('/api/ehr/reminders/unread-count', { params: type ? { type } : {} })
}

export function readReminder(id: string) {
  return request.post<never, void>(`/api/ehr/reminders/${id}/read`)
}

export function readAllReminders() {
  return request.post<never, void>('/api/ehr/reminders/read-all')
}

export function myEmployee() {
  return request.get<never, EmployeeItem | null>('/api/ehr/employees/me')
}

export function createEmployee(body: EmployeeSaveBody) {
  return request.post<never, EmployeeItem>('/api/ehr/employees', body)
}

export function updateEmployee(id: string, body: EmployeeSaveBody) {
  return request.put<never, EmployeeItem>(`/api/ehr/employees/${id}`, body)
}

/**
 * 人员信息变更提交（试用期/在职员工的「变更」）。
 * 基本信息只带可变 7 项；四类子表传目标态整表：带 id=已有行（内容可能改了）、
 * 不带 id=新增行、库里存在但没提交上来的算删除。服务端比对出差异后进审批，通过才落库。
 */
export interface EmpChangeBody {
  mobile?: string
  maritalStatus?: string
  politicalStatus?: string
  education?: string
  emergencyContact?: string
  emergencyPhone?: string
  currentAddress?: string
  banks?: (BankBody & { id?: string })[]
  educations?: (EducationBody & { id?: string })[]
  works?: (WorkBody & { id?: string })[]
  families?: (FamilyBody & { id?: string })[]
}

export interface EmpChangeResult {
  /** 变更单ID（字符串防精度丢失） */
  changeId: string
  /** 基本信息变更字段数 */
  baseChanges: number
  /** 子表新增行数 */
  addCount: number
  /** 子表修改行数 */
  modCount: number
  /** 子表删除行数 */
  delCount: number
  /** true=审批单已在途 */
  pendingApproval: boolean
  /** 变更摘要 */
  changeSummary: string
}

export function submitEmpChange(id: string, body: EmpChangeBody) {
  return request.post<never, EmpChangeResult>(`/api/ehr/employees/${id}/change-apply`, body)
}

export function deleteEmployee(id: string) {
  return request.delete(`/api/ehr/employees/${id}`)
}

export function openAccount(id: string) {
  return request.post<never, EmployeeItem>(`/api/ehr/employees/${id}/account`)
}

export interface ResignBody {
  resignDate?: string
  reason?: string
  /** 默认 true：同时停用统一账号 */
  disableAccount?: boolean
}

/** 办理离职：档案置离职并默认停用统一账号 */
export function resignEmployee(id: string, body: ResignBody) {
  return request.post<never, EmployeeItem>(`/api/ehr/employees/${id}/resign`, body)
}

/** 关闭账号：「待关闭账号」→「已离职」，并停用统一账号（离职/减员审批通过后的最后一步） */
export function closeAccountEmployee(id: string) {
  return request.post<never, EmployeeItem>(`/api/ehr/employees/${id}/close-account`)
}

/** 复职：恢复在职并默认重新启用统一账号 */
export function reinstateEmployee(id: string, body: { enableAccount?: boolean; remark?: string }) {
  return request.post<never, EmployeeItem>(`/api/ehr/employees/${id}/reinstate`, body)
}

/* ---------------- 复职申请（走审批中心 ehr.rehire） ---------------- */

export interface RehireApplyBody {
  /** 拟复职日期 yyyy-MM-dd，为空取当天 */
  rehireDate?: string
  reason?: string
  /** 默认 true：复职时一并启用统一账号 */
  enableAccount?: boolean
}

export interface RehireApplyItem {
  id: string
  employeeId: string
  empNo?: string
  employeeName: string
  orgName?: string
  /** 原离职日期 */
  resignDate?: string
  rehireDate?: string
  /** 离职月数 */
  leftMonths?: number
  reason?: string
  enableAccount?: boolean
  accountAction?: string
  status: number
  statusName: string
  applicantName?: string
  createdAt?: string
  approvalInstanceId?: string | null
  approvalBizType?: string | null
  mine: boolean
}

/** 提交复职申请：只落单并发起审批，通过后才真正复职 */
export function submitRehireApply(id: string, body: RehireApplyBody) {
  return request.post<never, RehireApplyItem>(`/api/ehr/employees/${id}/rehire-apply`, body)
}

/** scope=mine 我提交的；scope=all 全部（需审批权限） */
export function pageRehireApplies(params: Record<string, unknown>) {
  return request.get<never, PageData<RehireApplyItem>>('/api/ehr/approvals/rehires', { params })
}

export function cancelRehireApply(id: string) {
  return request.post<never, RehireApplyItem>(`/api/ehr/approvals/rehires/${id}/cancel`)
}

/* ---------------- 入职 / 转正 生命周期 ---------------- */

/** 待入职草稿提交：置「入职审批中」(20) 并向审批中心发起 ehr.onboard 审批；终审通过才开户 */
export function submitDraft(id: string) {
  return request.post<never, EmployeeItem>(`/api/ehr/employees/${id}/submit-draft`)
}

/** 办理入职：审批通过（25）后由 HR 在列表点「入职」确认到岗；免试用期直转正式，否则进入试用期 */
export function onboardEmployee(id: string) {
  return request.post<never, EmployeeItem>(`/api/ehr/employees/${id}/onboard`)
}

/** 转正申请填写内容（都是可选的，后端会兜底） */
export interface RegularizeApplyBody {
  /** 申请转正日期 yyyy-MM-dd */
  regularizeDate?: string
  /** 试用期工作自评 */
  selfReview?: string
  /** 试用期工作业绩与成果 */
  workSummary?: string
  /** 转正申请理由 */
  reason?: string
  /** 转正后的工作目标与计划 */
  nextPlan?: string
}

/** 试用期员工提交转正申请：发起审批中心 ehr.regularize 实例，终审通过才转正式 */
export function regularizeApply(id: string, body?: RegularizeApplyBody) {
  return request.post<never, EmployeeItem>(`/api/ehr/employees/${id}/regularize-apply`, body)
}

// ---------------- 转正申请单 ----------------

export interface RegularizeApplyItem {
  id: string
  employeeId: string
  empNo?: string
  /** 申请单号 */
  applyNo?: string
  employeeName?: string
  orgName?: string
  orgPath?: string
  position?: string
  /** 入职日期 */
  hireDate?: string
  /** 试用期月数 */
  probationMonths?: number
  /** 预计转正日期 */
  expectedRegularizeDate?: string
  /** 申请转正日期 */
  regularizeDate?: string
  selfReview?: string
  workSummary?: string
  reason?: string
  nextPlan?: string
  /** 0审批中 1已通过 2已驳回 3已撤销 */
  status: number
  statusName?: string
  applicantName?: string
  createdAt?: string
  approvalInstanceId?: string | null
  approvalBizType?: string
  /** 是否本人提交 */
  mine?: boolean
}

export function pageRegularizeApplies(params: Record<string, unknown>) {
  return request.get<never, PageData<RegularizeApplyItem>>('/api/ehr/approvals/regularizes', { params })
}

export function getRegularizeApply(id: string) {
  return request.get<never, RegularizeApplyItem>(`/api/ehr/approvals/regularizes/${id}`)
}

export function cancelRegularizeApply(id: string) {
  return request.post<never, RegularizeApplyItem>(`/api/ehr/approvals/regularizes/${id}/cancel`)
}

// ---------------- 离职申请 / 减员 / 审批中心 ----------------

// ---------------- 工作交接 ----------------

/** 一条交接内容；status 0 待确认 / 1 已确认 */
export interface HandoverItem {
  id: string
  /** 所属员工ID（被交接的离职/减员员工） */
  employeeId?: string
  /** 所属离职/减员申请ID */
  applyId?: string
  seq: number
  content: string
  status: number
  statusName: string
  note?: string
  confirmedAt?: string
}

export interface ResignApplyItem {
  id: string
  employeeId: string
  empNo?: string
  /** 申请单号 */
  applyNo?: string
  employeeName: string
  orgName?: string
  /** SELF 员工申请 / HR 减员 */
  source: 'SELF' | 'HR'
  sourceName: string
  applicantName: string
  resignDate?: string
  reason?: string
  /** 交接整体备注 */
  handover?: string
  /** 交接人 */
  handoverEmployeeId?: string | null
  handoverAccountId?: string | null
  handoverName?: string
  /** 0 待交接 / 1 交接已完成 / 2 无需交接 */
  handoverStatus?: number
  handoverStatusName?: string
  handoverProgress?: string
  handoverDone?: number
  handoverTotal?: number
  /** 交接全部完成（含无需交接）才允许负责人通过 */
  handoverCompleted?: boolean
  handoverConfirmedAt?: string
  handoverItems?: HandoverItem[]
  /** 当前登录人是否就是本单交接人 */
  handoverMine?: boolean
  status: number
  statusName: string
  applicantAccountId?: string
  createdAt?: string
  mine: boolean
  /** 审批中心实例 ID：交接全部确认后发起审批才有值 */
  approvalInstanceId?: string | null
  approvalBizType?: string | null
}

/** 提交离职/减员时的交接入参 */
export interface HandoverPayload {
  handoverEmployeeId?: string
  items?: string[]
  /** 确实没有在办事项时置 true，跳过交接 */
  noHandover?: boolean
}

/** 待我确认的交接（交接人视角）；scope=all 含已确认完的 */
export function fetchMyHandovers(scope: 'pending' | 'all' = 'pending') {
  return request.get<never, ResignApplyItem[]>('/api/ehr/approvals/handovers', { params: { scope } })
}

/**
 * 交接人候选（精简视图：只有选人需要的信息，不带手机号/邮箱）。
 * 走审批模块的专用口子，普通员工也能拿到。
 */
export interface HandoverCandidate {
  id: string
  empNo: string
  name: string
  position?: string
  orgId?: string
  orgName?: string
  orgPathName?: string
  accountId?: string | null
  accountUsername?: string
  status?: number
}

export function fetchHandoverCandidates() {
  // 后端该接口返回分页对象 {records,total,page,size}（R 壳经拦截器解包后即此对象）。
  // 历史上前端误按数组声明，导致 candidates 被赋成对象、下拉 filter 抛错变「暂无数据」。
  // 这里统一解包：既是数组（旧版）也兼容，分页对象则取 records。
  return request
    .get<never, HandoverCandidate[] | { records: HandoverCandidate[]; total: number }>(
      '/api/ehr/approvals/handover-candidates'
    )
    .then((res) => (Array.isArray(res) ? res : res?.records || []))
}

/** 确认交接项：不传 itemIds = 全部确认 */
export function confirmHandover(id: string, body: { itemIds?: string[]; note?: string }) {
  return request.post<never, ResignApplyItem>(`/api/ehr/approvals/resigns/${id}/handover`, body)
}

/** scope=mine 我提交的；scope=all 全部（需审批权限） */
export function pageResignApplies(params: Record<string, unknown>) {
  return request.get<never, PageData<ResignApplyItem>>('/api/ehr/approvals/resigns', { params })
}

export interface ResignApplyBody extends HandoverPayload {
  resignDate?: string
  reason?: string
  /** 交接整体备注 */
  handover?: string
}

/** 员工自助提交离职申请 */
export function submitResignApply(body: ResignApplyBody) {
  return request.post<never, ResignApplyItem>('/api/ehr/approvals/resigns', body)
}

export function cancelResignApply(id: string) {
  return request.post<never, ResignApplyItem>(`/api/ehr/approvals/resigns/${id}/cancel`)
}

/** 单据详情（含交接清单） */
export function getResignApply(id: string) {
  return request.get<never, ResignApplyItem>(`/api/ehr/approvals/resigns/${id}`)
}

/** HR 减员：只提交申请，走审批中心 ehr.resign；交接全部确认后才发起审批 */
export function reduceEmployee(id: string, body: ResignApplyBody) {
  return request.post<never, ResignApplyItem>(`/api/ehr/employees/${id}/reduce`, body)
}

// ---------------- 请假 ----------------

export interface LeaveItem {
  id: string
  employeeId: string
  accountId: string
  applicantName: string
  leaveType: string
  leaveTypeName: string
  startDate: string
  endDate: string
  startPeriod?: string
  endPeriod?: string
  /** 精确到半小时的开始/结束时间 HH:mm */
  startTime?: string
  endTime?: string
  dayMode?: string
  days: number
  reason: string
  returnDate?: string | null
  attachmentId?: string | null
  attachmentName?: string
  /** 证明材料列表（详情接口返回） */
  attachments?: LeaveAttachmentRef[]
  status: number
  statusName: string
  /** 审批转办人（部门负责人请假时指定）：审批通过后由其在请假期间代审 */
  delegateAccountId?: string | null
  delegateName?: string
  /** 销假备注（仅已销假状态使用） */
  approveNote?: string
  createdAt?: string
  mine: boolean
  /** 审批中心实例 ID；有值即显示「请假审批中」并可点开详情 */
  approvalInstanceId?: string | null
  approvalBizType?: string | null
}

export function pageLeaves(params: Record<string, unknown>) {
  return request.get<never, PageData<LeaveItem>>('/api/ehr/leaves', { params })
}

export function applyLeave(body: {
  leaveType: string
  startDate: string
  endDate: string
  startPeriod?: string
  endPeriod?: string
  /** 精确到半小时的开始/结束时间 HH:mm */
  startTime?: string
  endTime?: string
  dayMode?: string
  reason: string
  attachmentId?: string
  /** 证明材料附件ID列表（一单可传多个） */
  attachmentIds?: string[]
  /** 审批转办人账户ID：部门负责人请假必填 */
  delegateAccountId?: string
  /** true=只存草稿（不冻结额度、不发起审批） */
  draft?: boolean
  /** 草稿续提交时的原草稿单ID */
  draftId?: string
}) {
  return request.post<never, LeaveItem>('/api/ehr/leaves', body)
}

/** 提前返岗销假：按实际返岗日期重算天数并退回额度 */
export function earlyReturnLeave(id: string, body: { returnDate: string; note?: string }) {
  return request.post<never, LeaveItem>(`/api/ehr/leaves/${id}/early-return`, body)
}

/** 提交前时段冲突（只查本人） */
export function leaveConflicts(startDate: string, endDate: string) {
  return request.get<never, LeaveItem[]>('/api/ehr/leaves/conflicts', { params: { startDate, endDate } })
}

/** 团队请假视图：需 leave:team */
export function teamLeaves(params: { orgId?: string; from?: string; to?: string }) {
  return request.get<never, LeaveItem[]>('/api/ehr/leaves/team', { params })
}

// ---------------- 假期额度 / 类型规则 / 附件 ----------------

export interface LeaveQuotaItem {
  id: string
  employeeId: string
  leaveType: string
  leaveTypeName: string
  year: number
  totalDays: number
  usedDays: number
  frozenDays: number
  availableDays: number
  /** 上期结转进来 / 结转已消耗 / 结转剩余 / 结转失效日 */
  carryoverIn?: number
  carryoverUsed?: number
  carryoverRemaining?: number
  carryoverExpireAt?: string
  /** 是否已签署自动放弃结转（年假） */
  carryoverWaived?: boolean
  /** 12 月待办提示标记：结转剩余 >0 且未签署放弃（年假） */
  carryoverNotice?: boolean
  source?: string
  calcDetail?: string
}

/** 自动放弃上年结转剩余年假，返回放弃天数 */
export const waiveAnnualCarryover = () =>
  request.post<any, number>('/api/ehr/leave-quotas/me/annual-carryover/waive')

export interface LeaveTypeRule {
  leaveType: string
  enabled: number
  quotaRequired: number
  defaultQuotaDays: number
  attachmentRequired: number
  /** 允许的证明文件类型，如 pdf,jpg；空=不限 */
  proofTypes?: string
  /** 请假折算小时达到该值才强制证明（0=所有时长都要） */
  proofMinHours?: number
  /** 证明上传提示（员工手册口径） */
  proofHint?: string
  minDays: number
  maxDaysPerRequest: number
  minNoticeDays: number
  allowPastDays: number
  needDelegate: number
  /** 是否只能一次性休完（婚假、产假/陪产假等） */
  oneTimeOnly?: number
  sortNo: number
}

/** 请假证明材料（详情） */
export interface LeaveAttachmentRef {
  id?: string
  attachmentId: string
  fileName?: string
}

export interface QuotaLogItem {
  id: string
  leaveId?: string | null
  action: string
  actionName: string
  days: number
  beforeAvailable: number
  afterAvailable: number
  remark?: string
  createdAt?: string
}

export function myLeaveQuotas(year?: number) {
  return request.get<never, LeaveQuotaItem[]>('/api/ehr/leave-quotas/me', { params: { year } })
}

export function employeeLeaveQuotas(employeeId: string, year?: number) {
  return request.get<never, LeaveQuotaItem[]>('/api/ehr/leave-quotas', { params: { employeeId, year } })
}

export function initEmployeeLeaveQuota(employeeId: string, year?: number) {
  return request.post<never, LeaveQuotaItem[]>('/api/ehr/leave-quotas/init', null, {
    params: { employeeId, year }
  })
}

export function leaveQuotaLogs(quotaId: string) {
  return request.get<never, QuotaLogItem[]>(`/api/ehr/leave-quotas/${quotaId}/logs`)
}

/** 发起额度调整审批：审批通过后才生效 */
export function adjustLeaveQuota(quotaId: string, body: { delta: number; reason: string }) {
  return request.post<never, unknown>(`/api/ehr/leave-quotas/${quotaId}/adjust`, body)
}

export function leaveRules() {
  return request.get<never, LeaveTypeRule[]>('/api/ehr/leave-rules')
}

export function saveLeaveRule(leaveType: string, body: Partial<LeaveTypeRule>) {
  return request.put<never, LeaveTypeRule>(`/api/ehr/leave-rules/${leaveType}`, body)
}

/** 附件上传（请假证明材料），返回附件ID */
export function uploadEhrAttachment(file: File, bizType = 'LEAVE', bizId?: string) {
  const form = new FormData()
  form.append('file', file)
  form.append('bizType', bizType)
  if (bizId) form.append('bizId', bizId)
  return request.post<never, EhrAttachment>('/api/ehr/attachments', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function cancelLeave(id: string) {
  return request.post<never, LeaveItem>(`/api/ehr/leaves/${id}/cancel`)
}

/** 请假类型下拉（配置中心 ehr.leave_type 字典，后端带内置兜底） */
export interface TypeOption {
  value: string
  label: string
}

export function leaveTypeOptions() {
  return request.get<never, TypeOption[]>('/api/ehr/leaves/type-options')
}

/** 审批转办选项：required=true 表示当前登录人是部门负责人，请假必须选转办人 */
export interface LeaveDelegateOption {
  accountId: string
  name: string
  orgName: string
}

export interface LeaveDelegateOptions {
  required: boolean
  options: LeaveDelegateOption[]
}

export function leaveDelegateOptions() {
  return request.get<never, LeaveDelegateOptions>('/api/ehr/leaves/delegate-options')
}

/** 城市假期政策：婚假 / 产假 / 陪产假按员工所属二级单位城市配置天数 */
export interface LeaveCityPolicyItem {
  days: number
  /** NATURAL 自然日（含周末/法定节假日） / WORKDAY 工作日 */
  dayMode: 'NATURAL' | 'WORKDAY'
}

export interface LeaveCityPolicy {
  /** 员工所属二级单位城市 */
  city?: string
  /** 该城市三类假期的政策；未配置的类型不返回 */
  policies: Record<string, LeaveCityPolicyItem>
  /** 试算结果：假期类型 / 天数 / 计算方式 / 结束日期 */
  type?: string
  days?: number
  dayMode?: string
  endDate?: string
}

export function leaveCityPolicy() {
  return request.get<never, LeaveCityPolicy>('/api/ehr/leaves/city-policy')
}

/** 按开始日期试算结束日期（天数固定的城市政策类假期） */
export function leavePlan(leaveType: string, startDate: string) {
  return request.get<never, LeaveCityPolicy>('/api/ehr/leaves/plan', {
    params: { leaveType, startDate }
  })
}

/** 「本次请假时长」试算：与提交共用后端天数口径（工作日历 / 半天 / 城市政策固定天数） */
export interface LeavePreview {
  /** 本次请假时长（天） */
  days: number
  /** NATURAL 自然日 / WORKDAY 工作日 */
  dayMode?: string
  /** 天数计算告警（如未配置工作日历），无则为空 */
  warning?: string
}

export function leavePreview(params: {
  leaveType: string
  startDate: string
  endDate: string
  startTime?: string
  endTime?: string
  dayMode?: string
}) {
  return request.get<never, LeavePreview>('/api/ehr/leaves/preview', { params })
}

/* ---------------- 通知管理（人力中心发布 → 账号中心通知中心展示） ---------------- */

/** 内部通知附件：本体在统一文件服务，前端只拿展示信息 */
export interface AnnouncementAttachment {
  id: string
  fileName: string
  size?: number
  mime?: string
  downloadUrl?: string
}

export interface AnnouncementItem {
  id: string
  /** 业务编号，如 NOTICE-20261108-0001 */
  announcementNo?: string
  title: string
  summary?: string
  /** HOLIDAY / COMMENDATION / DEPARTMENT / POLICY / OTHER */
  category: string
  categoryName?: string
  /** 富文本 HTML；列表接口为空 */
  content?: string
  /** 0 全员（集团） / 1 按部门 */
  targetType: number
  targetOrgIds: string[]
  targetOrgNames?: string
  /** 1 置顶 */
  pinned: number
  /** 0 编辑中 / 1 已发布 / 2 已下架 */
  status: number
  statusName?: string
  publishAt?: string
  offlineAt?: string
  publisherName?: string
  readCount: number
  targetCount: number
  remark?: string
  createdAt?: string
  updatedAt?: string
  read?: boolean
  attachments?: AnnouncementAttachment[]
}

export interface AnnouncementSaveBody {
  title: string
  summary?: string
  category?: string
  content: string
  targetType: number
  targetOrgIds?: Array<string | number>
  pinned?: boolean
  remark?: string
  /** 附件ID列表：先调 uploadAnnouncementAttachment 上传，保存时一并提交 */
  attachmentIds?: string[]
}

/** 上传通知附件：服务端以 PRIVATE 存统一文件服务，返回临时附件ID，保存通知时绑定 */
export function uploadAnnouncementAttachment(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post<never, AnnouncementAttachment>('/api/ehr/announcements/attachments/upload', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function pageAnnouncements(params: Record<string, unknown>) {
  return request.get<never, PageData<AnnouncementItem>>('/api/ehr/announcements/manage', { params })
}

/** 通知目标选择的部门树：挂在 announcement:manage 下，不需要额外的 org:view */
export function announcementOrgTree() {
  return request.get<never, OrgNode[]>('/api/ehr/announcements/manage/org-tree')
}

export function getAnnouncement(id: string) {
  return request.get<never, AnnouncementItem>(`/api/ehr/announcements/manage/${id}`)
}

/** 下载通知附件（管理端同样受公告可见范围校验） */
export async function downloadAnnouncementAttachment(id: string, fileName?: string) {
  const res = await request.get<Blob>(`/api/ehr/announcements/attachments/${id}/download`, {
    responseType: 'blob'
  })
  const blob = res.data
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName || 'attachment'
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}

/* ---------------- 合同与档案附件（P1-1） ---------------- */

export interface ContractItem {
  id: string
  employeeId: string
  employeeName?: string
  contractNo?: string
  /** FIXED / UNFIXED / INTERN / LABOR */
  contractType: string
  contractTypeName?: string
  startDate?: string
  endDate?: string
  signDate?: string
  /** ACTIVE / PENDING / TERMINATING / EXPIRED / RENEWED / TERMINATED */
  status: string
  statusName?: string
  renewFromId?: string
  fileId?: string
  fileName?: string
  remark?: string
  /** 距到期天数；负数=已过期 */
  expireDays?: number
  /** RED 7 天内 / YELLOW 30 天内 */
  expireFlag?: string
  createdAt?: string
}

export interface ContractBody {
  contractNo?: string
  contractType: string
  startDate: string
  endDate?: string
  signDate?: string
  fileId?: string
  remark?: string
}

export interface ContractRenewBody extends ContractBody {
  reason?: string
}

export const listContracts = (employeeId: string) =>
  request.get<never, ContractItem[]>('/api/ehr/contracts', { params: { employeeId } })

export const addContract = (employeeId: string, body: ContractBody) =>
  request.post<never, ContractItem>('/api/ehr/contracts', body, { params: { employeeId } })

export const updateContract = (id: string, body: ContractBody) =>
  request.put<never, ContractItem>(`/api/ehr/contracts/${id}`, body)

export const renewContract = (id: string, body: ContractRenewBody) =>
  request.post<never, ContractItem>(`/api/ehr/contracts/${id}/renew`, body)

export const terminateContract = (id: string, reason: string) =>
  request.post<never, ContractItem>(`/api/ehr/contracts/${id}/terminate`, { reason })

/* ---------------- 人力台账 ---------------- */

export interface LedgerOrgOption { id: string; parentId?: string | null; name: string }
export interface LedgerCountItem { key: string; name: string; value: number }
export interface LedgerMonthCount { month: string; value: number }
export interface LedgerDailyCount { date: string; value: number }

export interface ContractLedgerRow {
  id: string; employeeId: string; name: string; empNo: string; org: string
  contractNo: string; type: string; startDate: string; endDate: string
  remainingDays: number; status: string
}
export interface ContractLedgerData {
  page: PageData<ContractLedgerRow>
  within30: number; within60: number; within90: number; expired: number
  orgs: LedgerOrgOption[]; monthly: LedgerMonthCount[]; types: LedgerCountItem[]
}

export interface MovementLedgerRow {
  id: string; employeeId: string; date: string; name: string; empNo: string
  org: string; event: string; detail: string
}
export interface MovementMonthCount { month: string; hires: number; resigns: number }
export interface MovementOrgNet { org: string; value: number }
export interface MovementLedgerData {
  page: PageData<MovementLedgerRow>
  hires: number; resigns: number; net: number; turnoverRate: number
  orgs: LedgerOrgOption[]; monthly: MovementMonthCount[]; orgNet: MovementOrgNet[]
}

export interface AttendanceLedgerRow {
  id: string; employeeId: string; date: string; name: string; empNo: string
  org: string; type: string; value: number; status: string
}
export interface AttendanceLedgerData {
  page: PageData<AttendanceLedgerRow>
  total: number; late: number; early: number; missing: number; absent: number
  lateMinutes: number; earlyMinutes: number
  orgs: LedgerOrgOption[]; daily: LedgerDailyCount[]; types: LedgerCountItem[]
}

export interface WorkforceLedgerRow {
  id: string; employeeId: string; name: string; empNo: string; org: string; position: string
  status: number; hireDate?: string | null; age?: number | null
  education: string; educationName: string; seniorityYears?: number | null
}
export interface WorkforceLedgerData {
  page: PageData<WorkforceLedgerRow>
  active: number; probation: number; pending: number; offboarding: number
  orgs: LedgerOrgOption[]; byOrg: LedgerCountItem[]; educations: LedgerCountItem[]
  ageGroups: LedgerCountItem[]; seniorityGroups: LedgerCountItem[]
}

export interface RegularizationLedgerRow {
  id: string; employeeId: string; name: string; empNo: string; org: string; position: string
  hireDate?: string | null; probationMonths?: number | null; expectedRegularizeDate?: string | null
  remainingDays?: number | null; lastApplyDate?: string | null; approvalStatus: number
}
export interface RegularizationOrgStat { org: string; overdue: number; due30: number }
export interface RegularizationLedgerData {
  page: PageData<RegularizationLedgerRow>
  current: number; overdue: number; due30: number; approving: number
  orgs: LedgerOrgOption[]; monthly: LedgerMonthCount[]; byOrg: RegularizationOrgStat[]
  approvalStatuses: LedgerCountItem[]
}

export interface LedgerAmountMonth { month: string; value: number }
export interface LedgerOrgAmount { org: string; value: number }
export interface LeaveLedgerRow {
  id: string; employeeId: string; leaveNo: string; name: string; empNo: string; org: string
  type: string; typeName: string; startDate: string; endDate: string; days: number
  dayMode: string; status: number; returnDate?: string | null
}
export interface LeaveTypeStat { key: string; name: string; count: number; days: number }
export interface LeaveLedgerData {
  page: PageData<LeaveLedgerRow>
  effectivePeople: number; effectiveDays: number; pendingCount: number; pendingDays: number
  orgs: LedgerOrgOption[]; monthly: LedgerAmountMonth[]; types: LeaveTypeStat[]; byOrg: LedgerOrgAmount[]
}

export interface OvertimeLedgerRow {
  id: string; employeeId: string; overtimeNo: string; name: string; empNo: string; org: string
  workDate: string; startTime: string; endTime: string; type: string; hours: number
  effectiveHours?: number | null; status: number; settleStatus?: number | null; settledAt?: string | null
}
export interface LedgerTypeAmount { key: string; name: string; value: number }
export interface OvertimeOrgStat { org: string; hours: number; unsettledHours: number }
export interface OvertimeLedgerData {
  page: PageData<OvertimeLedgerRow>
  approvedHours: number; effectiveHours: number; pendingCount: number; unsettledHours: number
  orgs: LedgerOrgOption[]; monthly: LedgerAmountMonth[]; types: LedgerTypeAmount[]; byOrg: OvertimeOrgStat[]
}

export interface RecruitmentLedgerRow {
  id: string; candidateId: string; candidateNo: string; name: string; org: string; position: string
  source: string; stage: string; ownerName: string; appliedAt?: string | null; lastStageAt?: string | null
}
export interface RecruitmentPositionStat { position: string; candidates: number; confirmedOffers: number }
export interface RecruitmentLedgerData {
  page: PageData<RecruitmentLedgerRow>
  newCandidates: number; interviewedCandidates: number; confirmedOffers: number; recruitedEmployees: number
  orgs: LedgerOrgOption[]; sources: LedgerCountItem[]; stages: LedgerCountItem[]; positions: RecruitmentPositionStat[]
}

export const getContractLedger = (params: Record<string, unknown>) =>
  request.get<never, ContractLedgerData>('/api/ehr/hr-ledgers/contracts', { params })
export const getMovementLedger = (params: Record<string, unknown>) =>
  request.get<never, MovementLedgerData>('/api/ehr/hr-ledgers/movement', { params })
export const getAttendanceLedger = (params: Record<string, unknown>) =>
  request.get<never, AttendanceLedgerData>('/api/ehr/hr-ledgers/attendance', { params })
export const getWorkforceLedger = (params: Record<string, unknown>) =>
  request.get<never, WorkforceLedgerData>('/api/ehr/hr-ledgers/workforce', { params })
export const getRegularizationLedger = (params: Record<string, unknown>) =>
  request.get<never, RegularizationLedgerData>('/api/ehr/hr-ledgers/regularization', { params })
export const getLeaveLedger = (params: Record<string, unknown>) =>
  request.get<never, LeaveLedgerData>('/api/ehr/hr-ledgers/leaves', { params })
export const getOvertimeLedger = (params: Record<string, unknown>) =>
  request.get<never, OvertimeLedgerData>('/api/ehr/hr-ledgers/overtimes', { params })
export const getRecruitmentLedger = (params: Record<string, unknown>) =>
  request.get<never, RecruitmentLedgerData>('/api/ehr/hr-ledgers/recruitment', { params })

export interface EhrAttachment {
  id: string
  /** 统一文件服务文件 ID（旧存量附件可能为空，此时不可分享） */
  fileId?: string
  fileName: string
  size: number
  mime?: string
  bizType?: string
  bizId?: string
  uploadedBy?: string
  createdAt?: string
}

export const listEhrAttachments = (bizType: string, bizId: string) =>
  request.get<never, EhrAttachment[]>('/api/ehr/attachments', { params: { bizType, bizId } })

export const deleteEhrAttachment = (id: string) => request.delete(`/api/ehr/attachments/${id}`)

export function downloadEhrAttachment(id: string) {
  return request.get<never, { data: Blob }>(`/api/ehr/attachments/${id}/download`, {
    responseType: 'blob'
  })
}

/* ---------------- 公共文件能力：分享（登录即可，无管理权限码） ---------------- */

export interface FileShare {
  id: string
  fileId: string
  shareCode: string
  url: string
  fileName?: string
  expiresAt?: string
  maxViews: number
  viewCount: number
  enabled: boolean
  createdAt: string
}

export function createFileShare(payload: {
  fileId: string
  password?: string
  expiresHours?: number
  maxViews?: number
}) {
  return request.post<never, FileShare>('/api/file/my/shares', payload)
}

/* ---------------- 轻量考勤（P1-2） ---------------- */

export interface OvertimeItem {
  id: string
  employeeId: string
  employeeName?: string
  workDate: string
  /** 加班时段 HH:mm ~ HH:mm */
  startTime?: string
  endTime?: string
  /** 有效加班小时数（扣除工作时段重叠后） */
  hours: number
  /** NORMAL / HOLIDAY / RESTDAY（由工作日历自动判定） */
  type: string
  typeName?: string
  reason?: string
  /** 0 待审批 / 1 已通过 / 2 已驳回 / 3 已撤销 */
  status: number
  statusName?: string
  approveNote?: string
  createdAt?: string
  mine?: boolean
  /** 审批中心实例 ID（终态也有值，供「审批详情」打开统一抽屉） */
  approvalInstanceId?: string | null
}

export interface OvertimePage {
  list: OvertimeItem[]
  total: number
}

export interface OvertimeBody {
  workDate: string
  /** HH:mm，不允许跨天 */
  startTime: string
  /** HH:mm，严格晚于 startTime */
  endTime: string
  reason?: string
  /** true=只存草稿（不发起审批） */
  draft?: boolean
  /** 草稿续提交时的原草稿单ID */
  draftId?: string
}

export const listOvertimes = (params: {
  scope?: string
  employeeId?: string
  month?: string
  page?: number
  size?: number
}) => request.get<never, OvertimePage>('/api/ehr/attendance/overtimes', { params })

export const submitOvertime = (body: OvertimeBody) =>
  request.post<never, OvertimeItem>('/api/ehr/attendance/overtimes', body)

export interface OvertimePreview {
  type?: string
  typeName?: string
  totalMinutes?: number
  overtimeMinutes?: number
  hours?: number
  punchExists?: boolean
  tip?: string
}

export const previewOvertime = (body: OvertimeBody) =>
  request.post<never, OvertimePreview>('/api/ehr/attendance/overtimes/preview', body)

export const cancelOvertime = (id: string) =>
  request.post<never, void>(`/api/ehr/attendance/overtimes/${id}/cancel`)

export interface AttendanceMonthItem {
  id: string
  employeeId: string
  employeeName?: string
  month: string
  shouldDays: number
  actualDays: number
  leaveDays: number
  overtimeHours: number
  absentDays: number
  /** 0 未确认 / 1 已确认 */
  confirmed: number
}

export const listAttendanceMonthly = (month: string, employeeId?: string) =>
  request.get<never, AttendanceMonthItem[]>('/api/ehr/attendance/monthly', {
    params: { month, employeeId }
  })

export const confirmAttendanceMonthly = (month: string, employeeId: string) =>
  request.post<never, AttendanceMonthItem>('/api/ehr/attendance/monthly/confirm', null, {
    params: { month, employeeId }
  })

/** 员工本人月度考勤（待办深链「只看自己」） */
export const listMyAttendanceMonthly = (month: string) =>
  request.get<never, AttendanceMonthItem[]>('/api/ehr/attendance/monthly/mine', {
    params: { month }
  })

/** 员工本人确认月度考勤，确认后后端自动置读该月待办 */
export const confirmMyAttendanceMonthly = (month: string) =>
  request.post<never, AttendanceMonthItem>('/api/ehr/attendance/monthly/confirm-me', null, {
    params: { month }
  })

export const unlockAttendanceMonthly = (month: string, employeeId: string, reason: string) =>
  request.post<never, AttendanceMonthItem>('/api/ehr/attendance/monthly/unlock', null, {
    params: { month, employeeId, reason }
  })

export function createAnnouncement(body: AnnouncementSaveBody) {
  return request.post<never, AnnouncementItem>('/api/ehr/announcements/manage', body)
}

export function updateAnnouncement(id: string, body: AnnouncementSaveBody) {
  return request.put<never, AnnouncementItem>(`/api/ehr/announcements/manage/${id}`, body)
}

export function publishAnnouncement(id: string) {
  return request.post<never, AnnouncementItem>(`/api/ehr/announcements/manage/${id}/publish`)
}

export function offlineAnnouncement(id: string) {
  return request.post<never, AnnouncementItem>(`/api/ehr/announcements/manage/${id}/offline`)
}

export function deleteAnnouncement(id: string) {
  return request.delete<never, void>(`/api/ehr/announcements/manage/${id}`)
}

/* ---------------- 招聘管道（P2-1） ---------------- */

export interface RecruitCandidate {
  id: string
  name: string
  mobile?: string
  email?: string
  source?: string
  position: string
  orgId?: string
  orgPath?: string
  stage: string
  ownerId?: string
  ownerName?: string
  remark?: string
  hasActiveOffer?: boolean
  offerId?: string
  offerStatus?: string
  createdAt?: string
  jobId?: string
  jobTitle?: string
  gender?: number
  birthday?: string
  education?: string
  school?: string
  major?: string
  workYears?: string
  currentCompany?: string
  expectedSalary?: string
  idCard?: string
  resumeFileId?: string
  resumeFileName?: string
  employeeId?: string
  employeeStatus?: string
  employeeStatusLabel?: string
  accountOpened?: boolean
  appliedAt?: string
  lastStageAt?: string
  activeApplyCount?: number
  /** 已通过的最大面试轮次 */
  interviewRoundNo?: number
  /** 已约未反馈的面试场次 */
  interviewPendingCount?: number
  interviewNextAt?: string
  lastCommAt?: string
  lastCommContent?: string
}

export interface RecruitCandidateBody {
  name: string
  mobile?: string
  email?: string
  source?: string
  position: string
  orgId?: string
  stage?: string
  remark?: string
  jobId?: string
  gender?: number
  birthday?: string
  education?: string
  school?: string
  major?: string
  workYears?: number
  currentCompany?: string
  expectedSalary?: number
  idCard?: string
  resumeFileId?: string
}

export interface RecruitOffer {
  id: string
  offerNo?: string
  candidateId: string
  candidateName?: string
  candidateMobile?: string
  position: string
  salary: string
  expectedOnboardDate?: string
  orgId?: string
  orgPath?: string
  status: string
  remark?: string
  employeeId?: string
  employeeName?: string
  employeeStatus?: string
  createdAt?: string
  jobId?: string
  confirmedAt?: string
  confirmedBy?: string
}

export interface RecruitOfferBody {
  candidateId: string
  jobId?: string
  position: string
  salary: number
  expectedOnboardDate: string
  orgId: string
  remark?: string
}

export interface JobPost {
  id: string
  jobNo: string
  title: string
  orgId?: string
  orgPath?: string
  jobType?: string
  workCity?: string
  headcount?: number
  salaryMin?: string
  salaryMax?: string
  salaryRange?: string
  educationReq?: string
  experienceReq?: string
  description?: string
  requirement?: string
  tags?: string
  status: string
  publishAt?: string
  closeAt?: string
  sortNo?: number
  ownerId?: string
  applyCount?: number
  createdAt?: string
}

export interface JobPostBody {
  title: string
  orgId?: string
  jobType?: string
  workCity?: string
  headcount?: number
  salaryMin?: number
  salaryMax?: number
  educationReq?: string
  experienceReq?: string
  description?: string
  requirement?: string
  tags?: string
  closeAt?: string
  sortNo?: number
  ownerId?: string
}

export const listRecruitCandidates = (params: {
  stage?: string
  keyword?: string
  from?: string
  to?: string
  page?: number
  size?: number
}) => request.get<never, PageData<RecruitCandidate>>('/api/ehr/recruits/candidates', { params })

export function downloadRecruitResume(id: string) {
  return request.get<never, { data: Blob }>(`/api/ehr/recruits/candidates/${id}/resume/download`, {
    responseType: 'blob'
  })
}

export const createRecruitCandidate = (body: RecruitCandidateBody) =>
  request.post<never, RecruitCandidate>('/api/ehr/recruits/candidates', body)

export const updateRecruitCandidate = (id: string, body: RecruitCandidateBody) =>
  request.put<never, RecruitCandidate>(`/api/ehr/recruits/candidates/${id}`, body)

export const eliminateRecruitCandidate = (id: string, remark?: string) =>
  request.post<never, void>(`/api/ehr/recruits/candidates/${id}/eliminate`, { remark })

export const restoreRecruitCandidate = (id: string) =>
  request.post<never, void>(`/api/ehr/recruits/candidates/${id}/restore`)

export const listRecruitOffers = (params: {
  status?: string
  keyword?: string
  from?: string
  to?: string
  page?: number
  size?: number
}) => request.get<never, PageData<RecruitOffer>>('/api/ehr/recruits/offers', { params })

export const createRecruitOffer = (body: RecruitOfferBody) =>
  request.post<never, RecruitOffer>('/api/ehr/recruits/offers', body)

export const cancelRecruitOffer = (id: string) =>
  request.post<never, void>(`/api/ehr/recruits/offers/${id}/cancel`)

/** 线下确认 Offer：APPROVED → CONFIRMED */
export const confirmRecruitOffer = (id: string) =>
  request.post<never, RecruitOffer>(`/api/ehr/recruits/offers/${id}/confirm`)

/** 候选人放弃 Offer */
export const declineRecruitOffer = (id: string, reason?: string) =>
  request.post<never, RecruitOffer>(`/api/ehr/recruits/offers/${id}/decline`, { reason })

/** 办理入职：确认后的 Offer 生成待入职员工档案（幂等） */
export const onboardRecruitOffer = (id: string) =>
  request.post<never, RecruitOffer>(`/api/ehr/recruits/offers/${id}/onboard`)

/* ---------------- 招聘多轮面试 ---------------- */

export interface RecruitInterview {
  id: string
  candidateId: string
  candidateName?: string
  jobId?: string
  interviewNo?: string
  roundNo: number
  interviewerId?: string
  interviewerName?: string
  scheduledAt?: string
  method?: string
  location?: string
  status: string
  score?: number
  feedback?: string
  feedbackAt?: string
  roundResult?: string
  decidedAt?: string
  remark?: string
}

export interface InterviewBody {
  interviewerIds: string[]
  scheduledAt: string
  method?: string
  location?: string
  remark?: string
}

export interface InterviewTodo {
  id: string
  candidateId: string
  candidateName?: string
  position?: string
  roundNo: number
  scheduledAt?: string
  method?: string
  location?: string
  status?: string
  score?: number
  feedback?: string
  result?: 'PASS' | 'FAIL'
  interviewNo?: string
  feedbackAt?: string
}

export interface CandidateComm {
  id: string
  candidateId: string
  type: string
  content: string
  expectedSalary?: string
  occurredAt?: string
  operatorName?: string
  createdAt?: string
}

export interface EmployeeLookup {
  employeeId: string
  name: string
  position?: string
  email?: string
  department?: string
}

export const listRecruitInterviews = (candidateId: string) =>
  request.get<never, RecruitInterview[]>(`/api/ehr/recruits/candidates/${candidateId}/interviews`)

export const createRecruitInterview = (candidateId: string, body: InterviewBody) =>
  request.post<never, RecruitInterview[]>(`/api/ehr/recruits/candidates/${candidateId}/interviews`, body)

export const cancelRecruitInterview = (id: string, remark?: string) =>
  request.post<never, void>(`/api/ehr/recruits/interviews/${id}/cancel`, { remark })

export const listMyInterviews = () =>
  request.get<never, InterviewTodo[]>('/api/ehr/recruits/interviews/my')

export const submitInterviewFeedback = (
  id: string,
  body: { score?: number; feedback: string; result: 'PASS' | 'FAIL' }
) => request.post<never, void>(`/api/ehr/recruits/interviews/${id}/feedback`, body)

export const listCandidateComms = (candidateId: string) =>
  request.get<never, CandidateComm[]>(`/api/ehr/recruits/candidates/${candidateId}/communications`)

export const addCandidateComm = (
  candidateId: string,
  body: { type?: string; content: string; expectedSalary?: number; occurredAt?: string }
) => request.post<never, CandidateComm>(`/api/ehr/recruits/candidates/${candidateId}/communications`, body)

export const searchEmployees = (keyword: string) =>
  request.get<never, EmployeeLookup[]>('/api/ehr/employees/lookup', { params: { keyword } })

/* 招聘职位（P3-2） */
export const listJobPosts = (params: { status?: string; keyword?: string; page?: number; size?: number }) =>
  request.get<never, PageData<JobPost>>('/api/ehr/jobs', { params })

export const createJobPost = (body: JobPostBody) => request.post<never, JobPost>('/api/ehr/jobs', body)

export const updateJobPost = (id: string, body: JobPostBody) =>
  request.put<never, JobPost>(`/api/ehr/jobs/${id}`, body)

export const publishJobPost = (id: string) => request.post<never, void>(`/api/ehr/jobs/${id}/publish`)

export const closeJobPost = (id: string) => request.post<never, void>(`/api/ehr/jobs/${id}/close`)

export const deleteJobPost = (id: string) => request.delete<never, void>(`/api/ehr/jobs/${id}`)

/* ---------------- P4 考勤日结果 / 打卡 / 补卡 / 规则 / 工作日历 ---------------- */

/** 考勤日结果（AttendanceDailyVO） */
export interface AttendanceDailyItem {
  id: string
  employeeId: string
  employeeName?: string
  workDate: string
  shiftStart?: string | null
  shiftEnd?: string | null
  firstIn?: string | null
  lastOut?: string | null
  lateMinutes: number
  earlyMinutes: number
  absentMinutes: number
  absentHours: number
  workMinutes: number
  overtimeMinutes: number
  /** WORKDAY / REST / LEGAL_HOLIDAY */
  dayType?: string
  /** NORMAL / LATE / EARLY / LATE_EARLY / ABSENT / MISSING_PUNCH / LEAVE / REST / HOLIDAY */
  status: string
  statusName?: string
  leaveId?: string | null
  leaveType?: string | null
  correctionStatus?: number
  remark?: string
}

/** 打卡流水（AttendancePunchVO，员工姓名/工号由后端批量回填） */
export interface AttendancePunchItem {
  id: string
  employeeId: string
  employeeName?: string | null
  employeeNo?: string | null
  punchTime: string
  /** IN / OUT，空=自动判定 */
  punchType?: string | null
  /** DEVICE / MOCK / MANUAL / CORRECTION */
  source?: string
  deviceNo?: string
  location?: string
  remark?: string
  createdAt?: string
}

export interface AttendancePunchBody {
  employeeId: string | number
  punchTime: string
  punchType?: string
  remark?: string
}

/** 我的页签补卡：员工 ID 由服务端按登录人推导，不由前端传 */
export interface AttendanceMyPunchBody {
  punchTime: string
  punchType?: string
  remark?: string
}

/** 补卡申请（AttendanceCorrectionVO） */
export interface AttendanceCorrectionItem {
  id: string
  employeeId: string
  employeeName?: string
  workDate: string
  /** MISSING_PUNCH / OVERTIME_PUNCH */
  type: string
  /** IN / OUT */
  punchType: string
  punchTime: string
  reason?: string
  /** 0 待审批 / 1 已通过 / 2 已驳回 */
  status: number
  statusName?: string
  approveNote?: string
  approvedAt?: string
  applicantName?: string
  createdAt?: string
  /** 审批中心实例 ID（有值即可打开统一审批详情抽屉） */
  approvalInstanceId?: string | null
  approvalBizType?: string
}

export interface AttendanceCorrectionBody {
  workDate: string
  punchType: string
  punchTime: string
  reason?: string
  type?: string
}

/** 考勤规则适用范围 */
export interface AttendanceRuleScopeItem {
  id?: string
  /** ALL / ORG / EMPLOYEE */
  scopeType: string
  scopeId?: string | number | null
  priority?: number | null
}

/** 考勤规则时间段 */
export interface AttendanceRuleSegmentItem {
  id?: string
  seq?: number | null
  name?: string | null
  startTime?: string | null
  endTime?: string | null
  workMinutes?: number | null
  needPunch?: number | null
  crossDay?: number | null
}

/** 考勤规则（AttendanceRuleVO） */
export interface AttendanceRuleItem {
  id: string
  code: string
  name: string
  /** 1 启用 / 0 停用 */
  status: number
  workStart?: string | null
  workEnd?: string | null
  restStart?: string | null
  restEnd?: string | null
  workHours?: number | null
  lateGrace?: number | null
  earlyGrace?: number | null
  absentMinMinutes?: number | null
  flexible?: number | null
  crossDay?: number | null
  requirePunch?: number | null
  color?: string | null
  remark?: string | null
  scopes?: AttendanceRuleScopeItem[]
  segments?: AttendanceRuleSegmentItem[]
}

export interface AttendanceRuleBody {
  code: string
  name: string
  status?: number
  workStart: string
  workEnd: string
  restStart?: string | null
  restEnd?: string | null
  workHours?: number | null
  lateGrace?: number | null
  earlyGrace?: number | null
  absentMinMinutes?: number | null
  flexible?: number | null
  crossDay?: number | null
  requirePunch?: number | null
  color?: string | null
  remark?: string | null
  scopes?: AttendanceRuleScopeItem[]
  segments?: AttendanceRuleSegmentItem[]
}

/** 工作日历（WorkCalendarVO） */
export interface WorkCalendarDay {
  workDate: string
  /** 1 工作日 / 0 休息日 */
  isWorkday: number
  holidayName?: string
  isConfigured?: boolean
  /** MANUAL 手动配置 / PRESET 法定节假日预设 / DEFAULT 默认推算 */
  source?: string
}

export interface WorkCalendarSaveItem {
  workDate: string
  isWorkday: number
  holidayName?: string
}

/** 我的考勤（当前登录员工本人，无需 HR 权限） */
export const myAttendance = (month: string) =>
  request.get<never, AttendanceDailyItem[]>('/api/ehr/attendance/my', { params: { month } })

export const pageAttendanceDaily = (params: {
  month: string
  employeeId?: string
  status?: string
  page?: number
  size?: number
}) => request.get<never, PageData<AttendanceDailyItem>>('/api/ehr/attendance/daily', { params })

export const pageAttendancePunches = (params: {
  employeeId?: string
  date?: string
  page?: number
  size?: number
}) => request.get<never, PageData<AttendancePunchItem>>('/api/ehr/attendance/punches', { params })

export const addAttendancePunch = (body: AttendancePunchBody) =>
  request.post<never, AttendancePunchItem>('/api/ehr/attendance/punches', body)

/** 我的打卡记录：只看当前登录员工 */
export const pageMyAttendancePunches = (params: {
  date?: string
  page?: number
  size?: number
}) => request.get<never, PageData<AttendancePunchItem>>('/api/ehr/attendance/punches/mine', { params })

/** 我的页签补卡：只能给自己补 */
export const addMyAttendancePunch = (body: AttendanceMyPunchBody) =>
  request.post<never, AttendancePunchItem>('/api/ehr/attendance/punches/mine', body)

export const applyAttendanceCorrection = (body: AttendanceCorrectionBody) =>
  request.post<never, AttendanceCorrectionItem>('/api/ehr/attendance/corrections', body)

export const pageAttendanceCorrections = (params: {
  status?: number
  month?: string
  page?: number
  size?: number
}) => request.get<never, PageData<AttendanceCorrectionItem>>('/api/ehr/attendance/corrections', { params })

export const approveAttendanceCorrection = (id: string, note?: string) =>
  request.post<never, AttendanceCorrectionItem>(`/api/ehr/attendance/corrections/${id}/approve`, { note })

export const rejectAttendanceCorrection = (id: string, note?: string) =>
  request.post<never, AttendanceCorrectionItem>(`/api/ehr/attendance/corrections/${id}/reject`, { note })

export const pageAttendanceRules = (params: { keyword?: string; page?: number; size?: number }) =>
  request.get<never, PageData<AttendanceRuleItem>>('/api/ehr/attendance/rules', { params })

export const getAttendanceRule = (id: string) =>
  request.get<never, AttendanceRuleItem>(`/api/ehr/attendance/rules/${id}`)

export const createAttendanceRule = (body: AttendanceRuleBody) =>
  request.post<never, AttendanceRuleItem>('/api/ehr/attendance/rules', body)

export const updateAttendanceRule = (id: string, body: AttendanceRuleBody) =>
  request.put<never, AttendanceRuleItem>(`/api/ehr/attendance/rules/${id}`, body)

export const toggleAttendanceRule = (id: string) =>
  request.post<never, AttendanceRuleItem>(`/api/ehr/attendance/rules/${id}/toggle`)

export const deleteAttendanceRule = (id: string) =>
  request.delete<never, void>(`/api/ehr/attendance/rules/${id}`)

/* ---------- 移动打卡地点配置（按人员/部门/城市） ---------- */

export interface AttendanceLocationItem {
  id: string
  city: string
  /** 部门组织节点；空=非部门配置 */
  orgId?: string | null
  orgName?: string | null
  /** 指定员工；空=非人员配置 */
  employeeIds?: string[]
  employeeNames?: string[]
  /** 内置默认点：不可删除，可编辑坐标/范围 */
  builtin?: boolean
  locationName: string
  address?: string | null
  longitude: number | string
  latitude: number | string
  radiusMeters: number
  allowFieldwork: boolean
  enabled: boolean
  remark?: string | null
}

export interface AttendanceLocationBody {
  id?: string
  city: string
  orgId?: string | null
  employeeIds?: string[] | null
  locationName: string
  address?: string
  longitude: number | string
  latitude: number | string
  radiusMeters: number
  allowFieldwork: boolean
  enabled: boolean
  remark?: string
}

export const pageAttendanceLocations = (params: {
  city?: string
  keyword?: string
  orgId?: string
  employeeId?: string
  page?: number
  size?: number
}) => request.get<never, PageData<AttendanceLocationItem>>('/api/ehr/attendance/locations', { params })

export const saveAttendanceLocation = (body: AttendanceLocationBody) =>
  request.post<never, AttendanceLocationItem>('/api/ehr/attendance/locations', body)

export const deleteAttendanceLocation = (id: string) =>
  request.delete<never, void>(`/api/ehr/attendance/locations/${id}`)

export const listWorkCalendar = (month: string) =>
  request.get<never, WorkCalendarDay[]>('/api/ehr/attendance/calendar', { params: { month } })

export const saveWorkCalendar = (items: WorkCalendarSaveItem[]) =>
  request.post<never, void>('/api/ehr/attendance/calendar', items)

/** CSV 导入工作日历：日期,是否工作日,节假日名称 */
export const importWorkCalendarCsv = (file: File) => {
  const form = new FormData()
  form.append('file', file)
  return request.post<never, number>('/api/ehr/attendance/calendar/import', form)
}

/** 下一年工作日历状态：11 月起未更新时 showButton=true */
export interface CalendarNextYearStatus {
  nextYear: number
  applied: boolean
  appliedAt?: string | null
  appliedBy?: string
  showButton: boolean
  holidayCount: number
  makeupCount: number
}
export const calendarNextYearStatus = () =>
  request.get<never, CalendarNextYearStatus>('/api/ehr/attendance/calendar/next-year-status')

/** 一键更新下一年工作日历（写入法定节假日与调休上班日） */
export const applyNextYearCalendar = () =>
  request.post<never, { nextYear: number; inserted: number; skipped: number }>(
    '/api/ehr/attendance/calendar/apply-next-year',
  )

/* ---------------- P4 年假策略 ---------------- */

export interface AnnualLeavePolicyItem {
  id: string
  name: string
  /** 1 启用 / 0 停用 */
  enabled: number
  tier1Years?: number | null
  tier1Days?: number | null
  tier2Years?: number | null
  tier2Days?: number | null
  tier3Years?: number | null
  tier3Days?: number | null
  carryoverEnabled?: number | null
  carryoverMaxDays?: number | null
  /** 结转额度失效月份（次年） */
  carryoverExpireMonth?: number | null
  effectiveFrom?: string | null
  remark?: string | null
  createdAt?: string
}

export type AnnualLeavePolicyBody = Omit<AnnualLeavePolicyItem, 'id' | 'createdAt'>

export const listAnnualLeavePolicies = () =>
  request.get<never, AnnualLeavePolicyItem[]>('/api/ehr/admin/annual-leave-policies')

export const updateAnnualLeavePolicy = (id: string, body: AnnualLeavePolicyBody) =>
  request.put<never, AnnualLeavePolicyItem>(`/api/ehr/admin/annual-leave-policies/${id}`, body)

export const enableAnnualLeavePolicy = (id: string) =>
  request.post<never, AnnualLeavePolicyItem>(`/api/ehr/admin/annual-leave-policies/${id}/enable`)

/* ---------------- P4 司龄核定 ---------------- */

export interface SeniorityItem {
  employeeId: string
  empNo?: string
  name?: string
  orgId?: string
  orgName?: string
  hireDate?: string | null
  seniorityStartDate?: string | null
  firstWorkDate?: string | null
  seniorityYears?: number | null
  priorYears?: number | null
  totalYears?: number | null
  /** SOCIAL_SECURITY / MANUAL / FIRST_HIRE */
  source?: string
  confirmedAt?: string
}

export interface SeniorityRecordItem {
  id: string
  employeeId: string
  effectiveDate?: string | null
  seniorityStartDate?: string | null
  firstWorkDate?: string | null
  priorYears?: number | null
  totalYears?: number | null
  source?: string
  proofFileId?: string | null
  remark?: string | null
  confirmedBy?: string | null
  confirmedAt?: string
  createdAt?: string
}

/** 司龄「前司工作段」：一人可多段、可不连续，每段必须上传证明附件 */
export interface SenioritySegmentItem {
  id?: string
  employeeId?: string
  recordId?: string
  company?: string | null
  startDate?: string | null
  endDate?: string | null
  proofFileId?: string | number | null
  proofFileName?: string | null
  remark?: string | null
}

export interface SenioritySegmentBody {
  company?: string | null
  startDate: string
  endDate: string
  proofFileId: string | number
  proofFileName?: string | null
  remark?: string
}

export interface SeniorityConfirmBody {
  effectiveDate?: string | null
  seniorityStartDate: string
  firstWorkDate: string
  priorYears?: number | null
  totalYears?: number | null
  source?: string
  proofFileId?: string | number | null
  remark?: string
  /** 前司多段工作经历；传了就按各段自动加总前司年限 */
  segments?: SenioritySegmentBody[]
}

export const senioritySegments = (employeeId: string) =>
  request.get<never, SenioritySegmentItem[]>(`/api/ehr/admin/seniority/${employeeId}/segments`)

export const pageSeniority = (params: {
  keyword?: string
  employeeId?: string
  page?: number
  size?: number
}) => request.get<never, PageData<SeniorityItem>>('/api/ehr/admin/seniority', { params })

/** 年假台账行：当年产生 / 上年结转 / 已用 / 剩余 */
export interface AnnualLeaveLedgerItem {
  employeeId: string
  empNo?: string
  name?: string
  orgName?: string
  hireDate?: string
  resignDate?: string
  status?: number
  statusName?: string
  year: number
  /** 年假档位：5 / 10 / 15（年内跨档显示 5→10） */
  tier?: string
  generatedDays: number
  carryoverIn: number
  carryoverRemaining: number
  usedDays: number
  frozenDays: number
  availableDays: number
  totalDays: number
  carryoverExpireAt?: string
  missing?: boolean
  calcDetail?: string
}

export const pageAnnualLeaveLedger = (params: {
  keyword?: string
  year?: number
  page?: number
  size?: number
}) => request.get<never, PageData<AnnualLeaveLedgerItem>>('/api/ehr/admin/annual-leave/ledger', { params })

export const seniorityRecords = (employeeId: string) =>
  request.get<never, SeniorityRecordItem[]>(`/api/ehr/admin/seniority/${employeeId}/records`)

export const confirmSeniority = (employeeId: string, body: SeniorityConfirmBody) =>
  request.post<never, SeniorityItem>(`/api/ehr/admin/seniority/${employeeId}`, body)

/** 当前账号可访问应用里指定编码的应用名（供布局标题用；取不到返回空串由调用方回退） */
export async function fetchAppName(appCode: string): Promise<string> {
  try {
    const apps = await request.get<never, Array<{ code: string; name: string }>>('/api/accounts/me/apps')
    return apps.find((a) => a.code === appCode)?.name || ''
  } catch {
    return ''
  }
}

