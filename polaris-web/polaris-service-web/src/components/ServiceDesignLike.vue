<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { UserOutlined } from '@ant-design/icons-vue'
import EntityPickerModal, { type PickerColumn, type PickerLoadParams, type PickerResult, type PickerRow } from '@shared/components/EntityPickerModal.vue'
import {
  services, tickets, timeline, agents, slaRules, dispatchRules,
  duties, ratings, faqs, crossOrg, todos, statusText, statusColor, priorityColor,
  CATEGORY_CODE, bootstrapServiceData, type ServiceCategory
} from '@/data/serviceRuntime'
import { get, post, put } from '@/api/app'
import { useUserStore } from '@/stores/user'
import { clientList } from '@/utils/table'

const props = defineProps<{ section: string }>()
const emit = defineEmits<{ (e: 'navigate', section: string): void }>()

const go = (s: string) => emit('navigate', s)

const lifeSteps = ['提交', '受理', '处理中', '待确认', '待评价', '已完成']
const lifeColors = ['#2f54eb', '#e8a33d', '#2f54eb', '#e8a33d', '#7c5cff', '#2eb872']
const lifeOf = (current: number) => lifeSteps.map((label, i) => ({
  label, done: i < current, active: i === current, color: lifeColors[i]
}))
const lifecycle = lifeOf(2)

const catalogCat = ref('全部服务')
const catalogKeyword = ref('')
const filteredServices = computed(() => services.filter((s) =>
  (catalogCat.value === '全部服务' || s.cat === catalogCat.value) &&
  (!catalogKeyword.value || s.name.includes(catalogKeyword.value) || s.id.includes(catalogKeyword.value))
))
const submitForm = reactive({
  cat: 'IT 服务' as ServiceCategory, service: 'IT-01',
  title: '', priority: '高', expect: '',
  applicant: '', org: '', desc: ''
})
// 服务分类 → 服务事项联动：按所选分类的字典编码前缀过滤事项
const serviceOptionsByCat = computed(() => {
  const prefix = CATEGORY_CODE[submitForm.cat] + '-'
  return services.filter((s) => s.id.startsWith(prefix)).map((s) => ({ value: s.id, label: s.name }))
})
const selectedService = computed(() => services.find((s) => s.id === submitForm.service))
const serviceName = computed(() => selectedService.value?.name || '')
const ownerGroup = computed(() => ({
  'IT 服务': 'IT 服务组', '行政服务': '行政服务组', 'HR 服务': 'HR 服务组'
}[submitForm.cat] || '服务台坐席组'))
const recommendedFaqs = computed(() => {
  const prefix = CATEGORY_CODE[submitForm.cat] + '-'
  return faqs.filter((f) => {
    const code = String(f.cat || '')
    return code === submitForm.service || code.startsWith(prefix)
  }).slice(0, 3)
})
watch(() => submitForm.cat, () => {
  const options = serviceOptionsByCat.value
  if (!options.some((o) => o.value === submitForm.service)) {
    submitForm.service = options[0]?.value || ''
  }
})
const myTab = ref('all')
const poolTab = ref('open')
const myTabs = computed(() => [
  { key: 'all', label: `全部 ${real.value.all}` },
  { key: 'progress', label: `处理中 ${real.value.progress}` },
  { key: 'pending', label: `待确认 ${real.value.pending}` },
  { key: 'done', label: `已完成 ${real.value.done}` }
])
const poolTabs = computed(() => [
  { key: 'open', label: `待认领 ${real.value.open}` },
  { key: 'progress', label: `我处理中 ${real.value.progress}` },
  { key: 'all', label: `全部工单 ${real.value.all}` },
  { key: 'urgent', label: `超时预警 ${real.value.urgent}` }
])
// ---------- 各列表：客户端搜索 + 分页（与线上管理列表同口径）----------
const myTicketList = clientList(() => tickets, r => [r.id, r.title, r.cat, r.applicant, r.org, r.agent, r.status])
const poolList = clientList(() => tickets, r => [r.id, r.title, r.cat, r.applicant, r.org, r.agent, r.priority])
const slaList = clientList(() => slaRules, r => [r.id, r.service, r.level, r.escalate, r.enabled ? '已启用' : '已停用'])
const catalogCfgList = clientList(() => services, r => [r.id, r.name, r.cat, r.sla, r.owner])
const dispatchList = clientList(() => dispatchRules, r => [r.name, r.itemText, r.deptText, r.then, r.enabled ? '生效中' : '停用'])
const dutyList = clientList(() => duties, r => [r.group, r.mon, r.tue, r.wed, r.thu, r.fri, r.sat, r.sun])
const ratingList = clientList(() => ratings, r => [r.ticket, r.title, r.by, r.comment, r.agent])
const knowledgeList = clientList(() => tickets.filter((t) => ['rate', 'done', 'closed'].includes(t.status)).slice(0, 6), r => [r.id, r.title, r.service, r.agent])
const qualityList = clientList(() => qualityRows, r => r.map(String))
const crossOrgList = clientList(() => crossOrg, r => [r.id, r.title, r.from, r.to, r.owner, r.status])
const todoList = clientList(() => todos, r => [r.id, r.title, r.type, r.from, r.status])
const slaEnabled = reactive<Record<string, boolean>>(Object.fromEntries(slaRules.map((r) => [r.id, r.enabled])))
const catalogCfgEnabled = reactive<Record<string, boolean>>(Object.fromEntries(services.map((s) => [s.id, true])))
const faqKeyword = ref('')
const filteredFaqs = computed(() => faqs.filter((f) => !faqKeyword.value || f.q.includes(faqKeyword.value) || f.a.includes(faqKeyword.value)))

const catOptions = ['IT 服务', '行政服务', 'HR 服务'].map((v) => ({ value: v, label: v }))
const prOptions = ['紧急', '高', '中', '低'].map((v) => ({ value: v, label: v }))
// 期望完成时间：按优先级累计“工作小时”，不跨午休/下班/周末简单加时钟。
const PRIORITY_WORK_HOURS: Record<string, number> = { 紧急: 1, 高: 2, 中: 4, 低: 8 }
const WORK_START_MIN = 9 * 60
const WORK_END_MIN = 18 * 60
const LUNCH_START_MIN = 12 * 60
const LUNCH_END_MIN = 13 * 60 + 30
const expectTouched = ref(false)

function pad2(n: number) { return String(n).padStart(2, '0') }
function formatDateTime(d: Date) {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}
function addWorkingHours(start: Date, hours: number): Date {
  let remain = Math.max(0, Number(hours) || 0) * 60
  const cur = new Date(start.getTime())
  while (remain > 0) {
    const day = cur.getDay()
    if (day === 0 || day === 6) {
      cur.setDate(cur.getDate() + 1); cur.setHours(9, 0, 0, 0); continue
    }
    const mins = cur.getHours() * 60 + cur.getMinutes()
    if (mins < WORK_START_MIN) { cur.setHours(9, 0, 0, 0); continue }
    if (mins >= WORK_END_MIN) { cur.setDate(cur.getDate() + 1); cur.setHours(9, 0, 0, 0); continue }
    if (mins >= LUNCH_START_MIN && mins < LUNCH_END_MIN) { cur.setHours(13, 30, 0, 0); continue }
    const segmentEnd = mins < LUNCH_START_MIN ? LUNCH_START_MIN : WORK_END_MIN
    const available = segmentEnd - mins
    if (remain <= available) { cur.setMinutes(cur.getMinutes() + remain); return cur }
    remain -= available
    if (segmentEnd === LUNCH_START_MIN) cur.setHours(13, 30, 0, 0)
    else { cur.setDate(cur.getDate() + 1); cur.setHours(9, 0, 0, 0) }
  }
  return cur
}
function recalcExpect() {
  expectTouched.value = false
  submitForm.expect = formatDateTime(addWorkingHours(new Date(), PRIORITY_WORK_HOURS[submitForm.priority] ?? 8))
}
watch(() => submitForm.priority, () => { if (!expectTouched.value) recalcExpect() })
recalcExpect()
const noticeList: string[][] = []
const hotSearch: Array<[string, number]> = []
const scoreDist: Array<[number, number, string]> = []
const groupScore: Array<[string, number]> = []
const deptRank: Array<[string, number]> = []
const qualityRows: string[][] = []

const ticketCols = [
  { title: '工单号', dataIndex: 'id', width: 165 },
  { title: '标题', dataIndex: 'title', width: 250 },
  { title: '分类', dataIndex: 'cat', width: 88 },
  { title: '状态', dataIndex: 'status', width: 100 },
  { title: '优先级', dataIndex: 'priority', width: 82 },
  { title: '申请人', dataIndex: 'applicant', width: 88 },
  { title: '组织', dataIndex: 'org', width: 190 },
  { title: '坐席', dataIndex: 'agent', width: 84 },
  { title: 'SLA', dataIndex: 'sla', width: 140 }
]
const poolCols = [...ticketCols, { title: '操作', key: 'action', width: 220, fixed: 'right' as const }]
const myCols = [...ticketCols, { title: '操作', key: 'action', width: 90, fixed: 'right' as const }]
const scrollCfg = { x: 1420 }

/** 设计视图统计一律由真实接口数据派生，没有数据源的指标显示「—」，不展示设计稿演示数字 */
const real = computed(() => {
  const count = (status: string) => tickets.filter((t) => t.status === status).length
  const today = new Date().toISOString().slice(0, 10)
  const totalStars = ratings.reduce((sum, r) => sum + Number(r.stars || 0), 0)
  return {
    all: tickets.length,
    open: count('open'),
    progress: count('progress'),
    pending: count('pending'),
    done: count('done'),
    urgent: tickets.filter((t) => t.status === 'urgent' || t.overdue).length,
    closed: count('closed'),
    today: tickets.filter((t) => String(t.created || '').startsWith(today)).length,
    services: services.length,
    rules: dispatchRules.length,
    duties: duties.length,
    ratings: ratings.length,
    faqs: faqs.length,
    todos: todos.length,
    sla: slaRules.length,
    cross: crossOrg.length,
    score: ratings.length ? (totalStars / ratings.length).toFixed(1) : '—',
    none: '—'
  }
})

// ---------- 设计视图按钮接真实后端 ----------
const store = useUserStore()
const currentTicketId = ref('')
const EMPTY_TICKET = {
  id: '', rawId: '', title: '', status: 'open', priority: '普通', applicant: '', dept: '', org: '',
  agent: '', sla: '—', desc: '', service: '', cat: '', created: '', updated: ''
}
const currentTicket = computed(() => tickets.find((t) => t.id === currentTicketId.value) || tickets[0] || EMPTY_TICKET)
const ticketIdOf = (row: any) => String(row?.rawId || row?.id || '')

// 人员字段只存姓名；所属组织由所选人员的 EHR 部门自动带出、只读不可改
type PersonPickerField = 'applicant' | 'assign' | 'reassign' | 'rule' | 'duty' | 'backup'
const personPickerOpen = ref(false)
const personPickerField = ref<PersonPickerField>('applicant')
const personPickerTitle = computed(() => ({
  applicant: '选择申请人', assign: '选择处理人', reassign: '选择新的处理人',
  rule: '选择处理人', duty: '选择值班人', backup: '选择备份人'
}[personPickerField.value]))
const personColumns: PickerColumn[] = [
  { title: '姓名', dataIndex: 'name', width: 110 },
  { title: '工号', dataIndex: 'empNo', width: 130 },
  { title: '所在部门', dataIndex: 'orgName', ellipsis: true }
]
const orgNodes = ref<Array<{ id: string; name: string; code?: string }>>([])
const orgNameOf = (orgId?: string) => orgId ? (orgNodes.value.find((n) => n.id === orgId)?.name || '') : ''
async function ensureOrgNodes() {
  if (orgNodes.value.length) return
  try {
    orgNodes.value = await get<Array<{ id: string; name: string; code?: string }>>('/api/contract/orgs/tree') || []
  } catch { orgNodes.value = [] }
}
async function loadPersonPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    await ensureOrgNodes()
    const all = await get<Array<{ name: string; empNo: string; orgId: string }>>('/api/contract/orgs/employees/active') || []
    const kw = params.keyword.trim().toLowerCase()
    const filtered = all.filter((e) => !kw || e.name.toLowerCase().includes(kw) || (e.empNo || '').toLowerCase().includes(kw))
    const start = (params.page - 1) * params.size
    return {
      records: filtered.slice(start, start + params.size).map((e) => ({
        name: e.name, empNo: e.empNo, orgName: orgNameOf(e.orgId), orgId: e.orgId
      })),
      total: filtered.length
    }
  } catch { return { records: [], total: 0 } }
}
function openPersonPicker(field: PersonPickerField) {
  personPickerField.value = field
  personPickerOpen.value = true
}
function onPersonPicked(row: PickerRow) {
  const name = row.name || ''
  switch (personPickerField.value) {
    case 'applicant':
      submitForm.applicant = name
      submitForm.org = row.orgName || ''
      break
    case 'assign': assignForm.handlerName = name; break
    case 'reassign': reassignForm.handlerName = name; break
    case 'rule':
      ruleForm.handlerName = name
      ruleForm.handlerOrg = row.orgName || ''
      break
    case 'duty': dutyForm.handlerName = name; break
    case 'backup': dutyForm.backupName = name; break
  }
  personPickerOpen.value = false
}
async function initApplicantDefault() {
  submitForm.applicant = store.displayName || ''
  try {
    await ensureOrgNodes()
    const all = await get<Array<{ name: string; empNo: string; orgId: string }>>('/api/contract/orgs/employees/active') || []
    const me = all.find((e) => e.name === store.displayName || e.empNo === store.username)
    if (me) submitForm.org = orgNameOf(me.orgId)
  } catch { submitForm.org = '' }
}
onMounted(() => { void initApplicantDefault() })

function openTicket(id: string, section: string) {
  currentTicketId.value = id
  go(section)
}

async function run(action: () => Promise<unknown>, ok: string, shouldRefresh = true): Promise<boolean> {
  try {
    await action()
    if (ok) message.success(ok)
    if (shouldRefresh) await bootstrapServiceData()
    return true
  } catch (e: any) {
    message.error(e?.message || '操作失败')
    return false
  }
}

function exportCsv(filename: string, rows: any[], columns: Array<{ title: string; dataIndex?: string; key?: string }>) {
  const keys = columns.filter((c) => c.dataIndex).map((c) => c.dataIndex as string)
  const head = keys.map((k) => columns.find((c) => c.dataIndex === k)?.title || k).join(',')
  const body = rows.map((r) => keys.map((k) => `"${String(r[k] ?? '').replace(/"/g, '""')}"`).join(',')).join('\n')
  const blob = new Blob(['\ufeff' + head + '\n' + body], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

function urgencyOf(priority: string): string {
  if (priority === '紧急' || priority === '高') return 'HIGH'
  if (priority === '中') return 'NORMAL'
  return 'LOW'
}

function ticketPayload() {
  const svc = services.find((s) => s.id === submitForm.service)
  return {
    title: submitForm.title,
    category: CATEGORY_CODE[submitForm.cat],
    itemCode: submitForm.service,
    itemName: svc?.name || submitForm.service,
    kind: svc?.kind || 'service',
    urgency: urgencyOf(submitForm.priority),
    description: submitForm.desc,
    deptName: submitForm.org,
    orgCode: '',
    expectDate: submitForm.expect ? submitForm.expect.slice(0, 10) : undefined,
    sourceNo: ''
  }
}

async function saveDraft() {
  await run(() => post('/api/service/tickets', ticketPayload()), '草稿已保存')
}

async function submitTicket() {
  const ok = await run(async () => {
    const saved = await post<{ id: string; no: string }>('/api/service/tickets', ticketPayload())
    if (saved?.id) await post(`/api/service/tickets/${saved.id}/submit`)
  }, '', false)
  if (!ok) return
  message.success('工单已提交并进入后续流程')
  await bootstrapServiceData()
  go('my-tickets')
}

async function claimTicket(row: any) {
  await run(() => post(`/api/service/tickets/${ticketIdOf(row)}/claim`, {
    handlerName: store.displayName || '', note: '工单池认领'
  }), `工单 ${row.id} 已认领`)
}

async function confirmTicket(row: any) {
  await run(() => post(`/api/service/tickets/${ticketIdOf(row)}/close`, { note: '申请人确认完成' }), '工单已确认完成')
}

async function urgeTicket(row: any) {
  await run(() => post(`/api/service/tickets/${ticketIdOf(row)}/urge`, { note: '申请人催办' }), '催单提醒已发送')
}

async function resolveTicket() {
  await run(() => post(`/api/service/tickets/${ticketIdOf(currentTicket.value)}/resolve`, { note: '处理完成，等待申请人确认' }),
    '工单已标记为已解决，等待申请人确认')
}

const ratingOpen = ref(false)
const ratingForm = reactive({ ticket: '', score: 5, comment: '' })
function openRating(ticketNo?: string) {
  ratingForm.ticket = ticketNo || currentTicket.value.id
  ratingForm.score = 5
  ratingForm.comment = ''
  ratingOpen.value = true
}
async function saveRating() {
  const row = tickets.find((t) => t.id === ratingForm.ticket) || currentTicket.value
  const ticketId = Number(ticketIdOf(row))
  if (!ticketId) { message.error('未找到对应工单'); return }
  const ok = await run(() => post('/api/service/satisfactions', {
    ticketId, score: ratingForm.score, comment: ratingForm.comment, raterName: store.displayName || ''
  }), '评价已提交')
  if (ok) ratingOpen.value = false
}

const assignOpen = ref(false)
const assignForm = reactive({ ids: [] as string[], handlerName: '', note: '' })
function openAssign(ids: string[]) {
  assignForm.ids = ids.map(ticketIdOf).filter(Boolean)
  assignForm.handlerName = ''
  assignForm.note = ''
  assignOpen.value = true
}
async function doAssign() {
  const ok = await run(() => post('/api/service/tickets/batch-assign', {
    ticketIds: assignForm.ids, handlerName: assignForm.handlerName, note: assignForm.note
  }), '派单成功')
  if (ok) assignOpen.value = false
}

const reassignOpen = ref(false)
const reassignForm = reactive({ id: '', handlerName: '', note: '' })
function openReassign(row?: any) {
  reassignForm.id = ticketIdOf(row || currentTicket.value)
  reassignForm.handlerName = ''
  reassignForm.note = ''
  reassignOpen.value = true
}
async function doReassign() {
  const ok = await run(() => post(`/api/service/tickets/${reassignForm.id}/reassign`, {
    handlerName: reassignForm.handlerName, note: reassignForm.note
  }), '工单已转派')
  if (ok) reassignOpen.value = false
}

const noteOpen = ref(false)
const noteForm = reactive({ id: '', note: '', internalNote: '' })
function openNote(row?: any) {
  noteForm.id = ticketIdOf(row || currentTicket.value)
  noteForm.note = ''
  noteOpen.value = true
}
async function saveNote() {
  const ok = await run(() => post(`/api/service/tickets/${noteForm.id}/notes`, { note: noteForm.note }), '处理记录已追加')
  if (ok) noteOpen.value = false
}

const collabOpen = ref(false)
const collabForm = reactive({ title: '', note: '' })
function openCollab() {
  collabForm.title = currentTicket.value.id ? `协同：${currentTicket.value.title}` : ''
  collabForm.note = ''
  collabOpen.value = true
}
async function doCollab() {
  const ok = await run(() => post('/api/service/tickets', {
    title: collabForm.title,
    category: CATEGORY_CODE[submitForm.cat],
    itemCode: submitForm.service || services[0]?.id || '',
    itemName: serviceName.value || '跨组织协同',
    kind: 'COLLAB',
    urgency: 'NORMAL',
    description: collabForm.note,
    deptName: submitForm.org,
    orgCode: '',
    sourceNo: currentTicket.value.id
  }), '协同工单已创建')
  if (ok) collabOpen.value = false
}

const faqOpen = ref(false)
const faqForm = reactive({ question: '', answer: '' })
function openFaq(question?: string) {
  faqForm.question = question || ''
  faqForm.answer = ''
  faqOpen.value = true
}
async function saveFaq() {
  const ok = await run(() => post('/api/service/faqs', {
    question: faqForm.question, answer: faqForm.answer,
    itemCode: submitForm.service || 'FAQ', helpCount: 0, enabled: 1
  }), '知识草稿已保存')
  if (ok) faqOpen.value = false
}
async function helpFaq(row: any) {
  await run(() => put(`/api/service/faqs/${row.id}`, {
    question: row.q, answer: row.a, itemCode: row.cat, helpCount: Number(row.hits || 0) + 1, enabled: 1
  }), '感谢反馈')
}

const ruleOpen = ref(false)
const ruleForm = reactive({
  id: '', name: '', itemCodes: [] as string[], deptNames: '', priority: 1,
  handlerName: '', handlerOrg: '', enabled: 1
})
const serviceTypeOptions = computed(() => services.map((s) => ({ value: String(s.id), label: String(s.name || s.id) })))
function csvOf(value: any): string[] {
  if (Array.isArray(value)) return value.map((v) => String(v || '').trim()).filter(Boolean)
  return String(value || '').split(',').map((v) => v.trim()).filter(Boolean)
}
function openRule(row?: any) {
  ruleForm.id = ticketIdOf(row)
  ruleForm.name = row?.name || ''
  ruleForm.itemCodes = row?.itemCodes?.length ? [...row.itemCodes] : (row?.rawItemCode ? [row.rawItemCode] : [])
  ruleForm.deptNames = row?.deptNames?.length ? row.deptNames.join(',') : ''
  ruleForm.priority = Number(row?.priority || 1)
  ruleForm.handlerName = row?.then && row.then !== '—' ? row.then : ''
  ruleForm.handlerOrg = row?.handlerOrg || ''
  ruleForm.enabled = row?.enabled ? 1 : 0
  ruleOpen.value = true
}
function rulePayload() {
  return {
    name: ruleForm.name,
    itemCodes: ruleForm.itemCodes,
    deptNames: csvOf(ruleForm.deptNames),
    priority: ruleForm.priority,
    handlerName: ruleForm.handlerName,
    handlerOrg: ruleForm.handlerOrg,
    enabled: ruleForm.enabled,
    orgCode: ''
  }
}
async function saveRule() {
  if (!ruleForm.itemCodes.length) { message.warning('请选择负责事项'); return }
  if (!ruleForm.deptNames.trim()) { message.warning('请选择负责部门'); return }
  if (!ruleForm.handlerName) { message.warning('请选择处理人'); return }
  const ok = await run(() => ruleForm.id
    ? put(`/api/service/assignment-rules/${ruleForm.id}`, rulePayload())
    : post('/api/service/assignment-rules', rulePayload()), '分派规则已保存')
  if (ok) ruleOpen.value = false
}
async function toggleRule(row: any) {
  await run(() => put(`/api/service/assignment-rules/${ticketIdOf(row)}`, {
    name: row.name, itemCodes: row.itemCodes || [], deptNames: row.deptNames || [],
    priority: Number(row.priority || 1),
    handlerName: row.then === '—' ? '' : row.then, handlerOrg: row.handlerOrg || '',
    enabled: row.enabled ? 0 : 1, orgCode: ''
  }), row.enabled ? '规则已停用' : '规则已启用')
}

const dutyOpen = ref(false)
const dutyForm = reactive({ id: '', dutyDate: '', handlerName: '', backupName: '', teamName: '' })
function openDuty(row?: any) {
  dutyForm.id = ticketIdOf(row)
  dutyForm.dutyDate = row?.dutyDate || new Date().toISOString().slice(0, 10)
  dutyForm.handlerName = row?.handlerName || ''
  dutyForm.backupName = row?.backupName || ''
  dutyForm.teamName = row?.group || ''
  dutyOpen.value = true
}
async function saveDuty() {
  const payload = {
    dutyDate: dutyForm.dutyDate, handlerName: dutyForm.handlerName,
    backupName: dutyForm.backupName, teamName: dutyForm.teamName, orgCode: ''
  }
  const ok = await run(() => dutyForm.id
    ? put(`/api/service/duties/${dutyForm.id}`, payload)
    : post('/api/service/duties', payload), '值班安排已保存')
  if (ok) dutyOpen.value = false
}

const personPickerValue = computed<string | null>(() => ({
  applicant: submitForm.applicant, assign: assignForm.handlerName, reassign: reassignForm.handlerName,
  rule: ruleForm.handlerName, duty: dutyForm.handlerName, backup: dutyForm.backupName
}[personPickerField.value]))

const orgPickerOpen = ref(false)
const orgPickerColumns: PickerColumn[] = [
  { title: '部门名称', dataIndex: 'name', ellipsis: true },
  { title: '组织编码', dataIndex: 'code', width: 160 }
]
const orgPickerValue = computed<string[]>(() => csvOf(ruleForm.deptNames))
async function loadOrgPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    await ensureOrgNodes()
    const kw = params.keyword.trim().toLowerCase()
    const all = orgNodes.value
      .filter((n) => !kw || n.name.toLowerCase().includes(kw) || String(n.code || '').toLowerCase().includes(kw))
      .map((n) => ({ code: n.code || n.id, name: n.name }))
    const start = (params.page - 1) * params.size
    return { records: all.slice(start, start + params.size), total: all.length }
  } catch { return { records: [], total: 0 } }
}
function onOrgsPicked(rows: PickerRow[]) {
  ruleForm.deptNames = rows.map((r) => String(r.name || '')).filter(Boolean).join(',')
  orgPickerOpen.value = false
}
</script>

<template>
  <div class="ft-page sd-design">
    <!-- ============ 工作台 ============ -->
    <template v-if="props.section === 'dashboard'">
      <section class="ft-scroll sd-fill">
        <div class="sd-welcome">
          <div style="flex:1;min-width:260px">
            <div class="sd-eyebrow">WEDNESDAY · 2026-12-02</div>
            <div class="sd-welcome-hi">上午好，{{ store.displayName || '同事' }}</div>
            <div class="sd-desc">您有 <b style="color:var(--brand)">{{ real.todos }}</b> 项待办需要处理，欢迎使用服务台自助解决常见问题。</div>
          </div>
          <a-space wrap>
            <a-button type="primary" @click="go('submit')">＋ 提交工单</a-button>
            <a-button @click="go('catalog')">▦ 我要报修 / 咨询</a-button>
            <a-button @click="go('my-tickets')">▤ 我的工单</a-button>
            <a-button @click="go('faq')">◇ 知识自助</a-button>
          </a-space>
        </div>
        <div class="sd-stats">
          <div class="sd-stat clickable" @click="go('ticket-pool')"><span class="sd-stat-label">待我处理</span><strong class="sd-stat-value">{{ real.open }}<span>单</span></strong><span class="sd-stat-foot">待受理工单</span></div>
          <div class="sd-stat clickable" @click="go('my-tickets')"><span class="sd-stat-label">今日新增</span><strong class="sd-stat-value">{{ real.today }}<span>单</span></strong><span class="sd-stat-foot">今日新增工单</span></div>
          <div class="sd-stat clickable" @click="go('basic-stats')"><span class="sd-stat-label">平均响应</span><strong class="sd-stat-value">{{ real.none }}<span>分钟</span></strong><span class="sd-stat-foot">暂无响应时长统计</span></div>
          <div class="sd-stat clickable" @click="go('reports')"><span class="sd-stat-label">SLA 达标率</span><strong class="sd-stat-value">{{ real.none }}<span>%</span></strong><span class="sd-stat-foot">暂无 SLA 统计</span></div>
        </div>
        <div class="sd-grid-2-1 sd-mt">
          <a-card title="我的待办" size="small" class="sd-todo-card">
            <template #extra><a-space :size="4"><a-button type="link" size="small" @click="bootstrapServiceData">刷新</a-button><a-button type="link" size="small" @click="go('ticket-pool')">进入工单池 →</a-button></a-space></template>
            <a-table :columns="ticketCols.slice(0, 5)" :data-source="tickets.slice(0, 3)" :pagination="false" size="small" row-key="id">
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'id'"><a class="sd-link" @click="openTicket(record.id, 'ticket-detail')">{{ record.id }}</a></template>
                <template v-else-if="column.dataIndex === 'title'"><span class="cell-ellipsis">{{ record.title }}</span></template>
                <template v-else-if="column.dataIndex === 'status'"><a-tag :color="statusColor[record.status]">{{ statusText[record.status] }}</a-tag></template>
                <template v-else-if="column.dataIndex === 'sla'"><span :style="{ color: record.overdue ? 'var(--st-urgent)' : 'var(--st-done)' }">◷ {{ record.sla }}</span></template>
              </template>
            </a-table>
          </a-card>
          <div class="sd-stack">
            <a-card title="服务公告" size="small">
              <template #extra><a-tag>3 条</a-tag></template>
              <div class="sd-list"><div v-for="n in noticeList" :key="n[0]" class="sd-list-item">
                <div class="sd-cell-main">{{ n[0] }}</div><div class="sd-cell-sub">{{ n[1] }}</div></div></div>
            </a-card>
            <a-card title="热门知识" size="small">
              <template #extra><a-button type="link" size="small" @click="go('faq')">全部 →</a-button></template>
              <div class="sd-list"><div v-for="(f, i) in faqs.slice(0, 4)" :key="f.q" class="sd-list-row">
                <span class="sd-mono sd-faint">0{{ i + 1 }}</span><span class="sd-ellipsis">{{ f.q }}</span><span class="sd-mono sd-muted">{{ f.hits }}</span>
              </div></div>
            </a-card>
          </div>
        </div>
        <a-card title="工单生命周期" size="small" class="sd-mt">
          <template #extra><span class="sd-desc">状态贯穿列表与详情 · 以 SD-20261201-0187 为例</span></template>
          <div class="sd-lifecycle"><template v-for="(s, i) in lifecycle" :key="s.label">
            <div class="sd-life-step" :class="{ done: s.done, active: s.active }">
              <span class="sd-life-dot" :style="{ background: s.done || s.active ? s.color : 'var(--border)' }">{{ s.done ? '✓' : i + 1 }}</span>
              <span class="sd-life-label">{{ s.label }}</span></div>
            <div v-if="i < lifeSteps.length - 1" class="sd-life-line" :style="{ background: s.done ? '#2f54eb' : 'var(--border)' }" />
          </template></div>
        </a-card>
      </section>
    </template>

    <!-- ============ 服务目录 ============ -->
    <template v-else-if="props.section === 'catalog'">
      <section class="ft-scroll">
        <a-card size="small">
          <a-tabs class="seg-tabs" v-model:activeKey="catalogCat">
            <a-tab-pane v-for="c in ['全部服务', 'IT 服务', '行政服务', 'HR 服务']" :key="c" :tab="c" />
          </a-tabs>
          <div class="sd-toolbar">
            <a-input v-model:value="catalogKeyword" placeholder="搜索服务事项，如 VPN、报销、权限" style="width:280px" allow-clear />
            <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><span class="sd-desc">共 <b>{{ filteredServices.length }}</b> 项服务</span><a-button type="primary" @click="go('submit')">✎ 提交工单</a-button>
          </div>
          <div class="sd-catalog-grid">
            <div v-for="s in filteredServices" :key="s.id" class="sd-catalog-card" @click="go('submit')">
              <div class="sd-cat-ico" :style="{ color: s.color, background: s.soft }">{{ s.icon }}</div>
              <div class="sd-cat-name">{{ s.name }}</div>
              <div class="sd-cat-desc">{{ s.desc }}</div>
              <div class="sd-cat-meta"><a-tag>{{ s.id }}</a-tag><span>月均 <b>{{ s.hot }}</b> 单</span></div>
              <div class="sd-cat-meta" style="border:0">
                <a-tag :color="s.cat === 'IT 服务' ? 'blue' : s.cat === '行政服务' ? 'cyan' : 'green'">{{ s.cat }}</a-tag><span style="color:var(--muted)">→</span>
              </div>
            </div>
          </div>
        </a-card>
      </section>
    </template>

    <!-- ============ 提交工单 ============ -->
    <template v-else-if="props.section === 'submit'">
      <section class="ft-head sd-page-head">
        <span class="grow" /><a-button @click="go('catalog')">← 返回服务目录</a-button>
      </section>
      <section class="ft-scroll">
        <a-steps :current="1" size="small" class="sd-mt"><a-step title="选择服务" /><a-step title="填写详情" /><a-step title="确认提交" /></a-steps>
        <div class="sd-grid-2-1 sd-mt">
          <a-card title="工单信息" size="small">
            <a-form layout="vertical">
              <div class="sd-form-grid">
                <a-form-item label="服务分类" required><a-select v-model:value="submitForm.cat" :options="catOptions" /></a-form-item>
                <a-form-item label="服务事项" required>
                  <a-select v-model:value="submitForm.service" :options="serviceOptionsByCat" :placeholder="`请先选择服务分类`" />
                  <div class="sd-hint">随服务分类联动 · 字典编码 {{ CATEGORY_CODE[submitForm.cat] }}-XX</div>
                </a-form-item>
                <a-form-item label="工单标题" required class="sd-full">
                  <a-input v-model:value="submitForm.title" placeholder="一句话描述问题，例如：工位电脑频繁蓝屏，无法进入系统" />
                </a-form-item>
                <a-form-item label="优先级" required>
                  <a-select v-model:value="submitForm.priority" :options="prOptions" />
                  <div class="sd-hint">紧急工单直达组长并触发 SLA 预警</div>
                </a-form-item>
                <a-form-item label="期望完成时间">
                  <a-date-picker v-model:value="submitForm.expect" show-time format="YYYY-MM-DD HH:mm"
                                 value-format="YYYY-MM-DD HH:mm" allow-clear style="width:100%"
                                 placeholder="可选，留空按优先级自动计算" @change="expectTouched = !!submitForm.expect" />
                </a-form-item>
                <a-form-item label="申请人">
                  <a-input v-model:value="submitForm.applicant" readonly class="pick-input" placeholder="点击选择人员" @click="openPersonPicker('applicant')">
                    <template #suffix><UserOutlined class="pick-icon" /></template>
                  </a-input>
                </a-form-item>
                <a-form-item label="所属组织"><a-input v-model:value="submitForm.org" readonly placeholder="选择申请人后自动带出，不可修改" /></a-form-item>
                <a-form-item label="问题描述" required class="sd-full">
                  <a-textarea v-model:value="submitForm.desc" :rows="4"
                              placeholder="请写明发生时间、错误码、已尝试的操作及影响范围，便于坐席快速定位" />
                </a-form-item>
                <a-form-item label="附件" class="sd-full">
                  <a-upload-dragger><p class="sd-upload-hint">＋ 点击或拖拽上传截图 / 日志（png、jpg、pdf、zip，单文件 ≤ 20MB）</p></a-upload-dragger>
                </a-form-item>
              </div>
            </a-form>
            <div class="sd-form-foot">
              <a-button @click="saveDraft">保存草稿</a-button>
              <a-button type="primary" @click="submitTicket">提交工单 →</a-button>
            </div>
          </a-card>
          <div class="sd-stack">
            <a-card title="相关知识推荐" size="small" class="sd-reco-card">
              <template #extra><a-tag color="blue">智能匹配</a-tag></template>
              <div class="sd-callout">根据「{{ serviceName }}」（{{ submitForm.service }}）自动匹配以下知识，或可先自助解决。</div>
              <div v-if="recommendedFaqs.length" class="sd-list sd-mt"><div v-for="f in recommendedFaqs" :key="f.q" class="sd-kb-item" @click="go('faq')">
                <div class="sd-cell-main">{{ f.q }}</div><div class="sd-cell-sub">{{ f.cat }} · {{ f.hits }} 次浏览</div></div></div>
              <div v-else class="sd-cell-sub sd-mt">暂无匹配知识，可提交工单由坐席解答</div>
            </a-card>
            <a-card title="服务承诺" size="small">
              <div class="sd-kv"><span class="sd-muted">响应时限</span><b>{{ real.none }}</b></div>
              <div class="sd-kv"><span class="sd-muted">解决时限</span><b>{{ real.none }}</b></div>
              <div class="sd-kv"><span class="sd-muted">负责坐席组</span><b>{{ ownerGroup }}</b></div>
              <div class="sd-callout warn sd-mt">超时将自动升级至组长，并通过站内消息通知您。</div>
            </a-card>
          </div>
        </div>
      </section>
    </template>

    <!-- ============ 我的工单 ============ -->
    <template v-else-if="props.section === 'my-tickets'">
      <section class="ft-scroll sd-fill-list">
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">全部工单</span><strong class="sd-stat-value">{{ real.all }}<span>单</span></strong><span class="sd-stat-foot">全部工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">处理中</span><strong class="sd-stat-value">{{ real.progress }}<span>单</span></strong><span class="sd-stat-foot">处理中工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">待我评价</span><strong class="sd-stat-value">{{ real.pending }}<span>单</span></strong><span class="sd-stat-foot">待确认工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">已完成</span><strong class="sd-stat-value">{{ real.done }}<span>单</span></strong><span class="sd-stat-foot">已完成工单</span></div>
        </div>
        <a-card size="small" class="sd-mt">
          <a-tabs class="seg-tabs" v-model:activeKey="myTab"><a-tab-pane v-for="t in myTabs" :key="t.key" :tab="t.label" /></a-tabs>
          <div class="sd-toolbar">
            <a-input v-model:value="myTicketList.keyword" placeholder="工单号 / 标题 / 申请人 / 组织" style="width:260px" allow-clear />
            <a-select placeholder="分类" style="width:130px" :options="catOptions" />
            <a-select placeholder="时间" style="width:120px" :options="['近 30 天','近 90 天','今年'].map(v=>({value:v,label:v}))" />
            <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button @click="exportCsv('我的工单.csv', myTicketList.filtered, myCols)">导出</a-button><a-button type="primary" @click="go('submit')">＋ 新建工单</a-button>
          </div>
          <div class="sd-table-wrap"><a-table :columns="myCols" :data-source="myTicketList.filtered" :scroll="scrollCfg" size="small" row-key="id" :pagination="myTicketList.pagination">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'id'"><a class="sd-link" @click="openTicket(record.id, 'ticket-detail')">{{ record.id }}</a></template>
              <template v-else-if="column.dataIndex === 'title'"><span class="cell-ellipsis">{{ record.title }}</span></template>
              <template v-else-if="column.dataIndex === 'status'"><a-tag :color="statusColor[record.status]">{{ statusText[record.status] }}</a-tag></template>
              <template v-else-if="column.dataIndex === 'priority'"><a-tag :color="priorityColor[record.priority]">{{ record.priority }}</a-tag></template>
              <template v-else-if="column.dataIndex === 'sla'"><span :style="{ color: record.overdue ? 'var(--st-urgent)' : 'var(--st-done)' }">◷ {{ record.sla }}</span></template>
              <template v-else-if="column.key === 'action'"><a-space :size="4">
                <a-button type="link" size="small" @click="openTicket(record.id, 'ticket-detail')">详情</a-button>
                <a-button v-if="record.status === 'rate'" type="link" size="small" @click="openRating(record.id)">评价</a-button>
                <a-button v-if="record.status === 'pending'" type="link" size="small" @click="confirmTicket(record)">确认</a-button>
                <a-button v-if="['open','progress','urgent'].includes(record.status)" type="link" size="small" @click="urgeTicket(record)">催单</a-button>
              </a-space></template>
            </template>
          </a-table></div>
        </a-card>
      </section>
    </template>

    <!-- ============ 工单详情 ============ -->
    <template v-else-if="props.section === 'ticket-detail'">
      <section class="ft-head sd-page-head">
        <span class="grow" />
        <a-button @click="urgeTicket(currentTicket)">催单</a-button>
        <a-button @click="openRating(currentTicket.id)">评价</a-button>
        <a-button type="primary" @click="openTicket(currentTicket.id, 'handle')">坐席处理视图 →</a-button>
      </section>
      <section class="ft-scroll">
        <a-card size="small" class="sd-mt">
          <div class="sd-detail-head">
            <div><div class="sd-detail-title">工位电脑频繁蓝屏，无法进入系统</div>
              <div class="sd-row" style="margin-top:8px"><a-tag :color="statusColor[currentTicket.status]">{{ statusText[currentTicket.status] }}</a-tag>
                <a-tag>{{ currentTicket.cat }}</a-tag><a-tag color="red">{{ currentTicket.priority }}</a-tag><a-tag>SD-20261201-0187</a-tag></div></div>
            <div style="text-align:right"><div style="color:var(--st-progress);font-weight:600">◷ {{ currentTicket.sla }}</div>
              <div class="sd-cell-sub">SLA 目标：2 小时响应 / 1 工作日解决</div></div>
          </div>
        </a-card>
        <a-card size="small" class="sd-mt">
          <div class="sd-lifecycle"><template v-for="(s, i) in lifecycle" :key="s.label">
            <div class="sd-life-step" :class="{ done: s.done, active: s.active }">
              <span class="sd-life-dot" :style="{ background: s.done || s.active ? s.color : 'var(--border)' }">{{ s.done ? '✓' : i + 1 }}</span>
              <span class="sd-life-label">{{ s.label }}</span></div>
            <div v-if="i < lifeSteps.length - 1" class="sd-life-line" :style="{ background: s.done ? '#2f54eb' : 'var(--border)' }" />
          </template></div>
        </a-card>
        <div class="sd-grid-2-1 sd-mt">
          <div class="sd-stack">
            <a-card title="处理进度" size="small">
              <template #extra><span class="sd-desc">内部备注对申请人不可见</span></template>
              <a-timeline><a-timeline-item v-for="(x, i) in timeline" :key="i" :color="x.color">
                <div class="sd-cell-main">{{ x.title }} <a-tag class="sd-mono">{{ x.who }}</a-tag> <span class="sd-mono sd-muted">{{ x.t }}</span>
                  <a-tag v-if="x.note" color="orange">内部备注</a-tag></div>
                <div class="sd-cell-sub">{{ x.body }}</div>
              </a-timeline-item></a-timeline>
            </a-card>
            <a-card title="问题描述与附件" size="small">
              <div class="sd-desc">{{ currentTicket.desc }}</div>
              <div class="sd-row sd-mt"><a-tag>▣ 蓝屏截图_1.png · 1.2MB</a-tag><a-tag>▣ 蓝屏截图_2.png · 980KB</a-tag></div>
            </a-card>
          </div>
          <div class="sd-stack">
            <a-card title="工单信息" size="small">
              <div class="sd-kv"><span class="sd-muted">服务事项</span><b>{{ currentTicket.service }}</b></div>
              <div class="sd-kv"><span class="sd-muted">所属分类</span><span>{{ currentTicket.cat }}</span></div>
              <div class="sd-kv"><span class="sd-muted">申请人</span><b>{{ currentTicket.applicant }}</b></div>
              <div class="sd-kv"><span class="sd-muted">所属部门</span><span>{{ currentTicket.dept }}</span></div>
              <div class="sd-kv"><span class="sd-muted">所属组织</span><span>{{ currentTicket.org }}</span></div>
              <div class="sd-kv"><span class="sd-muted">优先级</span><span>{{ currentTicket.priority }}</span></div>
              <div class="sd-kv"><span class="sd-muted">提交时间</span><span class="sd-mono">{{ currentTicket.created }}</span></div>
              <div class="sd-kv"><span class="sd-muted">最近更新</span><span class="sd-mono">{{ currentTicket.updated }}</span></div>
            </a-card>
            <a-card title="处理坐席" size="small">
              <div class="sd-row"><a-avatar style="background:#2f54eb">陈</a-avatar>
                <div><div style="font-weight:600">陈嘉树</div><div class="sd-cell-sub">IT 服务组 · 在线</div></div>
                <span class="grow" /><a-tag color="processing">处理中</a-tag></div>
              <div class="sd-callout sd-mt">技能标签：终端 / 邮箱 / 网络 · 当前在处理 7 单</div>
            </a-card>
          </div>
        </div>
        <a-card title="跨域闭环" size="small" class="sd-mt">
          <div class="sd-callout">服务台只做「申请入口 + 服务体验」，不碰资产台账；资产中心是台账唯一真相源。</div>
          <div class="sd-chain sd-mt">
            <div class="sd-chain-node"><b>北极星驿·服务台</b><span>工单</span></div>
            <span class="sd-chain-arrow">→</span>
            <div class="sd-chain-node"><b>北极星仓·资产中心</b><span>资产领用 / 维修</span></div>
            <span class="sd-chain-arrow">→</span>
            <div class="sd-chain-node"><b>北极星契·合同平台</b><span>采购需求 / 采购合同</span></div>
            <span class="sd-chain-arrow">→</span>
            <div class="sd-chain-node"><b>北极星账·财务中心</b><span>验收 / 折旧 / 报废凭证</span></div>
          </div>
          <div class="sd-hint sd-mt">服务台不建资产表、不建字典 / 单号 / 审批 / 消息 / 待办，全部复用平台现有能力。</div>
        </a-card>
      </section>
    </template>

    <!-- ============ 工单池 ============ -->
    <template v-else-if="props.section === 'ticket-pool'">
      <section class="ft-scroll sd-fill-list">
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">待认领</span><strong class="sd-stat-value">{{ real.open }}<span>单</span></strong><span class="sd-stat-foot">按 SLA 剩余时间排序</span></div>
          <div class="sd-stat"><span class="sd-stat-label">我处理中</span><strong class="sd-stat-value">{{ real.progress }}<span>单</span></strong><span class="sd-stat-foot">当前处理中</span></div>
          <div class="sd-stat"><span class="sd-stat-label">今日已结</span><strong class="sd-stat-value">{{ real.done }}<span>单</span></strong><span class="sd-stat-foot">已完成工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">超时预警</span><strong class="sd-stat-value" style="color:var(--st-urgent)">{{ real.urgent }}<span>单</span></strong><span class="sd-stat-foot">需立即处理</span></div>
        </div>
        <a-card size="small" class="sd-mt">
          <a-tabs class="seg-tabs" v-model:activeKey="poolTab"><a-tab-pane v-for="t in poolTabs" :key="t.key" :tab="t.label" /></a-tabs>
          <div class="sd-toolbar">
            <a-input v-model:value="poolList.keyword" placeholder="工单号 / 标题 / 申请人 / 组织" style="width:260px" allow-clear />
            <a-select placeholder="服务分类" style="width:130px" :options="catOptions" />
            <a-select placeholder="优先级" style="width:110px" :options="prOptions" />
            <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button type="primary" @click="openAssign(poolList.filtered.filter(t => t.status === 'open').map(ticketIdOf))">批量派单</a-button>
          </div>
          <div class="sd-table-wrap"><a-table :columns="poolCols" :data-source="poolList.filtered" :scroll="scrollCfg" size="small" row-key="id" :pagination="poolList.pagination">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'id'"><a class="sd-link" @click="openTicket(record.id, 'ticket-detail')">{{ record.id }}</a></template>
              <template v-else-if="column.dataIndex === 'title'"><span class="cell-ellipsis">{{ record.title }}</span></template>
              <template v-else-if="column.dataIndex === 'status'"><a-tag :color="statusColor[record.status]">{{ statusText[record.status] }}</a-tag></template>
              <template v-else-if="column.dataIndex === 'priority'"><a-tag :color="priorityColor[record.priority]">{{ record.priority }}</a-tag></template>
              <template v-else-if="column.dataIndex === 'sla'"><span :style="{ color: record.overdue ? 'var(--st-urgent)' : 'var(--st-done)' }">◷ {{ record.sla }}</span></template>
              <template v-else-if="column.key === 'action'"><a-space :size="4">
                <a-button type="link" size="small" @click="openTicket(record.id, 'ticket-detail')">详情</a-button>
                <a-button v-if="['open','progress','urgent'].includes(record.status)" type="link" size="small" @click="openTicket(record.id, 'handle')">处理</a-button>
                <a-button v-if="record.status === 'open'" type="primary" size="small" @click="claimTicket(record)">认领</a-button>
                <a-button v-if="['open','progress','urgent'].includes(record.status)" size="small" @click="openAssign([ticketIdOf(record)])">派单</a-button>
              </a-space></template>
            </template>
          </a-table></div>
        </a-card>
      </section>
    </template>

    <!-- ============ 接单处理 ============ -->
    <template v-else-if="props.section === 'handle'">
      <section class="ft-head sd-page-head">
        <a-button @click="go('ticket-pool')">返回工单池</a-button>
        <span class="grow" />
        <a-button @click="openReassign(currentTicket)">转派</a-button>
        <a-button @click="openCollab">申请协同</a-button>
        <a-button type="primary" @click="resolveTicket">标记已解决</a-button>
      </section>
      <section class="ft-scroll">
        <a-card size="small" class="sd-mt">
          <div class="sd-detail-head">
            <div><div class="sd-detail-title">{{ currentTicket.title || '—' }}</div>
              <div class="sd-row sd-mt"><a-tag :color="statusColor[currentTicket.status]">{{ statusText[currentTicket.status] }}</a-tag>
                <a-tag>{{ currentTicket.priority }}</a-tag><a-tag>{{ currentTicket.id || '—' }}</a-tag><a-tag>申请人：{{ currentTicket.applicant || '—' }} · {{ currentTicket.dept || '—' }}</a-tag></div></div>
            <div style="text-align:right"><div style="color:var(--st-progress);font-weight:600">◷ {{ currentTicket.sla }}</div><div class="sd-cell-sub">来自工单池的实时 SLA</div></div>
          </div>
        </a-card>
        <a-card size="small" class="sd-mt">
          <div class="sd-lifecycle"><template v-for="(s, i) in lifecycle" :key="s.label">
            <div class="sd-life-step" :class="{ done: s.done, active: s.active }">
              <span class="sd-life-dot" :style="{ background: s.done || s.active ? s.color : 'var(--border)' }">{{ s.done ? '✓' : i + 1 }}</span>
              <span class="sd-life-label">{{ s.label }}</span></div>
            <div v-if="i < lifeSteps.length - 1" class="sd-life-line" :style="{ background: s.done ? '#2f54eb' : 'var(--border)' }" />
          </template></div>
        </a-card>
        <div class="sd-grid-2-1 sd-mt">
          <div class="sd-stack">
            <a-card title="处理记录" size="small">
              <template #extra><span class="sd-desc">公开记录申请人可见</span></template>
              <a-textarea v-model:value="noteForm.note" :rows="3" placeholder="请输入处理记录" />
              <div class="sd-row" style="justify-content:flex-end;margin-top:12px">
                <a-button size="small" @click="openNote">存草稿</a-button>
                <a-button size="small" type="primary" @click="saveNote">追加记录</a-button>
              </div>
            </a-card>
            <a-card title="沟通时间线" size="small">
              <a-timeline><a-timeline-item v-for="(x, i) in timeline" :key="i" :color="x.color">
                <div class="sd-cell-main">{{ x.title }} <a-tag class="sd-mono">{{ x.who }}</a-tag> <span class="sd-mono sd-muted">{{ x.t }}</span></div>
                <div class="sd-cell-sub">{{ x.body }}</div>
              </a-timeline-item></a-timeline>
            </a-card>
          </div>
          <div class="sd-stack">
            <a-card title="内部备注" size="small">
              <template #extra><a-tag color="orange">仅坐席可见</a-tag></template>
              <a-textarea v-model:value="noteForm.internalNote" :rows="3" placeholder="请输入内部备注" />
              <div class="sd-callout warn sd-mt">内部备注不会推送给申请人，也不会出现在对外工单详情中。</div>
            </a-card>
            <a-card title="知识沉淀候选" size="small">
              <template #extra><a-button type="link" size="small" @click="go('to-knowledge')">去沉淀 →</a-button></template>
              <div class="sd-cell-main">{{ currentTicket.title || '—' }}</div>
              <div class="sd-cell-sub">系统根据处理记录自动推荐，确认后可转为 FAQ</div>
              <a-button size="small" class="sd-mt" @click="openFaq(currentTicket.title)">一键生成草稿</a-button>
            </a-card>
            <a-card title="工单信息" size="small">
              <div class="sd-kv"><span class="sd-muted">服务事项</span><b>{{ currentTicket.service }}</b></div>
              <div class="sd-kv"><span class="sd-muted">申请人</span><span>{{ currentTicket.applicant }}</span></div>
              <div class="sd-kv"><span class="sd-muted">所属部门</span><span>{{ currentTicket.dept }}</span></div>
              <div class="sd-kv"><span class="sd-muted">所属组织</span><span>{{ currentTicket.org }}</span></div>
              <div class="sd-kv"><span class="sd-muted">提交时间</span><span class="sd-mono">{{ currentTicket.created }}</span></div>
              <div class="sd-kv"><span class="sd-muted">优先级</span><span>{{ currentTicket.priority }}</span></div>
            </a-card>
          </div>
        </div>
        <a-card title="跨域闭环" size="small" class="sd-mt">
          <div class="sd-callout">服务台只做「申请入口 + 服务体验」，不碰资产台账；资产中心是台账唯一真相源。</div>
          <div class="sd-chain sd-mt">
            <div class="sd-chain-node"><b>北极星驿·服务台</b><span>工单</span></div>
            <span class="sd-chain-arrow">→</span>
            <div class="sd-chain-node"><b>北极星仓·资产中心</b><span>资产领用 / 维修</span></div>
            <span class="sd-chain-arrow">→</span>
            <div class="sd-chain-node"><b>北极星契·合同平台</b><span>采购需求 / 采购合同</span></div>
            <span class="sd-chain-arrow">→</span>
            <div class="sd-chain-node"><b>北极星账·财务中心</b><span>验收 / 折旧 / 报废凭证</span></div>
          </div>
          <div class="sd-hint sd-mt">服务台不建资产表、不建字典 / 单号 / 审批 / 消息 / 待办，全部复用平台现有能力。</div>
        </a-card>
      </section>
    </template>

    <!-- ============ 基础统计 ============ -->
    <template v-else-if="props.section === 'basic-stats'">
      <section class="ft-head sd-page-head">
        <span class="grow" /><a-button @click="exportCsv('工单明细.csv', tickets, ticketCols)">导出报表</a-button>
      </section>
      <section class="ft-scroll sd-fill">
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">近 7 日工单</span><strong class="sd-stat-value">{{ real.all }}<span>单</span></strong><span class="sd-stat-foot">工单总量</span></div>
          <div class="sd-stat"><span class="sd-stat-label">平均响应</span><strong class="sd-stat-value">{{ real.none }}<span>分钟</span></strong><span class="sd-stat-foot">暂无响应时长统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">平均解决</span><strong class="sd-stat-value">{{ real.none }}<span>小时</span></strong><span class="sd-stat-foot">暂无解决时长统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">一次解决率</span><strong class="sd-stat-value">{{ real.none }}<span>%</span></strong><span class="sd-stat-foot">暂无一次解决率统计</span></div>
        </div>
        <div class="sd-grid-2 sd-mt">
          <a-card title="近 7 日工单量" size="small">
            <template #extra><span class="sd-desc">单位：单</span></template>
            <div class="sd-bars"><div v-for="(v, i) in [28,36,31,44,39,52,47]" :key="i" class="sd-bar-col">
              <div class="sd-bar" :class="{ hot: i === 5 }" :style="{ height: (v/60*100)+'%' }" /><div class="sd-bar-lbl">{{ ['11/24','11/25','11/26','11/27','11/28','11/29','11/30'][i] }}</div>
            </div></div>
          </a-card>
          <a-card title="工单状态分布" size="small">
            <template #extra><span class="sd-desc">共 {{ real.all }} 单</span></template>
            <div class="sd-donut-wrap">
              <div class="sd-donut" style="background:conic-gradient(var(--border-subtle) 0 100%)"><div class="sd-donut-in"><b>{{ real.all }}</b><span>总工单</span></div></div>
              <div class="sd-legend"><div v-for="l in [['已完成',128,'#2eb872'],['处理中',72,'#2f54eb'],['待受理',39,'#13a8a8'],['待评价',22,'#7c5cff'],['已超时',16,'#e05252']]" :key="l[0]" class="sd-legend-item">
                <span class="sd-legend-dot" :style="{ background: String(l[2]) }" />{{ l[0] }} <b>{{ l[1] }}</b></div></div>
            </div>
          </a-card>
        </div>
        <div class="sd-grid-2 sd-mt">
          <a-card title="热门服务事项 TOP 5" size="small">
            <div v-for="s in [...services].sort((a,b)=>b.hot-a.hot).slice(0,5)" :key="s.id" class="sd-hbar">
              <span class="sd-hbar-lbl">{{ s.name }}</span><div class="sd-hbar-track"><div class="sd-hbar-fill" :style="{ width: (s.hot/5)+'%', background: s.color }" /></div><span class="sd-hbar-val">{{ s.hot }}</span>
            </div>
          </a-card>
          <a-card title="坐席工作量" size="small">
            <template #extra><span class="sd-desc">近 7 日</span></template>
            <div v-for="a in agents" :key="a.name" class="sd-hbar">
              <span class="sd-hbar-lbl">{{ a.name }}</span><div class="sd-hbar-track"><div class="sd-hbar-fill" :style="{ width: (a.load/10*100)+'%', background: a.load>=7?'#e8a33d':'#2f54eb' }" /></div><span class="sd-hbar-val">{{ a.load }} 单</span>
            </div>
          </a-card>
        </div>
      </section>
    </template>

    <!-- ============ 二期 · SLA 时限管理 ============ -->
    <template v-else-if="props.section === 'sla'">
      <section class="ft-scroll">
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">生效规则</span><strong class="sd-stat-value">{{ real.rules }}<span>条</span></strong><span class="sd-stat-foot">当前分派规则</span></div>
          <div class="sd-stat"><span class="sd-stat-label">本月达标率</span><strong class="sd-stat-value">{{ real.none }}<span>%</span></strong><span class="sd-stat-foot">暂无达标率统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">超时工单</span><strong class="sd-stat-value" style="color:var(--st-urgent)">{{ real.urgent }}<span>单</span></strong><span class="sd-stat-foot">超时/紧急工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">平均响应</span><strong class="sd-stat-value">{{ real.none }}<span>分钟</span></strong><span class="sd-stat-foot">暂无响应时长统计</span></div>
        </div>
        <a-card title="SLA 规则表" size="small" class="sd-mt">
          <template #extra><span class="sd-desc">按优先级从小到大匹配（数字越小越优先）</span></template>
          <div class="sd-toolbar">
            <a-input v-model:value="slaList.keyword" placeholder="规则编号 / 服务事项 / 优先级 / 超时升级" style="width:300px" allow-clear />
            <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button type="primary" @click="message.info('SLA 规则由配置中心埋点维护')">＋ 新建 SLA 规则</a-button>
          </div>
          <a-table :columns="[
            { title:'规则编号', dataIndex:'id', width:100 },
            { title:'服务事项', dataIndex:'service', width:170 },
            { title:'优先级', dataIndex:'level', width:90 },
            { title:'响应时限', dataIndex:'respond', width:100 },
            { title:'解决时限', dataIndex:'resolve', width:110 },
            { title:'超时升级', dataIndex:'escalate', width:230 },
            { title:'状态', dataIndex:'enabled', width:100 },
            { title:'操作', key:'action', width:130, fixed:'right' }
          ]" :data-source="slaList.filtered" :pagination="slaList.pagination" size="small" row-key="id" :scroll="{x:1030}">
            <template #bodyCell="{ column, record }">
              <template v-if="column.dataIndex === 'level'"><a-tag :color="record.level==='紧急'?'red':record.level==='高'?'orange':'default'">{{ record.level }}</a-tag></template>
              <template v-else-if="column.dataIndex === 'enabled'"><a-tag :color="slaEnabled[record.id]?'success':'default'">{{ slaEnabled[record.id]?'已启用':'已停用' }}</a-tag></template>
              <template v-else-if="column.key === 'action'"><a-space :size="4"><a-button type="link" size="small" @click="message.info('SLA 规则由配置中心埋点维护')">编辑</a-button><a-button type="link" size="small" @click="message.info('SLA 规则由配置中心埋点维护')">{{ slaEnabled[record.id]?'停用':'启用' }}</a-button></a-space></template>
            </template>
          </a-table>
        </a-card>
        <div class="sd-callout warn sd-mt">SLA 计时从工单提交时刻开始；「待确认」状态暂停计时，申请人确认后恢复。超时自动升级会同时通知坐席组长与申请人。</div>
      </section>
    </template>

    <!-- ============ 二期 · 服务目录配置 ============ -->
    <template v-else-if="props.section === 'catalog-config'">
      <section class="ft-scroll">
        <div class="sd-callout">分类 / 优先级 / 状态等枚举取 settings 字典（<span class="sd-mono">service.*</span>，前端经 <span class="sd-mono">fetchPublicDict</span> 读取），事项编号由 settings 编码规则 <span class="sd-mono">cfg_code_rule</span> 生成，均不在服务台自建字典表或拼号逻辑。</div>
        <div class="sd-grid-side sd-mt">
          <a-card title="服务分类" size="small">
            <template #extra><a-button type="text" size="small" @click="message.info('分类来自 settings 字典，请在配置中心维护')">＋</a-button></template>
            <div class="sd-cat-nav">
            <div class="sd-cat-nav-item active"><span>▦</span>全部服务<a-tag>15</a-tag></div>
            <div class="sd-cat-nav-item"><span>▣</span>IT 服务<a-tag>5</a-tag></div>
            <div class="sd-cat-nav-item"><span>▧</span>行政服务<a-tag>7</a-tag></div>
            <div class="sd-cat-nav-item"><span>◷</span>HR 服务<a-tag>3</a-tag></div>
            </div>
            <div class="sd-callout sd-mt">分类顺序即前台展示顺序；停用分类后其下所有事项不再出现在提交页。</div>
          </a-card>
          <a-card size="small">
            <a-tabs class="seg-tabs"><a-tab-pane v-for="t in ['全部事项','已启用','已停用']" :key="t" :tab="t" /></a-tabs>
            <div class="sd-toolbar"><a-input v-model:value="catalogCfgList.keyword" placeholder="事项名称 / 编号 / 分类 / 负责组" style="width:240px" allow-clear /><span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button @click="message.info('事项顺序来自 settings 字典，请在配置中心维护')">保存排序</a-button><a-button type="primary" @click="message.info('服务事项来自 settings 字典，请在配置中心维护')">＋ 新增服务事项</a-button></div>
            <a-table :columns="[
              { title:'编号', dataIndex:'id', width:110 },
              { title:'服务事项', dataIndex:'name', width:170 },
              { title:'分类', dataIndex:'cat', width:95 },
              { title:'绑定 SLA', dataIndex:'sla', width:200 },
              { title:'负责组', dataIndex:'owner', width:110 },
              { title:'状态', key:'st', width:95 },
              { title:'月均单量', dataIndex:'hot', width:95 },
              { title:'操作', key:'action', width:120, fixed:'right' }
            ]" :data-source="catalogCfgList.filtered" :pagination="catalogCfgList.pagination" size="small" row-key="id" :scroll="{x:990}">
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'st'"><a-tag :color="catalogCfgEnabled[record.id] ? 'success' : 'default'">{{ catalogCfgEnabled[record.id] ? '已启用' : '已停用' }}</a-tag></template>
                <template v-else-if="column.key === 'action'"><a-space :size="4"><a-button type="link" size="small" @click="message.info('服务事项来自 settings 字典，请在配置中心维护')">编辑</a-button><a-button type="link" size="small" @click="message.info('服务事项来自 settings 字典，请在配置中心维护')">{{ catalogCfgEnabled[record.id] ? '停用' : '启用' }}</a-button></a-space></template>
              </template>
            </a-table>
          </a-card>
        </div>
      </section>
    </template>

    <!-- ============ 二期 · 分派规则 ============ -->
    <template v-else-if="props.section === 'dispatch'">
      <section class="ft-scroll">
        <a-card title="分派规则" size="small">
          <template #extra><span class="sd-desc">命中第一条即停止匹配</span></template>
          <div class="sd-toolbar">
            <a-input v-model:value="dispatchList.keyword" placeholder="规则号 / 规则名称 / 匹配条件 / 分派目标" style="width:320px" allow-clear />
            <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button type="primary" @click="openRule()">＋ 新建规则</a-button>
          </div>
          <a-table :columns="[
            { title:'规则名称', dataIndex:'name', key:'name', width:160 },
            { title:'负责事项', dataIndex:'itemText', key:'itemText', width:180 },
            { title:'负责部门', dataIndex:'deptText', key:'deptText', width:180 },
            { title:'处理人', dataIndex:'then', key:'then', width:110 },
            { title:'优先级', dataIndex:'priority', key:'priority', width:80 },
            { title:'状态', key:'st', width:90 },
            { title:'操作', key:'action', width:110, fixed:'right' }
          ]" :data-source="dispatchList.filtered" :pagination="dispatchList.pagination" size="small" row-key="id" :scroll="{x:950}">
            <template #bodyCell="{ column, text, record }">
              <template v-if="column.key === 'itemText' || column.key === 'deptText'"><a-tooltip :title="text || '—'"><span class="cell-ellipsis">{{ text || '—' }}</span></a-tooltip></template>
              <template v-else-if="column.key === 'st'"><a-tag :color="record.enabled?'success':'default'">{{ record.enabled?'生效中':'停用' }}</a-tag></template>
              <template v-else-if="column.key === 'action'"><a-space :size="4">
                <a-button type="link" size="small" @click="openRule(record)">编辑</a-button>
                <a-button type="link" size="small" @click="toggleRule(record)">{{ record.enabled?'停用':'启用' }}</a-button>
              </a-space></template>
            </template>
          </a-table>
        </a-card>
      </section>
    </template>

    <!-- ============ 二期 · 值班配置 ============ -->
    <template v-else-if="props.section === 'duties'">
      <section class="ft-scroll">
        <a-card title="本周值班表" size="small">
          <template #extra><span class="sd-desc">按服务组维护值班人与备份人</span></template>
          <div class="sd-toolbar">
            <a-input v-model:value="dutyList.keyword" placeholder="服务组 / 值班人" style="width:240px" allow-clear />
            <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button type="primary" @click="openDuty()">＋ 新建安排</a-button>
          </div>
          <a-table :columns="[
            { title:'服务组', dataIndex:'group', width:120 },
            { title:'周一', dataIndex:'mon', width:80 },{ title:'周二', dataIndex:'tue', width:80 },
            { title:'周三', dataIndex:'wed', width:80 },{ title:'周四', dataIndex:'thu', width:80 },
            { title:'周五', dataIndex:'fri', width:80 },{ title:'周六', dataIndex:'sat', width:70 },
            { title:'周日', dataIndex:'sun', width:70 },{ title:'操作', key:'a', width:70, fixed:'right' }
          ]" :data-source="dutyList.filtered" :pagination="dutyList.pagination" size="small" row-key="group" :scroll="{x:720}">
            <template #bodyCell="{ column, text, record }">
              <template v-if="column.key === 'a'"><a-button type="link" size="small" @click="openDuty(record)">编辑</a-button></template>
              <template v-else-if="typeof text === 'string' && ['mon','tue','wed','thu','fri','sat','sun'].includes(String(column.dataIndex))">
                <a-tag v-if="text!=='—'" :color="text==='轮值'?'blue':'default'">{{ text }}</a-tag><span v-else class="sd-muted">—</span>
              </template>
            </template>
          </a-table>
        </a-card>
      </section>
    </template>

    <!-- ============ 二期 · 满意度评价 ============ -->
    <template v-else-if="props.section === 'satisfaction'">
      <section class="ft-scroll sd-fill-list">
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">综合满意度</span><strong class="sd-stat-value">{{ real.score }}<span>/ 5</span></strong><span class="sd-stat-foot">已收到 {{ real.ratings }} 条评价</span></div>
          <div class="sd-stat"><span class="sd-stat-label">评价覆盖率</span><strong class="sd-stat-value">{{ real.none }}<span>%</span></strong><span class="sd-stat-foot">暂无覆盖率统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">五星评价</span><strong class="sd-stat-value">{{ real.none }}<span>%</span></strong><span class="sd-stat-foot">暂无评价分布统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">差评工单</span><strong class="sd-stat-value" style="color:var(--st-urgent)">{{ real.none }}<span>单</span></strong><span class="sd-stat-foot">暂无差评统计</span></div>
        </div>
        <div class="sd-grid-2 sd-mt">
          <a-card title="评分分布" size="small">
            <div v-for="l in scoreDist" :key="l[0]" class="sd-hbar">
              <span class="sd-hbar-lbl">{{ l[0] }} 星</span><div class="sd-hbar-track"><div class="sd-hbar-fill" :style="{ width:l[1]+'%', background:String(l[2]) }" /></div><span class="sd-hbar-val">{{ l[1] }}</span>
            </div>
          </a-card>
          <a-card title="各服务组满意度" size="small">
            <div v-for="g in groupScore" :key="g[0]" class="sd-hbar">
              <span class="sd-hbar-lbl">{{ g[0] }}</span><div class="sd-hbar-track"><div class="sd-hbar-fill" :style="{ width:(Number(g[1])/5*100)+'%', background:'#2f54eb' }" /></div><span class="sd-hbar-val">{{ g[1] }}</span>
            </div>
            <div class="sd-callout sd-mt">评价为匿名展示，坐席仅可查看评语内容；差评自动推送至组长跟进。</div>
          </a-card>
        </div>
        <a-card title="评价明细" size="small" class="sd-mt">
          <template #extra><span class="sd-desc">最近 30 天</span></template>
          <div class="sd-toolbar">
            <a-input v-model:value="ratingList.keyword" placeholder="工单号 / 标题 / 评价人 / 评语 / 坐席" style="width:340px" allow-clear />
            <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button @click="exportCsv('评价明细.csv', ratingList.filtered, [])">导出明细</a-button>
          </div>
          <a-table :columns="[
            { title:'工单号', dataIndex:'ticket', width:165 },
            { title:'标题', dataIndex:'title', width:200 },
            { title:'评价人', dataIndex:'by', width:90 },
            { title:'评分', dataIndex:'stars', width:120 },
            { title:'评语', dataIndex:'comment', width:260 },
            { title:'处理坐席', dataIndex:'agent', width:100 },
            { title:'时间', dataIndex:'time', width:100 }
          ]" :data-source="ratingList.filtered" :pagination="ratingList.pagination" size="small" row-key="ticket" :scroll="{x:1035}">
            <template #bodyCell="{ column, text }">
              <template v-if="column.dataIndex === 'stars'"><span style="color:#e8a33d;letter-spacing:2px">{{ '★'.repeat(Number(text)) }}</span><span style="color:var(--border)">{{ '★'.repeat(5-Number(text)) }}</span></template>
              <template v-else-if="column.dataIndex === 'comment'"><span class="cell-ellipsis">{{ text }}</span></template>
            </template>
          </a-table>
        </a-card>
      </section>
    </template>

    <!-- ============ 二期 · 工单转知识 ============ -->
    <template v-else-if="props.section === 'to-knowledge'">
      <section class="ft-scroll">
        <div class="sd-callout sd-mt">系统按「重复提问次数 × 解决质量评分」识别高价值工单。转为知识后自动推送至北极星卷·知识库的 FAQ 分类，并回写工单关联。</div>
        <div class="sd-stats sd-mt">
          <div class="sd-stat"><span class="sd-stat-label">待沉淀候选</span><strong class="sd-stat-value">{{ real.none }}<span>单</span></strong><span class="sd-stat-foot">暂无候选统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">本月已沉淀</span><strong class="sd-stat-value">{{ real.faqs }}<span>篇</span></strong><span class="sd-stat-foot">当前知识条目</span></div>
          <div class="sd-stat"><span class="sd-stat-label">自助解决率</span><strong class="sd-stat-value">{{ real.none }}<span>%</span></strong><span class="sd-stat-foot">暂无自助解决率统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">减少重复提问</span><strong class="sd-stat-value">{{ real.none }}<span>次</span></strong><span class="sd-stat-foot">暂无减少提问统计</span></div>
        </div>
        <div class="sd-grid-2-1 sd-mt">
          <a-card title="待沉淀工单" size="small">
            <template #extra><span class="sd-desc">按价值评分排序</span></template>
            <div class="sd-toolbar">
              <a-input v-model:value="knowledgeList.keyword" placeholder="工单号 / 标题 / 服务事项 / 坐席" style="width:300px" allow-clear />
              <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button @click="go('faq')">查看知识库 →</a-button>
            </div>
            <a-table :columns="[
              { title:'工单号', dataIndex:'id', width:165 },
              { title:'标题', dataIndex:'title', width:230 },
              { title:'服务事项', dataIndex:'service', width:150 },
              { title:'处理坐席', dataIndex:'agent', width:100 },
              { title:'状态', key:'st', width:100 },
              { title:'价值', key:'val', width:90 },
              { title:'操作', key:'action', width:120, fixed:'right' }
            ]" :data-source="knowledgeList.filtered" :pagination="knowledgeList.pagination" size="small" row-key="id" :scroll="{x:955}">
              <template #bodyCell="{ column, record, index }">
                <template v-if="column.key === 'st'"><a-tag :color="statusColor[record.status]">{{ statusText[record.status] }}</a-tag></template>
                <template v-else-if="column.key === 'val'"><a-tag :color="index<2?'blue':'default'">{{ index<2?'高价值':'一般' }}</a-tag></template>
                <template v-else-if="column.key === 'action'">
                  <a-button v-if="['rate','done','closed'].includes(record.status)" type="primary" size="small" @click="openFaq(record.title)">转知识草稿</a-button>
                  <span v-else class="sd-muted">未解决</span>
                </template>
              </template>
            </a-table>
          </a-card>
          <a-card title="已沉淀知识" size="small">
            <template #extra><a-button type="link" size="small" @click="go('faq')">全部 →</a-button></template>
            <div class="sd-list"><div v-for="f in faqs.slice(0,5)" :key="f.q" class="sd-list-item">
              <div class="sd-cell-main">{{ f.q }}</div><div class="sd-cell-sub">{{ f.cat }} · {{ f.hits }} 次浏览 · 来源于工单</div></div></div>
          </a-card>
        </div>
      </section>
    </template>

    <!-- ============ 二期 · 统计报表 ============ -->
    <template v-else-if="props.section === 'reports'">
      <section class="ft-scroll">
        <div class="sd-toolbar">
          <a-select placeholder="时间" style="width:110px" :options="['本月','上月','本季度','自定义'].map(v=>({value:v,label:v}))" />
          <a-select placeholder="组织" style="width:200px" :options="['全部组织', ...orgNodes.map(n => n.name)].map(v=>({value:v,label:v}))" />
          <a-select placeholder="服务分类" style="width:130px" :options="catOptions" />
          <a-button @click="bootstrapServiceData">查询</a-button>
          <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button @click="exportCsv('服务台统计.csv', tickets, ticketCols)">生成报表</a-button><a-button type="primary" @click="exportCsv('服务台统计.csv', tickets, ticketCols)">导出 Excel</a-button>
        </div>
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">工单总量</span><strong class="sd-stat-value">{{ real.all }}<span>单</span></strong><span class="sd-stat-foot">工单总量</span></div>
          <div class="sd-stat"><span class="sd-stat-label">SLA 达标率</span><strong class="sd-stat-value">{{ real.none }}<span>%</span></strong><span class="sd-stat-foot">暂无达标率统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">满意度</span><strong class="sd-stat-value">{{ real.score }}<span>/ 5</span></strong><span class="sd-stat-foot">已收到 {{ real.ratings }} 条评价</span></div>
          <div class="sd-stat"><span class="sd-stat-label">自助解决率</span><strong class="sd-stat-value">{{ real.none }}<span>%</span></strong><span class="sd-stat-foot">暂无自助解决率统计</span></div>
        </div>
        <div class="sd-grid-2 sd-mt">
          <a-card title="近 7 周工单趋势" size="small">
            <template #extra><span class="sd-desc">单位：单</span></template>
            <div class="sd-bars"><div v-for="(v, i) in [42,48,45,56,51,63,58]" :key="i" class="sd-bar-col">
              <div class="sd-bar" :class="{ hot:i===5 }" :style="{ height:(v/70*100)+'%' }" /><div class="sd-bar-lbl">W{{ i+45 }}</div>
            </div></div>
          </a-card>
          <a-card title="组织工单量排行" size="small">
            <template #extra><span class="sd-desc">本月</span></template>
            <div v-for="d in deptRank" :key="d[0]" class="sd-hbar">
              <span class="sd-hbar-lbl">{{ d[0] }}</span><div class="sd-hbar-track"><div class="sd-hbar-fill" :style="{ width:d[1]+'%', background:'#2f54eb' }" /></div><span class="sd-hbar-val">{{ d[1] }}</span>
            </div>
          </a-card>
        </div>
        <a-card title="服务质量核心指标" size="small" class="sd-mt">
          <template #extra><span class="sd-desc">按服务组对比</span></template>
          <div class="sd-toolbar">
            <a-input v-model:value="qualityList.keyword" placeholder="服务组 / 指标" style="width:240px" allow-clear />
            <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button>
          </div>
          <a-table :columns="[
            { title:'服务组', dataIndex:0, width:120 },
            { title:'工单量', dataIndex:1, width:90 },
            { title:'平均响应', dataIndex:2, width:110 },
            { title:'平均解决', dataIndex:3, width:110 },
            { title:'SLA 达标率', dataIndex:4, width:110 },
            { title:'满意度', dataIndex:5, width:90 },
            { title:'一次解决率', dataIndex:6, width:110 },
            { title:'趋势', dataIndex:7, width:100 }
          ]" :data-source="qualityList.filtered" :pagination="qualityList.pagination" size="small" row-key="0">
            <template #bodyCell="{ column, text }">
              <template v-if="column.dataIndex === 7"><span :style="{ color: String(text).startsWith('↑')?'#f5222d':'#52a563' }">{{ text }}</span></template>
            </template>
          </a-table>
        </a-card>
      </section>
    </template>

    <!-- ============ 三期 · 知识自助 FAQ ============ -->
    <template v-else-if="props.section === 'faq'">
      <section class="ft-head sd-page-head">
        <span class="grow" /><a-button type="primary" @click="openFaq()">＋ 我要提问 / 贡献知识</a-button>
      </section>
      <section class="ft-scroll">
        <div class="sd-faq-hero">
          <div class="sd-eyebrow">SELF SERVICE</div>
          <div class="sd-faq-hero-title">遇到问题？先在这里找答案</div>
          <div class="sd-desc">已沉淀 {{ faqs.length * 24 }} 条知识，覆盖 IT / 行政 / HR 高频问题</div>
          <a-input v-model:value="faqKeyword" placeholder="输入问题关键词，如「VPN 连不上」「怎么补卡」" style="max-width:620px;margin:16px auto 0;display:block" size="large" allow-clear />
        </div>
        <div class="sd-grid-2-1 sd-mt">
          <a-card title="常见问题" size="small">
            <template #extra><span class="sd-desc">按浏览量排序</span></template>
            <a-collapse :bordered="false" ghost>
              <a-collapse-panel v-for="f in filteredFaqs" :key="f.q" :header="f.q">
                <div class="sd-cell-main">{{ f.a }}</div>
                <div class="sd-row sd-mt"><a-tag>{{ f.cat }}</a-tag><span class="sd-mono sd-muted">{{ f.hits }} 次浏览</span><span class="grow" /><a-button size="small" @click="helpFaq(f)">有帮助</a-button><a-button size="small" @click="go('submit')">没解决，提交工单</a-button></div>
                <template #extra><a-tag>{{ f.cat }}</a-tag></template>
              </a-collapse-panel>
            </a-collapse>
          </a-card>
          <div class="sd-stack">
            <a-card title="热门搜索" size="small">
              <div class="sd-list"><div v-for="(h, i) in hotSearch" :key="h[0]" class="sd-list-row">
                <span><span class="sd-mono sd-faint" style="margin-right:10px">0{{ i+1 }}</span>{{ h[0] }}</span><span class="sd-mono sd-muted">{{ h[1] }}</span>
              </div></div>
            </a-card>
            <a-card title="自助成效" size="small">
              <div class="sd-stat" style="border:0;padding:0"><span class="sd-stat-label">本月自助解决</span><strong class="sd-stat-value">{{ real.none }}<span>次</span></strong><span class="sd-stat-foot">暂无自助解决统计</span></div>
            </a-card>
            <a-card title="没找到答案？" size="small">
              <div class="sd-desc">直接提交工单，坐席会在 SLA 时限内响应；高频问题会被沉淀为新知识。</div>
              <a-button type="primary" class="sd-mt" @click="go('submit')">提交工单 →</a-button>
            </a-card>
          </div>
        </div>
      </section>
    </template>

    <!-- ============ 三期 · 跨组织协同 ============ -->
    <template v-else-if="props.section === 'cross-org'">
      <section class="ft-scroll">
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">协同中</span><strong class="sd-stat-value">{{ real.cross }}<span>单</span></strong><span class="sd-stat-foot">当前协同工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">待响应</span><strong class="sd-stat-value">{{ real.none }}<span>单</span></strong><span class="sd-stat-foot">暂无等待统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">本月完成</span><strong class="sd-stat-value">{{ real.none }}<span>单</span></strong><span class="sd-stat-foot">暂无协同耗时统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">协同满意度</span><strong class="sd-stat-value">{{ real.none }}<span>/ 5</span></strong><span class="sd-stat-foot">暂无互评统计</span></div>
        </div>
        <a-card size="small" class="sd-mt">
          <a-tabs class="seg-tabs"><a-tab-pane v-for="t in ['全部','协同中','待响应','已完成']" :key="t" :tab="t" /></a-tabs>
          <div class="sd-toolbar">
            <a-input v-model:value="crossOrgList.keyword" placeholder="协同编号 / 事项 / 发起方 / 协同方 / 负责人" style="width:360px" allow-clear />
            <span class="grow" /><a-button @click="bootstrapServiceData">刷新</a-button><a-button type="primary" @click="openCollab">＋ 发起协同</a-button>
          </div>
          <a-table :columns="[
            { title:'协同编号', dataIndex:'id', width:130 },
            { title:'事项', dataIndex:'title', width:260 },
            { title:'发起方', dataIndex:'from', width:230 },
            { title:'协同方', dataIndex:'to', width:230 },
            { title:'状态', dataIndex:'status', width:100 },
            { title:'负责人', dataIndex:'owner', width:100 },
            { title:'期望完成', dataIndex:'due', width:120 },
            { title:'操作', key:'action', width:90, fixed:'right' }
          ]" :data-source="crossOrgList.filtered" :pagination="crossOrgList.pagination" size="small" row-key="id" :scroll="{x:1260}">
            <template #bodyCell="{ column, record }">
              <template v-if="column.dataIndex === 'status'"><a-tag :color="statusColor[record.status]">{{ statusText[record.status] }}</a-tag></template>
              <template v-else-if="column.key === 'action'"><a-button type="link" size="small" @click="go('ticket-detail')">查看</a-button></template>
            </template>
          </a-table>
        </a-card>
      </section>
    </template>

    <!-- ============ 三期 · 统一待办（复用门户已有能力） ============ -->
    <template v-else-if="props.section === 'unified-todo'">
      <section class="ft-scroll">
        <div class="sd-callout sd-mt">本页为门户统一待办能力的复用视图：数据来自门户 <span class="sd-mono">GET /api/portal/todos</span>，底层即审批中心 <span class="sd-mono">approvalApi.pending</span>。服务台不落待办表、不建待办聚合接口；工单待办由统一审批/消息规则产生，点击跳回原系统处理。</div>
        <div class="sd-stats sd-mt">
          <div class="sd-stat"><span class="sd-stat-label">待办总数</span><strong class="sd-stat-value">{{ real.todos }}<span>项</span></strong><span class="sd-stat-foot">当前待办</span></div>
          <div class="sd-stat"><span class="sd-stat-label">今日到期</span><strong class="sd-stat-value" style="color:#e8a33d">{{ real.none }}<span>项</span></strong><span class="sd-stat-foot">暂无到期统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">工单待办</span><strong class="sd-stat-value">{{ real.none }}<span>项</span></strong><span class="sd-stat-foot">暂无分系统统计</span></div>
          <div class="sd-stat"><span class="sd-stat-label">审批待办</span><strong class="sd-stat-value">{{ real.none }}<span>项</span></strong><span class="sd-stat-foot">暂无分系统统计</span></div>
        </div>
        <div class="sd-grid-2-1 sd-mt">
          <a-card size="small">
            <a-tabs class="seg-tabs"><a-tab-pane v-for="t in ['全部','工单','审批','评价']" :key="t" :tab="t" /></a-tabs>
            <div class="sd-toolbar">
              <a-input v-model:value="todoList.keyword" placeholder="编号 / 待办事项 / 类型 / 来源系统" style="width:300px" allow-clear />
              <span class="grow" /><a-button title="读取门户待办" @click="go('unified-todo')">刷新</a-button>
            </div>
            <a-table :columns="[
              { title:'编号', dataIndex:'id', width:170 },
              { title:'待办事项', dataIndex:'title', width:260 },
              { title:'类型', dataIndex:'type', width:85 },
              { title:'来源系统', dataIndex:'from', width:120 },
              { title:'状态', dataIndex:'status', width:100 },
              { title:'截止时间', dataIndex:'due', width:100 },
              { title:'操作', key:'action', width:80, fixed:'right' }
            ]" :data-source="todoList.filtered" :pagination="todoList.pagination" size="small" row-key="id" :scroll="{x:915}">
              <template #bodyCell="{ column, record }">
                <template v-if="column.dataIndex === 'status'"><a-tag :color="record.color=== '#e05252'?'error':record.color==='#e8a33d'?'orange':record.color==='#7c5cff'?'purple':'blue'">{{ record.status }}</a-tag></template>
                <template v-else-if="column.key === 'action'"><a-space :size="4">
                  <a-button v-if="record.status === '待处理'" type="link" size="small" @click="openTicket(record.id, 'ticket-detail')">处理</a-button>
                  <a-button v-if="record.status === '待审批'" type="link" size="small" @click="openTicket(record.id, 'ticket-detail')">审批详情</a-button>
                  <a-button v-if="record.status === '待确认'" type="link" size="small" @click="confirmTicket(record)">确认</a-button>
                  <a-button v-if="record.status === '待评价'" type="link" size="small" @click="openRating(record.id)">评价</a-button>
                </a-space></template>
              </template>
            </a-table>
          </a-card>
          <a-card title="待办来源分布" size="small">
            <div class="sd-donut-wrap">
              <div class="sd-donut" style="background:conic-gradient(var(--border-subtle) 0 100%)"><div class="sd-donut-in"><b>{{ real.todos }}</b><span>待办总数</span></div></div>
              <div class="sd-legend">
                <div class="sd-legend-item"><span class="sd-legend-dot" style="background:#2f54eb" />工单 <b>{{ real.none }}</b></div>
                <div class="sd-legend-item"><span class="sd-legend-dot" style="background:#13a8a8" />审批 <b>{{ real.none }}</b></div>
                <div class="sd-legend-item"><span class="sd-legend-dot" style="background:#7c5cff" />评价 <b>{{ real.none }}</b></div>
              </div>
            </div>
            <div class="sd-callout sd-mt">门户「统一待办」组件已原生聚合各系统待办；服务台仅按 bizType 在 <span class="sd-mono">PortalTodoController.categoryOf()</span> 增加「工单」分类，点击后带令牌跳回原应用，无需新建待办接口。</div>
          </a-card>
        </div>
      </section>
    </template>

    <!-- ============ 真实后端交互弹窗 ============ -->
    <a-modal v-model:open="assignOpen" title="派单" ok-text="确认派单" @ok="doAssign">
      <a-form layout="vertical">
        <a-form-item label="处理人" required>
          <a-input v-model:value="assignForm.handlerName" readonly class="pick-input" placeholder="点击选择处理人" @click="openPersonPicker('assign')">
            <template #suffix><UserOutlined class="pick-icon" /></template>
          </a-input>
        </a-form-item>
        <a-form-item label="备注"><a-textarea v-model:value="assignForm.note" :rows="3" placeholder="选填" /></a-form-item>
      </a-form>
      <div class="sd-desc">本次派单 {{ assignForm.ids.length }} 条工单</div>
    </a-modal>
    <a-modal v-model:open="reassignOpen" title="转派工单" ok-text="确认转派" @ok="doReassign">
      <a-form layout="vertical">
        <a-form-item label="新的处理人" required>
          <a-input v-model:value="reassignForm.handlerName" readonly class="pick-input" placeholder="点击选择处理人" @click="openPersonPicker('reassign')">
            <template #suffix><UserOutlined class="pick-icon" /></template>
          </a-input>
        </a-form-item>
        <a-form-item label="转派原因"><a-textarea v-model:value="reassignForm.note" :rows="3" placeholder="选填" /></a-form-item>
      </a-form>
    </a-modal>
    <a-modal v-model:open="noteOpen" title="追加处理记录" ok-text="保存记录" @ok="saveNote">
      <a-form layout="vertical">
        <a-form-item label="处理记录" required><a-textarea v-model:value="noteForm.note" :rows="4" placeholder="请输入处理记录" /></a-form-item>
      </a-form>
    </a-modal>
    <a-modal v-model:open="collabOpen" title="发起跨组织协同" ok-text="创建协同工单" @ok="doCollab">
      <a-form layout="vertical">
        <a-form-item label="协同标题" required><a-input v-model:value="collabForm.title" placeholder="请输入协同事项标题" /></a-form-item>
        <a-form-item label="协同说明"><a-textarea v-model:value="collabForm.note" :rows="4" placeholder="选填" /></a-form-item>
      </a-form>
    </a-modal>
    <a-modal v-model:open="ratingOpen" title="评价工单" ok-text="提交评价" @ok="saveRating">
      <a-form layout="vertical">
        <a-form-item label="评分" required><a-rate v-model:value="ratingForm.score" /></a-form-item>
        <a-form-item label="评语"><a-textarea v-model:value="ratingForm.comment" :rows="3" placeholder="选填" /></a-form-item>
      </a-form>
    </a-modal>
    <a-modal v-model:open="faqOpen" title="贡献知识" ok-text="保存知识草稿" @ok="saveFaq">
      <a-form layout="vertical">
        <a-form-item label="问题" required><a-input v-model:value="faqForm.question" placeholder="请输入常见问题" /></a-form-item>
        <a-form-item label="答案" required><a-textarea v-model:value="faqForm.answer" :rows="5" placeholder="请输入答案" /></a-form-item>
      </a-form>
    </a-modal>
    <a-modal v-model:open="ruleOpen" title="分派规则" ok-text="保存规则" @ok="saveRule">
      <a-form layout="vertical">
        <a-form-item label="规则名称" required><a-input v-model:value="ruleForm.name" /></a-form-item>
        <a-form-item label="负责事项" required>
          <a-select v-model:value="ruleForm.itemCodes" mode="multiple" :options="serviceTypeOptions" :max-tag-count="2" placeholder="选择该规则负责的服务事项" />
        </a-form-item>
        <a-form-item label="负责部门" required>
          <a-input v-model:value="ruleForm.deptNames" readonly class="pick-input" placeholder="点击选择负责部门" @click="orgPickerOpen = true">
            <template #suffix><UserOutlined class="pick-icon" /></template>
          </a-input>
        </a-form-item>
        <a-form-item label="处理人" required>
          <a-input v-model:value="ruleForm.handlerName" readonly class="pick-input" placeholder="点击选择处理人" @click="openPersonPicker('rule')">
            <template #suffix><UserOutlined class="pick-icon" /></template>
          </a-input>
        </a-form-item>
        <a-form-item label="优先级"><a-input-number v-model:value="ruleForm.priority" :min="1" :max="99" style="width:100%" /></a-form-item>
        <a-form-item label="状态"><a-select v-model:value="ruleForm.enabled" :options="[{value:1,label:'生效'},{value:0,label:'停用'}]" /></a-form-item>
      </a-form>
    </a-modal>
    <a-modal v-model:open="dutyOpen" title="值班安排" ok-text="保存安排" @ok="saveDuty">
      <a-form layout="vertical">
        <a-form-item label="服务组" required><a-input v-model:value="dutyForm.teamName" /></a-form-item>
        <a-form-item label="值班日期" required><a-date-picker v-model:value="dutyForm.dutyDate" value-format="YYYY-MM-DD" style="width:100%" /></a-form-item>
        <a-form-item label="值班人" required>
          <a-input v-model:value="dutyForm.handlerName" readonly class="pick-input" placeholder="点击选择值班人" @click="openPersonPicker('duty')">
            <template #suffix><UserOutlined class="pick-icon" /></template>
          </a-input>
        </a-form-item>
        <a-form-item label="备份人">
          <a-input v-model:value="dutyForm.backupName" readonly class="pick-input" placeholder="点击选择备份人" @click="openPersonPicker('backup')">
            <template #suffix><UserOutlined class="pick-icon" /></template>
          </a-input>
        </a-form-item>
      </a-form>
    </a-modal>
    <EntityPickerModal v-model:open="personPickerOpen" :title="personPickerTitle" :columns="personColumns"
                       row-key="empNo" :initial-value="personPickerValue" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadPersonPicker" @confirm="onPersonPicked" />
    <EntityPickerModal v-model:open="orgPickerOpen" title="选择负责部门" :columns="orgPickerColumns"
                       multiple row-key="code" :initial-values="orgPickerValue" initial-match-key="name"
                       placeholder="部门名称 / 编码" :load="loadOrgPicker" @confirm-multi="onOrgsPicked" />
  </div>
</template>

<style scoped>
.sd-design { padding-bottom: 12px; }
/* 标题/工具栏行与下方卡片、表格之间留白，避免按钮贴住内容 */
.sd-design > .ft-head { margin-bottom: 12px; }
.sd-page-head { display: flex; align-items: flex-start; gap: 12px; }
.sd-eyebrow { font-size: 11px; letter-spacing: .08em; color: var(--muted); text-transform: uppercase; }
.sd-desc { font-size: 12px; color: var(--muted); }
.sd-mono { font-family: 'JetBrains Mono', monospace; font-size: .92em; }
.sd-muted { color: var(--muted); }
.sd-faint { color: var(--muted); opacity: .6; }
.sd-mt { margin-top: 12px; }
.grow { flex: 1 1 auto; }
.sd-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.sd-stack { display: flex; flex-direction: column; gap: 12px; min-width: 0; }
.sd-ellipsis { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.sd-cell-main { font-size: 12px; font-weight: 500; color: var(--text-base); }
.sd-cell-sub { font-size: 11px; color: var(--muted); margin-top: 2px; }
.sd-link { color: var(--brand); cursor: pointer; }
.sd-up { color: #f5222d; }

.sd-welcome { display: flex; align-items: center; gap: 20px; flex-wrap: wrap; padding: 16px 20px; margin-bottom: 12px; border: 1px solid var(--border-subtle); border-radius: 10px; background: var(--panel-bg); }
.sd-welcome-hi { font-size: 20px; font-weight: 650; letter-spacing: -.02em; margin: 4px 0 2px; }
.sd-stats { display: grid; grid-template-columns: repeat(4, minmax(0,1fr)); gap: 12px; }
.sd-stat { display: flex; flex-direction: column; gap: 5px; padding: 14px 16px; border: 1px solid var(--border-subtle); border-radius: 10px; background: var(--panel-bg); }
.sd-stat.clickable { cursor: pointer; }
.sd-stat.clickable:hover { border-color: var(--brand); }
.sd-stat-label { font-size: 12px; color: var(--muted); }
.sd-stat-value { font-size: 24px; line-height: 30px; color: var(--text-base); }
.sd-stat-value span { font-size: 12px; font-weight: 400; color: var(--muted); margin-left: 4px; }
.sd-stat-foot { font-size: 11px; color: var(--muted); }
.sd-grid-2-1 { display: grid; grid-template-columns: 2fr 1fr; gap: 12px; }
.sd-grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
/* 基础统计页：内容区撑满剩余高度，卡片与图表随可用高度拉伸 */
.sd-fill.ft-scroll { display: flex; flex-direction: column; overflow: hidden; }
.sd-fill > .sd-stats { flex: 0 0 auto; }
.sd-fill > .sd-grid-2 { flex: 1 1 0; min-height: 0; }
.sd-fill > .sd-grid-2 > :deep(.ant-card) { height: 100%; }
.sd-fill > .sd-grid-2 :deep(.ant-card-body) { height: calc(100% - 38px); min-height: 0; overflow: auto; }
.sd-fill :deep(.sd-bars) { height: 100%; min-height: 180px; }
/* 工作台同款铺满：欢迎区/统计卡保持自然高度，中间卡片区吃掉剩余高度 */
.sd-fill > .sd-welcome { flex: 0 0 auto; }
.sd-fill > .sd-grid-2-1 { flex: 1 1 0; min-height: 0; }
.sd-fill > .sd-grid-2-1 > :deep(.ant-card),
.sd-fill > .sd-grid-2-1 > :deep(.sd-stack) { height: 100%; min-height: 0; }
.sd-fill > .sd-grid-2-1 :deep(.ant-card-body) { height: calc(100% - 38px); min-height: 0; overflow: auto; }
.sd-fill > .sd-grid-2-1 > :deep(.sd-stack) { display: flex; flex-direction: column; gap: 12px; }
.sd-fill > .sd-grid-2-1 > :deep(.sd-stack) > :deep(.ant-card) { flex: 1 1 0; min-height: 0; }
.sd-fill > .sd-grid-2-1 > :deep(.sd-stack) :deep(.ant-card-body) { height: calc(100% - 38px); min-height: 0; overflow: auto; }
.sd-fill > :deep(.ant-card:last-child) { flex: 0 0 auto; }
/* 工作台「我的待办」卡片：表格无分页、最多 3 行，空态用自然高度即可，
   不能被列表页的 calc(100vh - 320px) 撑高，否则卡片 body 出现内部滚动条。 */
.sd-fill > .sd-grid-2-1 > :deep(.sd-todo-card > .ant-card-body) { overflow: hidden; }
.sd-todo-card :deep(.ant-table-placeholder) { min-height: 0; }
.sd-todo-card :deep(.ant-table-placeholder > td) { height: 160px; min-height: 160px; padding: 0; vertical-align: middle; }
/* 统计卡 + 卡片表格页（我的工单/工单池/满意度评价）整页不滚动：
   统计卡与概览卡固定高度，表格卡片吃掉剩余高度，空态填满、分页贴底。
   单次 :deep 穿透（连续 > :deep() > :deep() 会被编译器整条丢弃）。 */
.sd-fill-list.ft-scroll { display: flex; flex-direction: column; overflow: hidden; }
.sd-fill-list > .sd-stats,
.sd-fill-list > .sd-grid-2 { flex: 0 0 auto; }
.sd-fill-list > :deep(.ant-card) { flex: 1 1 0; min-height: 0; display: flex; flex-direction: column; }
.sd-fill-list > :deep(.ant-card > .ant-card-body) { flex: 1 1 0; min-height: 0; display: flex; flex-direction: column; overflow: hidden; }
.sd-fill-list :deep(.sd-table-wrap) { flex: 1 1 0; min-height: 0; display: flex; flex-direction: column; }
.sd-fill-list :deep(.ant-table-wrapper) { flex: 1 1 0; min-height: 0; display: flex; flex-direction: column; overflow-x: auto; }
.sd-fill-list :deep(.ant-spin-nested-loading),
.sd-fill-list :deep(.ant-spin-container) { flex: 1 1 0; min-height: 0; display: flex; flex-direction: column; }
.sd-fill-list :deep(.ant-table) { flex: 1 1 0; min-height: 0; display: flex; flex-direction: column; overflow: hidden; }
.sd-fill-list :deep(.ant-table-container) { flex: 1 1 0; min-height: 0; display: flex; flex-direction: column; }
.sd-fill-list :deep(.ant-table-content) { flex: 1 1 0; min-height: 0; }
.sd-fill-list :deep(.ant-table-content > table) { height: 100%; }
.sd-fill-list :deep(.ant-table-placeholder) { min-height: 0; }
.sd-fill-list :deep(.ant-table-placeholder > td) { height: 100%; min-height: 200px; padding: 0; vertical-align: middle; }
.sd-fill-list :deep(.ant-table-pagination.ant-pagination) { flex: 0 0 auto; position: sticky; bottom: 0; z-index: 5; margin: 8px 0 0; padding: 10px 0 0; background: var(--panel-bg); }
.sd-grid-side { display: grid; grid-template-columns: 280px 1fr; gap: 12px; align-items: start; }
.sd-cat-nav { display: flex; flex-direction: column; gap: 4px; }
.sd-cat-nav-item { display: flex; align-items: center; gap: 8px; padding: 8px 10px; border-radius: 6px; font-size: 12px; cursor: pointer; }
.sd-cat-nav-item:hover { background: rgba(47,84,235,.06); }
.sd-cat-nav-item.active { background: rgba(47,84,235,.12); color: var(--brand); font-weight: 600; }
.sd-cat-nav-item .ant-tag { margin-left: auto; }
.sd-faq-hero { text-align: center; padding: 26px 20px; border: 1px solid var(--border-subtle); border-radius: 10px; background: var(--panel-bg); }
.sd-faq-hero-title { font-size: 24px; font-weight: 650; letter-spacing: -.03em; margin: 8px 0; }
.sd-list { display: flex; flex-direction: column; gap: 10px; }
.sd-list-item { padding: 2px 0; }
.sd-list-row { display: flex; align-items: center; gap: 10px; font-size: 12px; }
.sd-kb-item { padding: 10px; border: 1px solid var(--border); border-radius: 8px; cursor: pointer; }
.sd-kb-item:hover { border-color: var(--brand); }
.sd-callout { padding: 10px 12px; border-radius: 8px; font-size: 12px; color: var(--text-base); background: rgba(47,84,235,.07); border: 1px solid rgba(47,84,235,.15); }
.sd-callout.warn { background: rgba(232,163,61,.08); border-color: rgba(232,163,61,.25); }
/* 相关知识推荐卡片：适度加大内边距，说明文字与知识条目之间留出间距 */
.sd-reco-card :deep(.ant-card-body) { padding: 14px 16px; }
.sd-reco-card .sd-list.sd-mt, .sd-reco-card .sd-cell-sub.sd-mt { margin-top: 14px; }
.sd-reco-card .sd-list { gap: 12px; }
.sd-reco-card .sd-kb-item { padding: 12px 14px; }
.sd-chain { display: flex; align-items: stretch; gap: 8px; flex-wrap: wrap; }
.sd-chain-node { flex: 1 1 150px; min-width: 150px; display: flex; flex-direction: column; gap: 4px; padding: 10px 12px; border: 1px solid var(--border-subtle); border-radius: 8px; background: var(--panel-bg); }
.sd-chain-node b { font-size: 12px; color: var(--text-base); }
.sd-chain-node span { font-size: 11px; color: var(--muted); }
.sd-chain-arrow { display: flex; align-items: center; color: var(--brand); font-size: 18px; font-weight: 600; }
.sd-kv { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 6px 0; font-size: 12px; border-bottom: 1px solid var(--border-subtle); }
.sd-kv:last-child { border-bottom: 0; }
.sd-detail-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; flex-wrap: wrap; }
.sd-detail-title { font-size: 17px; font-weight: 650; letter-spacing: -.02em; }
.sd-toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin: 10px 0 12px; }
.sd-table-wrap :deep(.ant-table-wrapper) { width: 100%; max-width: 100%; overflow-x: auto; }
.sd-toolbar :deep(.ant-btn-link) { padding-inline: 4px; }
.sd-hint { font-size: 11px; color: var(--muted); margin-top: 4px; }
.sd-form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.sd-form-grid .sd-full { grid-column: 1 / -1; }
.sd-form-foot { display: flex; justify-content: flex-end; gap: 8px; margin-top: 12px; }
.sd-upload-hint { margin: 0; font-size: 12px; color: var(--muted); }
.sd-catalog-grid { display: grid; grid-template-columns: repeat(4, minmax(0,1fr)); gap: 12px; margin-top: 12px; }
.sd-catalog-card { padding: 14px; border: 1px solid var(--border-subtle); border-radius: 10px; cursor: pointer; background: var(--panel-bg); display: flex; flex-direction: column; gap: 8px; }
.sd-catalog-card:hover { border-color: var(--brand); box-shadow: 0 4px 16px rgba(0,0,0,.06); }
.sd-cat-ico { width: 36px; height: 36px; border-radius: 9px; display: flex; align-items: center; justify-content: center; font-size: 18px; }
.sd-cat-name { font-size: 13px; font-weight: 600; }
.sd-cat-desc { font-size: 11px; color: var(--muted); min-height: 30px; }
.sd-cat-meta { display: flex; align-items: center; justify-content: space-between; gap: 6px; padding-top: 8px; margin-top: auto; border-top: 1px solid var(--border-subtle); font-size: 11px; }

.sd-lifecycle { display: flex; align-items: center; padding: 10px 4px; overflow-x: auto; }
.sd-life-step { display: flex; flex-direction: column; align-items: center; gap: 6px; flex: 0 0 auto; width: 64px; }
.sd-life-dot { width: 26px; height: 26px; border-radius: 50%; display: flex; align-items: center; justify-content: center; color: #fff; font-size: 12px; }
.sd-life-label { font-size: 11px; color: var(--muted); white-space: nowrap; }
.sd-life-step.active .sd-life-label { color: var(--brand); font-weight: 600; }
.sd-life-step.done .sd-life-label { color: var(--text-base); }
.sd-life-line { flex: 1 1 auto; height: 2px; min-width: 20px; }

.sd-bars { display: flex; align-items: flex-end; gap: 12px; height: 180px; padding-top: 12px; }
.sd-bar-col { flex: 1 1 auto; display: flex; flex-direction: column; align-items: center; justify-content: flex-end; height: 100%; gap: 6px; }
.sd-bar { width: 100%; max-width: 34px; background: var(--brand); border-radius: 4px 4px 0 0; min-height: 4px; }
.sd-bar.hot { background: #e8a33d; }
.sd-bar-lbl { font-size: 11px; color: var(--muted); white-space: nowrap; }
.sd-donut-wrap { display: flex; align-items: center; gap: 28px; flex-wrap: wrap; }
.sd-donut { width: 150px; height: 150px; border-radius: 50%; display: flex; align-items: center; justify-content: center; flex: 0 0 auto; }
.sd-donut-in { width: 104px; height: 104px; border-radius: 50%; background: var(--panel-bg); display: flex; flex-direction: column; align-items: center; justify-content: center; }
.sd-donut-in b { font-size: 24px; }
.sd-donut-in span { font-size: 11px; color: var(--muted); }
.sd-legend { display: flex; flex-direction: column; gap: 8px; font-size: 12px; }
.sd-legend-item { display: flex; align-items: center; gap: 8px; }
.sd-legend-dot { width: 9px; height: 9px; border-radius: 50%; }
.sd-hbar { display: flex; align-items: center; gap: 10px; margin-bottom: 10px; font-size: 12px; }
.sd-hbar-lbl { width: 110px; flex: 0 0 110px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.sd-hbar-track { flex: 1 1 auto; height: 9px; border-radius: 5px; background: var(--border-subtle); overflow: hidden; }
.sd-hbar-fill { height: 100%; border-radius: 5px; }
.sd-hbar-val { width: 66px; flex: 0 0 66px; text-align: right; font-family: 'JetBrains Mono', monospace; }

.pick-input { cursor: pointer; }
.pick-input :deep(input) { cursor: pointer; }
.pick-icon { color: var(--muted, #8a9099); }

/* 空态铺满内容区 + 分页固定右下角（设计视图所有列表统一口径） */
.sd-design :deep(.ant-table-placeholder) { min-height: calc(100vh - 320px); }
.sd-design :deep(.ant-table-placeholder > td) { height: calc(100vh - 320px); padding: 0; vertical-align: middle; }
.sd-design :deep(.ant-table-placeholder .ant-empty) { margin: 0; }
.sd-design :deep(.ant-table-pagination.ant-pagination) { position: sticky; bottom: 0; z-index: 5; margin: 8px 0 0; padding: 10px 0 0; background: var(--panel-bg); }
.sd-design :deep(.sd-table-wrap) { display: flex; flex-direction: column; min-height: 0; }

@media (max-width: 1200px) {
  .sd-stats { grid-template-columns: repeat(2, minmax(0,1fr)); }
  .sd-catalog-grid { grid-template-columns: repeat(2, minmax(0,1fr)); }
  .sd-grid-2-1, .sd-grid-2 { grid-template-columns: 1fr; }
}
</style>
