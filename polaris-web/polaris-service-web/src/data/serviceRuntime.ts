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

/**
 * 拉取真实数据并写入设计稿同款视图的数据源。
 * 没有后端的区块（SLA 规则、跨组织协同等）保持空态，不填充演示数据。
 */
export async function bootstrapServiceData(): Promise<void> {
  // 工单接口必须显式传 view：后端默认值为 mine（只返回本人申请的工单），
  // 工单池 / 统计 / 详情需要组织范围内全量（view=all），我的工单才是 view=mine。
  // 统一待办改读配置中心「工单待处理提醒」规则生成的站内待办（kind=1）。
  // svc_todo 是三期遗留空表，没有任何写入方，不再作为数据源。
  const [catalog, ticketPage, poolPage, minePage, rulePage, ratingPage, faqPage, todoNotices, employees, dashboard] = await Promise.all([
    safeGet<any>('/api/service/catalog'),
    safeGet<any>('/api/service/tickets', { view: 'all', current: 1, size: 1000 }),
    safeGet<any>('/api/service/tickets', { view: 'pool', current: 1, size: 1000 }),
    safeGet<any>('/api/service/tickets', { view: 'mine', current: 1, size: 1000 }),
    safeGet<any>('/api/service/assignment-rules', { current: 1, size: 1000 }),
    safeGet<any>('/api/service/satisfactions', { current: 1, size: 1000 }),
    safeGet<any>('/api/service/faqs', { current: 1, size: 1000 }),
    safeGet<any[]>('/api/settings/notices/my', { kind: 1, limit: 1000 }),
    safeGet<any[]>('/api/contract/orgs/employees/active'),
    safeGet<any>('/api/service/tickets/dashboard')
  ])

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
  const nameByAccount = new Map<string, string>()
  const nameByEmpNo = new Map<string, string>()
  ;(employees || []).forEach((e: any) => {
    const name = String(e?.name || '').trim()
    if (!name) return
    const accountId = String(e?.id || '').trim()
    if (accountId) nameByAccount.set(accountId, name)
    const empNo = String(e?.empNo || '').trim()
    if (empNo) nameByEmpNo.set(empNo.toLowerCase(), name)
  })
  const applicantNameOf = (row: any): string => {
    const accountId = String(row?.applicantId || '').trim()
    const stored = String(row?.applicantName || '').trim()
    return (accountId && nameByAccount.get(accountId)) ||
      (stored && nameByEmpNo.get(stored.toLowerCase())) ||
      stored || '—'
  }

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

  const mapTicket = (row: any) => ({
    id: row.no,
    rawId: row.id,
    title: row.title,
    service: row.itemName || row.itemCode || '—',
    cat: catOf(row.category || row.itemCode),
    status: TICKET_STATUS[row.status] || 'open',
    priority: URGENCY[row.urgency] || '普通',
    applicantId: String(row.applicantId || ''),
    applicant: applicantNameOf(row),
    // 原始 applicantName 历史上是登录名（如 panjingyong），用于把系统日志里的登录名回显为中文姓名。
    applicantRaw: String(row.applicantName || ''),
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
    // 本工单评价摘要随工单接口下发：坐席无满意度列表权限也能在处理记录末尾看到发起人评价。
    rating: row.rating ? {
      by: row.rating.raterName || '发起人',
      stars: Number(row.rating.score || 0),
      comment: row.rating.comment || '',
      tags: Array.isArray(row.rating.tags) ? row.rating.tags : csv(row.rating.tags),
      time: row.rating.createdAt ? String(row.rating.createdAt).replace('T', ' ').slice(0, 16) : ''
    } : null
  })
  if (ticketPage?.records) replace(tickets, (ticketPage.records as any[]).map(mapTicket))
  if (poolPage?.records) replace(poolTickets, (poolPage.records as any[]).map(mapTicket))
  else replace(poolTickets, [])
  if (minePage?.records) replace(myTickets, (minePage.records as any[]).map(mapTicket))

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

  if (ratingPage?.records) {
    replace(ratings, (ratingPage.records as any[]).map((row) => ({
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
    })))
  }

  if (faqPage?.records) {
    replace(faqs, (faqPage.records as any[]).map((row) => ({
      id: row.id,
      q: row.question || '',
      a: row.answer || '',
      hits: Number(row.helpCount || 0),
      cat: row.itemCode || 'FAQ'
    })))
  }

  if (Array.isArray(todoNotices)) {
    // 只认配置中心「工单待处理提醒」生成的工单待办。
    // ruleCode 由 settings 通知 VO 下发；旧版本 VO 没有该字段时按 bizType 兼容。
    const assigned = todoNotices.filter((row: any) => {
      const code = String(row?.ruleCode || '')
      if (code) return code === 'service.ticket.assigned'
      return String(row?.bizType || '') === 'SERVICE_TICKET'
    })
    replace(todos, assigned.map((row: any) => ({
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
      link: String(row.link || '')
    })))
  }
}
