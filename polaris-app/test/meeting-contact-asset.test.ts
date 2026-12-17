import { describe, it, expect, vi, beforeEach } from 'vitest'

const calls: Array<{ appCode: string; url: string; method?: string; data?: unknown }> = []
const nextResults: unknown[] = []
vi.mock('@/core/network/api-client', () => ({
  apiRequest: vi.fn(async (opts: { appCode: string; url: string; method?: string; data?: unknown }) => {
    calls.push(opts)
    if (nextResults.length) return nextResults.shift()
    return undefined
  }),
  shouldRetry: vi.fn(() => false),
  invalidateCache: vi.fn(),
}))

import {
  APP_CODE, fetchContacts, fetchMyAssets, fetchInfoRows, fetchOrgTree, ASSET_STATUS_NAMES,
  fetchMyEmployeeProfile,
} from '@/services/business-api'
import {
  bookingEndDateTime, selectedMinutes, pickRange, createBooking, fetchSchedule,
  fetchMyBookings, fetchBookingCounts, fetchBookingDetail, checkinBooking,
  cancelBooking, releaseBooking, extendBooking, updateBooking, fetchEmployeeNames,
  type Slot,
} from '@/services/meeting-api'
import {
  MY_BOOKING_TABS, bookingStatusText, bookingStatusColor, bookingTimeRange,
  bookingFullTime, isMidnightEnd,
} from '@/services/booking-utils'
import type { PageParams } from '@/shared/use-paged-list'

function page(over: Partial<PageParams> = {}): PageParams {
  return { page: 1, size: 10, keyword: '', type: '', ...over }
}
beforeEach(() => { calls.length = 0; nextResults.length = 0 })

describe('应用编码扩展', () => {
  it('会议室/资产 appCode 与 scope-exchange 目标一致', () => {
    expect(APP_CODE.meeting).toBe('meeting')
    expect(APP_CODE.asset).toBe('asset')
  })
})

describe('通讯录接真实 EHR 员工接口', () => {
  it('关键字/分页下推后端，状态固定在职40，字段映射部门/岗位/手机', async () => {
    nextResults.push({
      list: [{
        id: '7100000000000000001', name: '张伟', empNo: 'EMP1001', mobile: '138****1021',
        email: 'zhang@x.cn', orgName: '人力中心', orgPathName: '集团 / 人力中心', position: '人力资源经理', status: 40,
      }],
      total: 1,
    })
    const rows = await fetchContacts(page({ page: 2, size: 5, keyword: '张' }))
    expect(calls[0].appCode).toBe('ehr')
    expect(calls[0].url).toBe('/api/ehr/employees')
    expect(calls[0].data).toMatchObject({ page: 2, size: 5, keyword: '张', status: 40 })
    expect(rows.total).toBe(1)
    expect(rows.list[0]).toMatchObject({
      id: '7100000000000000001', title: '张伟', badge: '人力中心',
      subtitle: '集团 / 人力中心 · 人力资源经理',
    })
    expect(rows.list[0].fields.some((f) => f.label === '手机' && f.value === '138****1021')).toBe(true)
  })
})

describe('领用单自动带出领用人部门', () => {
  it('当前登录人部门从 EHR 本人档案反查，取所属节点名', async () => {
    nextResults.push({
      name: '王浩然', orgName: '研发中心', orgPathName: '晨星科技集团 / 研发中心',
    })
    const profile = await fetchMyEmployeeProfile()
    expect(calls[0]).toMatchObject({ appCode: 'ehr', url: '/api/ehr/employees/me' })
    expect(profile).toMatchObject({ name: '王浩然', orgName: '研发中心' })
  })

  it('账号没有员工档案时返回 null，表单保留空值不报错', async () => {
    nextResults.push(null)
    expect(await fetchMyEmployeeProfile()).toBeNull()
  })
})

describe('通讯录组织树下拉筛选', () => {
  it('组织树走免权限目录接口，雪花 ID 字符串化并递归子节点', async () => {
    nextResults.push([{
      id: '7100000000000000001', name: '晨星科技集团', typeName: '集团', employeeCount: 3,
      children: [{
        id: '7100000000000000002', parentId: '7100000000000000001', name: '研发中心',
        children: [{ id: '7100000000000000003', parentId: '7100000000000000002', name: '研发部', children: [] }],
      }],
    }])
    const tree = await fetchOrgTree()
    expect(calls[0].appCode).toBe('ehr')
    expect(calls[0].url).toBe('/api/ehr/orgs/directory-tree')
    expect(tree[0].id).toBe('7100000000000000001')
    expect(tree[0].children?.[0].id).toBe('7100000000000000002')
    expect(tree[0].children?.[0].children?.[0].name).toBe('研发部')
  })

  it('组织树接口返回空/异常结构时降级为空数组，不抛错', async () => {
    nextResults.push(null)
    expect(await fetchOrgTree()).toEqual([])
  })

  it('选中组织后 orgId 下推员工接口，fetchInfoRows 透传', async () => {
    nextResults.push({ list: [], total: 0 })
    await fetchContacts(page(), '7100000000000000002')
    expect(calls[0].data).toMatchObject({ orgId: '7100000000000000002', status: 40, reveal: true })

    nextResults.push({ list: [], total: 0 })
    await fetchInfoRows('contacts', page(), '7100000000000000003')
    expect(calls[1].data).toMatchObject({ orgId: '7100000000000000003' })
  })

  it('未选组织时不带 orgId（回到全部组织）', async () => {
    nextResults.push({ list: [], total: 0 })
    await fetchContacts(page())
    expect(calls[0].data).not.toHaveProperty('orgId')
  })
})

describe('我的资产接真实资产中心接口', () => {
  it('状态中文映射为后端编码，原值格式化，雪花ID字符串', async () => {
    nextResults.push({
      list: [{
        id: '7200000000000000001', assetNo: 'AST-2026-0108', name: 'ThinkPad L14',
        category: '笔记本电脑', spec: 'i7/32G', originalValue: 8999, deptName: '研发部',
        custodian: '王强', status: 'IN_USE', createdAt: '2026-03-12T10:00:00',
      }],
      total: 1,
    })
    const rows = await fetchMyAssets(page({ type: '在用' }))
    expect(calls[0].appCode).toBe('asset')
    expect(calls[0].url).toBe('/api/asset/cards')
    expect(calls[0].data).toMatchObject({ current: 1, size: 10, status: 'IN_USE', scope: 'mine' })
    expect(rows.list[0]).toMatchObject({
      id: '7200000000000000001', title: 'ThinkPad L14', badge: '在用', category: 'IN_USE',
    })
    expect(rows.list[0].fields.some((f) => f.label === '原值' && f.value === '8999.00 元')).toBe(true)
    expect(ASSET_STATUS_NAMES.IDLE).toBe('在库')
  })

  it('fetchInfoRows 分发 contacts / asset 到真实 fetcher', async () => {
    nextResults.push({ list: [], total: 0 })
    await fetchInfoRows('contacts', page())
    expect(calls[0].url).toBe('/api/ehr/employees')
    nextResults.push({ list: [], total: 0 })
    await fetchInfoRows('asset', page())
    expect(calls[1].url).toBe('/api/asset/cards')
  })
})

describe('会议室预约接口与选时逻辑', () => {
  it('档期走 meeting 应用并按日期/城市过滤', async () => {
    nextResults.push({ date: '2026-12-16', rooms: [] })
    await fetchSchedule({ date: '2026-12-16', city: '西安' })
    expect(calls[0].appCode).toBe('meeting')
    expect(calls[0].url).toBe('/api/meetingroom/schedule')
    expect(calls[0].data).toMatchObject({ date: '2026-12-16', city: '西安' })
  })

  it('结束24:00按次日00:00提交，普通时刻直接用当天', () => {
    expect(bookingEndDateTime('2026-12-16', '24:00')).toBe('2026-12-17T00:00:00')
    expect(bookingEndDateTime('2026-12-31', '24:00')).toBe('2027-01-01T00:00:00')
    expect(bookingEndDateTime('2026-12-16', '15:30')).toBe('2026-12-16T15:30:00')
  })

  it('创建预定：ISO T 分隔 + 参会人数组，走 POST', async () => {
    nextResults.push({ id: '1' })
    await createBooking({
      roomId: '301', title: '评审', startTime: '2026-12-16T14:00:00',
      endTime: '2026-12-16T15:00:00', attendeeCount: 3, attendeeIds: ['71', '72'],
    })
    expect(calls[0].url).toBe('/api/meetingroom/bookings')
    expect(calls[0].method).toBe('POST')
    const body = calls[0].data as Record<string, unknown>
    expect(body.startTime).toBe('2026-12-16T14:00:00')
    expect(body.attendeeIds).toEqual(['71', '72'])
  })

  it('选时：首次点设起点，点更晚空闲格延伸，中途占用则重置', () => {
    const slots: Slot[] = [
      { start: '09:00', end: '09:30', state: 'FREE' },
      { start: '09:30', end: '10:00', state: 'FREE' },
      { start: '10:00', end: '10:30', state: 'OTHERS' },
    ]
    const start = { start: '09:00', end: '09:30' }
    expect(pickRange(slots, undefined, slots[0])).toEqual(start)
    expect(pickRange(slots, start, slots[1])).toEqual({ start: '09:00', end: '10:00' })
    // 10:30 不存在；用 10:00(占用) 测试：非 FREE 直接 null
    expect(pickRange(slots, start, slots[2])).toBeNull()
    expect(selectedMinutes(slots, '09:00', '10:00')).toBe(60)
  })
})

describe('我的预约接口与展示口径', () => {
  it('列表/角标走 meeting 应用，tab/筛选/分页与 PC 同口径', async () => {
    nextResults.push({ list: [], total: 0 })
    await fetchMyBookings({ tab: 'booked', city: '西安', keyword: '评审', from: '2026-12-11', to: '2026-12-17', page: 1, size: 20 })
    expect(calls[0].appCode).toBe('meeting')
    expect(calls[0].url).toBe('/api/meetingroom/bookings')
    expect(calls[0].data).toMatchObject({ tab: 'booked', city: '西安', keyword: '评审', from: '2026-12-11', to: '2026-12-17', page: 1, size: 20 })
    expect(calls[0].offline).toBe(false)

    nextResults.push({ booked: 3, started: 1, ended: 2, cancelled: 0 })
    const counts = await fetchBookingCounts({ city: '西安' })
    expect(calls[1].url).toBe('/api/meetingroom/bookings/counts')
    expect(counts).toMatchObject({ booked: 3, started: 1 })
  })

  it('详情/签到/取消/释放/延时/修改走对应 REST 接口', async () => {
    nextResults.push({ id: '1', title: '评审' })
    await fetchBookingDetail('1')
    expect(calls[0]).toMatchObject({ url: '/api/meetingroom/bookings/1', appCode: 'meeting' })
    expect(calls[0].method).toBeUndefined() // GET 走默认方法

    await checkinBooking('1')
    expect(calls[1]).toMatchObject({ url: '/api/meetingroom/bookings/1/checkin', method: 'POST' })
    await cancelBooking('2')
    expect(calls[2]).toMatchObject({ url: '/api/meetingroom/bookings/2/cancel', method: 'POST' })
    await releaseBooking('3')
    expect(calls[3]).toMatchObject({ url: '/api/meetingroom/bookings/3/release', method: 'POST' })
    await extendBooking('4', '2026-12-17T16:00:00')
    expect(calls[4]).toMatchObject({ url: '/api/meetingroom/bookings/4/extend', method: 'POST' })
    expect((calls[4].data as Record<string, unknown>).endTime).toBe('2026-12-17T16:00:00')

    await updateBooking('5', {
      roomId: '301', title: '评审', startTime: '2026-12-17T14:00:00',
      endTime: '2026-12-17T15:00:00', attendeeCount: 2, attendeeIds: ['71'],
    })
    expect(calls[5]).toMatchObject({ url: '/api/meetingroom/bookings/5', method: 'PUT' })
  })

  it('参会人姓名批量回显按 ids 逗号拼接', async () => {
    nextResults.push({ '71': '张伟', '72': '李娜' })
    const names = await fetchEmployeeNames(['71', '72'])
    expect(calls[0].url).toBe('/api/meetingroom/employees/names')
    expect((calls[0].data as Record<string, unknown>).ids).toBe('71,72')
    expect(names['71']).toBe('张伟')
  })

  it('状态/时段展示口径与 PC 一致（含 24:00 与 RELEASED）', () => {
    expect(MY_BOOKING_TABS.map((t) => t.key)).toEqual(['booked', 'started', 'ended', 'cancelled'])
    expect(bookingStatusText('RELEASED', '已取消')).toBe('已取消（释放）')
    expect(bookingStatusText('PENDING', '已预约')).toBe('已预约')
    expect(bookingStatusColor('PENDING')).toBe('blue')
    expect(bookingStatusColor('CHECKED_IN')).toBe('green')
    const rec = { startTime: '2026-12-17T14:00:00', endTime: '2026-12-18T00:00:00' }
    expect(isMidnightEnd(rec)).toBe(true)
    expect(bookingTimeRange(rec)).toBe('14:00 – 24:00')
    expect(bookingFullTime(rec)).toBe('2026-12-17 14:00 – 2026-12-17 24:00')
  })
})
