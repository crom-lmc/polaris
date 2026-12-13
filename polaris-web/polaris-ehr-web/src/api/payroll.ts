import request from './request'

/** 发薪管理：薪资档案 + 薪资核算单；员工自助接口强制按本人过滤（后端保证）。 */

export interface PageResult<T> { list: T[]; total: number }

export interface SalaryArchive {
  id: string
  employeeId: string
  empNo: string
  name: string
  orgCode: string
  baseSalary: number
  positionSalary: number
  allowance: number
  performanceSalary: number
  senioritySalary: number
  bankAccount: string
  bankName: string
  bankBranch: string
  effectiveFrom: string | null
  status: string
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
  gross: number
  social: number
  tax: number
  otherDeduct: number
  net: number
  bankAccount: string
  bankName: string
  paymentStatus: string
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
  items?: PayrollItem[]
}

/* ---------- 薪资档案 ---------- */
export const pageArchives = (params: Record<string, unknown>) =>
  request.get<never, PageResult<SalaryArchive>>('/api/ehr/payroll/archives', { params })
export const listArchiveOptions = () =>
  request.get<never, Array<Record<string, unknown>>>('/api/ehr/payroll/archives/options')
export const saveArchive = (body: Record<string, unknown>) =>
  request.post<never, SalaryArchive>('/api/ehr/payroll/archives', body)
export const deleteArchive = (id: string) =>
  request.delete<never, void>(`/api/ehr/payroll/archives/${id}`)

/* ---------- 薪资核算单 ---------- */
export const pagePayrolls = (params: Record<string, unknown>) =>
  request.get<never, PageResult<Payroll>>('/api/ehr/payroll', { params })
export const payrollDetail = (id: string) =>
  request.get<never, Payroll>(`/api/ehr/payroll/${id}`)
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

/* ---------- 员工自助 ---------- */
export const selfPage = (params: Record<string, unknown>) =>
  request.get<never, PageResult<Record<string, unknown>>>('/api/ehr/payroll/self', { params })
export const selfDetail = (id: string) =>
  request.get<never, Record<string, unknown>>(`/api/ehr/payroll/self/${id}`)
