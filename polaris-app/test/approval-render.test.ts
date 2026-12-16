import { describe, expect, it } from 'vitest'
import {
  DEFAULT_LABELS,
  attachmentItemsOf,
  attachmentText,
  combineDateTimeRows,
  displayOf,
  instanceNoOf,
  isWideField,
  sectionsOf,
  tableCellText,
  tableColumnsOf,
  taskGroupsOf,
  titleOf,
  valueOf,
} from '@/services/approval-render'
import type { ApprovalContext, ApprovalInstance } from '@/services/business-api'

describe('日期+时间合并展示（与 PC 端 leaveRangeText 一致）', () => {
  it('请假：开始/结束日期与时间合并成两行，值拼接为 yyyy-MM-dd HH:mm', () => {
    const rows = combineDateTimeRows([
      { key: 'leaveTypeName', label: '请假类型', value: '年假', wide: false },
      { key: 'startDate', label: '开始日期', value: '2026-12-01', wide: false },
      { key: 'endDate', label: '结束日期', value: '2026-12-03', wide: false },
      { key: 'startTime', label: '开始时间（可选）', value: '09:00', wide: false },
      { key: 'endTime', label: '结束时间（可选）', value: '18:00', wide: false },
    ])
    expect(rows.map((r) => r.key)).toEqual(['leaveTypeName', 'startDate', 'endDate'])
    expect(rows.find((r) => r.key === 'startDate')).toMatchObject({ label: '开始时间', value: '2026-12-01 09:00' })
    expect(rows.find((r) => r.key === 'endDate')).toMatchObject({ label: '结束时间', value: '2026-12-03 18:00' })
  })

  it('加班：workDate + startTime/endTime 无日期字段时不合并，保持原样', () => {
    const rows = [
      { key: 'workDate', label: '加班日期', value: '2026-10-23', wide: false },
      { key: 'startTime', label: '开始时间', value: '18:30:00', wide: false },
      { key: 'endTime', label: '结束时间', value: '21:00:00', wide: false },
    ]
    expect(combineDateTimeRows(rows)).toEqual(rows)
  })

  it('缺时间的日期字段不误合并，单独的时间字段保留', () => {
    const rows = [
      { key: 'startDate', label: '开始日期', value: '2026-12-01', wide: false },
      { key: 'endTime', label: '结束时间', value: '18:00', wide: false },
    ]
    expect(combineDateTimeRows(rows)).toEqual(rows)
  })
})

describe('审批详情渲染口径（与 PC 端 ApprovalDetailDrawer 一致）', () => {
  it('未配置页面版式时按 values 键生成默认分组，内部字段被过滤，字段名走内置中文名', () => {
    const ctx: ApprovalContext = {
      instanceId: '1', status: 0,
      values: { reason: '测试', endDate: '2026-12-03', employeeId: '9001', customKey: 'x' },
    }
    const secs = sectionsOf(ctx)
    expect(secs).toHaveLength(1)
    const keys = secs[0].fields.map((f) => f.key)
    expect(keys).toContain('reason')
    expect(keys).not.toContain('employeeId')
    expect(secs[0].fields.find((f) => f.key === 'reason')?.label).toBe('事由')
    expect(secs[0].fields.find((f) => f.key === 'customKey')?.label).toBe('customKey')
  })

  it('context 不可用时用 formData 降级生成默认分组，不再显示暂无表单信息', () => {
    const secs = sectionsOf(null, {
      workDate: '2026-09-10', startTime: '19:00', endTime: '21:00', reason: '加班', employeeId: '9001',
    })
    expect(secs).toHaveLength(1)
    const keys = secs[0].fields.map((f) => f.key)
    expect(keys).toContain('workDate')
    expect(keys).toContain('reason')
    expect(keys).not.toContain('employeeId')
  })

  it('配置了 sections 时优先用服务端版式', () => {
    const ctx: ApprovalContext = {
      instanceId: '1', status: 0, values: { start: '09:00' },
      page: {
        titleTpl: '{applicantName}发起的{bizName}审批',
        sections: [{ key: 'g1', title: '分组一', fields: [{ key: 'start', label: '开始时间' }] }],
      },
    }
    const secs = sectionsOf(ctx)
    expect(secs).toHaveLength(1)
    expect(secs[0].title).toBe('分组一')
    expect(secs[0].fields[0].label).toBe('开始时间')
  })

  it('key=summary 但标题为业务信息（如加班信息）时保留，不再误删正文', () => {
    const ctx: ApprovalContext = {
      instanceId: '1', status: 1,
      values: { name: '王浩然', workDate: '2026-10-22' },
      page: {
        sections: [
          { key: 'summary', title: '加班信息', fields: [
            { key: 'name', label: '姓名' }, { key: 'workDate', label: '加班日期' },
          ] },
        ],
      },
    }
    const secs = sectionsOf(ctx)
    expect(secs).toHaveLength(1)
    expect(secs[0].title).toBe('加班信息')
    expect(secs[0].fields).toHaveLength(2)
  })

  it('费用报销：key=summary 且标题为「报销信息」时保留，表单不再显示暂无信息', () => {
    const ctx: ApprovalContext = {
      instanceId: '1', status: 1,
      values: { no: 'BX-20261206-006322', applicant: '许华', amount: 6948.14 },
      page: {
        sections: [{ key: 'summary', title: '报销信息', fields: [
          { key: 'no', label: '报销单号' },
          { key: 'applicant', label: '申请人' },
          { key: 'amount', label: '报销金额', format: 'money' },
        ] }],
      },
    }
    const secs = sectionsOf(ctx)
    expect(secs).toHaveLength(1)
    expect(secs[0].title).toBe('报销信息')
    expect(displayOf(secs[0].fields[2], ctx.values || {})).toBe('6948.14')
  })

  it('移动端过滤「申请人基本信息」section（按标题命中）', () => {
    const ctx: ApprovalContext = {
      instanceId: '1', status: 0, values: { reason: '年假' },
      page: {
        sections: [
          { key: 'summary', title: '申请人基本信息', fields: [{ key: 'name', label: '申请人' }] },
          { key: 'leaveInfo', title: '请假信息', fields: [{ key: 'reason', label: '请假事由' }] },
        ],
      },
    }
    const secs = sectionsOf(ctx)
    expect(secs).toHaveLength(1)
    expect(secs[0].title).toBe('请假信息')

    // 仅靠标题命中也要过滤
    const ctx2: ApprovalContext = {
      instanceId: '1', status: 0, values: {},
      page: {
        sections: [
          { key: 'g1', title: '申请人基本信息', fields: [] },
          { key: 'g2', title: '请假信息', fields: [{ key: 'reason', label: '事由' }] },
        ],
      },
    }
    const secs2 = sectionsOf(ctx2)
    expect(secs2).toHaveLength(1)
    expect(secs2[0].title).toBe('请假信息')
  })

  it('字段排版：span>=2 / textarea / attachment / 长文本字段通栏，其余左右对齐', () => {
    expect(isWideField({ key: 'startDate', span: 1 })).toBe(false)
    expect(isWideField({ key: 'leaveType' })).toBe(false)
    expect(isWideField({ key: 'reason', span: 2 })).toBe(true)
    expect(isWideField({ key: 'remark' })).toBe(true)
    expect(isWideField({ key: 'ehr_leave.reason' })).toBe(true)
    expect(isWideField({ key: 'files', format: 'attachment' })).toBe(true)
    expect(isWideField({ key: 'memo', format: 'textarea' })).toBe(true)
  })

  it('字段展示优先用服务端翻译好的 labels，money 两位小数，布尔转中文', () => {
    const values = { leaveType: 'ANNUAL', amount: 12.5, flag: true, arr: ['A', 'B'] }
    const labels = { leaveType: '年假' }
    expect(displayOf({ key: 'leaveType' }, values, labels)).toBe('年假')
    expect(displayOf({ key: 'amount', format: 'money' }, values, labels)).toBe('12.50')
    expect(displayOf({ key: 'flag' }, values, labels)).toBe('是')
    expect(displayOf({ key: 'arr' }, values, labels)).toBe('A、B')
    expect(displayOf({ key: 'none' }, values, labels)).toBe('—')
  })

  it('表名.列名有直接值时优先取之；缺值时仅 FK_LIST 回退首行，MAIN_ROW 不回退', () => {
    const rows = { emp: [{ name: '历史单' }] }
    expect(valueOf('emp.name', { 'emp.name': '张三', ...rows }, { emp: 'FK_LIST' })).toBe('张三')
    expect(valueOf('emp.name', rows, { emp: 'FK_LIST' })).toBe('历史单')
    expect(valueOf('emp.name', rows, { emp: 'MAIN_ROW' })).toBeUndefined()
  })

  it('附件字段显示签名中文名，无签名时降级为数量', () => {
    const values = { files: '4600000000000000115,4600000000000000116' }
    expect(attachmentText('files', values, { files: [{ fileId: '4600000000000000115', name: '证明.pdf' }] })).toBe('证明.pdf')
    expect(attachmentText('files', values, {})).toBe('2 个附件（签名不可用）')
  })

  it('附件项保留签名 URL 供 App 点击下载，所有审批通用', () => {
    const items = attachmentItemsOf('fileIds', {
      fileIds: [
        { fileId: '115', name: '报销单-BX-20261128-000096.pdf', url: 'https://file.example/view?id=115&sign=x' },
        { fileId: '116', name: '发票.pdf', url: null },
      ],
    }, { fileIds: '115,116' })
    expect(items).toEqual([
      { name: '报销单-BX-20261128-000096.pdf', fileId: '115', url: 'https://file.example/view?id=115&sign=x' },
      { name: '发票.pdf', fileId: '116', url: null },
    ])
    expect(attachmentItemsOf('files', {}, { files: '1,2' })).toEqual([
      { name: '1', fileId: '1', url: undefined },
      { name: '2', fileId: '2', url: undefined },
    ])
  })

  it('子表列优先用配置列，单元格优先用 rowLabels 行内翻译', () => {
    const rows = [{ stage: 'PREPAY', amount: '100' }]
    const cols = tableColumnsOf({ key: 'details', label: '明细', tableColumns: [{ key: 'stage', label: '阶段' }] }, rows)
    expect(cols).toEqual([{ key: 'stage', label: '阶段' }])
    expect(tableCellText('details', 0, 'stage', rows[0], {})).toBe('PREPAY')
    expect(tableCellText('details', 0, 'stage', rows[0], { details: [{ stage: '预付' }] })).toBe('预付')
    expect(tableColumnsOf({ key: 't', label: '表' }, rows).length).toBe(2)
  })

  it('审批步骤按分支分组，发起人作为虚拟卡片置顶，默认内置中文名', () => {
    const detail: ApprovalInstance = {
      id: '9', bizType: 'ehr.leave', bizId: '8', title: 'x', status: 0,
      applicantName: '王浩然', createdAt: '2026-12-01T09:00:00',
      steps: [{ seq: 1, name: '部门负责人', state: 'CURRENT', waitingJoin: true }],
      tasks: [{
        id: 't1', stepSeq: 1, stepName: '部门负责人', approverName: '李经理',
        status: 0, actedAt: '2026-12-01T10:00:00', branchPath: 'a', branchName: '金额分支',
        approveMode: 'ANY',
      }],
    }
    const groups = taskGroupsOf(detail)
    expect(groups[0].key).toBe('__applicant__')
    expect(groups[0].tasks[0].approverName).toBe('王浩然')
    expect(groups[1].name).toBe('部门负责人')
    expect(groups[1].branchName).toBe('金额分支')
    expect(groups[1].mode).toBe('ANY')
    expect(groups[1].tasks[0].statusName).toBe('待处理')
    expect(DEFAULT_LABELS.leaveType).toBe('请假类型')
  })

  it('标题模板支持表单快照变量与内置变量，缺省拼「X发起的Y审批」', () => {
    const detail: ApprovalInstance = {
      id: '1', bizType: 'ehr.leave', bizId: '1', title: '请假', status: 1,
      applicantName: '王浩然', bizName: '请假',
    }
    const ctx: ApprovalContext = {
      instanceId: '1', status: 1,
      page: { titleTpl: '{applicantName}发起的{leaveTypeName}申请' },
      values: { leaveTypeName: '年假' },
    }
    expect(titleOf(ctx, detail)).toBe('王浩然发起的年假申请')
    expect(titleOf(null, detail)).toBe('王浩然发起的请假审批')
  })

  it('详情头部只展示审批单自己的单号 apprNo，绝不拿业务单号 bizNo 冒充', () => {
    const detail: ApprovalInstance = {
      id: '1', bizType: 'finance.expense', bizId: '2', title: '报销', status: 1,
      bizNo: 'BX-20261128-000096', apprNo: 'SP-20261128-000430', applicantName: '王浩然',
    }
    expect(instanceNoOf(detail)).toBe('SP-20261128-000430')
    // 审批单号缺失时宁可不显示，也不能把报销单号 BX-... 当成审批单号
    expect(instanceNoOf({ ...detail, apprNo: undefined })).toBe('')
    expect(instanceNoOf({ ...detail, apprNo: '' })).toBe('')
    expect(instanceNoOf(null)).toBe('')
  })
})
