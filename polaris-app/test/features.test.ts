import { describe, it, expect } from 'vitest'
import { features, groupFeatures, findFeature, initialForm } from '@/services/features'
import {
  fetchFeatureRecords,
  fetchInfoRows,
  submitFeatureRecord,
  getAttendanceSnapshot,
  clockOut,
} from '@/services/demo-features'
import type { PageParams } from '@/shared/use-paged-list'

function page(over: Partial<PageParams> = {}): PageParams {
  return { page: 1, size: 10, keyword: '', type: '', ...over }
}

describe('移动端功能注册表', () => {
  it('功能编码唯一、分组有序', () => {
    const codes = features.map((f) => f.code)
    expect(new Set(codes).size).toBe(codes.length)
    expect(groupFeatures().map((g) => g.name)).toEqual([
      '北极星宿·人事中心', '北极星账·财务中心', '北极星会·会议管理',
      '北极星仓·资产中心', '北极星驿·服务台', '常用工具',
    ])
    expect(groupFeatures().every((g) => g.apps.length > 0)).toBe(true)
  })

  it('表单类功能的必填字段均有类型，select 均有选项', () => {
    for (const f of features.filter((x) => x.mode === 'form')) {
      expect(f.fields.length).toBeGreaterThan(0)
      for (const field of f.fields) {
        expect(field.label).toBeTruthy()
        expect(['text', 'textarea', 'number', 'date', 'time', 'select']).toContain(field.type)
        if (field.type === 'select') expect((field.options ?? []).length).toBeGreaterThan(0)
      }
      expect(initialForm(f).leaveType ?? '').toBeDefined()
    }
  })

  it('带列表的功能均有各业务搜索提示语，且互不相同', () => {
    const listable = features.filter((f) => ['form', 'info'].includes(f.mode))
    const hints = listable.map((f) => f.searchHint || '')
    for (const hint of hints) expect(hint.length).toBeGreaterThan(0)
    expect(new Set(hints).size).toBe(hints.length)
    expect(findFeature('contacts')?.searchHint).toContain('姓名')
    expect(findFeature('payslip')?.searchHint).toContain('月份')
    expect(findFeature('asset')?.searchHint).toContain('资产')
  })

  it('信息类功能绑定 infoKind，考勤功能不暴露表单', () => {
    for (const f of features.filter((x) => x.mode === 'info')) expect(f.infoKind).toBeTruthy()
    const attendance = findFeature('attendance')
    expect(attendance?.mode).toBe('attendance')
    expect(attendance?.fields).toEqual([])
    expect(findFeature('not-exist')).toBeUndefined()
    const scan = findFeature('scan')
    expect(scan?.mode).toBe('coming')
    expect(scan?.fields).toEqual([])
  })
})

describe('演示数据服务', () => {
  it('记录列表按页返回且两页不重叠', async () => {
    const first = await fetchFeatureRecords('leave', page())
    const second = await fetchFeatureRecords('leave', page({ page: 2 }))
    expect(first.list).toHaveLength(10)
    expect(first.total).toBeGreaterThan(10)
    expect(second.list.length).toBeGreaterThan(0)
    const ids = new Set(first.list.map((r) => r.id))
    expect(second.list.every((r) => !ids.has(r.id))).toBe(true)
  })

  it('类型过滤与关键字搜索可叠加', async () => {
    const filtered = await fetchFeatureRecords('overtime', page({ type: '周末' }))
    expect(filtered.list.length).toBeGreaterThan(0)
    expect(filtered.list.every((r) => r.category === '周末')).toBe(true)
    expect(filtered.total).toBeLessThan(22)

    const searched = await fetchFeatureRecords('overtime', page({ keyword: '季度盘点' }))
    expect(searched.list.length).toBeGreaterThan(0)
    expect(searched.list.every((r) => r.summary.indexOf('季度盘点') >= 0)).toBe(true)
  })

  it('会议室已切到 booking 专用模式，不再走演示提交', () => {
    const booking = findFeature('booking')
    expect(booking?.mode).toBe('booking')
    expect(booking?.api).toBe(true)
    expect(booking?.fields).toEqual([])
    // 演示提交只接受 form 模式，booking/payslip 都不再写回
    expect(submitFeatureRecord('booking', {})).toBeNull()
    expect(submitFeatureRecord('payslip', {})).toBeNull()
  })

  it('工资条 / 通讯录 / 资产三类信息均可分页与过滤', async () => {
    const payslip = await fetchInfoRows('payslip', page({ type: '2026' }))
    expect(payslip.list.length).toBeGreaterThan(0)
    expect(payslip.list.every((r) => r.category === '2026')).toBe(true)

    const contacts = await fetchInfoRows('contacts', page({ keyword: 'IT' }))
    expect(contacts.list.length).toBeGreaterThan(0)
    expect(contacts.list.every((r) => (r.title + r.subtitle).indexOf('IT') >= 0)).toBe(true)

    const asset = await fetchInfoRows('asset', page({ type: '维修中' }))
    expect(asset.list).toHaveLength(1)
    expect(asset.list[0].fields.some((f) => f.label === '资产编号')).toBe(true)
  })

  it('考勤打卡从下班未打卡切换到已打卡', () => {
    const before = getAttendanceSnapshot()
    expect(before.clockedOut).toBe(false)
    expect(before.week).toHaveLength(5)
    const after = clockOut()
    expect(after.clockedOut).toBe(true)
    expect(after.clockOut).toBeTruthy()
    expect(getAttendanceSnapshot().clockedOut).toBe(true)
  })
})
