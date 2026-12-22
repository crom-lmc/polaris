/**
 * 移动端功能注册表。
 *
 * - 首页「应用」tab 的一级/二级菜单由本表派生，不再在页面里另写一份清单。
 * - 单个功能页 `pages/feature/index?code=xxx` 通过 mode 选择渲染组件：
 *   form（发起申请 + 我的记录）/ info（信息查询 + 详情）/ attendance（考勤记录）/ punch（定位打卡）。
 * - `api:true` 的功能走 services/business-api.ts 真实后端；未标记的功能仍用 demo 数据演示。
 * - 表单字段名与 PC 端后端 DTO 一致（LeaveApplyRequest / OvertimeRequest /
 *   ExpenseSave / TicketSaveRequest）；字典 value 用编码（ANNUAL/TRAVEL/IT-01…）。
 * - `dynamic` / `dynamicFilters` 标记的选项在组件挂载时由后端字典覆盖，静态表仅作兜底。
 */
export type FeatureMode = 'form' | 'info' | 'attendance' | 'punch' | 'booking' | 'my-booking' | 'faq' | 'asset-use' | 'asset-transfer' | 'resign' | 'wiki' | 'forum' | 'qr-scan' | 'coming'
export type InfoKind = 'payslip' | 'contacts' | 'asset'
export type FieldType = 'text' | 'textarea' | 'richtext' | 'attachment' | 'number' | 'date' | 'datetime' | 'time' | 'select'
/** 动态字典来源标识，组件据此调用 business-api 加载真实选项 */
export type DynamicKey = 'leaveTypes' | 'expenseTypes' | 'serviceItems' | 'serviceCategories'

export interface SelectOption {
  label: string
  value: string
}

export interface FormField {
  key: string
  label: string
  type: FieldType
  required?: boolean
  placeholder?: string
  options?: SelectOption[]
  defaultValue?: string
  /** 需要后端字典覆盖时标记来源 */
  dynamic?: DynamicKey
  /** 只读字段：由登录人信息自动带出，用户不可编辑 */
  readonly?: boolean
  /** 自动带出来源：当前登录人姓名 / 所属部门 */
  autoFrom?: 'myName' | 'myDept'
  /** 与后续同组字段并排展示（如日期 + 时刻合并为「开始时间」一行） */
  group?: string
  /** 联动父字段：本字段选项随父字段值过滤（如服务事项随服务分类） */
  cascadeFrom?: string
  /** 由某字段变化自动带出（如紧急程度 → 期望完成时间） */
  autoFromField?: string
}

export interface FeatureFilter {
  value: string
  label: string
}

export interface FeatureDef {
  code: string
  name: string
  group: string
  mark: string
  color: string
  mode: FeatureMode
  formTitle: string
  fields: FormField[]
  filters: FeatureFilter[]
  infoKind?: InfoKind
  /** wiki 模式子类型：browse=知识浏览 / favorite=我的收藏 */
  wikiMode?: 'browse' | 'favorite'
  /** 搜索框提示语，按业务区分；未配置时用组件默认值兜底 */
  searchHint?: string
  /** 走真实后端接口（6 个自助功能）；未标记则用本地演示数据 */
  api?: boolean
  /** 过滤器选项由后端字典覆盖 */
  dynamicFilters?: DynamicKey | 'overtimeTypes'
  /** 不在工作台展示（仅从「我的」等其它入口进入），findFeature 仍可找到 */
  hiddenFromWorkbench?: boolean
  /** 仅「试用期」员工可发起（转正申请）：已转正在职时禁用入口，复职后档案重置为试用期可再次提交 */
  probationOnly?: boolean
}

const ALL: FeatureFilter = { value: '', label: '全部' }

/**
 * 一级分组名对齐 PC 端应用名（sso_application.name，见 _shared/AppCenterNav.vue 的 ALL_APPS）。
 * 扫一扫为 App 独有，放常用工具分组。
 */
export const FEATURE_GROUPS = [
  '北极星宿·人事中心',
  '北极星账·财务中心',
  '北极星会·会议管理',
  '北极星仓·资产中心',
  '北极星驿·服务台',
  '北极星卷·知识库',
  '北极星空·员工社区',
  '常用工具',
] as const

export const features: FeatureDef[] = [
  {
    code: 'leave',
    name: '请假',
    group: '北极星宿·人事中心',
    mark: '假',
    color: '#2f54eb',
    mode: 'form',
    api: true,
    formTitle: '发起请假申请',
    searchHint: '搜索请假类型或事由',
    dynamicFilters: 'leaveTypes',
    fields: [
      {
        key: 'leaveType', label: '请假类型', type: 'select', required: true,
        dynamic: 'leaveTypes', defaultValue: 'ANNUAL',
        options: [
          { label: '年假', value: 'ANNUAL' }, { label: '事假', value: 'PERSONAL' },
          { label: '病假', value: 'SICK' }, { label: '婚假', value: 'MARRIAGE' },
        ],
      },
      { key: 'startDate', label: '开始日期', type: 'date', required: true, group: 'start' },
      {
        key: 'startTime', label: '开始时刻', type: 'time', group: 'start',
        placeholder: 'HH:mm',
      },
      { key: 'endDate', label: '结束日期', type: 'date', required: true, group: 'end' },
      {
        key: 'endTime', label: '结束时刻', type: 'time', group: 'end',
        placeholder: 'HH:mm',
      },
      { key: 'reason', label: '请假事由', type: 'textarea', required: true, placeholder: '请填写请假事由' },
    ],
    filters: [
      ALL,
      { value: 'ANNUAL', label: '年假' }, { value: 'PERSONAL', label: '事假' },
      { value: 'SICK', label: '病假' }, { value: 'MARRIAGE', label: '婚假' },
    ],
  },
  {
    code: 'overtime',
    name: '加班',
    group: '北极星宿·人事中心',
    mark: '班',
    color: '#722ed1',
    mode: 'form',
    api: true,
    formTitle: '发起加班申请',
    searchHint: '搜索加班日期或事由',
    dynamicFilters: 'overtimeTypes',
    fields: [
      { key: 'workDate', label: '加班日期', type: 'date', required: true },
      { key: 'startTime', label: '开始时间', type: 'time', required: true, placeholder: 'HH:mm，如 19:00' },
      { key: 'endTime', label: '结束时间', type: 'time', required: true, placeholder: 'HH:mm，如 21:00' },
      { key: 'reason', label: '加班事由', type: 'textarea', placeholder: '请填写加班事由' },
    ],
    filters: [
      ALL,
      { value: 'NORMAL', label: '工作日' }, { value: 'RESTDAY', label: '休息日' },
      { value: 'HOLIDAY', label: '法定节假日' },
    ],
  },
  {
    code: 'regularize',
    name: '转正申请',
    group: '北极星宿·人事中心',
    mark: '转',
    color: '#13a8a8',
    mode: 'form',
    api: true,
    probationOnly: true,
    formTitle: '发起转正申请',
    searchHint: '搜索转正日期或申请理由',
    fields: [
      { key: 'regularizeDate', label: '申请转正日期', type: 'date', required: true },
      { key: 'selfReview', label: '试用期工作自评', type: 'textarea', required: true, placeholder: '总结试用期的工作表现' },
      { key: 'workSummary', label: '工作业绩与成果', type: 'textarea', required: true, placeholder: '列出主要业绩与成果' },
      { key: 'reason', label: '转正申请理由', type: 'textarea', required: true, placeholder: '说明申请转正的理由' },
      { key: 'nextPlan', label: '转正后工作目标', type: 'textarea', placeholder: '转正后的工作计划（选填）' },
    ],
    // 转正单量很少，无需状态/类型筛选
    filters: [],
  },
  {
    code: 'resign',
    name: '离职申请',
    group: '北极星宿·人事中心',
    mark: '离',
    color: '#f53f3f',
    mode: 'resign',
    api: true,
    formTitle: '发起离职申请',
    searchHint: '搜索离职日期或交接人',
    fields: [],
    // 离职单量很少，无需状态/类型筛选
    filters: [],
  },
  {
    code: 'correction',
    name: '补卡',
    group: '北极星宿·人事中心',
    mark: '补',
    color: '#fa541c',
    mode: 'form',
    api: true,
    formTitle: '发起补卡申请',
    searchHint: '搜索补卡日期或事由',
    fields: [
      { key: 'workDate', label: '补卡日期', type: 'date', required: true },
      {
        key: 'punchType', label: '补卡类型', type: 'select', required: true, defaultValue: 'IN',
        options: [
          { label: '上班卡（IN）', value: 'IN' }, { label: '下班卡（OUT）', value: 'OUT' },
        ],
      },
      { key: 'punchTime', label: '补卡时间', type: 'datetime', required: true, placeholder: '选择补卡的日期与时间' },
      { key: 'reason', label: '补卡事由', type: 'textarea', required: true, placeholder: '请填写补卡事由' },
    ],
    filters: [
      ALL,
      { value: 'MISSING_PUNCH', label: '缺卡补卡' },
      { value: 'OVERTIME_PUNCH', label: '加班补卡' },
    ],
  },
  {
    code: 'punch',
    name: '打卡',
    group: '北极星宿·人事中心',
    mark: '打',
    color: '#2f54eb',
    mode: 'punch',
    api: true,
    formTitle: '定位打卡',
    fields: [],
    filters: [],
  },
  {
    code: 'attendance',
    name: '考勤记录',
    group: '北极星宿·人事中心',
    mark: '勤',
    color: '#13a8a8',
    mode: 'attendance',
    api: true,
    formTitle: '考勤记录',
    fields: [],
    filters: [],
  },
  {
    code: 'payslip',
    name: '工资条',
    group: '北极星宿·人事中心',
    mark: '薪',
    color: '#389e0d',
    mode: 'info',
    api: true,
    infoKind: 'payslip',
    searchHint: '搜索工资月份',
    formTitle: '我的工资条',
    fields: [],
    // 年份改为工具栏右侧选择器（数据源 /api/ehr/payroll/self/years），不再固定两个年份
    filters: [],
  },
  {
    code: 'contacts',
    name: '通讯录',
    group: '北极星宿·人事中心',
    mark: '讯',
    color: '#0958d9',
    mode: 'info',
    api: true,
    infoKind: 'contacts',
    hiddenFromWorkbench: true,
    searchHint: '搜索姓名、部门或岗位',
    formTitle: '组织通讯录',
    fields: [],
    filters: [
      ALL,
      { value: '人力中心', label: '人力中心' }, { value: '财务中心', label: '财务中心' },
      { value: 'IT 服务台', label: 'IT 服务台' }, { value: '行政中心', label: '行政中心' },
    ],
  },
  {
    code: 'expense',
    name: '报销',
    group: '北极星账·财务中心',
    mark: '销',
    color: '#fa8c16',
    mode: 'form',
    api: true,
    formTitle: '发起费用报销',
    searchHint: '搜索报销类型、金额或说明',
    dynamicFilters: 'expenseTypes',
    fields: [
      {
        key: 'expenseType', label: '报销类型', type: 'select', required: true,
        dynamic: 'expenseTypes', defaultValue: 'TRAVEL',
        options: [
          { label: '差旅费', value: 'TRAVEL' }, { label: '办公费', value: 'OFFICE' },
          { label: '业务招待费', value: 'ENTERTAIN' }, { label: '培训费', value: 'TRAIN' },
          { label: '其他费用', value: 'OTHER' },
        ],
      },
      { key: 'amount', label: '报销金额（元）', type: 'number', required: true, placeholder: '请输入金额' },
      { key: 'date', label: '费用发生日期', type: 'date', required: true },
      { key: 'reason', label: '费用说明', type: 'textarea', required: true, placeholder: '请说明费用用途' },
    ],
    filters: [
      ALL,
      { value: 'TRAVEL', label: '差旅费' }, { value: 'OFFICE', label: '办公费' },
      { value: 'ENTERTAIN', label: '业务招待费' }, { value: 'TRAIN', label: '培训费' },
    ],
  },
  {
    code: 'booking',
    name: '会议室',
    group: '北极星会·会议管理',
    mark: '会',
    color: '#eb2f96',
    mode: 'booking',
    api: true,
    formTitle: '会议室预定',
    fields: [],
    filters: [],
  },
  {
    code: 'my-booking',
    name: '我的预约',
    group: '北极星会·会议管理',
    mark: '预',
    color: '#722ed1',
    mode: 'my-booking',
    api: true,
    formTitle: '我的预约',
    fields: [],
    filters: [],
  },
  {
    code: 'asset',
    name: '我的资产',
    group: '北极星仓·资产中心',
    mark: '资',
    color: '#2f54eb',
    mode: 'info',
    api: true,
    infoKind: 'asset',
    searchHint: '搜索资产名称或编号',
    formTitle: '我的资产',
    fields: [],
    filters: [ALL, { value: '在用', label: '在用' }, { value: '闲置', label: '闲置' }, { value: '维修中', label: '维修中' }],
  },
  {
    code: 'asset-use',
    name: '领用归还',
    group: '北极星仓·资产中心',
    mark: '领',
    color: '#1d39c4',
    mode: 'asset-use',
    api: true,
    formTitle: '资产领用归还',
    searchHint: '搜索领用单号、资产名称或编号',
    fields: [],
    filters: [ALL, { value: 'IN_USE', label: '已领用' }, { value: 'APPROVING', label: '审批中' }, { value: 'RETURNED', label: '已归还' }],
  },
  {
    code: 'asset-transfer',
    name: '调拨管理',
    group: '北极星仓·资产中心',
    mark: '调',
    color: '#0958d9',
    mode: 'asset-transfer',
    api: true,
    formTitle: '资产调拨管理',
    searchHint: '搜索调拨单号、资产名称或编号',
    fields: [],
    filters: [],
  },
  {
    code: 'ticket',
    name: '服务台',
    group: '北极星驿·服务台',
    mark: '服',
    color: '#1677ff',
    mode: 'form',
    api: true,
    formTitle: '提交服务工单',
    searchHint: '搜索工单标题或问题描述',
    dynamicFilters: 'serviceCategories',
    fields: [
      {
        key: 'serviceCategory', label: '服务分类', type: 'select', required: true,
        dynamic: 'serviceCategories', defaultValue: 'IT',
        options: [
          { label: 'IT 服务', value: 'IT' }, { label: '行政服务', value: 'AD' },
          { label: 'HR 服务', value: 'HR' },
        ],
      },
      {
        key: 'itemCode', label: '服务事项', type: 'select', required: true,
        dynamic: 'serviceItems', defaultValue: 'IT-01', cascadeFrom: 'serviceCategory',
        options: [
          { label: '账号开通', value: 'IT-01' }, { label: '权限变更', value: 'IT-02' },
          { label: '设备报修', value: 'IT-03' }, { label: '网络故障', value: 'IT-04' },
        ],
      },
      { key: 'title', label: '工单标题', type: 'text', required: true, placeholder: '请简要描述问题' },
      {
        key: 'urgency', label: '紧急程度', type: 'select', required: true, defaultValue: 'NORMAL',
        options: [
          { label: '低', value: 'LOW' }, { label: '普通', value: 'NORMAL' }, { label: '紧急', value: 'HIGH' },
        ],
      },
      {
        key: 'expectDate', label: '期望完成时间', type: 'datetime', autoFromField: 'urgency',
        placeholder: '选择紧急程度后自动带出，可手动修改（精确到分钟）',
      },
      { key: 'applicantName', label: '申请人', type: 'text', readonly: true, autoFrom: 'myName', placeholder: '自动带出登录人' },
      { key: 'deptName', label: '申请部门', type: 'text', readonly: true, autoFrom: 'myDept', placeholder: '自动带出登录人所属部门' },
      {
        key: 'description', label: '问题描述', type: 'richtext', required: true,
        placeholder: '请描述问题现象与期望，支持加粗/列表/插图',
      },
      {
        key: 'attachments', label: '附件', type: 'attachment',
        placeholder: '图片会插入正文，文档随工单保存并在处理记录中展示',
      },
    ],
    filters: [
      ALL,
      { value: 'IT 服务', label: 'IT 服务' }, { value: '行政服务', label: '行政服务' },
      { value: 'HR 服务', label: 'HR 服务' },
    ],
  },
  {
    code: 'faq',
    name: 'FAQ 知识',
    group: '北极星驿·服务台',
    mark: '识',
    color: '#096dd9',
    mode: 'faq',
    api: true,
    formTitle: 'FAQ 知识',
    searchHint: '搜索问题关键词，如 VPN、报销、门禁',
    fields: [],
    filters: [],
  },
  {
    code: 'wiki-browse',
    name: '知识浏览',
    group: '北极星卷·知识库',
    mark: '识',
    color: '#2f54eb',
    mode: 'wiki',
    wikiMode: 'browse',
    api: true,
    formTitle: '知识浏览',
    searchHint: '搜索标题或摘要',
    fields: [],
    filters: [],
  },
  {
    code: 'wiki-favorite',
    name: '我的收藏',
    group: '北极星卷·知识库',
    mark: '藏',
    color: '#722ed1',
    mode: 'wiki',
    wikiMode: 'favorite',
    api: true,
    formTitle: '我的收藏',
    searchHint: '搜索知识标题',
    fields: [],
    filters: [],
  },
  {
    code: 'forum',
    name: '社区论坛',
    // 员工社区是独立应用（PC 应用中心「北极星空·员工社区」），不并入知识库分组
    group: '北极星空·员工社区',
    mark: '社',
    color: '#13a8a8',
    mode: 'forum',
    api: true,
    formTitle: '员工社区',
    fields: [],
    filters: [],
  },
  {
    code: 'scan',
    name: '扫一扫',
    hiddenFromWorkbench: true,
    group: '常用工具',
    mark: '扫',
    color: '#2f54eb',
    mode: 'qr-scan',
    formTitle: '扫一扫登录 PC 端',
    fields: [],
    filters: [],
  },
]

export function findFeature(code: string | undefined): FeatureDef | undefined {
  if (!code) return undefined
  return features.find((f) => f.code === code)
}

/** 按固定顺序返回一级分组及其二级功能，供首页直接渲染。 */
export function groupFeatures(): Array<{ name: string; apps: FeatureDef[] }> {
  return FEATURE_GROUPS.map((name) => ({
    name,
    apps: features.filter((f) => f.group === name && !f.hiddenFromWorkbench),
  })).filter((g) => g.apps.length > 0)
}

export function optionsOf(field: FormField): SelectOption[] {
  return field.options ?? []
}

/** 同一 group 的连续字段并排成一行；无 group 的字段单独一行。 */
export function fieldRows(fields: FormField[]): FormField[][] {
  const rows: FormField[][] = []
  for (const field of fields) {
    const last = rows[rows.length - 1]
    if (field.group && last && last[0].group === field.group) last.push(field)
    else rows.push([field])
  }
  return rows
}

/** 并排字段行的统一标题（如「开始日期 + 开始时刻」显示为「开始时间」）。 */
export function rowLabel(row: FormField[]): string {
  if (row.length === 1) return row[0].label
  const labels: Record<string, string> = { start: '开始时间', end: '结束时间' }
  return labels[row[0].group || ''] || row[0].label
}

export function initialForm(feature: FeatureDef): Record<string, string> {
  const form: Record<string, string> = {}
  for (const field of feature.fields) form[field.key] = field.defaultValue ?? ''
  return form
}
