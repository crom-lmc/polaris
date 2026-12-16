/**
 * 审批详情渲染口径：与 PC 端 polaris-ehr-web 的 ApprovalDetailDrawer.vue 对齐。
 *
 * 服务端 context 已经算好 values / labels / rowLabels / attachmentUrls / page，
 * 这里只做「版式回退 + 字段取值 + 中文翻译」三件事，不参与任何业务判定。
 * 抽成纯函数便于 vitest 覆盖，页面组件只负责铺开。
 */
import type {
  ApprovalContext,
  ApprovalInstance,
  ApprovalPageField,
  ApprovalPageSection,
} from './business-api'

/** PC 端内置字段中文名：审批单未配页面版式时的回退标签 */
export const DEFAULT_LABELS: Record<string, string> = {
  orgPath: '所属组织',
  orgName: '所属组织',
  position: '职位',
  hireDate: '入职日期',
  probationText: '试用期',
  profileStats: '档案完整度',
  submitter: '提交人',
  applicantName: '提交人',
  name: '姓名',
  employeeName: '姓名',
  empNo: '工号',
  days: '天数',
  leaveType: '请假类型',
  leaveTypeName: '请假类型',
  startDate: '开始日期',
  endDate: '结束日期',
  startTime: '开始时间',
  endTime: '结束时间',
  reason: '事由',
  resignDate: '离职日期',
  lastWorkDate: '最后工作日',
  sourceName: '来源',
  handoverName: '交接人',
  handoverProgress: '交接进度',
  oldLeader: '原负责人',
  newLeader: '新负责人',
  // 报销单：context 拿不到时与 PC 端 ApprovalDetailDrawer 的 DEFAULT_LABELS 保持一致
  no: '报销单号',
  applicant: '申请人',
  expenseType: '报销类型',
  amount: '报销金额',
  dept: '归属部门',
  subject: '会计科目',
  fileIds: '报销凭证',
  submitTime: '提交时间',
}

/** 默认版式不展示的内部字段（与 PC 端一致） */
const HIDDEN_KEYS = ['employeeId', 'empId', 'orgId', 'exemptProbation', 'probationMonths', 'newLeaderEmployeeId']

/**
 * 移动端不展示的 section：仅「申请人基本信息」标题。
 * 注意：不能用 key=summary 判定——加班/报销等单据的正文 section 也用 summary 作 key，
 * 只按标题隐藏既去掉冗余的申请人信息，又不误删正文（否则会出现「暂无表单信息」）。
 */
const HIDDEN_SECTION_TITLES = ['申请人基本信息']
function hiddenSection(sec: ApprovalPageSection): boolean {
  return HIDDEN_SECTION_TITLES.includes((sec.title || '').trim())
}

export function isEmpty(v: unknown): boolean {
  return v === null || v === undefined || v === ''
}

/**
 * 字段排版：短值走「label 左 / value 右」，长值走「label 上 / value 下」通栏。
 * 优先用后端配置的 span>=2；再按 format 和已知长文本字段兜底，避免右对齐被挤压。
 */
const WIDE_FIELD_KEYS = /^(reason|remark|note|memo|desc|description|orgPath|orgName|content|detail|summary|handoverProgress)$/i
export function isWideField(field: { key?: string; format?: string; span?: number }): boolean {
  if ((field.span || 1) >= 2) return true
  if (field.format === 'textarea' || field.format === 'attachment') return true
  const lastKey = (field.key || '').split('.').pop() || ''
  return WIDE_FIELD_KEYS.test(lastKey)
}

/** 页面版式：配置优先；没配就按 values 的键生成单分组默认版式 */
export function sectionsOf(
  ctx: ApprovalContext | null,
  fallbackValues?: Record<string, unknown>,
): ApprovalPageSection[] {
  const configured = ctx?.page?.sections
  if (configured && configured.length) {
    const kept = configured.filter((s) => !hiddenSection(s))
    // 全部被过滤时回退到原配置，避免正文 section 被误判后整页空白
    return kept.length ? kept : configured
  }
  // 老单 / 无页面配置时 context 可能拿不到，退回审批详情自带的 formData（与 PC 端抽屉一致）
  const vals = ctx?.values || fallbackValues || {}
  const keys = Object.keys(vals).filter((k) => !HIDDEN_KEYS.includes(k))
  if (!keys.length) return []
  return [{
    key: 'default',
    title: '',
    columns: 2,
    fields: keys.map<ApprovalPageField>((k) => ({ key: k, label: DEFAULT_LABELS[k] || k, format: 'text' })),
  }]
}

/**
 * 字段取值：常规按 key 直接取；「表名.列名」缺值时只有 FK_LIST 允许回退取首行，
 * MAIN_ROW / BIZ_ROW 一律用扁平键，避免一对多场景把历史单当成此次单据。
 */
export function valueOf(
  key: string,
  values: Record<string, unknown>,
  tableModes: Record<string, string> = {},
): unknown {
  const direct = values[key]
  if (!isEmpty(direct)) return direct
  const dot = key.lastIndexOf('.')
  if (dot < 0) return direct
  const tableName = key.slice(0, dot)
  const column = key.slice(dot + 1)
  if (tableModes[tableName] === 'MAIN_ROW' || tableModes[tableName] === 'BIZ_ROW') return direct
  const rows = values[tableName]
  if (Array.isArray(rows) && rows.length) {
    const first = rows[0] as Record<string, unknown>
    return first[column]
  }
  return direct
}

function cellText(v: unknown): string {
  if (isEmpty(v)) return '—'
  if (typeof v === 'object') {
    try { return JSON.stringify(v) } catch { return String(v) }
  }
  return String(v)
}

/** 普通字段展示：服务端翻译好的中文优先，再按 format 兜底 */
export function displayOf(
  field: Pick<ApprovalPageField, 'key' | 'format'>,
  values: Record<string, unknown>,
  labels: Record<string, string> = {},
  tableModes: Record<string, string> = {},
): string {
  const v = valueOf(field.key, values, tableModes)
  if (isEmpty(v)) return '—'
  const label = labels[field.key]
  if (label) return label
  if (field.format === 'money') {
    const n = Number(v)
    return Number.isFinite(n) ? n.toFixed(2) : String(v)
  }
  if (typeof v === 'boolean') return v ? '是' : '否'
  if (Array.isArray(v)) return v.map(cellText).join('、')
  if (typeof v === 'object') return cellText(v)
  return String(v)
}

/** 可点击下载的附件项：名称 + 服务端签名 URL */
export interface AttachmentItem {
  name: string
  fileId?: string
  url?: string | null
}

/**
 * 通用附件项解析：优先用 context.attachmentUrls 的签名链接；
 * 无签名时退回表单快照里的 file_id 串，页面据此禁用点击并提示签名不可用。
 */
export function attachmentItemsOf(
  key: string,
  attachmentUrls: Record<string, Array<{ name?: string; fileId?: string; url?: string | null }>> = {},
  values: Record<string, unknown> = {},
  tableModes: Record<string, string> = {},
): AttachmentItem[] {
  const links = attachmentUrls[key]
  if (links?.length) {
    return links.map((l, i) => ({
      name: l.name || l.fileId || `附件 ${i + 1}`,
      fileId: l.fileId,
      url: l.url,
    }))
  }
  const raw = valueOf(key, values, tableModes)
  const ids = Array.isArray(raw)
    ? raw.map((v) => String(v ?? '').trim()).filter(Boolean)
    : String(raw ?? '').split(',').map((v) => v.trim()).filter(Boolean)
  return ids.map((fileId) => ({ name: fileId, fileId, url: undefined }))
}

/** 附件展示：优先服务端签发的中文名，取不到按数量降级 */
export function attachmentText(
  key: string,
  values: Record<string, unknown>,
  attachmentUrls: Record<string, Array<{ name?: string; fileId?: string }>> = {},
  tableModes: Record<string, string> = {},
): string {
  const links = attachmentUrls[key]
  if (links && links.length) return links.map((l) => l.name || l.fileId || '附件').join('、')
  const v = valueOf(key, values, tableModes)
  const n = Array.isArray(v) ? v.length : String(v || '').split(',').filter(Boolean).length
  return n ? `${n} 个附件（签名不可用）` : '无附件'
}

export function asRows(v: unknown): Array<Record<string, unknown>> {
  return Array.isArray(v) ? (v as Array<Record<string, unknown>>) : []
}

/** 已算出展示值的字段行，供「日期 + 时间」合并与页面渲染共用 */
export interface ValueRow {
  key: string
  label: string
  value: string
  wide: boolean
}

function joinDateAndTime(date: string, time: string): string {
  const d = date && date !== '—' ? date.trim() : ''
  const t = time && time !== '—' ? time.trim() : ''
  return (d && t ? `${d} ${t}` : d || t) || '—'
}

/**
 * 把「开始日期 / 开始时间」「结束日期 / 结束时间」合并成一行，
 * 展示口径与 PC 端 leaveRangeText 一致：2026-12-01 09:00。
 * 仅当日期与时间字段同时存在时才合并；加班单的 workDate + startTime/endTime 不受影响。
 */
export function combineDateTimeRows<R extends ValueRow>(rows: R[]): R[] {
  const has = (key: string) => rows.some((r) => r.key === key)
  const pairs = [
    { date: 'startDate', time: 'startTime', label: '开始时间' },
    { date: 'endDate', time: 'endTime', label: '结束时间' },
  ].filter((p) => has(p.date) && has(p.time))
  if (!pairs.length) return rows

  const dropTime = new Set(pairs.map((p) => p.time))
  const byKey = new Map(rows.map((r) => [r.key, r]))
  const out: R[] = []
  for (const row of rows) {
    if (dropTime.has(row.key)) continue
    const pair = pairs.find((p) => p.date === row.key)
    if (pair) {
      const timeRow = byKey.get(pair.time)!
      out.push({ ...row, label: pair.label, value: joinDateAndTime(row.value, timeRow.value) })
    } else {
      out.push(row)
    }
  }
  return out
}

/** 子表列：配置里选中的列优先，没选就按首行键推导 */
export function tableColumnsOf(
  field: ApprovalPageField,
  rows: Array<Record<string, unknown>>,
): Array<{ key: string; label: string }> {
  const cfg = field.tableColumns || []
  if (cfg.length) return cfg.map((c) => ({ key: c.key, label: c.label || c.key }))
  const keys = new Set<string>()
  for (const r of rows) for (const k of Object.keys(r)) keys.add(k)
  return [...keys].map((k) => ({ key: k, label: k }))
}

/** 子表单元格：行内字典翻译优先（rowLabels），取不到回退原值 */
export function tableCellText(
  tableKey: string,
  rowIndex: number,
  colKey: string,
  row: Record<string, unknown>,
  rowLabels: Record<string, Array<Record<string, string>>> = {},
): string {
  const label = rowLabels[tableKey]?.[rowIndex]?.[colKey]
  const v = row[colKey]
  return label && !isEmpty(v) ? label : cellText(v)
}

export interface TaskGroup {
  key: string
  seq: number
  name: string
  mode?: string
  tasks: Array<{
    id: string
    approverName: string
    delegateOwnerName?: string
    statusName: string
    opinion?: string
    time: string
  }>
  branchName: string
  depth: number
  waitingJoin: boolean
}

export function statusText(s?: number): string {
  return ({ 0: '进行中', 1: '已通过', 2: '已驳回', 3: '已撤回', 4: '已终止' } as Record<number, string>)[s ?? -1] || '未知'
}

export function taskText(s?: number): string {
  return ({ 0: '待处理', 1: '已通过', 2: '已驳回', 3: '已跳过', 4: '已取消', 9: '已转办' } as Record<number, string>)[s ?? -1] || '未知'
}

export function modeText(mode?: string): string {
  return ({ ANY: '或签（一人通过即可）', ALL: '会签（全部通过）', SEQ: '依次审批' } as Record<string, string>)[mode || ''] || ''
}

function fmtTime(s?: string): string {
  return s ? String(s).replace('T', ' ').slice(0, 19) : ''
}

/** 审批步骤分组：按「步骤 + 分支路径」聚合，发起人作为虚拟卡片放最前 */
export function taskGroupsOf(detail: ApprovalInstance | null): TaskGroup[] {
  if (!detail) return []
  const tasks = detail.tasks || []
  const stepMap = new Map((detail.steps || []).map((s) => [s.seq, s]))
  const map = new Map<string, TaskGroup>()
  for (const t of tasks) {
    const path = t.branchPath || ''
    const key = `${t.stepSeq}::${path}`
    const step = stepMap.get(t.stepSeq)
    const g: TaskGroup = map.get(key) || {
      key, seq: t.stepSeq, name: t.stepName, mode: t.approveMode,
      tasks: [],
      branchName: t.branchName || (path ? step?.branchName || '' : ''),
      depth: t.depth ?? step?.depth ?? 0,
      waitingJoin: !!step?.waitingJoin,
    }
    g.tasks.push({
      id: t.id,
      approverName: t.approverName,
      delegateOwnerName: t.delegateOwnerName,
      statusName: t.statusName || taskText(t.status),
      opinion: t.opinion,
      time: fmtTime(t.actedAt),
    })
    if (t.approveMode) g.mode = t.approveMode
    map.set(key, g)
  }
  const groups = [...map.values()].sort((a, b) => a.seq - b.seq || a.depth - b.depth)

  // 发起人是虚拟节点，不出现在 tasks 里，单独补一张卡片
  const applicant: TaskGroup = {
    key: '__applicant__',
    seq: 0,
    name: '发起申请',
    tasks: [{
      id: '__applicant__',
      approverName: detail.applicantName || '发起人',
      statusName: '已提交',
      time: fmtTime(detail.createdAt),
    }],
    branchName: '',
    depth: 0,
    waitingJoin: false,
  }
  return [applicant, ...groups]
}

/**
 * 详情头部展示的单号：只认审批单自己的单号 apprNo（SP-...）。
 * 绝不降级到业务单号 bizNo（BX-/CGJH-... 等）：那是报销/采购等业务单据的号，
 * 显示在审批单号位置会误导用户以为它就是审批单号。审批单号缺失时宁可不显示。
 */
export function instanceNoOf(detail: ApprovalInstance | null): string {
  if (!detail) return ''
  return detail.apprNo || ''
}

/** 标题模板：{xxx} 变量取自实例内置字段与表单快照（与 PC 端一致） */
export function titleOf(ctx: ApprovalContext | null, detail: ApprovalInstance | null): string {
  const tpl = ctx?.page?.titleTpl
  if (!detail) return '审批详情'
  if (tpl) {
    const values = ctx?.values || detail.formData || {}
    return tpl
      .replace(/\{([^{}]+)\}/g, (raw, key: string) => {
        const builtIn: Record<string, string> = {
          bizName: detail.bizName || '', applicantName: detail.applicantName || '',
          bizNo: detail.bizNo || '', apprNo: detail.apprNo || '', title: detail.title || '',
        }
        if (key in builtIn) return builtIn[key] || raw
        const v = values[key]
        return v === undefined || v === null ? raw : String(v)
      })
      .replace(/[·\-–、,，]\s*$/, '')
      .trim()
  }
  if (detail.title?.includes('发起')) return detail.title
  return `${detail.applicantName || '发起人'}发起的${detail.bizName || detail.title || '审批'}审批`
}
