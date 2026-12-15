/**
 * 移动端功能注册表。
 *
 * - 首页「应用」tab 的一级/二级菜单由本表派生，不再在页面里另写一份清单。
 * - 单个功能页 `pages/feature/index?code=xxx` 通过 mode 选择渲染组件：
 *   form（发起申请 + 我的记录）/ info（信息查询 + 详情）/ attendance（打卡 + 周记录）。
 * - `api:true` 的功能走 services/business-api.ts 真实后端；未标记的功能仍用 demo 数据演示。
 * - 表单字段名与 PC 端后端 DTO 一致（LeaveApplyRequest / OvertimeRequest /
 *   ExpenseSave / TicketSaveRequest）；字典 value 用编码（ANNUAL/TRAVEL/IT-01…）。
 * - `dynamic` / `dynamicFilters` 标记的选项在组件挂载时由后端字典覆盖，静态表仅作兜底。
 */
export type FeatureMode = 'form' | 'info' | 'attendance' | 'booking' | 'coming'
export type InfoKind = 'payslip' | 'contacts' | 'asset'
export type FieldType = 'text' | 'textarea' | 'number' | 'date' | 'time' | 'select'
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
  /** 搜索框提示语，按业务区分；未配置时用组件默认值兜底 */
  searchHint?: string
  /** 走真实后端接口（6 个自助功能）；未标记则用本地演示数据 */
  api?: boolean
  /** 过滤器选项由后端字典覆盖 */
  dynamicFilters?: DynamicKey | 'overtimeTypes'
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
      { key: 'startDate', label: '开始日期', type: 'date', required: true },
      { key: 'endDate', label: '结束日期', type: 'date', required: true },
      {
        key: 'startTime', label: '开始时间（可选）', type: 'time',
        placeholder: 'HH:mm，如 09:00',
      },
      {
        key: 'endTime', label: '结束时间（可选）', type: 'time',
        placeholder: 'HH:mm，如 18:00',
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
    code: 'attendance',
    name: '考勤打卡',
    group: '北极星宿·人事中心',
    mark: '勤',
    color: '#13a8a8',
    mode: 'attendance',
    api: true,
    formTitle: '考勤打卡',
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
    filters: [ALL, { value: '2026', label: '2026 年' }, { value: '2025', label: '2025 年' }],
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
    code: 'asset',
    name: '我的资产',
    group: '北极星仓·资产中心',
    mark: '资',
    color: '#d48806',
    mode: 'info',
    api: true,
    infoKind: 'asset',
    searchHint: '搜索资产名称或编号',
    formTitle: '我的资产',
    fields: [],
    filters: [ALL, { value: '在用', label: '在用' }, { value: '闲置', label: '闲置' }, { value: '维修中', label: '维修中' }],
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
        key: 'itemCode', label: '服务事项', type: 'select', required: true,
        dynamic: 'serviceItems', defaultValue: 'IT-01',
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
      { key: 'description', label: '问题描述', type: 'textarea', required: true, placeholder: '请描述问题现象与期望' },
    ],
    filters: [
      ALL,
      { value: 'IT 服务', label: 'IT 服务' }, { value: '行政服务', label: '行政服务' },
      { value: 'HR 服务', label: 'HR 服务' },
    ],
  },
  {
    code: 'scan',
    name: '扫一扫',
    group: '常用工具',
    mark: '扫',
    color: '#2f54eb',
    mode: 'coming',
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
    apps: features.filter((f) => f.group === name),
  })).filter((g) => g.apps.length > 0)
}

export function optionsOf(field: FormField): SelectOption[] {
  return field.options ?? []
}

export function initialForm(feature: FeatureDef): Record<string, string> {
  const form: Record<string, string> = {}
  for (const field of feature.fields) form[field.key] = field.defaultValue ?? ''
  return form
}
