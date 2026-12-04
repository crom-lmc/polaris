// 服务台设计稿同款视图的线上数据适配层。
// 只保留设计稿需要的导出形状，数据全部来自服务台真实接口，不内置演示数据。
import { reactive } from 'vue'
import { get } from '@/api/app'

export const DESIGN_DEMO = false

export type TicketStatus = 'draft' | 'open' | 'progress' | 'pending' | 'rate' | 'urgent' | 'done' | 'closed'
export type ServiceCategory = 'IT 服务' | '行政服务' | 'HR 服务'

export const CATEGORY_CODE: Record<ServiceCategory, string> = {
  'IT 服务': 'IT',
  '行政服务': 'AD',
  'HR 服务': 'HR'
}

export const statusText: Record<string, string> = {
  draft: '草稿', open: '待受理', progress: '处理中', pending: '待确认', rate: '待评价',
  urgent: '紧急超时', done: '已完成', closed: '已关闭'
}
export const statusColor: Record<string, string> = {
  draft: 'default', open: 'blue', progress: 'processing', pending: 'orange', rate: 'purple',
  urgent: 'error', done: 'success', closed: 'default'
}
export const priorityColor: Record<string, string> = {
  紧急: 'red', 高: 'orange', 中: 'blue', 低: 'default', 普通: 'default'
}

export const services = reactive<any[]>([])
/** 统计 / 详情用：当前账号数据范围内的全部工单（view=all）。 */
export const tickets = reactive<any[]>([])
/** 工单池专用：后端 view=pool 只含 WAITING+PROCESSING，草稿/已完成不会混进待认领。 */
export const poolTickets = reactive<any[]>([])
/** 「我的工单」用：仅当前账号作为申请人的工单（view=mine）。 */
export const myTickets = reactive<any[]>([])
export const agents = reactive<any[]>([])
export const slaRules = reactive<any[]>([])
export const dispatchRules = reactive<any[]>([])
export const ratings = reactive<any[]>([])
export const faqs = reactive<any[]>([])
export const crossOrg = reactive<any[]>([])
export const todos = reactive<any[]>([])
/** 统一待办真实计数（后端聚合），页签与卡片数字都从这里取，不再靠当前页数组推算。 */
export const todoStats = reactive({ all: 0, waiting: 0, done: 0, dueToday: 0 })
/**
 * 我的工单页签计数：走列表同款 view=mine（只需 ticket:list 权限），不依赖 overview 的 dashboard 权限。
 * 普通申请人账号没有 service:dashboard:view，overview 会 403 导致角标全 0，与列表实际条数不符。
 */
export const myTicketStat = reactive({ all: 0, progress: 0, pending: 0, done: 0 })
export async function fetchMyTicketStat(): Promise<void> {
  const base = { view: 'mine', current: 1, size: 1 }
  const [all, progress, pending, done] = await Promise.all([
    safeGet<any>('/api/service/tickets', base),
    safeGet<any>('/api/service/tickets', { ...base, status: 'PROCESSING' }),
    safeGet<any>('/api/service/tickets', { ...base, status: 'RESOLVED' }),
    safeGet<any>('/api/service/tickets', { ...base, status: 'CLOSED' })
  ])
  myTicketStat.all = Number(all?.total || 0)
  myTicketStat.progress = Number(progress?.total || 0)
  myTicketStat.pending = Number(pending?.total || 0)
  myTicketStat.done = Number(done?.total || 0)
}
/** 概览聚合统计（SQL 全量），真分页后统计卡片/图表统一从这里取，不再遍历当前页数组。 */
export const overview = reactive<Record<string, any>>({
  total: 0, waiting: 0, processing: 0, pending: 0, done: 0, closed: 0, urgent: 0, today: 0,
  weeklyBars: [], weeklyTrend: [], hotServices: [], agentWorkload: [],
  ratings: 0, score: '—', ratedTickets: 0, coverage: '0.0', fiveCount: 0, fiveRate: '0.0', badCount: 0,
  scoreDist: [], groupScore: []
})
/** 工单统计指标：由后端按数据范围从日志派生，未取到接口时保持 null（页面显示「—」）。 */
export const serviceStats = reactive({
  avgResponseMinutes: null as number | null,
  avgResolveHours: null as number | null,
  firstSolveRate: null as number | null,
  responseSample: 0,
  resolveSample: 0,
  firstSolveSample: 0,
  /** SLA 达标率来自后端按配置阈值与首次响应时长计算；无配置/无样本保持 null（页面显示「—」）。 */
  slaRate: null as number | null,
  slaSample: 0,
  slaMet: 0,
  slaMonthRate: null as number | null,
  slaMonthSample: 0,
  slaMonthMet: 0
})

const CAT_LABEL: Record<string, ServiceCategory> = {
  IT: 'IT 服务', AD: '行政服务', HR: 'HR 服务'
}
const CAT_THEME: Record<ServiceCategory, { icon: string; color: string; soft: string }> = {
  'IT 服务': { icon: '▣', color: '#2f54eb', soft: 'rgba(47,84,235,.12)' },
  '行政服务': { icon: '▧', color: '#13a8a8', soft: 'rgba(19,168,168,.12)' },
  'HR 服务': { icon: '◷', color: '#2eb872', soft: 'rgba(46,184,114,.12)' }
}
const TICKET_STATUS: Record<string, TicketStatus> = {
  DRAFT: 'draft', WAITING: 'open', PROCESSING: 'progress', RESOLVED: 'pending',
  CLOSED: 'done', REJECTED: 'closed', CANCELLED: 'closed'
}
const URGENCY: Record<string, '紧急' | '高' | '中' | '低'> = {
  HIGH: '紧急', NORMAL: '中', LOW: '低'
}

function parseRemark(remark?: string): Record<string, any> {
  if (!remark) return {}
  try { return JSON.parse(remark) || {} } catch { return {} }
}
function csv(value: any): string[] {
  if (Array.isArray(value)) return value.map((v) => String(v ?? '').trim()).filter(Boolean)
  return String(value || '').split(',').map((v) => v.trim()).filter(Boolean)
}
function catOf(code?: string): ServiceCategory {
  return CAT_LABEL[String(code || '').split('-')[0]] || 'IT 服务'
}
function replace(list: any[], rows: any[]) {
  list.splice(0, list.length, ...rows)
}
async function safeGet<T>(path: string, params?: Record<string, unknown>): Promise<T | null> {
  try { return await get<T>(path, params) as unknown as T } catch { return null }
}

/** 中文姓名反查缓存：EHR 员工真相源，bootstrap 时填充，分页查询复用，避免每页都拉员工列表。 */
const nameByAccount = new Map<string, string>()
const nameByEmpNo = new Map<string, string>()

/**
 * 服务端真分页：按 view/筛选条件向后端取一页，返回 {rows, total}。
 * 分页/搜索/筛选都走后端，前端只渲染当前页，不再把 5w+ 数据拉到浏览器做假分页。
 */
export async function fetchTicketPage(params: {
  view: string
  current: number
  size: number
  keyword?: string
  status?: string
  statuses?: string
  category?: string
  urgency?: string
}): Promise<{ rows: any[]; total: number }> {
  const query: Record<string, unknown> = {
    view: params.view, current: params.current, size: params.size
  }
  if (params.keyword) query.keyword = params.keyword
  if (params.status) query.status = params.status
  if (params.statuses) query.statuses = params.statuses
  if (params.category) query.category = params.category
  if (params.urgency) query.urgency = params.urgency
  const page = await get<any>('/api/service/tickets', query)
  const rows = (page?.records || []).map((row: any) => mapTicketRow(row))
  return { rows, total: Number(page?.total || 0) }
}

/** 服务端真分页：评价明细。 */
export async function fetchRatingPage(params: {
  current: number
  size: number
  keyword?: string
}): Promise<{ rows: any[]; total: number }> {
  const query: Record<string, unknown> = { current: params.current, size: params.size }
  if (params.keyword) query.keyword = params.keyword
  const page = await get<any>('/api/service/satisfactions', query)
  const rows = (page?.records || []).map((row: any) => ({
    id: String(row.id || ''),
    ticket: row.ticketNo || '',
    rawId: String(row.ticketId || ''),
    title: row.ticketTitle || row.ticketNo || '',
    by: row.raterName || '—',
    stars: Number(row.score || 0),
    comment: row.comment || '',
    tags: Array.isArray(row.tags) ? row.tags : csv(row.tags),
    agent: row.handlerName || '—',
    time: row.createdAt ? String(row.createdAt).replace('T', ' ').slice(0, 16) : ''
  }))
  return { rows, total: Number(page?.total || 0) }
}

/** 统一待办服务端真分页：只取「工单待处理提醒」规则生成的待办，total 由后端给出。 */
export async function fetchTodoPage(params: {
  current: number
  size: number
  keyword?: string
  status?: 'all' | 'waiting' | 'done'
}): Promise<{ rows: any[]; total: number }> {
  const query: Record<string, unknown> = {
    kind: 1, ruleCode: 'service.ticket.assigned',
    current: params.current, size: params.size
  }
  // 待办状态由 readAt 派生：待处理=未读、已完成=已读；未指定则全部。
  if (params.status === 'waiting') query.unreadOnly = true
  if (params.status === 'done') query.unreadOnly = false
  if (params.keyword) query.keyword = params.keyword
  const page = await get<any>('/api/settings/notices/my/page', query)
  const rows = ((page?.records || []) as any[]).map((row) => ({
    id: String(row.id || ''),
    rawId: String(row.bizId || ''),
    no: String(row.bizNo || ''),
    title: String(row.title || row.bizNo || ''),
    type: '工单待办',
    from: row.module || '服务台',
    sourceNo: String(row.bizNo || ''),
    status: row.readAt ? '已完成' : '待处理',
    due: row.createdAt ? String(row.createdAt).replace('T', ' ').slice(0, 16) : '',
    color: row.readAt ? '#2eb872' : '#2f54eb',
    link: String(row.link || ''),
    content: String(row.content || '')
  }))
  return { rows, total: Number(page?.total || 0) }
}

/** 统一待办真实计数（全部/待处理/已完成/今日生成），后端按当前账号聚合。 */
export async function fetchTodoStats(): Promise<void> {
  const stats = await safeGet<any>('/api/settings/notices/my/stats', { ruleCode: 'service.ticket.assigned' })
  if (stats) {
    todoStats.all = Number(stats.all || 0)
    todoStats.waiting = Number(stats.waiting || 0)
    todoStats.done = Number(stats.done || 0)
    todoStats.dueToday = Number(stats.dueToday || 0)
  }
}

/** 按工单 ID 取单条详情，供真分页列表点开详情/处理页时精确取数（不依赖当前页数组）。 */
export async function fetchTicketDetail(id: string): Promise<any | null> {
  const row = await safeGet<any>(`/api/service/tickets/${encodeURIComponent(id)}`)
  return row ? mapTicketRow(row) : null
}

function mapTicketRow(row: any) {
  const stored = String(row?.applicantName || '').trim()
  const accountId = String(row?.applicantId || '').trim()
  const applicant = (accountId && nameByAccount.get(accountId))
    || (stored && nameByEmpNo.get(stored.toLowerCase())) || stored || '—'
  return {
    id: row.no,
    rawId: row.id,
    title: row.title,
    service: row.itemName || row.itemCode || '—',
    cat: catOf(row.category || row.itemCode),
    status: TICKET_STATUS[row.status] || 'open',
    priority: URGENCY[row.urgency] || '普通',
    applicantId: accountId,
    applicant,
    applicantRaw: stored,
    dept: row.deptName || '—',
    org: row.orgName || row.deptName || '—',
    agent: row.handlerName || '—',
    created: row.createdAt || '',
    updated: row.updatedAt || row.createdAt || '',
    sla: row.slaText || '—',
    slaOverdue: !!row.slaOverdue,
    pct: Number(row.progress || 0),
    overdue: !!row.overdue,
    desc: row.description || '',
    kind: row.kind || 'service',
    rawStatus: row.status || '',
    rating: row.rating ? {
      by: row.rating.raterName || '发起人',
      stars: Number(row.rating.score || 0),
      comment: row.rating.comment || '',
      tags: Array.isArray(row.rating.tags) ? row.rating.tags : csv(row.rating.tags),
      time: row.rating.createdAt ? String(row.rating.createdAt).replace('T', ' ').slice(0, 16) : ''
    } : null
  }
}

/**
 * 拉取真实数据并写入设计稿同款视图的数据源。
 * 没有后端的区块（SLA 规则、跨组织协同等）保持空态，不填充演示数据。
 */
export async function bootstrapServiceData(): Promise<void> {
  // 工单接口必须显式传 view：后端默认值为 mine（只返回本人申请的工单），
  // 工单池 / 统计 / 详情需要组织范围内全量（view=all），我的工单才是 view=mine。
  // 统一待办改读配置中心「工单待处理提醒」规则生成的站内待办（kind=1）。
  // svc_todo 是三期遗留空表，没有任何写入方，不再作为数据源。
  // 工单/评价列表不再在此一次性拉全量：三个表格改服务端真分页（fetchTicketPage/fetchRatingPage），
  // 统计卡片/图表改读 overview 后端聚合。此处只加载小数据 + 概览 + 员工姓名映射。
  const [catalog, rulePage, faqPage, employees, dashboard, overviewData] = await Promise.all([
    safeGet<any>('/api/service/catalog'),
    safeGet<any>('/api/service/assignment-rules', { current: 1, size: 1000 }),
    safeGet<any>('/api/service/faqs', { current: 1, size: 1000 }),
    safeGet<any[]>('/api/contract/orgs/employees/active'),
    safeGet<any>('/api/service/tickets/dashboard'),
    safeGet<any>('/api/service/tickets/overview')
  ])
  // 统一待办改为服务端真分页 + 后端真实计数，不再一次性拉列表（旧接口 limit 被截断到 100）。
  void fetchTodoStats()
  // 我的工单角标走列表同款 view=mine（普通申请人无 dashboard 权限，overview 会 403）。
  void fetchMyTicketStat()

  if (overviewData) Object.assign(overview, overviewData)

  const numOrNull = (value: unknown): number | null =>
    value === null || value === undefined || value === '' ? null : Number(value)
  serviceStats.avgResponseMinutes = numOrNull(dashboard?.avgResponseMinutes)
  serviceStats.avgResolveHours = numOrNull(dashboard?.avgResolveHours)
  serviceStats.firstSolveRate = numOrNull(dashboard?.firstSolveRate)
  serviceStats.responseSample = Number(dashboard?.responseSample || 0)
  serviceStats.resolveSample = Number(dashboard?.resolveSample || 0)
  serviceStats.firstSolveSample = Number(dashboard?.firstSolveSample || 0)
  serviceStats.slaRate = numOrNull(dashboard?.slaRate)
  serviceStats.slaSample = Number(dashboard?.slaSample || 0)
  serviceStats.slaMet = Number(dashboard?.slaMet || 0)
  serviceStats.slaMonthRate = numOrNull(dashboard?.slaMonthRate)
  serviceStats.slaMonthSample = Number(dashboard?.slaMonthSample || 0)
  serviceStats.slaMonthMet = Number(dashboard?.slaMonthMet || 0)

  // 工单 applicantName 历史上存的是拼音账号（AccountContext.getUsername()），
  // 这里按 EHR 真相源的 accountId 反查中文姓名；查不到时保留原值，禁止展示假姓名。
  ;(employees || []).forEach((e: any) => {
    const name = String(e?.name || '').trim()
    if (!name) return
    const accountId = String(e?.id || '').trim()
    if (accountId) nameByAccount.set(accountId, name)
    const empNo = String(e?.empNo || '').trim()
    if (empNo) nameByEmpNo.set(empNo.toLowerCase(), name)
  })
  if (catalog?.items) {
    const rows = (catalog.items as any[]).map((item) => {
      const meta = parseRemark(item.remark)
      const cat = catOf(item.category || item.value)
      const theme = CAT_THEME[cat]
      return {
        id: item.value,
        cat,
        name: item.label,
        icon: theme.icon,
        color: theme.color,
        soft: theme.soft,
        desc: meta.desc || meta.description || `${item.label} · ${cat}`,
        sla: meta.sla || '按服务台 SLA 执行',
        owner: meta.owner || `${cat}组`,
        kind: meta.kind || 'service'
      }
    })
    replace(services, rows)
  }

  // 工单列表数据改由 fetchTicketPage 真分页按需加载；此处不再拉全量写入 tickets/poolTickets/myTickets。

  // 后端 list 返回分页对象 PageResult（records），不是裸数组；取 records 再映射，
  // 否则 Array.isArray 恒 false，分派规则永远空态（新增成功也看不到）。
  if (Array.isArray(rulePage?.records)) {
    replace(dispatchRules, rulePage.records.map((row: any) => {
      const itemCodes = csv(row.itemCodes)
      const deptNames = csv(row.deptNames)
      const itemText = itemCodes.length
        ? itemCodes.map((code) => services.find((s) => s.id === code)?.name || code).join('、')
        : '全部事项'
      const deptText = deptNames.length ? deptNames.join('、') : '全部部门'
      return {
        id: String(row.id || ''),
        rawId: row.id,
        rawItemCode: row.itemCode || '',
        itemCodes,
        deptNames,
        itemText,
        deptText,
        name: row.name || '未命名规则',
        when: `事项 ${itemText} · 部门 ${deptText}`,
        then: row.handlerName || '—',
        handlerOrg: row.handlerOrg || '',
        priority: Number(row.priority || 0),
        enabled: Number(row.enabled) === 1
      }
    }))
  }

  // 评价明细改由 fetchRatingPage 真分页按需加载。

  if (faqPage?.records) {
    replace(faqs, (faqPage.records as any[]).map((row) => ({
      id: row.id,
      q: row.question || '',
      a: row.answer || '',
      hits: Number(row.helpCount || 0),
      cat: row.itemCode || 'FAQ',
      // 1=常见问题（默认展示），0=长尾问题（仅顶部搜索可见）
      featured: Number(row.featured || 0)
    })))
  }

  // 统一待办列表已改为 fetchTodoPage 服务端分页，见 ServiceDesignLike.vue 的 todoList。
}
