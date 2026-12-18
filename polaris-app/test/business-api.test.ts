import { describe, it, expect, vi, beforeEach } from 'vitest'

// mock 业务请求层：捕获每次调用的 url/method/data，不触发真实网络
// nextResults 队列供单个用例注入返回值（避免 mockResolvedValueOnce 覆盖实现导致 calls 丢失）
const calls: Array<{ appCode: string; url: string; method?: string; data?: unknown }> = []
const nextResults: unknown[] = []
vi.mock('@/core/network/api-client', () => ({
  apiRequest: vi.fn(async (opts: { appCode: string; url: string; method?: string; data?: unknown }) => {
    calls.push(opts)
    // 今日业务日由独立接口提供，不占用用例的 nextResults 队列
    if (opts.url === '/api/ehr/attendance/today') return localToday()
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
  fetchApprovalList,
  fetchAttendanceRecords,
  currentMonth,
  approveApprovalTask,
  withdrawApproval,
  deleteFeatureRecord,
  isMobileApprovalBiz,
  fetchAttendanceSnapshot,
  resolvePunchAction,
  plainTextOf,
  chatHtmlOf,
  ticketChatSide,
  fetchTicketDetail,
  fetchTicketLogs,
  fetchTicketAttachments,
  fetchRecordAttachments,
  addTicketNote,
  closeTicket,
  submitTicketRating,
  uploadTicketAttachment,
  uploadTicketFile,
  fetchFaqs,
  markFaqHelp,
  fetchAvailableAssets,
  fetchMyAssetCards,
  fetchAssetUses,
  fetchAssetUseRecords,
  createAssetUse,
  returnAssetUse,
  fetchAssetTransfers,
  createAssetTransferBatch,
  confirmAssetTransfer,
  withdrawAssetTransfer,
  type AttendancePunchConfig,
  APP_CODE,
} from '@/services/business-api'
import type { PageParams } from '@/shared/use-paged-list'

function page(over: Partial<PageParams> = {}): PageParams {
  return { page: 1, size: 10, keyword: '', type: '', ...over }
}

function localToday(): string {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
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

  it('期望完成时间/申请人/申请部门按 PC TicketSaveRequest 透传', async () => {
    await submitTicket(
      {
        itemCode: 'IT-04', title: '网络故障', urgency: 'NORMAL', description: '无法上网',
        expectDate: '2026-12-20', applicantName: '王浩然', deptName: '技术部',
      },
      { categories: [], items: [{ value: 'IT-04', label: '网络故障', category: 'IT' }] },
    )
    const body = calls[0].data as Record<string, unknown>
    expect(body).toMatchObject({
      expectDate: '2026-12-20', applicantName: '王浩然', deptName: '技术部',
    })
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

  it('附件控件 JSON 转成后端 fileIds，图片插图仍留在 description', async () => {
    await submitTicket(
      {
        itemCode: 'IT-01', title: '附件测试', urgency: 'NORMAL',
        description: '<p>现象</p><img src="https://cdn.test/a.png"/>',
        attachments: JSON.stringify([
          { fileId: 'f1', name: '日志.pdf' },
          { fileId: '', name: '截图.png', url: 'https://cdn.test/a.png' },
        ]),
      },
      { categories: [], items: [{ value: 'IT-01', label: '账号开通', category: 'IT' }] },
    )
    const body = calls[0].data as Record<string, unknown>
    expect(body.fileIds).toBe('f1')
    expect(String(body.description)).toContain('<img')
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

  it('工单列表摘要去掉富文本 HTML 标签', async () => {
    nextResults.push({
      records: [{ id: '10', title: '报修', description: '<p>王浩然反馈：无法开机，谢谢。</p>', status: 'CLOSED' }],
      total: 1,
    })
    const res = await fetchTicketRecords(page())
    expect(res.list[0].summary).toBe('王浩然反馈：无法开机，谢谢。')
    expect(res.list[0].summary).not.toContain('<p>')
  })

  it('纯文本清洗还原换行与实体', () => {
    expect(plainTextOf('<p>第一行<br/>第二行&nbsp;&amp;结尾</p>')).toBe('第一行\n第二行 &结尾')
    expect(plainTextOf('')).toBe('')
  })

  it('对话正文保留图片链接，其余标签转义不注入', () => {
    const html = chatHtmlOf('<p>您好<img src="https://x/a.png" alt="a"/>，<script>alert(1)</script></p>')
    expect(html).toContain('<img src="https://x/a.png"')
    expect(html).not.toContain('<script>')
    expect(html).toContain('alert(1)')
  })

  it('工单对话分边对齐 PC：仅 SYSTEM 居中，自己按用户名靠右，别人靠左', () => {
    const me = ['王浩然', 'wanghaoran']
    // 系统留痕（含自动派单）居中，不管 operatorName 是谁
    expect(ticketChatSide({ role: 'SYSTEM', operatorName: '' }, me)).toEqual({ system: true, self: false })
    expect(ticketChatSide({ role: 'SYSTEM', operatorName: '陈志强' }, me)).toEqual({ system: true, self: false })
    // 创建/提交/关闭等非 NOTE 操作，只要 role 与人名匹配就进对话分边，不再被当系统消息居中
    expect(ticketChatSide({ role: 'APPLICANT', operatorName: '王浩然' }, me)).toEqual({ system: false, self: true })
    expect(ticketChatSide({ role: 'APPLICANT', operatorName: 'wanghaoran' }, me)).toEqual({ system: false, self: true })
    expect(ticketChatSide({ role: 'AGENT', operatorName: '陈志强' }, me)).toEqual({ system: false, self: false })
    // 大小写/空格不敏感
    expect(ticketChatSide({ role: 'AGENT', operatorName: ' 王浩然 ' }, me)).toEqual({ system: false, self: true })
    // 拿不到账号名时用 role 兜底（我的工单视角）
    expect(ticketChatSide({ role: 'APPLICANT', operatorName: '王浩然' }, [])).toEqual({ system: false, self: true })
    expect(ticketChatSide({ role: 'AGENT', operatorName: '陈志强' }, [])).toEqual({ system: false, self: false })
  })

  it('工单详情/处理记录/发消息/关单/评价/附件接口路径对齐 PC', async () => {
    nextResults.push({ id: '9', title: '工单', rating: { score: 5, tags: ['态度友好'] } })
    const detail = await fetchTicketDetail('9')
    expect(detail.rating?.score).toBe(5)
    expect(calls[calls.length - 1].url).toBe('/api/service/tickets/9')

    nextResults.push([{ id: 'l1', action: 'NOTE', role: 'AGENT', note: '您好' }])
    const logs = await fetchTicketLogs('9')
    expect(logs).toHaveLength(1)
    expect(calls[calls.length - 1].url).toBe('/api/service/tickets/9/logs')

    await addTicketNote('9', '<p>已处理</p>', 'f1,f2')
    expect(calls[calls.length - 1]).toMatchObject({ url: '/api/service/tickets/9/notes', method: 'POST', data: { note: '<p>已处理</p>', fileIds: 'f1,f2' } })

    await closeTicket('9')
    expect(calls[calls.length - 1].url).toBe('/api/service/tickets/9/close')

    await submitTicketRating({ ticketId: '9', score: 4, comment: '还行', tags: ['解答清晰'] })
    expect(calls[calls.length - 1]).toMatchObject({ url: '/api/service/satisfactions', data: { ticketId: '9', score: 4 } })

    nextResults.push({ fileId: 'f-1', name: 'a.png', url: 'https://x/a.png' })
    const file = await uploadTicketAttachment({ name: 'a.png', type: 'image/png', base64: 'AAA' })
    expect(file.url).toBe('https://x/a.png')
    expect(calls[calls.length - 1]).toMatchObject({ url: '/api/service/files/inline-upload', data: { originalName: 'a.png', content: 'AAA' } })

    nextResults.push({ fileId: 'f-2', name: '日志.pdf', url: 'https://x/日志.pdf' })
    const doc = await uploadTicketFile({ name: '日志.pdf', type: 'application/pdf', base64: 'BBB' })
    expect(doc).toMatchObject({ fileId: 'f-2', name: '日志.pdf' })
    expect(calls[calls.length - 1]).toMatchObject({ url: '/api/service/files/upload', data: { originalName: '日志.pdf', content: 'BBB' } })

    nextResults.push([{ fileId: 'f-2', name: '日志.pdf', url: 'https://x/日志.pdf' }])
    const attachments = await fetchTicketAttachments('9')
    expect(attachments[0].fileId).toBe('f-2')
    expect(calls[calls.length - 1].url).toBe('/api/service/tickets/9/attachments')
  })

  it('报销列表把 POSTED 状态码映射为中文已入账', async () => {
    nextResults.push({
      list: [{ id: '5', expenseTypeName: '差旅费', amount: '7119.54', reason: '出差', status: 'POSTED', createdAt: '2026-12-06T10:00:00' }],
      total: 1,
    })
    const res = await fetchExpenseRecords(page())
    expect(res.list[0].status).toBe('已入账')
    expect(calls[0].data).toMatchObject({ scope: 'mine', page: 1, size: 10 })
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
    expect(calls[0]).toMatchObject({ appCode: 'sso-center', url: '/api/accounts/approvals/9001', offline: false })
    expect(calls[1]).toMatchObject({
      appCode: 'sso-center',
      url: '/api/accounts/approvals/9001/context?view=APPROVAL',
      offline: false,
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

describe('审批中心列表 / 通过驳回接口', () => {
  it('审批列表按 scope 走账号中心代理，分页对象归一且 ID 保持字符串', async () => {
    nextResults.push({
      records: [{ id: '4600000000000000115', bizType: 'ehr.leave', bizName: '请假', title: '年假审批', status: 0, myTaskId: '4600000000000000116' }],
      total: 1,
    })
    const res = await fetchApprovalList('pending', { page: 1, size: 10, keyword: '年假' })
    expect(calls[0]).toMatchObject({
      appCode: 'sso-center',
      url: '/api/accounts/approvals',
      data: { scope: 'pending', page: 1, size: 10, keyword: '年假' },
    })
    expect(res.total).toBe(1)
    expect(res.list[0].id).toBe('4600000000000000115')
    expect(res.list[0].myTaskId).toBe('4600000000000000116')
  })

  it('审批列表兼容数组返回并默认 total 为条数', async () => {
    nextResults.push([{ id: '7', bizType: 'finance.expense', status: 1 }])
    const res = await fetchApprovalList('mine', { page: 1, size: 10 })
    expect(res.list).toHaveLength(1)
    expect(res.total).toBe(1)
  })

  it('通过/驳回按 taskId 走账号中心 approve 端点，带 pass 与意见', async () => {
    await approveApprovalTask('9002', false, '发票不全')
    expect(calls[0]).toMatchObject({
      appCode: 'sso-center',
      url: '/api/accounts/approvals/tasks/9002/approve',
      method: 'POST',
      data: { pass: false, note: '发票不全' },
    })
  })
})

describe('考勤记录与今日卡片', () => {
  it('今日卡片日期始终是当天，不把最后一条历史记录当成今天', async () => {
    nextResults.push([
      { workDate: '2026-12-15', firstIn: '08:59', lastOut: '18:02', status: 'NORMAL', statusName: '正常' },
    ])
    const snapshot = await fetchAttendanceSnapshot()
    expect(snapshot.date).toBe(localToday())
    expect(snapshot.clockIn).toBe('--')
    expect(snapshot.clockOut).toBe('--')
    expect(calls.some((c) => c.appCode === 'ehr' && c.url === '/api/ehr/attendance/my')).toBe(true)
  })

  it('当前月按到今天完整日期倒序展示，未生成当天也展示，休息日保留', async () => {
    nextResults.push([
      { workDate: '2026-12-13', status: 'REST', statusName: '休息' },
      { workDate: '2026-12-14', firstIn: '08:55', lastOut: '18:11', status: 'NORMAL', statusName: '正常' },
    ])
    const days = await fetchAttendanceRecords(currentMonth())
    expect(days[0].date).toBe(localToday())
    expect(days[days.length - 1].date).toBe(`${currentMonth()}-01`)
    expect(days.some((d) => d.status === '休息')).toBe(true)
    for (let i = 1; i < days.length; i++) {
      expect(days[i - 1].date > days[i].date).toBe(true)
    }
  })

  it('历史月展示整月并倒序', async () => {
    nextResults.push([
      { workDate: '2026-11-30', firstIn: '08:58', lastOut: '18:00', status: 'NORMAL', statusName: '正常' },
    ])
    const days = await fetchAttendanceRecords('2026-11')
    expect(days).toHaveLength(30)
    expect(days[0].date).toBe('2026-11-30')
    expect(days[29].date).toBe('2026-11-01')
  })

  it('休息日不计入本月异常', async () => {
    nextResults.push([{ workDate: localToday(), status: 'REST', statusName: '休息' }])
    const snapshot = await fetchAttendanceSnapshot()
    expect(snapshot.exceptionCount).toBe(0)
  })

  it('异常数按整个月统计，不只统计本周', async () => {
    nextResults.push([
      { workDate: `${currentMonth()}-02`, status: 'ABNORMAL', statusName: '异常' },
      { workDate: localToday(), status: 'NORMAL', statusName: '正常' },
    ])
    const snapshot = await fetchAttendanceSnapshot()
    expect(snapshot.exceptionCount).toBe(1)
  })
})

describe('移动打卡按钮状态', () => {
  const base: AttendancePunchConfig = {
    city: '西安', configured: true, allowFieldwork: false,
    withinRange: true, distanceMeters: 30, locationName: '西安研发中心',
  }
  const morning = new Date('2026-12-16T10:00:00')
  const afternoon = new Date('2026-12-16T13:00:00')

  it('12 点前未打上班卡显示上班打卡（含后端占位符）', () => {
    expect(resolvePunchAction(base, '', morning)).toMatchObject({ label: '上班打卡', type: 'IN', disabled: false })
    expect(resolvePunchAction(base, '--', morning)).toMatchObject({ label: '上班打卡', type: 'IN', disabled: false })
    expect(resolvePunchAction(base, '--:--', morning)).toMatchObject({ label: '上班打卡', type: 'IN', disabled: false })
  })

  it('12 点后即使没有上班卡也只能下班打卡', () => {
    expect(resolvePunchAction(base, '', afternoon)).toMatchObject({ label: '下班打卡', type: 'OUT', disabled: false })
    expect(resolvePunchAction(base, '--', afternoon)).toMatchObject({ label: '下班打卡', type: 'OUT', disabled: false })
  })

  it('范围外且未开启外勤打卡时按钮置灰', () => {
    const config = { ...base, withinRange: false, distanceMeters: 3000 }
    expect(resolvePunchAction(config, '', morning).disabled).toBe(true)
  })

  it('开启外勤打卡后范围外显示外勤打卡', () => {
    const config = { ...base, withinRange: false, distanceMeters: 3000, allowFieldwork: true }
    expect(resolvePunchAction(config, '', morning)).toMatchObject({ label: '外勤打卡', disabled: false })
  })

  it('未配置打卡地点或定位失败时置灰', () => {
    expect(resolvePunchAction(null, '', morning).disabled).toBe(true)
    expect(resolvePunchAction({ ...base, distanceMeters: -1 }, '', morning).disabled).toBe(true)
  })

  it('未配置时提示同时覆盖部门与城市口径', () => {
    expect(resolvePunchAction({ ...base, configured: false }, '', morning).reason).toContain('部门或城市')
  })

  it('打卡配置携带部门来源信息，供界面区分部门点与城市默认点', () => {
    const dept: AttendancePunchConfig = {
      ...base, source: 'DEPT', orgId: '1001', orgName: '研发中心',
    }
    const city: AttendancePunchConfig = { ...base, source: 'CITY' }
    expect(dept.source).toBe('DEPT')
    expect(dept.orgName).toBe('研发中心')
    expect(city.source).toBe('CITY')
    expect(city.orgId).toBeUndefined()
  })
})

describe('资产领用归还与调拨', () => {
  it('领用只拉在库资产，我的领用下推 scope=mine', async () => {
    nextResults.push({ list: [{ id: '1', assetNo: 'ZC-001', name: '笔记本' }], total: 1 })
    const assets = await fetchAvailableAssets('笔记本', 2, 5)
    expect(calls[0].appCode).toBe('asset')
    expect(calls[0].url).toBe('/api/asset/cards')
    expect(calls[0].data).toMatchObject({ current: 2, size: 5, status: 'IDLE', keyword: '笔记本' })
    expect(assets.list[0].assetNo).toBe('ZC-001')

    nextResults.push({ records: [{
      id: '11', no: 'LY-001', assetName: '笔记本', cardNo: 'ZC-001', status: 'IN_USE',
    }], total: 1 })
    const uses = await fetchAssetUses(page({ page: 1, size: 10, type: 'IN_USE', keyword: 'LY' }))
    expect(calls[1]).toMatchObject({
      appCode: 'asset', url: '/api/asset/uses',
      data: { current: 1, size: 10, status: 'IN_USE', keyword: 'LY', scope: 'mine' },
    })
    expect(uses.list[0].id).toBe('11')
  })

  it('领用提交字段对齐 UseSaveRequest，归还走本人接口', async () => {
    await createAssetUse({
      cardNo: 'ZC-001', applicantName: '王浩然', deptName: 'IT 服务台',
      useDate: '2026-12-16', kind: '借用', expectReturnDate: '2026-12-20',
      purpose: '项目使用', remark: '测试',
    })
    expect(calls[0]).toMatchObject({
      appCode: 'asset', url: '/api/asset/uses', method: 'POST',
    })
    expect(calls[0].data).toMatchObject({
      cardNo: 'ZC-001', applicantName: '王浩然', kind: '借用',
      expectReturnDate: '2026-12-20', purpose: '项目使用',
    })
    await returnAssetUse('11')
    expect(calls[1]).toMatchObject({
      appCode: 'asset', url: '/api/asset/uses/11/return', method: 'POST',
    })
  })

  it('待我接收自动按 WAITING 过滤，我调出的不过滤状态', async () => {
    nextResults.push({ records: [], total: 0 })
    await fetchAssetTransfers(page(), 'in')
    expect(calls[0].data).toMatchObject({ status: 'WAITING', scope: 'in' })

    nextResults.push({ records: [], total: 0 })
    await fetchAssetTransfers(page(), 'out')
    expect(calls[1].data).toMatchObject({ scope: 'out' })
    expect(calls[1].data).not.toHaveProperty('status')
  })

  it('调拨从我调出的/待我接收拉取，批量建单与确认调拨接口正确', async () => {
    nextResults.push({ records: [{ id: '21', no: 'DB-001', status: 'WAITING', custodian: '王浩然' }], total: 1 })
    const incoming = await fetchAssetTransfers(page({ type: 'WAITING' }), 'in')
    expect(calls[0]).toMatchObject({
      appCode: 'asset', url: '/api/asset/transfers',
      data: { status: 'WAITING', scope: 'in' },
    })
    expect(incoming.list[0].no).toBe('DB-001')

    nextResults.push([{ id: '21' }, { id: '22' }])
    const created = await createAssetTransferBatch({
      cardNos: ['ZC-001', 'ZC-002'], fromCustodian: '王浩然',
      toCustodian: '李雷', toDept: '财务中心', transferDate: '2026-12-16',
    })
    expect(created).toBe(2)
    expect(calls[1]).toMatchObject({
      appCode: 'asset', url: '/api/asset/transfers/batch', method: 'POST',
    })
    expect(calls[1].data).toMatchObject({
      cardNos: ['ZC-001', 'ZC-002'], toCustodian: '李雷',
    })

    await confirmAssetTransfer('21')
    expect(calls[2]).toMatchObject({
      appCode: 'asset', url: '/api/asset/transfers/21/confirm', method: 'POST',
    })

    await withdrawAssetTransfer('22')
    expect(calls[3]).toMatchObject({
      appCode: 'asset', url: '/api/asset/transfers/22/withdraw', method: 'POST',
    })
  })

  it('调拨资产来源是我的资产卡片，scope=mine 下推后端', async () => {
    nextResults.push({ list: [{ id: '1', assetNo: 'ZC-001', status: 'IN_USE' }], total: 1 })
    const rows = await fetchMyAssetCards('笔记本', 'IN_USE', 1, 20)
    expect(calls[0]).toMatchObject({
      appCode: 'asset', url: '/api/asset/cards',
      data: { scope: 'mine', status: 'IN_USE', keyword: '笔记本' },
    })
    expect(rows.list[0].assetNo).toBe('ZC-001')
  })
})

describe('服务台 FAQ 知识', () => {
  it('常见问题与搜索分别下推 featured / keyword 参数，雪花 ID 保持字符串', async () => {
    nextResults.push({
      list: [{ id: '2200000000000000001', question: 'VPN 连不上', answer: '检查客户端', itemCode: 'IT-04', helpCount: 128, featured: 1 }],
      total: 1,
    })
    const res = await fetchFaqs(page({ page: 2, size: 5, keyword: 'VPN', type: 'featured' }))
    expect(calls[0].appCode).toBe('service')
    expect(calls[0].url).toContain('/api/service/faqs?')
    expect(calls[0].url).toContain('featured=1')
    expect(calls[0].url).toContain('keyword=VPN')
    expect(calls[0].url).toContain('current=2')
    expect(calls[0].url).toContain('size=5')
    expect(res.list[0].id).toBe('2200000000000000001')
  })

  it('全部知识不下推 featured 参数，反馈有帮助走 POST help', async () => {
    nextResults.push({ records: [], total: 0 })
    await fetchFaqs(page())
    expect(calls[0].url).not.toContain('featured')
    await markFaqHelp('2200000000000000001')
    expect(calls[1]).toMatchObject({
      appCode: 'service', method: 'POST', url: '/api/service/faqs/2200000000000000001/help',
    })
  })
})

describe('待办点击分流：审批业务是否已接入移动端详情', () => {
  it('请假/加班/报销/服务台/资产领用（含高级模板）命中，跳单据详情', () => {
    for (const biz of ['ehr.leave', 'ehr.overtime', 'ehr.overtime.hr',
      'finance.expense', 'finance.expense.senior',
      'service.ticket.approve', 'service.ticket.approve.senior',
      'asset.use.approve', 'asset.use.approve.senior']) {
      expect(isMobileApprovalBiz(biz)).toBe(true)
    }
  })

  it('未接入业务（合同/资产调拨/招聘等）与非审批待办走「即将接入」提示', () => {
    for (const biz of ['contract.payment', 'contract.purchase', 'asset.use',
      'asset.transfer', 'ehr.onboard', 'ehr.recruit.offer', '', undefined]) {
      expect(isMobileApprovalBiz(biz)).toBe(false)
    }
  })
})

describe('业务记录详情附件', () => {
  it('已发起审批：从审批上下文取附件，展示中文名与签名链接，按 fileId 去重', async () => {
    nextResults.push({
      attachmentUrls: {
        fileIds: [
          { fileId: 'f1', name: '发票.pdf', url: 'https://x/1' },
          { fileId: 'f1', name: '发票.pdf', url: 'https://x/1' },
          { fileId: 'f2', name: '行程单.png', url: 'https://x/2' },
          { fileId: 'f3', name: '无链接', url: null },
        ],
      },
    })
    const rows = await fetchRecordAttachments('expense', '100', '900')
    expect(rows).toHaveLength(2)
    expect(rows[0]).toMatchObject({ fileId: 'f1', name: '发票.pdf', url: 'https://x/1' })
    expect(rows[1]).toMatchObject({ fileId: 'f2', name: '行程单.png' })
    expect(calls[0].url).toContain('/api/accounts/approvals/900/context?view=APPROVAL')
  })

  it('草稿未发起审批：报销详情签名链接兜底', async () => {
    nextResults.push({ fileIds: ['a1', 'a2'], attachmentUrls: ['https://x/a1', 'https://x/a2'] })
    const rows = await fetchRecordAttachments('expense', '200')
    expect(rows).toEqual([
      { fileId: 'a1', name: '报销凭证 1', url: 'https://x/a1' },
      { fileId: 'a2', name: '报销凭证 2', url: 'https://x/a2' },
    ])
    expect(calls[0].url).toBe('/api/finance/expenses/200')
  })

  it('无审批实例且非报销业务：返回空，不请求详情', async () => {
    const rows = await fetchRecordAttachments('leave', '300')
    expect(rows).toEqual([])
    expect(calls).toHaveLength(0)
  })

  it('审批上下文失败后详情也失败时降级为空，不影响详情主体', async () => {
    nextResults.push(new Error('context down'))
    nextResults.push(new Error('detail down'))
    const rows = await fetchRecordAttachments('expense', '400', '900')
    expect(rows).toEqual([])
    expect(calls.map((c) => c.url)).toEqual([
      '/api/accounts/approvals/900/context?view=APPROVAL',
      '/api/finance/expenses/400',
    ])
  })
})

describe('资产领用接入标准审批记录', () => {
  it('领用单映射成标准记录，并注入审批实例号/状态供查看审批与撤回', async () => {
    nextResults.push({
      list: [{
        id: '501', no: 'LY-20261217-0001', assetName: 'ThinkPad 笔记本', cardNo: 'ZC-001',
        applicantName: 'wanghaoran', deptName: '研发部', useDate: '2026-12-17',
        kind: '领用', purpose: '项目使用', status: 'APPROVING',
        createdAt: '2026-12-17 10:00:00', approvalInstanceId: '8801',
      }],
      total: 1,
    })
    // 审批 brief 反查（withApprovalRefs）
    nextResults.push([{ id: '8801', bizId: '501', bizType: 'asset.use.approve', status: 0 }])
    const res = await fetchAssetUseRecords(page())
    expect(res.total).toBe(1)
    const row = res.list[0]
    expect(row.no).toBe('LY-20261217-0001')
    expect(row.approvalInstanceId).toBe('8801')
    expect(row.approvalStatus).toBe(0)
    expect(row.values['资产名称']).toBe('ThinkPad 笔记本')
    expect(row.values['领用类型']).toBe('领用')
    // 反查用的是 asset.use.approve，不是普通 asset.use
    const batch = calls.find((c) => c.url.includes('latest-batch'))
    expect(JSON.stringify(batch?.data)).toContain('asset.use.approve')
  })

  it('按状态过滤与关键字搜索可叠加', async () => {
    nextResults.push({
      list: [
        { id: '1', no: 'LY-1', assetName: '显示器', status: 'IN_USE', purpose: '日常办公' },
        { id: '2', no: 'LY-2', assetName: '投影仪', status: 'RETURNED', purpose: '临时支援' },
      ],
      total: 2,
    })
    nextResults.push([]) // 无审批 brief
    const res = await fetchAssetUseRecords(page({ type: 'IN_USE', keyword: '显示器' }))
    expect(res.list).toHaveLength(1)
    expect(res.list[0].no).toBe('LY-1')
    expect(res.total).toBe(1)
  })
})
