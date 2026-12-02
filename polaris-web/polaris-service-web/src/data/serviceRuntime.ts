// 服务台设计稿同款视图的线上数据适配层。
// 只保留设计稿需要的导出形状，数据全部来自服务台真实接口，不内置演示数据。
import { reactive } from 'vue'
import { get } from '@/api/app'

export const DESIGN_DEMO = false

export type TicketStatus = 'open' | 'progress' | 'pending' | 'rate' | 'urgent' | 'done' | 'closed'
export type ServiceCategory = 'IT 服务' | '行政服务' | 'HR 服务'

export const CATEGORY_CODE: Record<ServiceCategory, string> = {
  'IT 服务': 'IT',
  '行政服务': 'AD',
  'HR 服务': 'HR'
}

export const statusText: Record<string, string> = {
  open: '待受理', progress: '处理中', pending: '待确认', rate: '待评价',
  urgent: '紧急超时', done: '已完成', closed: '已关闭'
}
export const statusColor: Record<string, string> = {
  open: 'blue', progress: 'processing', pending: 'orange', rate: 'purple',
  urgent: 'error', done: 'success', closed: 'default'
}
export const priorityColor: Record<string, string> = {
  紧急: 'red', 高: 'orange', 中: 'blue', 低: 'default', 普通: 'default'
}

export const services = reactive<any[]>([])
export const tickets = reactive<any[]>([])
export const timeline = reactive<any[]>([])
export const agents = reactive<any[]>([])
export const slaRules = reactive<any[]>([])
export const dispatchRules = reactive<any[]>([])
export const duties = reactive<any[]>([])
export const ratings = reactive<any[]>([])
export const faqs = reactive<any[]>([])
export const crossOrg = reactive<any[]>([])
export const todos = reactive<any[]>([])

const CAT_LABEL: Record<string, ServiceCategory> = {
  IT: 'IT 服务', AD: '行政服务', HR: 'HR 服务'
}
const CAT_THEME: Record<ServiceCategory, { icon: string; color: string; soft: string }> = {
  'IT 服务': { icon: '▣', color: '#2f54eb', soft: 'rgba(47,84,235,.12)' },
  '行政服务': { icon: '▧', color: '#13a8a8', soft: 'rgba(19,168,168,.12)' },
  'HR 服务': { icon: '◷', color: '#2eb872', soft: 'rgba(46,184,114,.12)' }
}
const TICKET_STATUS: Record<string, TicketStatus> = {
  DRAFT: 'open', WAITING: 'open', PROCESSING: 'progress', RESOLVED: 'pending',
  CLOSED: 'done', REJECTED: 'closed', CANCELLED: 'closed'
}
const URGENCY: Record<string, '紧急' | '高' | '普通'> = {
  HIGH: '紧急', NORMAL: '普通', LOW: '普通'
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
  const [catalog, ticketPage, rules, dutyPage, ratingPage, faqPage, todoPage] = await Promise.all([
    safeGet<any>('/api/service/catalog'),
    safeGet<any>('/api/service/tickets', { current: 1, size: 200 }),
    safeGet<any[]>('/api/service/assignment-rules'),
    safeGet<any>('/api/service/duties', { current: 1, size: 200 }),
    safeGet<any>('/api/service/satisfactions', { current: 1, size: 200 }),
    safeGet<any>('/api/service/faqs', { current: 1, size: 200 }),
    safeGet<any>('/api/service/todos', { current: 1, size: 200 })
  ])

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
        hot: Number(meta.hot || 0),
        kind: meta.kind || 'service'
      }
    })
    replace(services, rows)
  }

  if (ticketPage?.records) {
    const rows = (ticketPage.records as any[]).map((row) => ({
      id: row.no,
      rawId: row.id,
      title: row.title,
      service: row.itemName || row.itemCode || '—',
      cat: catOf(row.category || row.itemCode),
      status: TICKET_STATUS[row.status] || 'open',
      priority: URGENCY[row.urgency] || '普通',
      applicant: row.applicantName || '—',
      dept: row.deptName || '—',
      org: row.orgName || row.deptName || '—',
      agent: row.handlerName || '—',
      created: row.createdAt || '',
      updated: row.updatedAt || row.createdAt || '',
      sla: row.slaText || '—',
      pct: Number(row.progress || 0),
      overdue: !!row.overdue,
      desc: row.description || '',
      kind: row.kind || 'service'
    }))
    replace(tickets, rows)
  }

  if (Array.isArray(rules)) {
    replace(dispatchRules, rules.map((row) => {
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

  if (dutyPage?.records) {
    const groups = new Map<string, any>()
    for (const row of dutyPage.records as any[]) {
      const group = row.teamName || '默认值班组'
      if (!groups.has(group)) groups.set(group, { group, rawId: row.id, dutyDate: row.dutyDate, handlerName: row.handlerName, backupName: row.backupName, mon: '—', tue: '—', wed: '—', thu: '—', fri: '—', sat: '—', sun: '—' })
      const day = String(row.dutyDate || '').slice(-2)
      const idx = Number(day) - 1
      const key = ['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun'][idx]
      if (key) groups.get(group)[key] = row.handlerName || '—'
    }
    replace(duties, Array.from(groups.values()))
  }

  if (ratingPage?.records) {
    replace(ratings, (ratingPage.records as any[]).map((row) => ({
      ticket: row.ticketNo || '',
      title: row.ticketTitle || row.ticketNo || '',
      by: row.raterName || '—',
      stars: Number(row.score || 0),
      comment: row.comment || '',
      agent: row.handlerName || '—',
      time: row.createdAt || ''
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

  if (todoPage?.records) {
    replace(todos, (todoPage.records as any[]).map((row) => ({
      id: row.no || String(row.id),
      title: row.title || '',
      type: row.source || '待办',
      from: row.sourceLabel || row.source || '北极星驿',
      status: row.status === 'WAITING' ? '待处理' : '已完成',
      due: row.dueDate || '',
      color: row.status === 'WAITING' ? '#2f54eb' : '#2eb872'
    })))
  }
}
