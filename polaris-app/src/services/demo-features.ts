/**
 * 业务功能演示数据服务（一期不接接口）。
 *
 * 约定：导出的 fetcher 签名与后续真实 API 一致（PageParams -> PageData），
 * 接后端时只替换本文件内部实现，页面组件与分页逻辑不用改。
 * 数据由固定模板生成，不依赖随机源和 App 引擎可能缺失的 Web API。
 */
import type { PageData, PageParams } from '@/shared/use-paged-list'
import { findFeature, type FeatureDef, type InfoKind } from './features'

export interface FeatureRecord {
  id: string
  /** 业务单号（请假 leaveNo / 加班 overtimeNo / 报销 no / 工单 no），无单号时为空 */
  no?: string
  category: string
  categoryName: string
  title: string
  summary: string
  time: string
  status: string
  values: Record<string, string>
  /** 审批中心实例号：有值才显示「查看审批」，雪花 ID 保持字符串 */
  approvalInstanceId?: string
  /** 审批实例状态：0 进行中可撤回；不传表示未发起审批 */
  approvalStatus?: number
  /** 草稿态（请假/加班 status=9，报销/工单 DRAFT）：显示「删除」 */
  draft?: boolean
  /** 业务原始状态码，撤回/删除请求按此判定，不用中文文案反推 */
  rawStatus?: string | number
  /** 详情/编辑跳转时携带的功能编码 */
  featureCode?: string
  /** 表单原始值（字典编码而非中文），供编辑草稿回填；缺省时回退到 values */
  rawValues?: Record<string, string>
}

export interface InfoRow {
  id: string
  title: string
  subtitle: string
  badge: string
  time: string
  category: string
  fields: Array<{ label: string; value: string }>
  /** 通讯录列表附带：工号 / 手机号（完整，不脱敏） */
  empNo?: string
  mobile?: string
}

export interface AttendanceDay {
  day: string
  date: string
  clockIn: string
  clockOut: string
  hours: string
  status: string
}

export interface AttendanceSnapshot {
  date: string
  clockIn: string
  clockOut: string
  clockedOut: boolean
  week: AttendanceDay[]
  exceptionCount: number
}

interface RecordTemplate {
  category: string
  title: string
  summary: string
  status: string
}

const categoryKeyByCode: Record<string, string> = {
  leave: 'leaveType',
  overtime: 'period',
  expense: 'expenseType',
  booking: 'room',
  ticket: 'ticketType',
}

const templates: Record<string, RecordTemplate[]> = {
  leave: [
    { category: '年假', title: '年假申请', summary: '春节期间休年假 3 天，工作已交接。', status: '已通过' },
    { category: '事假', title: '事假申请', summary: '家中有事需处理，请假 1 天。', status: '审批中' },
    { category: '病假', title: '病假申请', summary: '身体不适就医，请假 2 天。', status: '已通过' },
    { category: '婚假', title: '婚假申请', summary: '婚假 5 天，已提前完成工作交接。', status: '已通过' },
  ],
  overtime: [
    { category: '工作日夜间', title: '版本上线加班申请', summary: '版本发布值守，加班 3 小时。', status: '已通过' },
    { category: '周末', title: '周末加班申请', summary: '季度盘点支持，加班 6 小时。', status: '审批中' },
    { category: '法定节假日', title: '节假日值守申请', summary: '系统巡检值守，加班 8 小时。', status: '已通过' },
  ],
  expense: [
    { category: '差旅费', title: '杭州出差报销', summary: '高铁往返与住宿费用，合计 2,860.00 元。', status: '已支付' },
    { category: '办公费', title: '办公耗材报销', summary: '打印纸与硒鼓采购，合计 468.00 元。', status: '审批中' },
    { category: '业务招待费', title: '客户接待报销', summary: '客户来访工作餐，合计 1,280.00 元。', status: '已通过' },
    { category: '交通费', title: '市内交通报销', summary: '客户现场支持打车费用，合计 156.00 元。', status: '已支付' },
  ],
  booking: [
    { category: 'A301 会议室', title: '季度经营分析会', summary: 'A301 会议室，14:00-15:30，参会 12 人。', status: '已预定' },
    { category: 'B205 会议室', title: '版本需求评审', summary: 'B205 会议室，09:00-10:30，参会 8 人。', status: '已预定' },
    { category: '路演厅', title: '新员工培训', summary: '路演厅，16:00-17:30，参会 30 人。', status: '已结束' },
  ],
  ticket: [
    { category: 'IT 支持', title: '办公电脑无法连接内网', summary: '工位电脑无法访问内网盘，已提交 IT 服务台。', status: '处理中' },
    { category: '人力资源', title: '入职材料提交咨询', summary: '咨询新同事入职材料提交入口与截止时间。', status: '已解决' },
    { category: '行政后勤', title: '工位门锁损坏报修', summary: '工位柜门锁无法正常开合，申请上门维修。', status: '待受理' },
  ],
}

function categoryNameOf(feature: FeatureDef, value: string): string {
  const hit = feature.filters.find((f) => f.value === value)
  return hit ? hit.label : '其他'
}

function buildRecords(feature: FeatureDef): FeatureRecord[] {
  const templatesForCode = templates[feature.code] ?? []
  const rows: FeatureRecord[] = []
  const count = 22 // 两页以上，便于验证触底加载
  for (let i = 0; i < count; i++) {
    const t = templatesForCode[i % templatesForCode.length]
    const day = String(28 - Math.floor(i / 2)).padStart(2, '0')
    const hour = String(9 + (i % 9)).padStart(2, '0')
    const values: Record<string, string> = {}
    for (const field of feature.fields) values[field.key] = field.defaultValue ?? ''
    const categoryField = categoryKeyByCode[feature.code]
    if (categoryField) values[categoryField] = t.category
    const prefix: Record<string, string> = { leave: 'QJ', overtime: 'JB', expense: 'BX', booking: 'HY', ticket: 'GD' }
    rows.push({
      id: `${feature.code}-${String(i + 1).padStart(3, '0')}`,
      no: `${prefix[feature.code] || 'BD'}2026${String(i + 1).padStart(5, '0')}`,
      category: t.category,
      categoryName: categoryNameOf(feature, t.category),
      title: t.title,
      summary: t.summary,
      time: `2026-11-${day} ${hour}:20`,
      status: t.status,
      values,
    })
  }
  return rows
}

const recordStore: Record<string, FeatureRecord[]> = {}

function recordsOf(code: string): FeatureRecord[] {
  if (!recordStore[code]) {
    const feature = findFeature(code)
    recordStore[code] = feature ? buildRecords(feature) : []
  }
  return recordStore[code]
}

/** 统一分页查询：类型过滤 + 关键字（标题/摘要/表单值）匹配 + 分页。 */
export async function fetchFeatureRecords(code: string, params: PageParams): Promise<PageData<FeatureRecord>> {
  let rows = recordsOf(code)
  if (params.type) rows = rows.filter((r) => r.category === params.type)
  const kw = params.keyword.trim().toLowerCase()
  if (kw) {
    rows = rows.filter((r) => {
      if (r.title.toLowerCase().indexOf(kw) >= 0 || r.summary.toLowerCase().indexOf(kw) >= 0) return true
      return Object.keys(r.values).some((k) => String(r.values[k]).toLowerCase().indexOf(kw) >= 0)
    })
  }
  const start = (params.page - 1) * params.size
  return { list: rows.slice(start, start + params.size), total: rows.length }
}

/** 演示提交：写入本地记录集并置顶，返回新记录；接真实接口时改为 POST。 */
export function submitFeatureRecord(code: string, values: Record<string, string>): FeatureRecord | null {
  const feature = findFeature(code)
  if (!feature || feature.mode !== 'form') return null
  const categoryField = categoryKeyByCode[code]
  const category = categoryField ? (values[categoryField] || '') : ''
  const detailKey = feature.fields.find((f) => f.type === 'textarea')?.key ?? ''
  const titleKey = feature.fields.find((f) => f.type === 'text')?.key ?? ''
  const dateKey = feature.fields.find((f) => f.type === 'date')?.key ?? ''
  const amountKey = feature.fields.find((f) => f.type === 'number')?.key ?? ''

  let title = `${feature.name}申请`
  if (code === 'leave') title = `${values.leaveType || '请假'}申请 · ${values.startDate || ''}`
  else if (code === 'overtime') title = `加班申请 · ${values.workDate || ''}`
  else if (code === 'expense') title = `${values.expenseType || '费用'}报销 · ¥${values.amount || '0'}`
  else if (code === 'booking') title = `${values.topic || '会议'} · ${values.room || ''}`
  else if (code === 'ticket') title = values.title || '服务工单'
  else if (titleKey && values[titleKey]) title = values[titleKey]

  const summary = values[detailKey] || (dateKey ? `${values[dateKey]} · ${amountKey ? values[amountKey] : ''}` : '')

  const prefix: Record<string, string> = { leave: 'QJ', overtime: 'JB', expense: 'BX', booking: 'HY', ticket: 'GD' }
  const record: FeatureRecord = {
    id: `${code}-new-${String(recordsOf(code).length + 1).padStart(3, '0')}`,
    no: `${prefix[code] || 'BD'}2026${String(recordsOf(code).length + 1).padStart(5, '0')}`,
    category,
    categoryName: categoryNameOf(feature, category),
    title,
    summary,
    time: '2026-12-15 21:30',
    status: '审批中',
    values: { ...values },
  }
  recordsOf(code).unshift(record)
  return record
}

// ---------------------------------------------------------------------------
// 信息查询类（工资条 / 通讯录 / 我的资产）
// ---------------------------------------------------------------------------

function buildPayslipRows(): InfoRow[] {
  const months = ['2026-11', '2026-10', '2026-09', '2026-08', '2026-07', '2025-12']
  return months.map((m, i) => ({
    id: `payslip-${m}`,
    title: `${m} 工资条`,
    subtitle: '已发放 · 实发 12,680.00 元',
    badge: '已发放',
    time: `${m}-15`,
    category: m.slice(0, 4),
    fields: [
      { label: '基本工资', value: '9,800.00 元' },
      { label: '绩效奖金', value: '4,200.00 元' },
      { label: '应发合计', value: '14,000.00 元' },
      { label: '社保个人部分', value: '1,120.00 元' },
      { label: '公积金个人部分', value: '980.00 元' },
      { label: '个人所得税', value: '220.00 元' },
      { label: '实发工资', value: i === 0 ? '12,680.00 元' : '12,480.00 元' },
    ],
  }))
}

function buildContactRows(): InfoRow[] {
  const people = [
    ['张伟', '人力中心', '人力资源经理', '138 0000 1021'],
    ['李娜', '财务中心', '费用会计', '138 0000 2032'],
    ['王强', 'IT 服务台', '桌面运维工程师', '138 0000 3043'],
    ['赵敏', '行政中心', '行政主管', '138 0000 4054'],
    ['陈晨', '人力中心', '招聘专员', '138 0000 5065'],
    ['刘洋', '财务中心', '资金专员', '138 0000 6076'],
    ['周杰', 'IT 服务台', '应用支持工程师', '138 0000 7087'],
    ['吴静', '行政中心', '前台文员', '138 0000 8098'],
    ['郑浩', '人力中心', '薪酬专员', '138 0000 9109'],
    ['孙悦', '财务中心', '税务会计', '138 0000 0210'],
    ['马超', 'IT 服务台', '网络工程师', '138 0000 1321'],
    ['胡蝶', '行政中心', '资产管理专员', '138 0000 2432'],
  ]
  return people.map((p, i) => ({
    id: `contact-${String(i + 1).padStart(3, '0')}`,
    title: p[0],
    subtitle: `${p[1]} · ${p[2]}`,
    badge: p[1],
    time: p[3],
    category: p[1],
    fields: [
      { label: '姓名', value: p[0] },
      { label: '部门', value: p[1] },
      { label: '岗位', value: p[2] },
      { label: '手机', value: p[3] },
      { label: '邮箱', value: `user${i + 1}@laimengchao.site` },
      { label: '工号', value: `EMP${String(1001 + i)}` },
    ],
  }))
}

function buildAssetRows(): InfoRow[] {
  const assets = [
    ['ThinkPad L14 Gen 4', 'AST-2026-0108', '笔记本电脑', '在用', '2026-03-12'],
    ['27 寸显示器', 'AST-2026-0116', '办公设备', '在用', '2026-03-12'],
    ['工位 E-12', 'AST-2026-0203', '办公家具', '在用', '2026-01-08'],
    ['人体工学椅', 'AST-2026-0231', '办公家具', '在用', '2026-01-08'],
    ['投影仪', 'AST-2025-0781', '办公设备', '闲置', '2025-09-20'],
    ['移动硬盘 1TB', 'AST-2025-0802', '电子设备', '维修中', '2025-10-11'],
  ]
  return assets.map((a, i) => ({
    id: `asset-${String(i + 1).padStart(3, '0')}`,
    title: a[0],
    subtitle: `${a[1]} · ${a[2]}`,
    badge: a[3],
    time: a[4],
    category: a[3],
    fields: [
      { label: '资产名称', value: a[0] },
      { label: '资产编号', value: a[1] },
      { label: '资产类别', value: a[2] },
      { label: '状态', value: a[3] },
      { label: '领用日期', value: a[4] },
      { label: '使用人', value: '当前登录人' },
    ],
  }))
}

const infoBuilders: Record<InfoKind, () => InfoRow[]> = {
  payslip: buildPayslipRows,
  contacts: buildContactRows,
  asset: buildAssetRows,
}

const infoStore: Partial<Record<InfoKind, InfoRow[]>> = {}

function infoRowsOf(kind: InfoKind): InfoRow[] {
  if (!infoStore[kind]) infoStore[kind] = infoBuilders[kind]()
  return infoStore[kind] as InfoRow[]
}

export async function fetchInfoRows(kind: InfoKind, params: PageParams): Promise<PageData<InfoRow>> {
  let rows = infoRowsOf(kind)
  if (params.type) rows = rows.filter((r) => r.category === params.type)
  const kw = params.keyword.trim().toLowerCase()
  if (kw) {
    rows = rows.filter(
      (r) => r.title.toLowerCase().indexOf(kw) >= 0 || r.subtitle.toLowerCase().indexOf(kw) >= 0,
    )
  }
  const start = (params.page - 1) * params.size
  return { list: rows.slice(start, start + params.size), total: rows.length }
}

export function findInfoRow(kind: InfoKind, id: string): InfoRow | undefined {
  return infoRowsOf(kind).find((r) => r.id === id)
}

// ---------------------------------------------------------------------------
// 考勤打卡
// ---------------------------------------------------------------------------

let attendanceClockedOut = false

/** 固定演示日期，避免演示结果随真实日期漂移；接真实接口时由后端返回当天数据。 */
export function getAttendanceSnapshot(): AttendanceSnapshot {
  return {
    date: '2026-12-15 周二',
    clockIn: '09:02',
    clockOut: attendanceClockedOut ? '18:35' : '',
    clockedOut: attendanceClockedOut,
    exceptionCount: 1,
    week: [
      { day: '周一', date: '12-14', clockIn: '08:56', clockOut: '18:22', hours: '8.5', status: '正常' },
      { day: '周二', date: '12-15', clockIn: '09:02', clockOut: attendanceClockedOut ? '18:35' : '--', hours: attendanceClockedOut ? '8.5' : '--', status: '正常' },
      { day: '周三', date: '12-16', clockIn: '--', clockOut: '--', hours: '--', status: '未到' },
      { day: '周四', date: '12-17', clockIn: '--', clockOut: '--', hours: '--', status: '未到' },
      { day: '周五', date: '12-18', clockIn: '--', clockOut: '--', hours: '--', status: '未到' },
    ],
  }
}

/** 演示下班打卡：写入固定时间并返回最新快照。 */
export function clockOut(): AttendanceSnapshot {
  attendanceClockedOut = true
  return getAttendanceSnapshot()
}
