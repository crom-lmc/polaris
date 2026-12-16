import { describe, it, expect, vi, beforeEach } from 'vitest'

const calls: Array<{ appCode: string; url: string; method?: string; data?: unknown }> = []
const nextResults: unknown[] = []
vi.mock('@/core/network/api-client', () => ({
  apiRequest: vi.fn(async (opts: { appCode: string; url: string; method?: string; data?: unknown }) => {
    calls.push(opts)
    if (nextResults.length) return nextResults.shift()
    if (opts.method === 'POST' && /expenses$|tickets$/.test(opts.url)) return { id: 'new-1' }
    return undefined
  }),
  shouldRetry: vi.fn(() => false),
  invalidateCache: vi.fn(),
}))

import {
  submitFeatureRecord, saveDraftFeatureRecord, fetchLeaveRecords, isEditableRecord,
  type ExpenseProfile, type ServiceCatalog,
} from '@/services/business-api'
import { putRecord, getRecord, removeRecord } from '@/services/record-store'
import type { FeatureRecord } from '@/services/demo-features'
import type { PageParams } from '@/shared/use-paged-list'

function page(over: Partial<PageParams> = {}): PageParams {
  return { page: 1, size: 10, keyword: '', type: '', ...over }
}
const profile: ExpenseProfile = { applicant: '王浩然', dept: '研发部' }
const catalog: ServiceCatalog = { items: [{ value: 'IT-01', label: '电脑故障', category: 'IT', remark: '' }] }
beforeEach(() => { calls.length = 0; nextResults.length = 0 })

describe('详情/编辑跳转缓存 store', () => {
  const record: FeatureRecord = {
    id: '4600000000000000001', category: 'ANNUAL', categoryName: '年假',
    title: '年假 · 12-01 至 12-03', summary: '休息', time: '2026-11-29 10:29', status: '草稿',
    values: { leaveType: '年假', reason: '休息' },
    rawValues: { leaveType: 'ANNUAL', reason: '休息' }, draft: true,
  }

  it('按 id 存取，带 featureCode，删除后取不到', () => {
    putRecord(record, 'leave')
    const got = getRecord(record.id)!
    expect(got.featureCode).toBe('leave')
    expect(got.rawValues?.leaveType).toBe('ANNUAL')
    removeRecord(record.id)
    expect(getRecord(record.id)).toBeUndefined()
  })
})

describe('草稿编辑：draftId 续提交与原单更新', () => {
  it('请假提交草稿带 draftId，后端删旧建新', async () => {
    await submitFeatureRecord('leave', { leaveType: 'ANNUAL', startDate: '2026-12-01', endDate: '2026-12-03', reason: 'x' }, undefined, '9001')
    expect(calls[0].url).toBe('/api/ehr/leaves')
    const body = calls[0].data as Record<string, unknown>
    expect(body.draftId).toBe('9001')
    expect(body.draft).toBeUndefined()
  })

  it('请假保存草稿也带 draftId + draft=true', async () => {
    await saveDraftFeatureRecord('leave', { leaveType: 'ANNUAL', startDate: '', endDate: '', reason: 'x' }, undefined, '9002')
    const body = calls[0].data as Record<string, unknown>
    expect(body.draftId).toBe('9002')
    expect(body.draft).toBe(true)
  })

  it('报销编辑草稿走 PUT 更新，不新建；提交再调 submit', async () => {
    await submitFeatureRecord('expense', { expenseType: 'TRAVEL', amount: '100', date: '2026-12-01', reason: 'x' }, { expenseProfile: profile }, '9100')
    expect(calls[0]).toMatchObject({ url: '/api/finance/expenses/9100', method: 'PUT' })
    expect(calls[1]).toMatchObject({ url: '/api/finance/expenses/9100/submit', method: 'POST' })
    expect(calls.some((c) => c.url === '/api/finance/expenses' && c.method === 'POST')).toBe(false)
  })

  it('工单编辑草稿走 PUT 更新后 submit', async () => {
    await submitFeatureRecord('ticket', { itemCode: 'IT-01', title: 'x', description: 'y', urgency: 'NORMAL' }, { serviceCatalog: catalog }, '9200')
    expect(calls[0]).toMatchObject({ url: '/api/service/tickets/9200', method: 'PUT' })
    expect(calls[1]).toMatchObject({ url: '/api/service/tickets/9200/submit', method: 'POST' })
  })

  it('无 draftId 的报销仍走 POST 建单', async () => {
    await saveDraftFeatureRecord('expense', { expenseType: 'TRAVEL', amount: '100', date: '2026-12-01', reason: 'x' }, { expenseProfile: profile })
    expect(calls[0]).toMatchObject({ url: '/api/finance/expenses', method: 'POST' })
  })
})

describe('已撤销单据支持重新编辑', () => {
  it('请假 rawStatus=3 判为可编辑，草稿态也可编辑，审批中不可编辑', () => {
    expect(isEditableRecord('leave', 3, false)).toBe(true)
    expect(isEditableRecord('leave', 9, true)).toBe(true)
    expect(isEditableRecord('leave', 0, false)).toBe(false)
    expect(isEditableRecord('overtime', 3, false)).toBe(true)
  })

  it('报销/工单无撤销态，不因 rawStatus=3 放通编辑', () => {
    expect(isEditableRecord('expense', 'REJECTED', false)).toBe(false)
    expect(isEditableRecord('ticket', 'CANCELLED', false)).toBe(false)
  })

  it('已撤销重新提交不带 draftId，走 POST 新建正式单', async () => {
    await submitFeatureRecord('leave', { leaveType: 'ANNUAL', startDate: '2026-12-16', endDate: '2026-12-16', reason: 'x' }, undefined, undefined)
    expect(calls[0].url).toBe('/api/ehr/leaves')
    const body = calls[0].data as Record<string, unknown>
    expect(body.draftId).toBeUndefined()
    expect(body.draft).toBeUndefined()
  })
})

describe('列表 rawValues 供编辑回填', () => {
  it('请假 rawValues.leaveType 是编码 ANNUAL，values 里是中文', async () => {
    nextResults.push({
      list: [{ id: '7', leaveType: 'ANNUAL', leaveTypeName: '年假', startDate: '2026-12-01', endDate: '2026-12-03', reason: '休息', status: 0 }],
      total: 1,
    })
    nextResults.push([]) // 审批反查为空
    const res = await fetchLeaveRecords(page())
    expect(res.list[0].values.leaveType).toBe('年假')
    expect(res.list[0].rawValues?.leaveType).toBe('ANNUAL')
    expect(res.list[0].rawValues?.startDate).toBe('2026-12-01')
  })
})
