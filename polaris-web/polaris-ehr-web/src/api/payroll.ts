import request from './request'

/** 薪资管理：薪资档案 + 薪资核算单 + 社保配置；员工自助接口强制按本人过滤（后端保证）。 */

export interface PageResult<T> { list: T[]; total: number }

export interface SalaryArchive {
  id: string
  employeeId: string
  empNo: string
  name: string
  orgCode: string
  /** 部门名称：查看抽屉由前端按 orgCode 映射后填入，非后端字段 */
  orgName?: string
  baseSalary: number
  positionSalary: number
  allowance: number
  performanceSalary: number
  senioritySalary: number
  bankAccount: string
  bankName: string
  bankBranch: string
  effectiveFrom: string | null
  /** 档案内状态：ACTIVE / INACTIVE（离职后保留档案并置 INACTIVE） */
  status: string
  /** 员工生命周期状态：ACTIVE / LEFT，列表状态列据此显示「已离职」 */
  employmentStatus?: string
  statusText?: string
  resignDate?: string | null
  /** 服务端按 employee:sensitive:view 权限对五项收入打码 */
  salaryMasked?: boolean
  /** 审批状态：DRAFT 草稿 / APPROVING 审批中 / EFFECTIVE 已生效 / REJECTED 已驳回 */
  approvalStatus?: string
  approvalStatusText?: string
  applicantName?: string
  changeRemark?: string
  /** 是否有待生效变更快照（变更审批通过后覆盖正式列） */
  hasPending?: boolean
  canEdit?: boolean
  canChange?: boolean
  canSubmit?: boolean
  canWithdraw?: boolean
}

export interface PayrollItem {
  id: string
  employeeId: string
  empNo: string
  name: string
  orgCode: string
  base: number
  position: number
  allowance: number
  performance: number
  seniority: number
  bonus: number
  adjustment: number
  changeRemark: string
  gross: number
  social: number
  socialDetail: string
  tax: number
  otherDeduct: number
  /** 考勤缺勤扣款：固定工资 / 月应出勤天数 / 640 × 缺勤分钟 */
  attendanceDeduct?: number
  shouldDays?: number
  actualDays?: number
  leaveDays?: number
  absentDays?: number
  absentMinutes?: number
  lateMinutes?: number
  overtimeHours?: number
  attendanceConfirmed?: number
  net: number
  bankAccount: string
  bankName: string
  paymentStatus: string
  confirmStatus: string
  confirmedAt: string | null
}

export interface Payroll {
  id: string
  no: string
  period: string
  title: string
  headCount: number
  totalGross: number
  totalDeduct: number
  totalNet: number
  applicantName: string
  dept: string
  orgCode: string
  status: string
  financeStatus: string
  financeError: string
  financeRetryCount: number
  financeProcessedAt: string | null
  approvalInstanceId: string | null
  canWithdraw: boolean
  canDelete: boolean
  canSubmit: boolean
  canApprovalDetail: boolean
  payableNo: string
  paymentNo: string
  voucherNo: string
  voucherSsNo: string
  /** 按考勤生成时若有未确认月度考勤，服务端给出提示 */
  attendanceWarning?: string
  items?: PayrollItem[]
}

/* ---------- 薪资档案 ---------- */
export const pageArchives = (params: Record<string, unknown>) =>
  request.get<never, PageResult<SalaryArchive>>('/api/ehr/payroll/archives', { params })
export const listArchiveOptions = () =>
  request.get<never, Array<Record<string, unknown>>>('/api/ehr/payroll/archives/options')
/** 入职/人员编辑回填薪资组成；未录入返回 null */
export const salaryArchiveByEmployee = (employeeId: string) =>
  request.get<never, SalaryArchive | null>(`/api/ehr/payroll/archives/by-employee/${employeeId}`)
/** 查看薪资档案五项收入明文（需 employee:sensitive:view，留 PLAIN 审计） */
export const sensitiveArchive = (id: string) =>
  request.get<never, SalaryArchive>(`/api/ehr/payroll/archives/${id}/sensitive`)
/** 从员工银行卡档案带出工资卡到薪资档案表单 */
export const employeeBankForArchive = (employeeId: string) =>
  request.get<never, { bankAccount: string; bankName: string; bankBranch: string }>(
    `/api/ehr/payroll/archives/bank-of-employee/${employeeId}`)
export const saveArchive = (body: Record<string, unknown>) =>
  request.post<never, SalaryArchive>('/api/ehr/payroll/archives', body)
/** 发起薪资档案变更：写入待生效快照并走两级审批，通过后覆盖原档案 */
export const changeArchive = (id: string, body: Record<string, unknown>) =>
  request.post<never, SalaryArchive>(`/api/ehr/payroll/archives/${id}/change`, body)
export const submitArchive = (id: string) =>
  request.post<never, SalaryArchive>(`/api/ehr/payroll/archives/${id}/submit`)
export const withdrawArchive = (id: string) =>
  request.post<never, void>(`/api/ehr/payroll/archives/${id}/withdraw`)
/** 反查薪资档案审批实例号，供「查看审批」 */
export const archiveApprovalInstance = (id: string) =>
  request.get<never, string | null>(`/api/ehr/payroll/archives/${id}/approval-instance`)

/* ---------- 薪资核算单 ---------- */
export const pagePayrolls = (params: Record<string, unknown>) =>
  request.get<never, PageResult<Payroll>>('/api/ehr/payroll', { params })
export const payrollDetail = (id: string) =>
  request.get<never, Payroll>(`/api/ehr/payroll/${id}`)
/** 新建核算单时按月度考勤预填明细草稿（只读不落库）：五项固定工资+考勤快照+缺勤扣款 */
export const attendanceDraft = (period: string) =>
  request.get<never, { period: string; title: string; items: Array<Record<string, unknown>>; attendanceWarning?: string }>(
    '/api/ehr/payroll/attendance-draft', { params: { period } })
export const savePayroll = (body: Record<string, unknown>) =>
  request.post<never, Payroll>('/api/ehr/payroll', body)
export const submitPayroll = (id: string) =>
  request.post<never, Payroll>(`/api/ehr/payroll/${id}/submit`)
export const withdrawPayroll = (id: string) =>
  request.post<never, void>(`/api/ehr/payroll/${id}/withdraw`)
export const financeRetry = (id: string) =>
  request.post<never, void>(`/api/ehr/payroll/${id}/finance-retry`)
export const deletePayroll = (id: string) =>
  request.delete<never, void>(`/api/ehr/payroll/${id}`)
export const payrollByNo = (no: string) =>
  request.get<never, { id: string }>('/api/ehr/payroll/by-no', { params: { no } })
/** 已生成薪资核算单的月份，薪资异动归属月份选择器需禁用 */
export const usedPayrollPeriods = () =>
  request.get<never, string[]>('/api/ehr/payroll/used-periods')

/* ---------- 薪资异动 ---------- */
export interface SalaryChange {
  id: string
  employeeId: string
  empNo: string
  name: string
  orgCode: string
  period: string
  /** BONUS 奖金 / AWARD 奖项 / REISSUE 补发(上月少发) / DEDUCT 扣回(上月多发) */
  type: string
  typeName: string
  reason: string
  amount: number
  signedAmount: number
  sourceNo: string
  occurrenceDate: string | null
  remark: string
  /** DRAFT 草稿 / APPROVING 审批中 / ACTIVE 已生效 / REJECTED 已驳回 / APPLIED 已并入 / VOID 已作废 */
  status: string
  applicantName: string
  appliedPayrollNo: string
  approvalInstanceId?: string | null
  canSubmit?: boolean
  canWithdraw?: boolean
  canApprovalDetail?: boolean
}

export const pageSalaryChanges = (params: Record<string, unknown>) =>
  request.get<never, PageResult<SalaryChange>>('/api/ehr/payroll/changes', { params })
/** 核算单带入：仅 ACTIVE（审批通过的异动） */
export const listActiveChanges = (period: string) =>
  request.get<never, Array<SalaryChange>>('/api/ehr/payroll/changes/active', { params: { period } })
export const saveSalaryChange = (body: Record<string, unknown>) =>
  request.post<never, SalaryChange>('/api/ehr/payroll/changes', body)
export const submitSalaryChange = (id: string) =>
  request.post<never, SalaryChange>(`/api/ehr/payroll/changes/${id}/submit`)
export const withdrawSalaryChange = (id: string) =>
  request.post<never, void>(`/api/ehr/payroll/changes/${id}/withdraw`)
export const salaryChangeApprovalInstance = (id: string) =>
  request.get<never, string | null>(`/api/ehr/payroll/changes/${id}/approval-instance`)
export const voidSalaryChange = (id: string) =>
  request.post<never, void>(`/api/ehr/payroll/changes/${id}/void`)
export const deleteSalaryChange = (id: string) =>
  request.delete<never, void>(`/api/ehr/payroll/changes/${id}`)

/* ---------- 社保配置（城市必填、部门可选） ---------- */
export interface SocialConfig {
  id: string
  city: string
  orgCode: string
  orgName: string
  /** 通用申报基数（各险种基数留空时继承） */
  base: number
  /** 各险种申报基数，null/空 = 继承通用 base */
  pensionBase?: number | null
  medicalBase?: number | null
  unemploymentBase?: number | null
  injuryBase?: number | null
  maternityBase?: number | null
  housingBase?: number | null
  /** 个人缴纳比例，0.08 = 8% */
  pensionRate: number
  medicalRate: number
  unemploymentRate: number
  injuryRate: number
  maternityRate: number
  housingRate: number
  totalRate: number
  socialAmount: number
  socialDetail: string
  status: string
  remark: string
}

export const pageSocialConfigs = (params: Record<string, unknown>) =>
  request.get<never, PageResult<SocialConfig>>('/api/ehr/payroll/social-configs', { params })
/** 按员工参保城市+部门预览命中配置与自动扣款 */
export const socialConfigByEmployee = (employeeId: string) =>
  request.get<never, { matched: boolean; city?: string; orgCode?: string; base?: number; social: number; detail: string }>(
    `/api/ehr/payroll/social-configs/by-employee/${employeeId}`)
export const saveSocialConfig = (body: Record<string, unknown>) =>
  request.post<never, SocialConfig>('/api/ehr/payroll/social-configs', body)
export const deleteSocialConfig = (id: string) =>
  request.delete<never, void>(`/api/ehr/payroll/social-configs/${id}`)
/** 启用/停用社保配置（城市基础配置用此停用，不允许删除） */
export const updateSocialConfigStatus = (id: string, status: string) =>
  request.put<never, SocialConfig>(`/api/ehr/payroll/social-configs/${id}/status`, null, { params: { status } })

/* ---------- 员工自助 ---------- */
export const selfPage = (params: Record<string, unknown>) =>
  request.get<never, PageResult<Record<string, unknown>>>('/api/ehr/payroll/self', { params })
export const selfDetail = (id: string) =>
  request.get<never, Record<string, unknown>>(`/api/ehr/payroll/self/${id}`)
/** 员工确认本人薪资，确认后关闭待办 */
export const selfConfirmPayroll = (id: string, remark = '') =>
  request.post<never, Record<string, unknown>>(`/api/ehr/payroll/self/${id}/confirm`, { remark })
