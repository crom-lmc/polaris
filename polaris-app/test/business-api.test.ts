import { describe, it, expect, vi, beforeEach } from 'vitest'

// mock 业务请求层：捕获每次调用的 url/method/data，不触发真实网络
// nextResults 队列供单个用例注入返回值（避免 mockResolvedValueOnce 覆盖实现导致 calls 丢失）
const calls: Array<{ appCode: string; url: string; method?: string; data?: unknown }> = []
const nextResults: unknown[] = []
vi.mock('@/core/network/api-client', () => ({
  apiRequest: vi.fn(async (opts: { appCode: string; url: string; method?: string; data?: unknown }) => {
    calls.push(opts)
    if (nextResults.length) return nextResults.shift()
    // 建单接口要返回 id 供第二步 submit 使用
    if (opts.method === 'POST' && /expenses$|tickets$/.test(opts.url)) return { id: 'new-1' }
    if (/\/self\/\d+$/.test(opts.url)) return { period: '2026-11', base: 9800, net: 12680 }
    return undefined
  }),
  shouldRetry: vi.fn(() => false),
  invalidateCache: vi.fn(),
}))

import {
  submitLeave,
  submitOvertime,
  submitExpense,
  submitTicket,
  fetchLeaveRecords,
  fetchTicketRecords,
  fetchExpenseRecords,
  displayStatus,
  saveDraftFeatureRecord,
  fetchPayslipDetail,
  fetchApprovalDetail,
  fetchApprovalContext,
  withdrawApproval,
  deleteFeatureRecord,
  APP_CODE,
} from '@/services/business-api'
import type { PageParams } from '@/shared/use-paged-list'

function page(over: Partial<PageParams> = {}): PageParams {
  return { page: 1, size: 10, keyword: '', type: '', ...over }
}

beforeEach(() => { calls.length = 0; nextResults.length = 0 })

describe('业务接口应用编码', () => {
  it('6 个功能归属 ehr / finance / service，与 scope-exchange 目标一致', () => {
    expect(APP_CODE.ehr).toBe('ehr')
    expect(APP_CODE.finance).toBe('finance')
    expect(APP_CODE.service).toBe('service')
    expect(APP_CODE.account).toBe('sso-center')
  })
})

describe('请假提交字段对齐 PC 端 LeaveApplyRequest', () => {
  it('必填字段用编码值，天数由服务端算不传 days', async () => {
    await submitLeave({
      leaveType: 'ANNUAL', startDate: '2026-12-20', endDate: '2026-12-22',
      startTime: '09:00', endTime: '18:00', days: '3', reason: '年假',
    })
    expect(calls).toHaveLength(1)
    expect(calls[0].url).toBe('/api/ehr/leaves')
    expect(calls[0].method).toBe('POST')
    const body = calls[0].data as Record<string, unknown>
    expect(body).toMatchObject({
      leaveType: 'ANNUAL', startDate: '2026-12-20', endDate: '2026-12-22', reason: '年假',
    })
    expect(body.days).toBeUndefined()
    expect(body.startTime).toBe('09:00')
  })

  it('可选时段为空时不带该字段', async () => {
    await submitLeave({ leaveType: 'SICK', startDate: '2026-12-20', endDate: '2026-12-20', reason: '就医' })
    const body = calls[0].data as Record<string, unknown>
    expect(body.startTime).toBeUndefined()
    expect(body.endTime).toBeUndefined()
  })
})

describe('加班提交字段对齐 PC 端 OvertimeRequest', () => {
  it('用 workDate + 起止时间，不传 hours / type / period', async () => {
    await submitOvertime({
      workDate: '2026-12-19', startTime: '19:00', endTime: '21:00',
      hours: '2', period: '工作日夜间', reason: '版本发布',
    })
    expect(calls[0].url).toBe('/api/ehr/attendance/overtimes')
    const body = calls[0].data as Record<string, unknown>
    expect(body).toEqual({
      workDate: '2026-12-19', startTime: '19:00', endTime: '21:00', reason: '版本发布',
    })
    expect(body.hours).toBeUndefined()
    expect(body.type).toBeUndefined()
  })
})

describe('报销提交字段对齐 PC 端 ExpenseSave + 两步提交', () => {
  it('带服务端反查的 applicant/dept，建单后再 submit', async () => {
    await submitExpense(
      { expenseType: 'TRAVEL', amount: '1280', date: '2026-12-14', reason: '出差' },
      { applicant: '张伟', dept: '人力中心' },
    )
    expect(calls).toHaveLength(2)
    expect(calls[0].url).toBe('/api/finance/expenses')
    const body = calls[0].data as Record<string, unknown>
    expect(body).toMatchObject({
      applicant: '张伟', dept: '人力中心', expenseType: 'TRAVEL', reason: '出差',
      amount: 1280, date: '2026-12-14', fileIds: [],
    })
    expect(typeof body.amount).toBe('number')
    expect(calls[1].url).toBe('/api/finance/expenses/new-1/submit')
  })
})

describe('服务工单提交字段对齐 PC 端 TicketSaveRequest', () => {
  it('从事项 remark 派生 category/kind，建单后再 submit', async () => {
    await submitTicket(
      { itemCode: 'IT-03', title: '电脑报修', urgency: 'HIGH', description: '无法开机' },
      {
        categories: [],
        items: [{ value: 'IT-03', label: '设备报修', category: 'IT', remark: '{"category":"IT 服务","kind":"asset-repair"}' }],
      },
    )
    expect(calls).toHaveLength(2)
    expect(calls[0].url).toBe('/api/service/tickets')
    const body = calls[0].data as Record<string, unknown>
    expect(body).toMatchObject({
      title: '电脑报修', category: 'IT', itemCode: 'IT-03', itemName: '设备报修',
      kind: 'asset-repair', urgency: 'HIGH', description: '无法开机',
    })
    expect(calls[1].url).toBe('/api/service/tickets/new-1/submit')
  })

  it('remark 非 JSON 时容错降级为 service', async () => {
    await submitTicket(
      { itemCode: 'HR-02', title: '证明开具', urgency: 'NORMAL', description: '需要在职证明' },
      { categories: [], items: [{ value: 'HR-02', label: '证明开具', remark: 'bad-json' }] },
    )
    const body = calls[0].data as Record<string, unknown>
    expect(body.kind).toBe('service')
    expect(body.category).toBe('HR')
  })
})

describe('列表字段映射与分页归一', () => {
  it('请假列表下推 scope=mine 并把编码类型映射为分类', async () => {
    nextResults.push({
      list: [{ id: '1', leaveType: 'ANNUAL', leaveTypeName: '年假', startDate: '2026-12-20', endDate: '2026-12-22', reason: '休假', status: 0, statusName: '审批中', createdAt: '2026-12-15T10:00:00' }],
      total: 1,
    })
    const res = await fetchLeaveRecords(page())
    expect(calls[0].data).toMatchObject({ scope: 'mine', page: 1, size: 10 })
    expect(res.list[0].category).toBe('ANNUAL')
    expect(res.list[0].categoryName).toBe('年假')
    expect(res.total).toBe(1)
  })

  it('工单列表兼容 records 壳并下推 view=mine', async () => {
    nextResults.push({
      records: [{ id: '9', title: '报修', status: 'WAITING', createdAt: '2026-12-15T09:00:00' }],
      total: 1,
    })
    const res = await fetchTicketRecords(page({ type: 'IT 服务' }))
    expect(calls[0].data).toMatchObject({ view: 'mine', category: 'IT 服务' })
    expect(res.list[0].title).toBe('报修')
    expect(res.list[0].status).toBe('待接单')
    expect(res.total).toBe(1)
  })

  it('报销列表把 POSTED 状态码映射为中文已入账', async () => {
    nextResults.push({
      list: [{ id: '5', expenseTypeName: '差旅费', amount: '7119.54', reason: '出差', status: 'POSTED', createdAt: '2026-12-06T10:00:00' }],
      total: 1,
    })
    const res = await fetchExpenseRecords(page())
    expect(res.list[0].status).toBe('已入账')
  })

  it('详情状态映射幂等：英文码转中文，已是中文则原样', () => {
    expect(displayStatus('expense', 'POSTED')).toBe('已入账')
    expect(displayStatus('expense', '已入账')).toBe('已入账')
    expect(displayStatus('ticket', 'WAITING')).toBe('待接单')
    expect(displayStatus('ticket', 'PROCESSING')).toBe('处理中')
    expect(displayStatus('leave', '待审批')).toBe('待审批')
    expect(displayStatus('expense', '')).toBe('')
  })

  it('工资条详情映射金额字段', async () => {
    const rows = await fetchPayslipDetail('101')
    expect(calls[0].url).toBe('/api/ehr/payroll/self/101')
    const base = rows.find((r) => r.label === '基本工资')
    expect(base?.value).toBe('9800.00 元')
  })
})

describe('保存草稿：只落草稿态不发起审批', () => {
  it('请假草稿 body 带 draft=true', async () => {
    const ok = await saveDraftFeatureRecord('leave', {
      leaveType: 'ANNUAL', startDate: '2026-12-20', endDate: '2026-12-22', reason: '休假',
    })
    expect(ok).toBe(true)
    expect(calls).toHaveLength(1)
    expect(calls[0].url).toBe('/api/ehr/leaves')
    expect((calls[0].data as Record<string, unknown>).draft).toBe(true)
  })

  it('加班草稿 body 带 draft=true', async () => {
    await saveDraftFeatureRecord('overtime', {
      workDate: '2026-12-19', startTime: '19:00', endTime: '21:00',
    })
    expect(calls).toHaveLength(1)
    expect((calls[0].data as Record<string, unknown>).draft).toBe(true)
  })

  it('报销草稿只建单不调 submit', async () => {
    await saveDraftFeatureRecord('expense',
      { expenseType: 'TRAVEL', amount: '1280', date: '2026-12-14', reason: '出差' },
      { expenseProfile: { applicant: '张伟', dept: '人力中心' } },
    )
    expect(calls).toHaveLength(1)
    expect(calls[0].url).toBe('/api/finance/expenses')
    expect(calls.some((c) => c.url.includes('/submit'))).toBe(false)
  })

  it('服务台草稿只建单不调 submit', async () => {
    await saveDraftFeatureRecord('ticket',
      { itemCode: 'IT-03', title: '电脑报修', description: '无法开机' },
      { serviceCatalog: { categories: [], items: [{ value: 'IT-03', label: '设备报修', category: 'IT' }] } },
    )
    expect(calls).toHaveLength(1)
    expect(calls[0].url).toBe('/api/service/tickets')
    expect(calls.some((c) => c.url.includes('/submit'))).toBe(false)
  })

  it('不支持保存草稿的功能返回 false', async () => {
    expect(await saveDraftFeatureRecord('payslip', {})).toBe(false)
    expect(calls).toHaveLength(0)
  })
})

describe('我的记录：审批反查 / 草稿标记', () => {
  it('报销列表按业务 ID 批量反查审批，挂载实例号与审批中状态', async () => {
    nextResults.push(
      { list: [{ id: '5', expenseTypeName: '差旅费', amount: '1280', status: 'PENDING' }], total: 1 },
      [{ id: '9001', bizId: '5', bizType: 'finance.expense', status: 0 }],
    )
    const res = await fetchExpenseRecords(page())
    expect(calls[1]).toMatchObject({
      appCode: 'sso-center',
      url: '/api/accounts/approvals/latest-batch',
      method: 'POST',
    })
    expect(calls[1].data).toEqual([
      { bizType: 'finance.expense', bizId: '5' },
      { bizType: 'finance.expense.senior', bizId: '5' },
    ])
    expect(res.list[0].approvalInstanceId).toBe('9001')
    expect(res.list[0].approvalStatus).toBe(0)
    expect(res.list[0].draft).toBe(false)
  })

  it('请假草稿按状态码 9 标记，后续提交不显示审批按钮', async () => {
    nextResults.push(
      { list: [{ id: '7', leaveType: 'ANNUAL', startDate: '2026-12-20', endDate: '2026-12-21', status: 9, statusName: '草稿' }], total: 1 },
      [],
    )
    const res = await fetchLeaveRecords(page())
    expect(res.list[0].draft).toBe(true)
    expect(res.list[0].approvalInstanceId).toBeUndefined()
    expect(res.list[0].status).toBe('草稿')
  })

  it('同一业务命中普通/高级两条模板时优先展示进行中的实例', async () => {
    nextResults.push(
      { records: [{ id: '9', title: '报修', status: 'PROCESSING' }], total: 1 },
      [
        { id: '8001', bizId: '9', bizType: 'service.ticket.approve', status: 1 },
        { id: '8002', bizId: '9', bizType: 'service.ticket.approve.senior', status: 0 },
      ],
    )
    const res = await fetchTicketRecords(page())
    expect(res.list[0].approvalInstanceId).toBe('8002')
    expect(res.list[0].approvalStatus).toBe(0)
  })
})

describe('审批详情 / 撤回 / 草稿删除接口', () => {
  it('详情与上下文都走账号中心代理，上下文带 view=APPROVAL', async () => {
    await fetchApprovalDetail('9001')
    await fetchApprovalContext('9001')
    expect(calls[0]).toMatchObject({ appCode: 'sso-center', url: '/api/accounts/approvals/9001' })
    expect(calls[1]).toMatchObject({
      appCode: 'sso-center',
      url: '/api/accounts/approvals/9001/context',
      data: { view: 'APPROVAL' },
    })
  })

  it('撤回调用审批中心 withdraw 端点', async () => {
    await withdrawApproval('9001')
    expect(calls[0]).toMatchObject({
      appCode: 'sso-center',
      url: '/api/accounts/approvals/9001/withdraw',
      method: 'POST',
    })
  })

  it('四类草稿删除按功能路由到对应业务域 DELETE', async () => {
    expect(await deleteFeatureRecord('leave', '1')).toBe(true)
    expect(await deleteFeatureRecord('overtime', '2')).toBe(true)
    expect(await deleteFeatureRecord('expense', '3')).toBe(true)
    expect(await deleteFeatureRecord('ticket', '4')).toBe(true)
    expect(calls.map((c) => [c.appCode, c.url, c.method])).toEqual([
      ['ehr', '/api/ehr/leaves/1', 'DELETE'],
      ['ehr', '/api/ehr/attendance/overtimes/2', 'DELETE'],
      ['finance', '/api/finance/expenses/3', 'DELETE'],
      ['service', '/api/service/tickets/4', 'DELETE'],
    ])
    expect(await deleteFeatureRecord('payslip', '5')).toBe(false)
  })
})
