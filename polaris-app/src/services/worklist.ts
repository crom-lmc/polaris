/**
 * 消息 / 待办 / 审批统一列表服务：消息与待办走消息中心 feed 真实接口，
 * 审批走审批中心真实接口；未登录或接口异常时降级为本地演示数据。
 * 统一返回分页结构，页面与 usePagedList 无需感知数据源差异。
 */
import type { PageData, PageParams } from '@/shared/use-paged-list'
import { fetchApprovalList, fetchNoticeFeed, markNoticesRead, type ApprovalScope, type NoticeFeedItem } from './business-api'
import { isLoggedIn } from '@/auth/auth'

export type WorkKind = 'message' | 'todo' | 'approval'

export interface WorkItem {
  id: string
  kind: WorkKind
  category: string
  categoryName: string
  title: string
  summary: string
  time: string
  status: string
  unread: boolean
  /** 审批 tab 的真实实例 ID；有值时点开走审批详情页面 */
  instanceId?: string
  /** 当前登录人在该单上的待办任务 ID；有值时详情页显示通过/驳回 */
  myTaskId?: string | null
  /** 真实审批单业务类型（ehr.leave / finance.expense …），判断是否已接入移动端详情 */
  bizType?: string
}

export interface WorkFilter {
  value: string
  label: string
}

/** 消息/待办共用同一套类型过滤项，两个 tab 都能按全部类型筛选。 */
const workTypeFilters: WorkFilter[] = [
  { value: '', label: '全部' },
  { value: 'system', label: '系统通知' },
  { value: 'approval', label: '审批结果' },
  { value: 'remind', label: '提醒' },
  { value: 'leave', label: '请假' },
  { value: 'overtime', label: '加班' },
  { value: 'expense', label: '报销' },
  { value: 'other', label: '其他' },
]

export const workFilters: Record<WorkKind, WorkFilter[]> = {
  message: workTypeFilters,
  todo: workTypeFilters,
  approval: [
    { value: '', label: '全部' },
    { value: 'pending', label: '待我审批' },
    { value: 'done', label: '已处理' },
    { value: 'mine', label: '我发起的' },
  ],
}

const categoryNames: Record<string, string> = {
  system: '系统通知',
  approval: '审批结果',
  remind: '提醒',
  leave: '请假',
  overtime: '加班',
  expense: '报销',
  other: '其他',
  pending: '待我审批',
  done: '已处理',
  mine: '我发起的',
}

/** 固定种子内容，确定性生成，避免每次调用结果漂移。 */
const templates: Record<WorkKind, Array<{ category: string; title: string; summary: string; status: string }>> = {
  message: [
    { category: 'system', title: '账号登录提醒', summary: '您的账号在移动端完成登录，如非本人操作请及时修改密码。', status: '已读' },
    { category: 'approval', title: '请假申请已通过', summary: '您提交的请假申请已通过部门负责人审批。', status: '已处理' },
    { category: 'remind', title: '待处理事项提醒', summary: '您有新的待办事项需要处理，请及时查看。', status: '待查看' },
    { category: 'system', title: '系统升级通知', summary: '北极星系统将于本周日 22:00-23:00 进行例行维护。', status: '已读' },
    { category: 'approval', title: '报销单已驳回', summary: '您提交的报销单因发票信息不完整被驳回，请补充后重新提交。', status: '已处理' },
    { category: 'leave', title: '年假余额提醒', summary: '您本年度剩余年假 5 天，请合理安排休假。', status: '已读' },
    { category: 'overtime', title: '加班确认通知', summary: '上周末加班 6 小时已确认，已计入考勤记录。', status: '已读' },
    { category: 'expense', title: '报销到账通知', summary: '差旅报销 2,860.00 元已到账，请查收。', status: '已处理' },
    { category: 'other', title: '会议室预定成功', summary: 'A301 会议室已为您预定，请按时参加。', status: '已读' },
  ],
  todo: [
    { category: 'leave', title: '年假申请待审批', summary: '员工提交 3 天年假申请，请查看并审批。', status: '待处理' },
    { category: 'overtime', title: '加班申请待确认', summary: '员工提交周末加班申请，请确认加班时长。', status: '待处理' },
    { category: 'expense', title: '差旅报销待审核', summary: '员工提交差旅报销单，金额 2,860.00 元，请审核。', status: '待处理' },
    { category: 'other', title: '会议室预定待确认', summary: '员工预定 A301 会议室，请确认是否冲突。', status: '待处理' },
    { category: 'leave', title: '病假申请待审批', summary: '员工提交 1 天病假申请，请查看并审批。', status: '待处理' },
    { category: 'system', title: '账号信息待完善', summary: '员工账号缺少紧急联系人信息，请通知补充。', status: '待处理' },
    { category: 'approval', title: '调岗审批待处理', summary: '员工提交调岗申请，请核实用人部门意见。', status: '待处理' },
    { category: 'remind', title: '试用期转正提醒', summary: '3 名员工试用期即将届满，请安排转正评估。', status: '待处理' },
  ],
  approval: [
    { category: 'pending', title: '请假审批 · 张伟', summary: '年假 3 天，2026-11-28 至 2026-11-30，等待您审批。', status: '待审批' },
    { category: 'done', title: '报销审批 · 李娜', summary: '差旅报销 2,860.00 元，您已于昨日通过。', status: '已通过' },
    { category: 'mine', title: '我发起的加班申请', summary: '周末加班申请，已提交部门负责人审批。', status: '审批中' },
    { category: 'pending', title: '会议室审批 · 王强', summary: 'A301 会议室预定申请，请确认时段。', status: '待审批' },
    { category: 'done', title: '采购审批 · 赵敏', summary: '办公用品采购申请，您已驳回。', status: '已驳回' },
  ],
}

function buildDataset(kind: WorkKind): WorkItem[] {
  const rows: WorkItem[] = []
  const list = templates[kind]
  const count = 26 // 两页以上，便于验证加载更多
  for (let i = 0; i < count; i++) {
    const t = list[i % list.length]
    const day = String(28 - Math.floor(i / 2)).padStart(2, '0')
    const hour = String(9 + (i % 9)).padStart(2, '0')
    rows.push({
      id: `${kind}-${String(i + 1).padStart(3, '0')}`,
      kind,
      category: t.category,
      categoryName: categoryNames[t.category] || '其他',
      title: t.title,
      summary: t.summary,
      time: `2026-11-${day} ${hour}:20`,
      status: t.status,
      unread: i % 3 === 0,
    })
  }
  return rows
}

const datasets: Record<WorkKind, WorkItem[]> = {
  message: buildDataset('message'),
  todo: buildDataset('todo'),
  approval: buildDataset('approval'),
}

/**
 * 消息已读状态：内存 Set + 本地持久化。
 * 演示数据没有后端，点击「查看」后记为本机已读；测试环境无 uni 时安全降级。
 */
const READ_STORAGE_KEY = 'polaris.message.read.ids'
const readIds = new Set<string>()

function loadReadIds(): void {
  try {
    const g = globalThis as unknown as { uni?: { getStorageSync?: (k: string) => unknown } }
    const raw = g.uni?.getStorageSync?.(READ_STORAGE_KEY)
    if (Array.isArray(raw)) {
      raw.forEach((id) => { if (typeof id === 'string') readIds.add(id) })
    }
  } catch { /* 无本地存储能力时忽略 */ }
}
loadReadIds()

function persistReadIds(): void {
  try {
    const g = globalThis as unknown as { uni?: { setStorageSync?: (k: string, v: unknown) => void } }
    g.uni?.setStorageSync?.(READ_STORAGE_KEY, Array.from(readIds))
  } catch { /* 无本地存储能力时忽略 */ }
}

/** 标记消息为已读：内存 + 本地持久化即时反映；真实消息（数字 ID）同步后端置读 */
export function markMessageRead(id: string): void {
  if (!readIds.has(id)) {
    readIds.add(id)
    persistReadIds()
  }
  // 演示数据 ID 形如 message-001，真实消息中心 ID 为数字；未登录时不发请求
  if (isLoggedIn() && /^\d+$/.test(id) && Number(id) > 0) {
    void markNoticesRead([id]).catch(() => { /* 置读失败不影响本地即时反馈 */ })
  }
}

function applyReadState(row: WorkItem): WorkItem {
  return readIds.has(row.id) ? { ...row, unread: false, status: '已读' } : row
}

/**
 * 审批 tab 的真实数据源：待我审批 / 已处理(=已审批) / 我发起的 三视图。
 * 与 PC 审批中心同口径，返回体映射成 WorkItem，带 instanceId 供详情跳转。
 */
const APPROVAL_SCOPE: Record<string, ApprovalScope> = {
  pending: 'pending', done: 'approved', mine: 'mine',
}
const APPROVAL_STATUS_NAMES: Record<number, string> = {
  0: '审批中', 1: '已通过', 2: '已驳回', 3: '已撤回', 4: '已终止',
}

/** 真实 bizType → 列表过滤类别（对齐演示过滤器：leave/overtime/expense/other） */
function bizTypeCategory(bizType?: string): string {
  if (!bizType) return 'other'
  if (bizType === 'ehr.leave') return 'leave'
  if (bizType.startsWith('ehr.overtime')) return 'overtime'
  if (bizType.startsWith('finance.expense')) return 'expense'
  return 'other'
}

/** 真实审批单 → 列表项：审批 tab 与待办 tab 共用同一映射口径 */
function approvalToWorkItem(r: import('./business-api').ApprovalListItem, kind: WorkKind): WorkItem {
  return {
    id: r.id,
    kind,
    category: kind === 'todo' ? bizTypeCategory(r.bizType) : r.bizType,
    categoryName: r.bizName || r.bizType || '审批',
    title: r.title || r.bizName || '未命名单据',
    summary: `${r.applicantName || '—'} 发起${r.apprNo ? ` · ${r.apprNo}` : ''}`,
    time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
    status: r.statusName || APPROVAL_STATUS_NAMES[r.status] || '审批中',
    unread: false,
    instanceId: r.id,
    myTaskId: r.myTaskId,
    bizType: r.bizType,
  }
}

async function fetchApprovalWorkItems(params: PageParams): Promise<PageData<WorkItem>> {
  const scope = APPROVAL_SCOPE[params.type] || 'pending'
  const { list, total } = await fetchApprovalList(scope, {
    page: params.page, size: params.size, keyword: params.keyword || undefined,
  })
  return { list: list.map((r) => approvalToWorkItem(r, 'approval')), total }
}

/**
 * 消息中心待办 → 列表项（与 PC「待办信息」同口径）。
 * 待办含站内待办 + 审批待我审批，来自不同业务模块（人事/合同/招聘…），
 * 统一按 module 展示为分类标签；有审批实例且已接入移动端时带 instanceId 供详情跳转。
 */
export function feedToWorkItem(r: NoticeFeedItem): WorkItem {
  const category = r.module || r.todoType || 'other'
  return {
    id: r.id,
    kind: 'todo',
    category,
    categoryName: r.module || r.todoType || r.groupName || '待办',
    title: r.title || r.bizNo || '待办事项',
    summary: (r.content || '').replace(/\s*详情：\s*https?:\/\/\S+/g, '').trim() || (r.applicantName ? `${r.applicantName} 发起` : ''),
    time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
    status: r.readAt ? '已读' : '待处理',
    unread: !r.readAt,
    instanceId: r.bizType?.startsWith('ehr.leave') || r.bizType?.startsWith('ehr.overtime') || r.bizType?.startsWith('finance.expense') ? r.bizId : undefined,
    bizType: r.bizType,
  }
}

/**
 * 消息中心消息（kind=2）→ 列表项（与 PC「消息中心」同口径）。
 * module 为中文业务名，归一到现有过滤器 value，保证「系统通知/审批结果/提醒…」筛选可用。
 */
export function messageToWorkItem(r: NoticeFeedItem): WorkItem {
  const moduleName = r.module || r.todoType || r.groupName || ''
  const text = `${moduleName} ${r.title || ''} ${r.bizType || ''}`
  let category = 'other'
  if (/系统|调度|报警|维护|登录|账号|system/i.test(text)) category = 'system'
  else if (/审批|已通过|已驳回|通过|驳回|approval/i.test(text)) category = 'approval'
  else if (/提醒|待处理|remind/i.test(text)) category = 'remind'
  else if (/请假|年假|病假|leave/i.test(text)) category = 'leave'
  else if (/加班|overtime/i.test(text)) category = 'overtime'
  else if (/报销|薪资|发薪|付款|费用|expense|finance|payroll/i.test(text)) category = 'expense'
  return {
    id: r.id,
    kind: 'message',
    category,
    categoryName: moduleName || categoryNames[category] || '消息',
    title: r.title || r.bizNo || '消息',
    summary: (r.content || '').replace(/\s*详情：\s*https?:\/\/\S+/g, '').trim() || (r.applicantName ? `发起人：${r.applicantName}` : ''),
    time: (r.createdAt || '').slice(0, 16).replace('T', ' '),
    status: r.readAt ? '已读' : '未读',
    unread: !r.readAt,
  }
}

/**
 * 待办 tab 的真实数据源：消息中心统一 feed（kind=1），与 PC「待办信息」完全一致。
 * 站外待办（合同/招聘/薪资等）带 link 指向 PC；移动端已接入的审批业务走详情。
 * 未登录或接口异常时降级演示数据，保证离线/测试环境仍可用。
 */
async function fetchTodoApprovalItems(params: PageParams): Promise<PageData<WorkItem>> {
  const { list, total } = await fetchNoticeFeed({
    kind: 1,
    page: params.page, size: params.size,
    subject: params.keyword || undefined,
  })
  let rows = list.map(feedToWorkItem)
  // feed 的 module 是中文业务名（人事中心/合同平台…），与演示过滤器 value 不同；
  // 按分类标签本地筛：兼容「全部」及点击某个 module 标签的场景。
  if (params.type) rows = rows.filter((r) => r.category === params.type || workTypeFilterLabel(params.type) === r.category)
  return { list: rows, total: params.type ? rows.length : total }
}

/** 过滤器 value → 中文标签（用于按 module 标签匹配真实 feed 分类） */
function workTypeFilterLabel(value: string): string {
  return categoryNames[value] || ''
}

/**
 * 消息 tab 的真实数据源：消息中心统一 feed（kind=2），与 PC「消息中心」完全一致。
 * 主题关键字下推服务端；已读判读 readAt；分类按 module/标题归一到本地过滤器 value。
 */
async function fetchMessageFeedItems(params: PageParams): Promise<PageData<WorkItem>> {
  const { list, total } = await fetchNoticeFeed({
    kind: 2,
    subject: params.keyword || undefined,
    page: params.page, size: params.size,
  })
  let rows = list.map(messageToWorkItem).map(applyReadState)
  if (params.type) rows = rows.filter((r) => r.category === params.type)
  return { list: rows, total: params.type ? rows.length : total }
}

/** 本地演示数据的分页 + 类型/关键字过滤（离线兜底） */
function demoPage(kind: WorkKind, params: PageParams): PageData<WorkItem> {
  let rows = datasets[kind]
  if (params.type) rows = rows.filter((r) => r.category === params.type)
  const kw = params.keyword.trim().toLowerCase()
  if (kw) {
    rows = rows.filter(
      (r) => r.title.toLowerCase().indexOf(kw) >= 0 || r.summary.toLowerCase().indexOf(kw) >= 0,
    )
  }
  const start = (params.page - 1) * params.size
  const page = rows.slice(start, start + params.size)
  return {
    list: kind === 'message' ? page.map(applyReadState) : page,
    total: rows.length,
  }
}

/**
 * 统一分页查询：审批 / 待办 / 消息均走真实接口（待办与消息同源于消息中心 feed）。
 * 真实接口失败（未登录/弱网）时自动降级演示数据，不阻塞列表。
 */
export async function fetchWorkList(kind: WorkKind, params: PageParams): Promise<PageData<WorkItem>> {
  if (kind === 'approval') return fetchApprovalWorkItems(params)
  if (kind === 'todo' || kind === 'message') {
    if (isLoggedIn()) {
      try {
        return kind === 'todo'
          ? await fetchTodoApprovalItems(params)
          : await fetchMessageFeedItems(params)
      } catch {
        return demoPage(kind, params)
      }
    }
    return demoPage(kind, params)
  }
  return demoPage(kind, params)
}
