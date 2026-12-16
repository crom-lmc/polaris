import { describe, it, expect } from 'vitest'
import { features, groupFeatures, findFeature, initialForm } from '@/services/features'
import {
  fetchFeatureRecords,
  fetchInfoRows,
  submitFeatureRecord,
  getAttendanceSnapshot,
  clockOut,
} from '@/services/demo-features'
import { iconUri, iconCodes } from '@/services/icons'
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
      '北极星仓·资产中心', '北极星驿·服务台',
    ])
    expect(groupFeatures().every((g) => g.apps.length > 0)).toBe(true)
  })

  it('通讯录与扫一扫不在工作台展示，但仍可从注册表按编码找到', () => {
    expect(groupFeatures().some((g) => g.apps.some((f) => f.code === 'contacts'))).toBe(false)
    expect(groupFeatures().some((g) => g.apps.some((f) => f.code === 'scan'))).toBe(false)
    expect(groupFeatures().some((g) => g.name === '常用工具')).toBe(false)
    expect(findFeature('contacts')?.name).toBe('通讯录')
    expect(findFeature('scan')?.name).toBe('扫一扫')
  })

  it('每个功能编码都有矢量图标，未知编码回退默认图标', () => {
    const codes = iconCodes()
    for (const f of features) expect(codes).toContain(f.code)
    for (const key of ['profile', 'cache', 'about', 'logout']) expect(codes).toContain(key)
    const uri = iconUri('leave')
    expect(uri).toContain('data:image/svg+xml')
    expect(uri).toContain('%3Csvg') // <svg 已编码进 data URI
    expect(iconUri('unknown_a')).toBe(iconUri('unknown_b')) // 未知编码统一回退默认图标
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
    expect(attendance?.name).toBe('考勤记录')
    expect(attendance?.fields).toEqual([])
    expect(findFeature('not-exist')).toBeUndefined()
    const scan = findFeature('scan')
    expect(scan?.mode).toBe('coming')
    expect(scan?.fields).toEqual([])
  })

  it('资产领用归还与调拨管理作为独立真实功能接入工作台', () => {
    const use = findFeature('asset-use')
    const transfer = findFeature('asset-transfer')
    expect(use?.name).toBe('领用归还')
    expect(use?.mode).toBe('asset-use')
    expect(use?.api).toBe(true)
    expect(transfer?.name).toBe('调拨管理')
    expect(transfer?.mode).toBe('asset-transfer')
    expect(transfer?.api).toBe(true)
    const asset = groupFeatures().find((g) => g.name === '北极星仓·资产中心')
    expect(asset?.apps.map((f) => f.code)).toEqual(expect.arrayContaining(['asset', 'asset-use', 'asset-transfer']))
    // 三个资产菜单与请假等保持同一蓝色系（不再是橙黄/青绿/橙红）
    const blue = /^#(2f54eb|1d39c4|0958d9)$/i
    for (const code of ['asset', 'asset-use', 'asset-transfer']) {
      expect(blue.test(findFeature(code)?.color || '')).toBe(true)
    }
    // 领用单接入标准审批：带状态过滤器供「我的记录」列表使用
    expect(use?.filters.some((f) => f.value === 'APPROVING')).toBe(true)
  })

  it('服务台 FAQ 作为独立真实功能接入工作台', () => {
    const faq = findFeature('faq')
    expect(faq?.name).toBe('FAQ 知识')
    expect(faq?.mode).toBe('faq')
    expect(faq?.api).toBe(true)
    expect(faq?.fields).toEqual([])
    expect(faq?.searchHint).toContain('关键词')
    const service = groupFeatures().find((g) => g.name === '北极星驿·服务台')
    expect(service?.apps.map((f) => f.code)).toContain('faq')
  })

  it('打卡是独立功能，不与考勤记录混在一起', () => {
    const punch = findFeature('punch')
    expect(punch?.name).toBe('打卡')
    expect(punch?.mode).toBe('punch')
    expect(punch?.api).toBe(true)
    expect(punch?.fields).toEqual([])
    expect(punch?.filters).toEqual([])
    expect(findFeature('attendance')?.mode).toBe('attendance')
    const hr = groupFeatures().find((g) => g.name === '北极星宿·人事中心')
    expect(hr?.apps.map((f) => f.code)).toContain('punch')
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

  it('考勤记录从下班未打卡切换到已打卡', () => {
    const before = getAttendanceSnapshot()
    expect(before.clockedOut).toBe(false)
    expect(before.week).toHaveLength(5)
    const after = clockOut()
    expect(after.clockedOut).toBe(true)
    expect(after.clockOut).toBeTruthy()
    expect(getAttendanceSnapshot().clockedOut).toBe(true)
  })
})
