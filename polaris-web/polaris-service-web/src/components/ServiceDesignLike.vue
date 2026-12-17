<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { message, type TableColumnsType } from 'ant-design-vue'
import { UserOutlined } from '@ant-design/icons-vue'
import EntityPickerModal, { type PickerColumn, type PickerLoadParams, type PickerResult, type PickerRow } from '@shared/components/EntityPickerModal.vue'
import ServiceConversationCard from './ServiceConversationCard.vue'
import ServiceRichEditor from './ServiceRichEditor.vue'
import {
  services, slaRules, dispatchRules,
  faqs, crossOrg, todoStats, myTicketStat, serviceStats, overview, statusText, statusColor, priorityColor,
  CATEGORY_CODE, bootstrapServiceData, fetchTicketPage, fetchRatingPage, fetchTicketDetail,
  fetchTodoPage, fetchTodoStats, fetchMyTicketStat,
  type ServiceCategory
} from '@/data/serviceRuntime'
import { fetchPublicDict, get, post, put, type PageShell } from '@/api/app'
import { useUserStore } from '@/stores/user'
import { clientList, serverList } from '@/utils/table'
import { richTextForSave } from '@/utils/html'

const props = defineProps<{ section: string }>()
const route = useRoute()
const emit = defineEmits<{ (e: 'navigate', section: string, ticketId?: string): void }>()

const go = (s: string) => emit('navigate', s)
// 已评价：工单接口随单带出 rating（后端 fillRating），真分页后不再依赖全量评价数组。
const isRated = (row?: any) => Number(row?.rating?.stars || 0) > 0
// 当前工单的发起人评价，挂在处理记录末尾展示：得分/标签/备注/评价人。
const currentRating = computed(() => {
  const row = currentTicket.value as any
  if (!row) return null
  return row.rating && Number(row.rating.stars || 0) > 0 ? row.rating : null
})
// 发起人（申请人）判断：优先按 applicantId 精确匹配当前账号 ID，兜底按姓名/登录名；一个工单只有发起人有资格评价。
const isApplicant = (row?: any): boolean => {
  const aid = String(row?.applicantId || '').trim()
  const cid = String(store.accountId || '').trim()
  if (aid && cid && aid === cid) return true
  // 无账号 ID 时退回姓名匹配（老数据 / 无账号场景），但仍要求有姓名避免空值误命中。
  const who = String(row?.applicant || '').trim().toLowerCase()
  return !!who && currentUserNames.value.includes(who)
}
// 评价只在「发起人 + 已完成且未评价」的工单上出现；评价统一在「我的工单」列表里操作，详情页不再放评价按钮。
const canRateRow = (row?: any) => row?.status === 'done' && !isRated(row) && isApplicant(row)
// 催单依赖独立权限码 service:ticket:urge，不能只按状态判断（否则申请人必 403）。
const canUrge = (status?: string) => store.can('service:ticket:urge')
  && !['draft', 'done', 'closed'].includes(String(status || ''))
// 终态工单（已完成/已关闭/已驳回）只读，不再允许发消息。
const isTicketFinished = (status?: string) => ['done', 'closed'].includes(String(status || ''))

const lifeSteps = ['提交', '受理', '处理中', '待确认', '待评价', '已完成']
const lifeColors = ['#2f54eb', '#e8a33d', '#2f54eb', '#e8a33d', '#7c5cff', '#2eb872']
const lifeOf = (current: number) => lifeSteps.map((label, i) => ({
  label, done: i < current, active: i === current, color: lifeColors[i]
}))
// 状态 → 生命周期步骤：open=受理(1)、progress=处理中(2)、pending=待确认(3)、rate=待评价(4)、done/closed=已完成(5)
const STATUS_LIFE_STEP: Record<string, number> = {
  draft: 0, open: 1, progress: 2, urgent: 2, pending: 3, rate: 4, done: 5, closed: 5
}

const catalogCat = ref('全部服务')
// 服务目录 Tab：key 沿用分类名（过滤逻辑依赖它），perm 为配置化展示码。
const catalogTabs = [
  { key: '全部服务', label: '全部服务', perm: 'service:catalog:list:all-service' },
  { key: 'IT 服务', label: 'IT 服务', perm: 'service:catalog:list:it-service' },
  { key: '行政服务', label: '行政服务', perm: 'service:catalog:list:admin-service' },
  { key: 'HR 服务', label: 'HR 服务', perm: 'service:catalog:list:hr-service' }
]
const catalogKeyword = ref('')
const filteredServices = computed(() => services.filter((s) =>
  (catalogCat.value === '全部服务' || s.cat === catalogCat.value) &&
  (!catalogKeyword.value || s.name.includes(catalogKeyword.value) || s.id.includes(catalogKeyword.value))
))
// 分类计数只按真实事项统计，不写死数量。
const catalogCatCount = computed(() => ({
  all: services.length,
  it: services.filter((s) => s.cat === 'IT 服务').length,
  ad: services.filter((s) => s.cat === '行政服务').length,
  hr: services.filter((s) => s.cat === 'HR 服务').length
}))
const submitForm = reactive({
  cat: 'IT 服务' as ServiceCategory, service: 'IT-04',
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
  'IT 服务': 'IT 服务组', '行政服务': '行政服务组', 'HR 服务': '服务台坐席组'
}[submitForm.cat] || '服务台坐席组'))
// 服务承诺直接取服务目录事项 remark 里的 sla/owner（如「30 分钟响应 / 4 小时解决」），不再写死「—」。
const servicePromise = computed(() => {
  const raw = String(selectedService.value?.sla || '').trim()
  const owner = String(selectedService.value?.owner || '').trim() || ownerGroup.value
  if (!raw || raw === '按服务台 SLA 执行') return { response: '—', resolve: '—', owner }
  const parts = raw.split(/[\/／]/).map((s) => s.trim()).filter(Boolean)
  let response = parts[0] || '—'
  let resolve = parts[1] || '—'
  if (parts.length < 2) {
    const match = raw.match(/(.+?响应).*?[，,；;\s]+(.+?(?:解决|处置|完成))/)
    if (match) {
      response = match[1].trim()
      resolve = match[2].trim()
    }
  }
  return { response, resolve, owner }
})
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
// 从服务目录进入提交页：带入所点分类/事项，不再停留在默认项。
function submitFor(s: { id: string; cat?: string }) {
  openSubmit(s.cat && services.some((x) => x.id === s.id)
    ? { cat: s.cat as ServiceCategory, service: s.id }
    : undefined)
}
function submitFromCatalog() {
  const cat = catalogCat.value !== '全部服务' ? catalogCat.value as ServiceCategory : undefined
  openSubmit({ cat })
}
// 每次进入新建工单都从干净表单开始，避免把上一单富文本/附件带到新工单。
function resetSubmitForm() {
  submitForm.cat = 'IT 服务'
  submitForm.service = serviceOptionsByCat.value[0]?.value || ''
  submitForm.title = ''
  submitForm.priority = '高'
  submitForm.expect = ''
  submitForm.applicant = ''
  submitForm.org = ''
  submitForm.desc = ''
  // 期望完成时间默认按优先级自动计算。这里必须重算：reset 会清空 expect，
  // 从服务目录跳转走的是 SPA 内的 openSubmit，组件不重新挂载，只有强刷才会
  // 重新执行 setup 顶层的 recalcExpect()，否则字段一直是空的。
  recalcExpect()
}
function openSubmit(options?: { cat?: ServiceCategory; service?: string }) {
  resetSubmitForm()
  if (options?.cat) submitForm.cat = options.cat
  if (options?.service) submitForm.service = options.service
  // 重置后必须重新带出登录人所属部门，否则 dept_name 为空会导致自动派单匹配不到坐席。
  void applyApplicantDefault()
  go('submit')
}
const myTab = ref('all')
const poolTab = ref('open')
// 统一待办：业务无审批流，待办只有「待处理/已完成」两种状态，tab 按真实状态过滤才算闭环。
const todoTab = ref('all')
const myCatFilter = ref<string | undefined>(undefined)
const myTimeFilter = ref<string | undefined>(undefined)
const poolCatFilter = ref<string | undefined>(undefined)
const poolPriFilter = ref<string | undefined>(undefined)
// 我的工单角标：走列表同款 view=mine 的轻量计数（fetchMyTicketStat），
// 不依赖 overview——普通申请人没有 service:dashboard:view 权限，overview 会 403 导致角标全 0。
const myStat = computed(() => ({
  all: Number(myTicketStat.all || 0),
  progress: Number(myTicketStat.progress || 0),
  pending: Number(myTicketStat.pending || 0),
  done: Number(myTicketStat.done || 0)
}))
// Tab 权限码：与权限重构清单 service 段一致，纯前端展示码（接口仍用粗粒度 menu 码），
// 用 v-if 控制显隐、permName 取后台配置名。
const myTabs = computed(() => [
  { key: 'all', label: `全部 ${myStat.value.all}`, perm: 'service:ticket:list:all' },
  { key: 'progress', label: `处理中 ${myStat.value.progress}`, perm: 'service:ticket:list:processing' },
  { key: 'pending', label: `待确认 ${myStat.value.pending}`, perm: 'service:ticket:list:pending-confirm' },
  { key: 'done', label: `已完成 ${myStat.value.done}`, perm: 'service:ticket:list:done' }
])
const poolStat = computed(() => ({
  open: Number(overview.waiting || 0),
  progress: Number(overview.myHandle || 0),
  done: Number(overview.done || 0),
  urgent: Number(overview.urgent || 0)
}))
const poolTabs = computed(() => [
  { key: 'open', label: `待认领 ${poolStat.value.open}`, perm: 'service:pool:list:unclaimed' },
  { key: 'progress', label: `我处理中 ${poolStat.value.progress}`, perm: 'service:pool:list:my-processing' },
  { key: 'all', label: `全部工单 ${Number(overview.total || 0)}`, perm: 'service:pool:list:all-ticket' },
  { key: 'done', label: `已完成 ${poolStat.value.done}`, perm: 'service:pool:list:done' },
  { key: 'urgent', label: `超时预警 ${poolStat.value.urgent}`, perm: 'service:pool:list:timeout-alert' }
])
// 待办计数由后端聚合下发（真实总数，不受历史 limit=100 截断），页签/卡片都取真实值。
const todoStat = todoStats
const todoTabs = computed(() => [
  { key: 'all', label: `全部 ${todoStat.all}`, perm: 'service:todo:list:all' },
  { key: 'waiting', label: `待处理 ${todoStat.waiting}`, perm: 'service:todo:list:pending' },
  { key: 'done', label: `已完成 ${todoStat.done}`, perm: 'service:todo:list:done' }
])
// ---------- 各列表：服务端真分页（current/size/total 来自后端）----------
// 我的工单：view=mine，tab 映射后端 status；分类/时间筛选交给后端。
const myTicketList = serverList((p) => {
  const statusByTab: Record<string, string> = { progress: 'PROCESSING', pending: 'RESOLVED', done: 'CLOSED' }
  return fetchTicketPage({
    view: 'mine', current: p.current, size: p.size, keyword: p.keyword,
    status: statusByTab[myTab.value], category: myCatFilter.value
  }).then((r) => {
    let rows = r.rows
    // 时间筛选无法下推到当前接口口径，保留前端按当前页过滤（不改变 total 语义时够用）。
    if (myTimeFilter.value) {
      const days = myTimeFilter.value === '近 30 天' ? 30 : myTimeFilter.value === '近 90 天' ? 90 : 0
      rows = rows.filter((t) => {
        const ts = new Date(String(t.created || '').replace(' ', 'T')).getTime()
        if (Number.isNaN(ts)) return false
        if (days && Date.now() - ts > days * 86400000) return false
        if (myTimeFilter.value === '今年' && new Date(ts).getFullYear() !== new Date().getFullYear()) return false
        return true
      })
    }
    return { rows, total: r.total }
  })
})
// 工单池：open/progress/done/urgent 用各自视图与状态，全部工单用 view=all。
const poolList = serverList((p) => {
  const view = poolTab.value === 'progress' ? 'handle' : (poolTab.value === 'open' || poolTab.value === 'urgent' ? 'pool' : 'all')
  const statusByTab: Record<string, string> = {
    open: 'WAITING', progress: 'PROCESSING',
    done: 'CLOSED,REJECTED,CANCELLED,RESOLVED'
  }
  return fetchTicketPage({
    view, current: p.current, size: p.size, keyword: p.keyword,
    statuses: statusByTab[poolTab.value], category: poolCatFilter.value,
    urgency: poolPriFilter.value
  }).then((r) => ({
    // 超时预警：后端未单列 SLA 超时视图，用随单 slaOverdue 标记在当前页过滤。
    rows: poolTab.value === 'urgent' ? r.rows.filter((t) => t.slaOverdue || t.overdue) : r.rows,
    total: r.total
  }))
})
// 工单池勾选（仅待受理行可派单）
const poolSelected = ref<string[]>([])
// 切换工单池页签后清掉跨页签勾选，避免批量派单带上不可见工单；并重拉服务端分页。
watch(poolTab, () => { poolSelected.value = []; poolList.reload() })
watch([myTab, myCatFilter, myTimeFilter], () => myTicketList.reload())
watch([poolCatFilter, poolPriFilter], () => poolList.reload())
const onPoolSelect = (keys: (string | number)[]) => { poolSelected.value = keys.map(String) }
const poolCheckboxProps = (row: any) => ({ disabled: row.status !== 'open' })
// 批量派单用勾选行的真实 ID（rawId），不是工单号
const assignSelected = () => openAssign(
  poolList.filtered.filter((t) => poolSelected.value.includes(t.id)).map(ticketIdOf)
)
const slaList = clientList(() => slaRules, r => [r.id, r.service, r.level, r.escalate, r.enabled ? '已启用' : '已停用'])
const catalogCfgList = clientList(() => services, r => [r.id, r.name, r.cat, r.sla, r.owner])
const dispatchList = clientList(() => dispatchRules, r => [r.name, r.itemText, r.deptText, r.then, r.enabled ? '生效中' : '停用'])
const ratingList = serverList((p) => fetchRatingPage({ current: p.current, size: p.size, keyword: p.keyword }))
const ratingTagsText = (r: any) => Array.isArray(r?.tags) ? r.tags.join('、') : ''
const ratingCols = [
  { title: '工单号', dataIndex: 'ticket', width: 165 },
  { title: '标题', dataIndex: 'title', width: 200 },
  { title: '评价人', dataIndex: 'by', width: 90 },
  { title: '评分', dataIndex: 'stars', width: 120 },
  { title: '标签', dataIndex: 'tags', width: 160 },
  { title: '评语', dataIndex: 'comment', width: 260 },
  { title: '处理坐席', dataIndex: 'agent', width: 100 },
  { title: '时间', dataIndex: 'time', width: 150 }
]
// 工作台/知识沉淀的小样本数据：按服务端查询取少量行，不拉全量。
const workbenchTodos = ref<any[]>([])
const knowledgeRows = ref<any[]>([])
const knowledgeList = clientList(() => knowledgeRows.value, r => [r.id, r.title, r.service, r.agent])
async function loadWorkbenchSamples() {
  try {
    const [todo, done] = await Promise.all([
      fetchTicketPage({ view: 'handle', current: 1, size: 6 }),
      fetchTicketPage({ view: 'all', current: 1, size: 6, statuses: 'RESOLVED,CLOSED,REJECTED,CANCELLED' })
    ])
    workbenchTodos.value = todo.rows.filter((t) => !['done', 'closed'].includes(String(t.status || '')))
    knowledgeRows.value = done.rows
  } catch { workbenchTodos.value = []; knowledgeRows.value = [] }
}
const qualityList = clientList(() => qualityRows, r => r.map(String))
const crossOrgList = clientList(() => crossOrg, r => [r.id, r.title, r.from, r.to, r.owner, r.status])
// 统一待办改服务端真分页：状态页签下推后端按 readAt 过滤，关键词也走后端匹配。
const todoList = serverList((p) => fetchTodoPage({
  current: p.current, size: p.size, keyword: p.keyword,
  status: (todoTab.value === 'waiting' || todoTab.value === 'done') ? todoTab.value : 'all'
}))
// 切换页签重新拉第一页；统计数字由后端另给，不随分页变化。
watch(todoTab, () => todoList.reload())
const slaEnabled = reactive<Record<string, boolean>>(Object.fromEntries(slaRules.map((r) => [r.id, r.enabled])))
const catalogCfgEnabled = reactive<Record<string, boolean>>(Object.fromEntries(services.map((s) => [s.id, true])))
const faqKeyword = ref('')
// 默认只展示常见问题（featured=1）；输入关键词后覆盖全部 FAQ（含长尾问题），按浏览量降序。
const faqSearching = computed(() => Boolean(faqKeyword.value.trim()))
const filteredFaqs = computed(() => faqs
  .filter((f) => faqSearching.value
    ? f.q.includes(faqKeyword.value.trim()) || f.a.includes(faqKeyword.value.trim()) || String(f.cat || '').includes(faqKeyword.value.trim())
    : Number(f.featured) === 1)
  .slice()
  .sort((a, b) => Number(b.hits || 0) - Number(a.hits || 0)))
const featuredFaqCount = computed(() => faqs.filter((f) => Number(f.featured) === 1).length)
// FAQ 数量有限且前端已全量缓存，用客户端分页：列表只渲染当前页，标题仍显示命中总数。
const faqCurrent = ref(1)
const faqPageSize = ref(10)
const pagedFaqs = computed(() => {
  const start = (faqCurrent.value - 1) * faqPageSize.value
  return filteredFaqs.value.slice(start, start + faqPageSize.value)
})
const faqPagination = computed(() => ({
  current: faqCurrent.value,
  pageSize: faqPageSize.value,
  total: filteredFaqs.value.length,
  hideOnSinglePage: false,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
  position: ['bottomRight' as const]
}))
function onFaqPageChange(page: number, pageSize: number) {
  faqCurrent.value = page
  // 切每页条数时回到第一页，避免停留在越界页码导致空列表。
  if (pageSize !== faqPageSize.value) { faqPageSize.value = pageSize; faqCurrent.value = 1 }
}
watch(faqKeyword, () => { faqCurrent.value = 1 })
// 热门搜索 = 浏览量 Top5 的常见问题；无数据时自然空态。
const hotSearch = computed<Array<[string, number]>>(() => faqs
  .filter((f) => Number(f.featured) === 1 && Number(f.hits || 0) > 0)
  .sort((a, b) => Number(b.hits || 0) - Number(a.hits || 0))
  .slice(0, 5)
  .map((f) => [String(f.q || ''), Number(f.hits || 0)]))
// 自助成效 = 全部 FAQ 的「有帮助」累计数，来自真实反馈。
const selfServeHits = computed(() => faqs.reduce((sum, f) => sum + Number(f.hits || 0), 0))

const catOptions = ['IT 服务', '行政服务', 'HR 服务'].map((v) => ({ value: v, label: v }))
const prOptions = ['紧急', '高', '中', '低'].map((v) => ({ value: v, label: v }))
// 期望完成时间：按优先级累计“工作小时”，不跨午休/下班/周末简单加时钟。
const PRIORITY_WORK_HOURS: Record<string, number> = { 紧急: 1, 高: 2, 中: 4, 低: 8 }
const WORK_START_MIN = 9 * 60
const WORK_END_MIN = 18 * 60
const LUNCH_START_MIN = 12 * 60
const LUNCH_END_MIN = 13 * 60 + 30
const expectTouched = ref(false)
// 期望完成时间最早可选：当前时间之后至少 2 小时，不允许选过去或过近的时刻。
const MIN_EXPECT_LEAD_MS = 2 * 60 * 60 * 1000
function expectMinTime() { return new Date(Date.now() + MIN_EXPECT_LEAD_MS) }
function disabledExpectDate(current: any) {
  if (!current) return false
  // current 是当天 00:00 的 dayjs 对象；当天最后一刻都早于最早可选时刻，则整天禁选。
  return current.endOf('day').valueOf() < expectMinTime().getTime()
}
function disabledExpectTime(current: any) {
  const min = expectMinTime()
  const sameDay = current && current.year() === min.getFullYear() &&
    current.month() === min.getMonth() && current.date() === min.getDate()
  if (!sameDay) return {}
  const minHour = min.getHours()
  const minMinute = min.getMinutes()
  return {
    disabledHours: () => Array.from({ length: minHour }, (_, i) => i),
    disabledMinutes: (hour: number) =>
      hour === minHour ? Array.from({ length: minMinute + 1 }, (_, i) => i) : [],
    disabledSeconds: () => []
  }
}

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
  const auto = addWorkingHours(new Date(), PRIORITY_WORK_HOURS[submitForm.priority] ?? 8)
  const min = expectMinTime()
  // 基准取 max(按优先级算出, 现在+2h)，再向上取整到下一分钟：
  // ① formatDateTime 截到分钟，若不取整会落在 min 前几秒导致校验不过；
  // ② +1 分钟与面板 disabledExpectTime「禁用 min 所在分钟及更早」口径一致。
  const base = Math.max(auto.getTime(), min.getTime())
  submitForm.expect = formatDateTime(new Date(Math.ceil(base / 60000) * 60000))
}
// 手动输入可能绕过日期面板的禁用规则，提交前再校验一次。
function validateExpect(): boolean {
  const raw = String(submitForm.expect || '').trim()
  if (!raw) return true
  const ts = new Date(raw.replace(/-/g, '/')).getTime()
  if (!Number.isFinite(ts)) {
    message.warning('期望完成时间格式不正确')
    return false
  }
  // 与面板口径一致：禁用 min 所在分钟及更早，合法最早是下一分钟整点。
  const earliest = (Math.floor(expectMinTime().getTime() / 60000) + 1) * 60000
  if (ts < earliest) {
    message.warning('期望完成时间至少要比当前时间晚 2 小时')
    return false
  }
  return true
}
watch(() => submitForm.priority, () => { if (!expectTouched.value) recalcExpect() })
recalcExpect()
// 评分分布 / 各服务组满意度：全部由真实评价与工单数据派生，没有评价时保持空态。
const scoreDist = computed<Array<[number, number, string]>>(() => {
  const colors = ['#2eb872', '#7c5cff', '#2f54eb', '#e8a33d', '#e05252']
  return (overview.scoreDist || []).map((x: any, i: number): [number, number, string] =>
    [Number(x[0]), Number(x[1]), colors[i] || '#2f54eb'])
})
const groupScore = computed<Array<[string, string]>>(() =>
  (overview.groupScore || []).map((x: any): [string, string] => [String(x[0]), String(x[1])]))
// 知识沉淀候选的价值按该工单真实评分展示；真分页下 rating 随工单接口下发。
const knowledgeValue = (row: any): number => Number(row?.rating?.stars || 0)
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
const myCols = [...ticketCols, { title: '操作', key: 'action', width: 150, fixed: 'right' as const }]
const scrollCfg = { x: 1480 }

/** 按真实状态分布生成环形图 conic-gradient；全为 0 时返回空环。 */
function donutGradient(dist: { label: string; value: number; color: string }[]) {
  const total = dist.reduce((s, d) => s + d.value, 0)
  if (!total) return 'conic-gradient(var(--border-subtle) 0 100%)'
  let acc = 0
  const stops = dist.filter((d) => d.value > 0).map((d) => {
    const start = acc / total * 100
    acc += d.value
    return `${d.color} ${start}% ${acc / total * 100}%`
  })
  return `conic-gradient(${stops.join(',')})`
}

// 本地日期（不能用 toISOString：UTC 日在东八区 00:00~08:00 会落到前一天）
function localDateKey(d: Date = new Date()): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
const todayLabel = computed(() => {
  const d = new Date()
  const week = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'][d.getDay()]
  return `${week} · ${localDateKey(d)}`
})

/** 设计视图统计一律由后端 overview 全量聚合派生，不遍历当前页数组，也不展示设计稿演示数字。 */
const real = computed(() => {
  const weeklyBars = (overview.weeklyBars || []).map((b: any) => ({ label: String(b.date), value: Number(b.count || 0) }))
  const weeklyTotal = weeklyBars.reduce((sum: number, d: any) => sum + d.value, 0)
  const weeklyMax = Math.max(1, ...weeklyBars.map((d: any) => d.value))
  return {
    all: Number(overview.total || 0),
    open: Number(overview.waiting || 0),
    progress: Number(overview.processing || 0),
    pending: Number(overview.pending || 0),
    done: Number(overview.done || 0),
    urgent: Number(overview.urgent || 0),
    closed: Number(overview.closed || 0),
    today: Number(overview.today || 0),
    services: services.length,
    rules: dispatchRules.length,
    ratings: Number(overview.ratings || 0),
    faqs: faqs.length,
    todos: todoStats.waiting,
    sla: slaRules.length,
    cross: crossOrg.length,
    score: overview.score || '—',
    ratedTickets: Number(overview.ratedTickets || 0),
    coverage: overview.coverage || '0.0',
    fiveCount: Number(overview.fiveCount || 0),
    fiveRate: overview.fiveRate || '0.0',
    badCount: Number(overview.badCount || 0),
    statusDist: [
      { label: '已完成', value: Number(overview.done || 0), color: '#2eb872' },
      { label: '处理中', value: Number(overview.processing || 0), color: '#2f54eb' },
      { label: '待受理', value: Number(overview.waiting || 0), color: '#13a8a8' },
      { label: '待评价', value: Number(overview.pending || 0), color: '#7c5cff' },
      { label: '已超时', value: Number(overview.urgent || 0), color: '#e05252' }
    ],
    weeklyBars,
    weeklyTotal,
    weeklyMax,
    none: '—'
  }
})

// 热门服务事项 / 坐席工作量 / 趋势：全部走 overview SQL 聚合，不再遍历当前页数组。
// 后端已返回全量聚合结果：卡片只取 Top5，「查看全部」弹窗用完整列表。
const allHotServices = computed(() => {
  const rows = (overview.hotServices || []).map((r: any) => {
    const name = String(r.name || '')
    const matched = services.find((s) => s.id === name || s.name === name)
    return { id: matched?.id || name, name: matched?.name || name, count: Number(r.count || 0), color: matched?.color || '#2f54eb' }
  })
  const max = Math.max(1, ...rows.map((r: any) => r.count))
  return rows.map((r: any) => ({ ...r, percent: r.count / max * 100 }))
})
const hotServices = computed(() => allHotServices.value.slice(0, 5))

const allAgentWorkload = computed(() => {
  const rows = (overview.agentWorkload || []).map((r: any) => ({
    name: String(r.name || ''), count: Number(r.count || 0), active: Number(r.active || 0)
  }))
  const max = Math.max(1, ...rows.map((r: any) => r.count))
  return rows.map((r: any) => ({
    ...r, percent: r.count / max * 100, color: r.count >= 7 ? '#e8a33d' : '#2f54eb'
  }))
})
const agentWorkload = computed(() => allAgentWorkload.value.slice(0, 5))

const hotAllOpen = ref(false)
const agentAllOpen = ref(false)
const hotAllColumns: TableColumnsType = [
  { title: '序号', key: 'index', width: 70 },
  { title: '服务事项', dataIndex: 'name', key: 'name' },
  { title: '工单数', dataIndex: 'count', key: 'count', width: 120, align: 'right' },
  { title: '占比', key: 'percent', width: 120, align: 'right' }
]
const agentAllColumns: TableColumnsType = [
  { title: '序号', key: 'index', width: 70 },
  { title: '处理人', dataIndex: 'name', key: 'name' },
  { title: '累计工单', dataIndex: 'count', key: 'count', width: 120, align: 'right' },
  { title: '处理中', dataIndex: 'active', key: 'active', width: 110, align: 'right' },
  { title: '占比', key: 'percent', width: 110, align: 'right' }
]

// 坐席「当前在处理 N 单」从 overview.agentWorkload.active 取全量聚合值。
const activeCountOf = (name?: string): number => {
  const who = String(name || '').trim().toLowerCase()
  if (!who) return 0
  const hit = (overview.agentWorkload || []).find((r: any) => String(r.name || '').trim().toLowerCase() === who)
  return hit ? Number(hit.active || 0) : 0
}
// 近 7 周工单趋势：overview 后端按自然周聚合，前端只做百分比换算。
const weeklyTrend = computed(() => {
  const rows = (overview.weeklyTrend || []).map((b: any) => ({ label: String(b.date), value: Number(b.count || 0) }))
  const max = Math.max(1, ...rows.map((b: any) => b.value))
  return rows.map((b: any) => ({ label: b.label, value: b.value, percent: b.value / max * 100 }))
})

// ---------- 设计视图按钮接真实后端 ----------
const store = useUserStore()

// 默认落到有权限的 Tab：只授部分页签的角色不会停在已隐藏的页签上。
// 在权限名加载完成后回退一次（store.me 异步），后续由用户点击切换。
watch(() => store.me, () => {
  if (!store.me) return
  if (!store.can(myTabs.value.find((t) => t.key === myTab.value)?.perm || '')) {
    myTab.value = myTabs.value.find((t) => store.can(t.perm))?.key || myTab.value
  }
  if (!store.can(poolTabs.value.find((t) => t.key === poolTab.value)?.perm || '')) {
    poolTab.value = poolTabs.value.find((t) => store.can(t.perm))?.key || poolTab.value
  }
  if (!store.can(todoTabs.value.find((t) => t.key === todoTab.value)?.perm || '')) {
    todoTab.value = todoTabs.value.find((t) => store.can(t.perm))?.key || todoTab.value
  }
  if (!store.can(catalogTabs.find((t) => t.key === catalogCat.value)?.perm || '')) {
    catalogCat.value = catalogTabs.find((t) => store.can(t.perm))?.key || catalogCat.value
  }
}, { immediate: true })

/** 各页面「刷新」按钮权限码：名称取 sso_permission.name，文档未收录的页面保留内置文案。 */
const SECTION_REFRESH_PERMS: Record<string, string> = {
  dashboard: 'service:dashboard:view:refresh',
  catalog: 'service:catalog:list:refresh',
  'my-tickets': 'service:ticket:list:refresh',
  'ticket-pool': 'service:pool:list:refresh',
  dispatch: 'service:rule:list:refresh',
  satisfaction: 'service:satisfaction:list:refresh',
  'unified-todo': 'service:todo:list:refresh'
}
function sectionRefreshPerm(): string | undefined {
  return SECTION_REFRESH_PERMS[props.section]
}
function canRefreshSection(): boolean {
  const code = sectionRefreshPerm()
  return !code || store.can(code)
}
function sectionRefreshLabel(): string {
  const code = sectionRefreshPerm()
  return code ? store.permName(code, '刷新') : '刷新'
}

// 当前登录人的姓名/登录名，统一用于判断工单是否派给自己。
// handlerName 存的是 EHR 中文姓名；登录名仅作兼容兜底。
const currentUserNames = computed(() => [store.displayName, store.username]
  .map((v) => String(v || '').trim().toLowerCase())
  .filter(Boolean))
const isCurrentAgent = (row?: any): boolean => {
  const agent = String(row?.agent || '').trim().toLowerCase()
  return !!agent && currentUserNames.value.includes(agent)
}
// ---------- 处理记录操作人统一显示中文姓名 ----------
// 后端 AccountContext 只带登录名，系统动作日志写的是登录名；这里按 EHR 活跃员工
// 把「登录名/工号/账号ID」统一翻译成中文姓名，供对话气泡与左右分栏使用。
interface OrgEmployee { id: string; name: string; empNo: string; orgId: string }
const orgEmployees = ref<OrgEmployee[]>([])
let employeesLoaded = false
async function ensureEmployees(): Promise<OrgEmployee[]> {
  if (employeesLoaded) return orgEmployees.value
  try {
    orgEmployees.value = await get<OrgEmployee[]>('/api/contract/orgs/employees/active') || []
  } catch { orgEmployees.value = [] }
  employeesLoaded = true
  return orgEmployees.value
}
function displayNameOf(raw?: string): string {
  const name = String(raw || '').trim()
  if (!name) return ''
  const key = name.toLowerCase()
  // 当前登录人：历史日志存的是登录名，统一回显为中文姓名
  if (currentUserNames.value.includes(key)) return store.displayName || name
  const hit = orgEmployees.value.find((e) =>
    String(e.empNo || '').toLowerCase() === key ||
    String(e.name || '').toLowerCase() === key ||
    String(e.id) === name
  )
  return hit?.name || name
}
// 工作台「我的待办」只展示派给当前接单人的未完结工单。
// 工单池仍按数据权限展示组织内全部工单，不能用全局 tickets 直接当个人待办。
const myTodoTickets = computed(() => workbenchTodos.value.filter((t) =>
  isCurrentAgent(t) && !['done', 'closed'].includes(String(t.status || ''))
))
// 工作台「待我处理」只数当前接单人仍需动手的工单，和「处理」按钮的可见口径一致。
const myPendingTickets = computed(() => myTodoTickets.value.filter((t) =>
  ['open', 'progress', 'urgent'].includes(String(t.status || ''))
))
// 工单 ID 持久化在 URL query（?ticket=工单号），强刷后从 URL 恢复，避免详情/处理页重挂载后数据全空。
const currentTicketId = ref(String(route.query.ticket || ''))
// 浏览器前进/后退或地址栏改 query 时同步当前工单；只在详情/处理类 section 生效，避免其它页面被污染。
watch(() => route.query.ticket, (v) => {
  const id = String(v || '')
  if (['ticket-detail', 'handle'].includes(props.section) && id) currentTicketId.value = id
})
const EMPTY_TICKET = {
  id: '', rawId: '', title: '', status: 'open', priority: '普通', applicant: '', dept: '', org: '',
  agent: '', sla: '—', desc: '', service: '', cat: '', created: '', updated: ''
}
// 详情/处理页工单按 ID 单独取（真分页下列表只含当前页，不能从全量数组里找）。
const currentTicket = ref<any>({ ...EMPTY_TICKET })
// 提单附件：后端按 file_id 实时签名；与 App 端一样并入对话顶部展示。
const ticketAttachments = ref<Array<{ fileId?: string; name?: string; url?: string }>>([])
async function loadCurrentTicket() {
  const id = String(currentTicketId.value || '')
  if (!id) { currentTicket.value = { ...EMPTY_TICKET }; ticketAttachments.value = []; return }
  try {
    const row = await fetchTicketDetail(id)
    currentTicket.value = row || { ...EMPTY_TICKET }
  } catch { currentTicket.value = { ...EMPTY_TICKET } }
  const rawId = ticketIdOf(currentTicket.value)
  try {
    ticketAttachments.value = rawId
      ? await get<Array<{ fileId?: string; name?: string; url?: string }>>(`/api/service/tickets/${rawId}/attachments`) || []
      : []
  } catch { ticketAttachments.value = [] }
}
const ticketIdOf = (row: any) => String(row?.rawId || row?.id || '')
// 待确认（RESOLVED→pending）时，申请人在工单详情页可直接确认完成/打回；确认后工单关闭，对话自动禁言。
// 坐席侧「接单处理」页不展示：后端 close/reopen 校验发起人，坐席点了只会 403。
// 判据以日志中的 RESOLVE 动作为准：对话区每 5 秒轮询日志，工单状态只在整页加载时刷新，
// 若只看 page 里的 status，坐席点「申请处理完成」后申请人要等到手动刷新才看得到按钮。
const hasResolveAwaiting = computed(() => {
  const rows = ticketLogs.value || []
  for (let i = rows.length - 1; i >= 0; i--) {
    const action = String(rows[i]?.action || '').toUpperCase()
    if (action === 'CLOSE' || action === 'REOPEN' || action === 'REJECTED' || action === 'CANCELLED') return false
    if (action === 'RESOLVE') return true
  }
  return false
})
const canConfirmCurrent = computed(() => {
  const row = currentTicket.value
  if (!isApplicant(row) || !store.can('service:ticket:close')) return false
  const status = String(row?.status || '')
  if (['done', 'closed'].includes(status)) return false
  return status === 'pending' || hasResolveAwaiting.value
})
// 申请人点「确认完成」后日志出现 CLOSE，但整页 status 仍是缓存的 pending。
// 对话区必须立刻切只读，否则会残留「存草稿/发送记录」输入区。
const hasConfirmCompleted = computed(() => {
  const rows = ticketLogs.value || []
  for (let i = rows.length - 1; i >= 0; i--) {
    const action = String(rows[i]?.action || '').toUpperCase()
    if (action === 'CLOSE' || action === 'REJECTED' || action === 'CANCELLED') return true
    if (action === 'RESOLVE' || action === 'REOPEN') return false
  }
  return false
})
const conversationReadonly = computed(() =>
  isTicketFinished(currentTicket.value.status) || hasConfirmCompleted.value)
// 待办行带 sourceNo（工单号）与 link；真分页后按工单号走站内跳转，保留同应用 SPA 导航。
function ticketOfTodo(row: any) {
  const no = String(row?.sourceNo || '').trim()
  return no || null
}
// 待办「处理」跳接单处理页（handle），「查看」跳详情；均走 SPA 导航（携带 ticket 参数支持强刷恢复）。
async function openTodo(row: any) {
  const no = ticketOfTodo(row)
  if (no) {
    const isPendingTodo = String(row?.status || '') === '待处理'
    try {
      // 取一次详情判定是否派给自己、是否已完结，决定跳处理页还是详情页。
      const ticket = await fetchTicketDetail(no)
      if (ticket) {
        const unfinished = !['done', 'closed'].includes(String(ticket.status || ''))
        const handlerView = isPendingTodo && unfinished && isCurrentAgent(ticket)
        openTicket(String(ticket.rawId || ticket.id || no), handlerView ? 'handle' : 'ticket-detail')
        return
      }
    } catch { /* 取详情失败则退回链接 */ }
    openTicket(no, isPendingTodo ? 'handle' : 'ticket-detail')
    return
  }
  const link = String(row?.link || '')
  if (link) { window.open(link, '_blank'); return }
  message.warning('未找到关联工单')
}
const todoRowProps = (row: any) => ({ onClick: () => openTodo(row) })
// 详情/接单处理页的进度条跟随当前工单状态
const currentLifecycle = computed(() => lifeOf(STATUS_LIFE_STEP[currentTicket.value.status] ?? 1))
// 工作台「我的待办」：点击某行即选中该工单，下方生命周期按该工单状态联动；默认选中第一行。
const dashboardSelectedId = ref('')
watch(myTodoTickets, (list) => {
  if (!list.some((t) => ticketIdOf(t) === dashboardSelectedId.value)) {
    dashboardSelectedId.value = ticketIdOf(list[0] || {}) || ''
  }
}, { immediate: true })
const dashboardTicket = computed(() =>
  myTodoTickets.value.find((t) => ticketIdOf(t) === dashboardSelectedId.value) || myTodoTickets.value[0] || null)
const dashboardLifecycle = computed(() =>
  lifeOf(dashboardTicket.value ? (STATUS_LIFE_STEP[String(dashboardTicket.value.status)] ?? 1) : 1))
function selectDashboardTicket(row: any) {
  dashboardSelectedId.value = ticketIdOf(row)
}

// 人员字段只存姓名；所属组织由所选人员的 EHR 部门自动带出、只读不可改
type PersonPickerField = 'applicant' | 'assign' | 'reassign' | 'rule'
const personPickerOpen = ref(false)
const personPickerField = ref<PersonPickerField>('applicant')
const personPickerTitle = computed(() => ({
  applicant: '选择申请人', assign: '选择处理人', reassign: '选择新的处理人',
  rule: '选择处理人'
}[personPickerField.value]))
const personColumns: PickerColumn[] = [
  { title: '姓名', dataIndex: 'name', width: 110 },
  { title: '工号', dataIndex: 'empNo', width: 130 },
  { title: '所在部门', dataIndex: 'orgName', ellipsis: true }
]
const orgNodes = ref<Array<{ id: string; parentId?: string | null; name: string; code?: string; typeName?: string; employeeCount?: number }>>([])
const orgNameOf = (orgId?: string) => orgId ? (orgNodes.value.find((n) => n.id === orgId)?.name || '') : ''
async function ensureOrgNodes() {
  if (orgNodes.value.length) return
  try {
    orgNodes.value = await get<Array<{ id: string; parentId?: string | null; name: string; code?: string; typeName?: string; employeeCount?: number }>>('/api/contract/orgs/tree') || []
  } catch { orgNodes.value = [] }
}
async function loadPersonPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    await ensureOrgNodes()
    const res = await get<PageShell<{ name: string; empNo: string; orgId: string }>>(
      '/api/contract/orgs/employees/active/page',
      { keyword: params.keyword, page: params.page, size: params.size })
    return {
      records: (res?.records || []).map((e) => ({
        name: e.name, empNo: e.empNo, orgName: orgNameOf(e.orgId), orgId: e.orgId
      })),
      total: res?.total || 0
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
      // 手选后取消尚未返回的默认值填充，避免异步 EHR 结果覆盖人工选择。
      applicantDefaultSeq++
      submitForm.applicant = name
      submitForm.org = row.orgName || ''
      break
    case 'assign': assignForm.handlerName = name; break
    case 'reassign': reassignForm.handlerName = name; break
    case 'rule':
      ruleForm.handlerName = name
      ruleForm.handlerOrg = row.orgName || ''
      break
  }
  personPickerOpen.value = false
}
// 申请人/组织默认值：不仅首屏加载要做，每次「新建工单」重置表单后也要重新带出。
// 用序号防止异步返回覆盖用户在弹窗里刚手选的申请人。
let applicantDefaultSeq = 0
async function applyApplicantDefault(seq = ++applicantDefaultSeq) {
  try {
    await ensureOrgNodes()
    const all = await ensureEmployees()
    // 用账号 ID 命中 EHR 中文姓名；老账号 / 无账号 ID 时再退回工号、昵称。
    const me = all.find((e) => String(e.id) === String(store.accountId)) ||
      all.find((e) => e.empNo === store.username || e.name === store.displayName)
    if (seq !== applicantDefaultSeq) return
    if (me) {
      submitForm.applicant = me.name
      submitForm.org = orgNameOf(me.orgId)
      return
    }
  } catch {
    // EHR 拉取失败不影响表单，保持当前值。
  }
  if (seq !== applicantDefaultSeq) return
  if (!String(submitForm.applicant || '').trim()) submitForm.applicant = store.displayName || ''
}
// 满意度标签候选来自 settings 字典 service.satisfaction_tag；拉取失败保持空数组，不写死选项。
const tagOptions = ref<Array<{ value: string; label: string }>>([])
async function initRatingTags() {
  try {
    tagOptions.value = (await fetchPublicDict('service.satisfaction_tag')).map((d) => ({
      value: d.value, label: d.label
    }))
  } catch { tagOptions.value = [] }
}
/** 统一刷新：概览统计 + 四个真分页列表（含待办）+ 工作台小样本。 */
async function refreshAll() {
  await bootstrapServiceData()
  await Promise.all([
    myTicketList.reload(), poolList.reload(), ratingList.reload(), todoList.reload(),
    fetchTodoStats(), fetchMyTicketStat(), loadWorkbenchSamples()
  ])
}
onMounted(() => {
  void applyApplicantDefault()
  void initRatingTags()
  void refreshAll()
})

function openTicket(id: string, section: string) {
  currentTicketId.value = id
  emit('navigate', section, id)
}

// 图片统一走富文本插图：上传后写进 description/处理记录 HTML，不再有独立附件通道。
const ticketLogs = ref<any[]>([])
async function loadTicketLogs(silent = false, syncTicket = true) {
  const id = ticketIdOf(currentTicket.value)
  if (!id) { ticketLogs.value = []; return }
  try {
    await ensureEmployees()
    const rows = await get<any[]>(`/api/service/tickets/${id}/logs`) || []
    // 系统动作日志后端写的是登录名，展示前统一回显中文姓名。
    // EHR 员工接口不带登录名，先用本工单的 applicantName 原始登录名做精确映射，
    // 再按动作归属把坐席登录名回显为当前处理人姓名；NOTE 日志后端已是中文名，保持不变。
    const ticket = currentTicket.value as any
    const applicantRaw = String(ticket?.applicantRaw || '').trim().toLowerCase()
    const applicantName = String(ticket?.applicant || '').trim()
    const agentName = String(ticket?.agent || '').trim()
    const agentActions = new Set(['CLAIM', 'RESOLVE', 'ASSIGN', 'REASSIGN', 'AUTO_ASSIGN'])
    const normalized = rows.map((r) => {
      const raw = String(r.operatorName || '').trim()
      const key = raw.toLowerCase()
      let name = displayNameOf(raw)
      if (applicantRaw && key === applicantRaw && applicantName) name = applicantName
      else if (name === raw && /^[a-z0-9_.-]+$/i.test(raw) && agentName && agentName !== '—'
        && agentActions.has(String(r.action || '').toUpperCase())) name = agentName
      return { ...r, operatorName: name }
    })
    // 对话区每 5 秒轮询日志，工单状态只在整页加载时取；检测到新的流转动作就同步刷新工单，
    // 否则申请人看到「处理完成」消息时，列表状态/生命周期/确认按钮仍停留在旧状态。
    const prevIds = new Set(ticketLogs.value.map((r) => String(r.id || '')))
    const stateActions = new Set(['RESOLVE', 'CLOSE', 'REOPEN', 'CLAIM', 'ASSIGN', 'AUTO_ASSIGN', 'REJECTED', 'CANCELLED'])
    const hasNewState = syncTicket && normalized.some((r) =>
      !prevIds.has(String(r.id || '')) && stateActions.has(String(r.action || '').toUpperCase()))
    ticketLogs.value = normalized
    if (hasNewState) void refreshAll()
  } catch { if (!silent) ticketLogs.value = [] }
}
// 对话区监听新消息：详情/处理页打开时每 5 秒拉一次，切走或切换工单即清理。
let logPollTimer: ReturnType<typeof setInterval> | null = null
function stopLogPoll() {
  if (logPollTimer) { clearInterval(logPollTimer); logPollTimer = null }
}
function startLogPoll() {
  stopLogPoll()
  logPollTimer = setInterval(() => { void loadTicketLogs(true) }, 5000)
}
watch([() => props.section, () => currentTicketId.value], ([section, id]) => {
  if ((section === 'ticket-detail' || section === 'handle') && id) {
    void loadCurrentTicket().then(() => loadTicketLogs())
    startLogPoll()
  } else {
    stopLogPoll()
    ticketLogs.value = []
  }
}, { immediate: true })
onBeforeUnmount(stopLogPoll)

async function run(action: () => Promise<unknown>, ok: string, shouldRefresh = true): Promise<boolean> {
  try {
    await action()
    if (ok) message.success(ok)
    if (shouldRefresh) await refreshAll()
    return true
  } catch (e: any) {
    message.error(e?.message || '操作失败')
    return false
  }
}

/** 导出全量工单：真分页下逐页从服务端拉取后一次性导出，不依赖当前页数组。 */
async function exportAllTickets(filename: string, columns: Array<{ title: string; dataIndex?: string; key?: string }>) {
  const all: any[] = []
  let current = 1
  const size = 500
  while (true) {
    const page = await fetchTicketPage({ view: 'all', current, size })
    all.push(...page.rows)
    if (!page.rows.length || all.length >= page.total) break
    current += 1
  }
  exportCsv(filename, all, columns)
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
    description: richTextForSave(submitForm.desc),
    deptName: submitForm.org,
    orgCode: '',
    expectDate: submitForm.expect || undefined,
    sourceNo: ''
  }
}

// 自动带出的期望时间基准是打开表单那一刻的「现在」；填表耗时越久越可能不再满足「晚于当前时间 2 小时」。
// 提交前对用户未手动改过的时间按当前时刻重算，避免"自己带出来的时间反而提交不了"。
function refreshExpectIfAuto() {
  if (!expectTouched.value) recalcExpect()
}

async function saveDraft() {
  refreshExpectIfAuto()
  if (!validateExpect()) return
  await run(() => post('/api/service/tickets', ticketPayload()), '草稿已保存')
}

async function submitTicket() {
  refreshExpectIfAuto()
  if (!validateExpect()) return
  const ok = await run(async () => {
    const saved = await post<{ id: string; no: string }>('/api/service/tickets', ticketPayload())
    if (saved?.id) await post(`/api/service/tickets/${saved.id}/submit`)
  }, '', false)
  if (!ok) return
  message.success('工单已提交并进入后续流程')
  await refreshAll()
  go('my-tickets')
}

async function claimTicket(row: any) {
  await run(() => post(`/api/service/tickets/${ticketIdOf(row)}/claim`, {
    handlerName: store.displayName || '', note: '工单池认领'
  }), `工单 ${row.id} 已认领`)
}

async function confirmTicket(row: any) {
  const ok = await run(() => post(`/api/service/tickets/${ticketIdOf(row)}/close`, { note: '申请人确认完成' }), '工单已确认完成')
  if (ok) {
    await refreshAll()
    void loadTicketLogs(false, false)
  }
}

const reopenOpen = ref(false)
const reopenForm = reactive({ id: '', note: '' })
function reopenTicket(row: any) {
  reopenForm.id = ticketIdOf(row)
  reopenForm.note = ''
  reopenOpen.value = true
}
async function doReopen() {
  const note = reopenForm.note.trim() || '申请人确认未解决，退回处理中'
  const ok = await run(() => post(`/api/service/tickets/${reopenForm.id}/reopen`, { note }),
    '工单已打回，退回处理中')
  if (ok) {
    reopenOpen.value = false
    await refreshAll()
    void loadTicketLogs(false, false)
  }
}

async function urgeTicket(row: any) {
  await run(() => post(`/api/service/tickets/${ticketIdOf(row)}/urge`, { note: '申请人催办' }), '催单提醒已发送')
}

async function resolveTicket() {
  const row = currentTicket.value
  if (!store.can('service:ticket:resolve')) { message.error('没有处理工单的权限'); return }
  if (row.status !== 'progress' || !isCurrentAgent(row)) { message.error('只能处理指派给自己的工单'); return }
  await run(() => post(`/api/service/tickets/${ticketIdOf(row)}/resolve`, { note: '处理完成，等待申请人确认' }),
    '工单已标记为已解决，等待申请人确认')
}

const ratingOpen = ref(false)
const ratingForm = reactive({ ticket: '', score: 5, comment: '', tags: [] as string[] })
function openRating(ticketNo?: string) {
  ratingForm.ticket = ticketNo || currentTicket.value.id
  ratingForm.score = 5
  ratingForm.comment = ''
  ratingForm.tags = []
  ratingOpen.value = true
}
const ratingSaving = ref(false)
// 对话区内联打分：用当前工单号直接校验+提交，提交成功后刷新列表，canRateRow 变 false，打分条自动收起。
async function submitInlineRating(score: number, comment: string, tags: string[]) {
  const row = currentTicket.value
  if (!canRateRow(row)) { message.error('只有发起人可以评价已完成的工单'); return }
  const ticketId = ticketIdOf(row)
  if (!ticketId) { message.error('未找到对应工单'); return }
  if (ratingSaving.value) return
  ratingSaving.value = true
  try {
    await run(() => post('/api/service/satisfactions', { ticketId, score, comment, tags }), '评价已提交')
  } finally {
    ratingSaving.value = false
  }
}
async function saveRating() {
  if (ratingSaving.value) return
  // 真分页下列表只含当前页：评价目标不在当前页时按工单号单独取详情，不误用 currentTicket。
  const row = await fetchTicketDetail(ratingForm.ticket)
  if (!row) { message.error('未找到对应工单'); return }
  if (!canRateRow(row)) { message.error('只有发起人可以评价已完成的工单'); return }
  // 雪花 ID 必须按字符串传，Number() 会丢精度导致 ticket_id 存错
  const ticketId = ticketIdOf(row)
  if (!ticketId) { message.error('未找到对应工单'); return }
  ratingSaving.value = true
  try {
    const ok =     await run(() => post('/api/service/satisfactions', {
      ticketId, score: ratingForm.score, comment: ratingForm.comment, tags: ratingForm.tags
    }), '评价已提交')
    if (ok) ratingOpen.value = false
  } finally {
    ratingSaving.value = false
  }
}

const assignOpen = ref(false)
const assignForm = reactive({ ids: [] as string[], handlerName: '', note: '' })
function openAssign(ids: string[]) {
  // 调用方已传工单 ID 字符串，此处不能再按工单行二次映射，否则 ID 会全部变成空串
  assignForm.ids = ids.map((id) => String(id ?? '')).filter(Boolean)
  if (!assignForm.ids.length) {
    message.error('请先选择需要派单的工单')
    return
  }
  assignForm.handlerName = ''
  assignForm.note = ''
  assignOpen.value = true
}
async function doAssign() {
  if (!assignForm.ids.length) {
    message.error('请先选择需要派单的工单')
    return
  }
  if (!assignForm.handlerName.trim()) {
    message.error('请选择处理人')
    return
  }
  const ok = await run(() => post('/api/service/tickets/batch-assign', {
    ticketIds: assignForm.ids, handlerName: assignForm.handlerName.trim(), note: assignForm.note
  }), '派单成功')
  if (ok) {
    assignOpen.value = false
    await refreshAll()
  }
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
  if (!reassignForm.handlerName.trim()) { message.error('请选择新的处理人'); return }
  const ok = await run(() => post(`/api/service/tickets/${reassignForm.id}/reassign`, {
    handlerName: reassignForm.handlerName.trim(), note: reassignForm.note
  }), '工单已转派')
  if (ok) reassignOpen.value = false
}

const noteForm = reactive({ id: '', note: '', internalNote: '' })
// 切换工单/页面时清掉未发送的处理记录，避免把上一单的富文本带到下一单。
watch([() => props.section, () => ticketIdOf(currentTicket.value)], () => {
  noteForm.id = ''
  noteForm.note = ''
  noteForm.internalNote = ''
}, { immediate: true })
function saveNoteDraft() {
  // 草稿直接留在富文本编辑器里，不写库、不弹窗，可继续编辑后再发送。
  message.success('草稿已保留，可继续编辑后再发送')
}
async function saveNote() {
  const id = String(noteForm.id || ticketIdOf(currentTicket.value) || '')
  if (!id) { message.error('未找到对应工单'); return }
  const note = richTextForSave(noteForm.note)
  if (!note || ['<p></p>', '<p><br></p>'].includes(note)) { message.warning('请输入处理记录'); return }
  // 发言人不由前端自报，后端按登录账号生成，避免伪造身份把消息渲染到对方一侧。
  const ok = await run(() => post(`/api/service/tickets/${id}/notes`, { note }), '处理记录已发送')
  if (ok) {
    noteForm.note = ''
    await loadTicketLogs()
  }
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
  await run(() => post(`/api/service/faqs/${row.id}/help`), '感谢反馈')
}

const ruleOpen = ref(false)
const ruleForm = reactive({
  id: '', name: '', cat: '' as ServiceCategory | '', itemCodes: [] as string[],
  deptNames: '', priority: 1, handlerName: '', handlerOrg: '', enabled: 1
})
// 负责事项先按大类过滤，再选具体事项；大类必选，仅前端筛选，不写入 payload。
const ruleCatOptions = (['IT 服务', '行政服务', 'HR 服务'] as ServiceCategory[])
  .map((v) => ({ value: v, label: v }))
const serviceTypeOptions = computed(() => services
  .filter((s) => s.cat === ruleForm.cat)
  .map((s) => ({ value: String(s.id), label: String(s.name || s.id) })))
function onRuleCatChange() {
  ruleForm.itemCodes = []
}
function csvOf(value: any): string[] {
  if (Array.isArray(value)) return value.map((v) => String(v || '').trim()).filter(Boolean)
  return String(value || '').split(',').map((v) => v.trim()).filter(Boolean)
}
function openRule(row?: any) {
  ruleForm.id = ticketIdOf(row)
  ruleForm.name = row?.name || ''
  ruleForm.itemCodes = row?.itemCodes?.length ? [...row.itemCodes] : (row?.rawItemCode ? [row.rawItemCode] : [])
  const first = services.find((s) => ruleForm.itemCodes.includes(String(s.id)))
  ruleForm.cat = first?.cat || ''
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
  if (!ruleForm.cat) { message.warning('请选择事项大类'); return }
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

const personPickerValue = computed<string | null>(() => ({
  applicant: submitForm.applicant, assign: assignForm.handlerName, reassign: reassignForm.handlerName,
  rule: ruleForm.handlerName
}[personPickerField.value]))

const orgPickerOpen = ref(false)
const orgTreeKeyword = ref('')
const orgTreeChecked = ref<string[]>([])
type OrgTreeNode = { key: string; title: string; raw: any; children?: OrgTreeNode[] }
type OrgCheckedKeys = string[] | { checked?: (string | number)[]; halfChecked?: (string | number)[] }

// AntDV 非严格勾选时 a-tree 可能回传 { checked, halfChecked }，统一收敛成已勾选 key 数组。
function normalizeOrgCheckedKeys(keys?: OrgCheckedKeys): string[] {
  if (Array.isArray(keys)) return keys.map(String)
  return (keys?.checked || []).map(String)
}
function onOrgTreeCheck(keys: OrgCheckedKeys) {
  orgTreeChecked.value = normalizeOrgCheckedKeys(keys)
}

// /api/contract/orgs/tree 返回扁平组织（id/parentId 均为字符串），前端自行组树。
function buildOrgTreeData(list: Array<any>): OrgTreeNode[] {
  const idToKey = new Map<string, string>()
  const map = new Map<string, OrgTreeNode>()
  list.forEach((n) => idToKey.set(String(n.id), String(n.code || n.id)))
  list.forEach((n) => {
    const key = String(n.code || n.id)
    map.set(key, { key, title: String(n.name || ''), raw: n, children: [] })
  })
  const roots: OrgTreeNode[] = []
  list.forEach((n) => {
    const node = map.get(String(n.code || n.id))!
    const parentKey = n.parentId ? idToKey.get(String(n.parentId)) : null
    const parent = parentKey ? map.get(parentKey) : null
    if (parent) parent.children!.push(node)
    else roots.push(node)
  })
  const trim = (n: OrgTreeNode): OrgTreeNode => n.children?.length
    ? { ...n, children: n.children.map(trim) }
    : { ...n, children: undefined }
  return roots.map(trim)
}
function filterOrgTree(nodes: OrgTreeNode[], kw: string): OrgTreeNode[] {
  return nodes.map((n) => {
    const children = filterOrgTree(n.children || [], kw)
    const hit = n.title.toLowerCase().includes(kw) || String(n.raw?.code || '').toLowerCase().includes(kw)
    if (!hit && !children.length) return null
    return { ...n, children }
  }).filter(Boolean) as OrgTreeNode[]
}
const orgTreeFull = computed(() => buildOrgTreeData(orgNodes.value))
const orgTreeData = computed(() => {
  const kw = orgTreeKeyword.value.trim().toLowerCase()
  return kw ? filterOrgTree(orgTreeFull.value, kw) : orgTreeFull.value
})
async function openOrgPicker() {
  orgTreeKeyword.value = ''
  await ensureOrgNodes()
  const selected = new Set(csvOf(ruleForm.deptNames))
  orgTreeChecked.value = orgNodes.value
    .filter((n) => selected.has(n.name))
    .map((n) => String(n.code || n.id))
  orgPickerOpen.value = true
}
function confirmOrgTree() {
  const keyToName = new Map(orgNodes.value.map((n) => [String(n.code || n.id), String(n.name || '')]))
  ruleForm.deptNames = normalizeOrgCheckedKeys(orgTreeChecked.value)
    .map((key) => keyToName.get(key))
    .filter(Boolean)
    .join(',')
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
            <div class="sd-eyebrow">{{ todayLabel }}</div>
            <div class="sd-welcome-hi">上午好，{{ store.displayName || '同事' }}</div>
            <div class="sd-desc">您有 <b style="color:var(--brand)">{{ real.todos }}</b> 项待办，欢迎使用服务台自助解决常见问题。</div>
          </div>
          <a-space wrap>
            <a-button v-if="store.can('service:dashboard:view:submit-ticket')" type="primary" @click="openSubmit()">{{ store.permName('service:dashboard:view:submit-ticket','提交工单') }}</a-button>
            <a-button v-if="store.can('service:dashboard:view:repair-consult')" @click="go('catalog')">{{ store.permName('service:dashboard:view:repair-consult','我要报修 / 咨询') }}</a-button>
            <a-button v-if="store.can('service:dashboard:view:my-ticket')" @click="go('my-tickets')">{{ store.permName('service:dashboard:view:my-ticket','我的工单') }}</a-button>
            <a-button v-if="store.can('service:dashboard:view:kb-self-service')" @click="go('faq')">{{ store.permName('service:dashboard:view:kb-self-service','知识自助') }}</a-button>
          </a-space>
        </div>
        <div class="sd-stats">
          <div v-if="store.can('service:dashboard:pending')" class="sd-stat clickable" @click="go('ticket-pool')"><span class="sd-stat-label">{{ store.permName('service:dashboard:pending','待我处理') }}</span><strong class="sd-stat-value">{{ myPendingTickets.length }}<span>单</span></strong><span class="sd-stat-foot">当前接单人待处理工单</span></div>
          <div v-if="store.can('service:dashboard:today')" class="sd-stat clickable" @click="go('ticket-pool')"><span class="sd-stat-label">{{ store.permName('service:dashboard:today','今日新增') }}</span><strong class="sd-stat-value">{{ real.today }}<span>单</span></strong><span class="sd-stat-foot">今日新增工单</span></div>
          <div v-if="store.can('service:dashboard:avg-response')" class="sd-stat clickable" @click="go('basic-stats')"><span class="sd-stat-label">{{ store.permName('service:dashboard:avg-response','平均响应') }}</span><strong class="sd-stat-value">{{ serviceStats.avgResponseMinutes ?? real.none }}<span>分钟</span></strong><span class="sd-stat-foot">{{ serviceStats.responseSample ? `基于 ${serviceStats.responseSample} 单首次受理` : '暂无响应时长统计' }}</span></div>
          <div v-if="store.can('service:dashboard:sla-rate')" class="sd-stat clickable" @click="go('reports')"><span class="sd-stat-label">{{ store.permName('service:dashboard:sla-rate','SLA 达标率') }}</span><strong class="sd-stat-value">{{ serviceStats.slaRate ?? real.none }}<span>%</span></strong><span class="sd-stat-foot">{{ serviceStats.slaSample ? `${serviceStats.slaMet}/${serviceStats.slaSample} 单按时首次响应` : '暂无 SLA 统计' }}</span></div>
        </div>
        <div class="sd-grid-2-1 sd-mt">
          <a-card :title="store.permName('service:dashboard:todo','我的待办')" size="small" class="sd-todo-card">
            <template #extra><a-space :size="4"><a-button v-if="canRefreshSection()" type="link" size="small" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><a-button type="link" size="small" @click="go('ticket-pool')">{{ store.permName('service:dashboard:view:enter-pool','进入工单池') }}</a-button></a-space></template>
            <a-table
              :columns="ticketCols.slice(0, 5)" :data-source="myTodoTickets.slice(0, 3)"
              :pagination="false" size="small" row-key="id"
              :custom-row="(record: any) => ({ onClick: () => selectDashboardTicket(record) })"
              :row-class-name="(record: any) => ticketIdOf(record) === dashboardSelectedId ? 'sd-todo-selected' : ''"
            >
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'id'"><a class="sd-link" @click="openTicket(ticketIdOf(record),'ticket-detail')">{{ record.id }}</a></template>
                <template v-else-if="column.dataIndex === 'title'"><span class="cell-ellipsis">{{ record.title }}</span></template>
                <template v-else-if="column.dataIndex === 'status'"><a-tag :color="statusColor[record.status]">{{ statusText[record.status] }}</a-tag></template>
                <template v-else-if="column.dataIndex === 'sla'"><span :style="{ color: record.slaOverdue || record.overdue ? 'var(--st-urgent)' : 'var(--st-done)' }">◷ {{ record.sla }}</span></template>
              </template>
            </a-table>
          </a-card>
          <div class="sd-stack">
            <a-card :title="store.permName('service:dashboard:hot-faq','热门知识')" size="small">
              <template #extra><a-button v-if="store.can('service:dashboard:view:all')" type="link" size="small" @click="go('faq')">{{ store.permName('service:dashboard:view:all','全部') }}</a-button></template>
              <div class="sd-list"><div v-for="(f, i) in faqs.slice(0, 4)" :key="f.q" class="sd-list-row">
                <span class="sd-mono sd-faint">0{{ i + 1 }}</span><span class="sd-ellipsis">{{ f.q }}</span><span class="sd-mono sd-muted">{{ f.hits }}</span>
              </div></div>
            </a-card>
          </div>
        </div>
        <a-card :title="store.permName('service:dashboard:lifecycle','工单生命周期')" size="small" class="sd-mt">
          <template #extra>
            <span class="sd-desc">{{ dashboardTicket ? `${dashboardTicket.id} · ${statusText[dashboardTicket.status] || ''}` : '点击上方待办工单查看' }}</span>
          </template>
          <div v-if="dashboardTicket" class="sd-lifecycle"><template v-for="(s, i) in dashboardLifecycle" :key="s.label">
            <div class="sd-life-step" :class="{ done: s.done, active: s.active }">
              <span class="sd-life-dot" :style="{ background: s.done || s.active ? s.color : 'var(--border)' }">{{ s.done ? '✓' : i + 1 }}</span>
              <span class="sd-life-label">{{ s.label }}</span></div>
            <div v-if="i < lifeSteps.length - 1" class="sd-life-line" :style="{ background: s.done ? '#2f54eb' : 'var(--border)' }" />
          </template></div>
          <div v-else class="sd-cell-sub">暂无待办工单，生命周期随所选工单展示</div>
        </a-card>
      </section>
    </template>

    <!-- ============ 服务目录 ============ -->
    <template v-else-if="props.section === 'catalog'">
      <section class="ft-scroll">
        <a-card size="small">
          <a-tabs class="seg-tabs" v-model:activeKey="catalogCat">
            <template v-for="t in catalogTabs" :key="t.key">
              <a-tab-pane v-if="store.can(t.perm)" :key="t.key" :tab="store.permName(t.perm, t.label)" />
            </template>
          </a-tabs>
          <div class="sd-toolbar">
            <a-input v-model:value="catalogKeyword" placeholder="搜索服务事项，如 Wi-Fi、蓝屏、门禁" style="width:280px" allow-clear />
            <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" /><span class="sd-desc">共 <b>{{ filteredServices.length }}</b> 项服务</span><a-button v-if="store.can('service:catalog:list:submit-ticket')" type="primary" @click="submitFromCatalog()">{{ store.permName('service:catalog:list:submit-ticket','提交工单') }}</a-button>
          </div>
          <div class="sd-catalog-grid">
            <div v-for="s in filteredServices" :key="s.id" class="sd-catalog-card" @click="submitFor(s)">
              <div class="sd-cat-ico" :style="{ color: s.color, background: s.soft }">{{ s.icon }}</div>
              <div class="sd-cat-name">{{ s.name }}</div>
              <div class="sd-cat-desc">{{ s.desc }}</div>
              <div class="sd-cat-meta"><a-tag>{{ s.id }}</a-tag><span>{{ s.sla }}</span></div>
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
                                 :disabled-date="disabledExpectDate" :disabled-time="disabledExpectTime"
                                 placeholder="可选，留空按优先级自动计算" @change="expectTouched = !!submitForm.expect" />
                </a-form-item>
                <a-form-item label="申请人">
                  <a-input v-model:value="submitForm.applicant" readonly class="pick-input" placeholder="点击选择人员" @click="openPersonPicker('applicant')">
                    <template #suffix><UserOutlined class="pick-icon" /></template>
                  </a-input>
                </a-form-item>
                <a-form-item label="所属组织"><a-input v-model:value="submitForm.org" readonly placeholder="选择申请人后自动带出，不可修改" /></a-form-item>
                <a-form-item label="问题描述" required class="sd-full">
                  <ServiceRichEditor v-model="submitForm.desc" placeholder="" />
                  <div class="sd-hint">截图、日志等图片直接粘贴/上传到上方编辑器，随工单保存并在详情与对话中展示。</div>
                </a-form-item>
              </div>
            </a-form>
            <div class="sd-form-foot">
              <a-button @click="saveDraft">保存草稿</a-button>
              <a-button type="primary" @click="submitTicket">提交工单</a-button>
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
              <div class="sd-kv"><span class="sd-muted">响应时限</span><b>{{ servicePromise.response }}</b></div>
              <div class="sd-kv"><span class="sd-muted">解决时限</span><b>{{ servicePromise.resolve }}</b></div>
              <div class="sd-kv"><span class="sd-muted">负责坐席组</span><b>{{ servicePromise.owner }}</b></div>
              <div class="sd-callout sd-mt">时限按所选服务事项配置读取；首次响应达标情况可在工单 SLA 列查看。</div>
            </a-card>
          </div>
        </div>
      </section>
    </template>

    <!-- ============ 我的工单 ============ -->
    <template v-else-if="props.section === 'my-tickets'">
      <section class="ft-scroll sd-fill-list">
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">全部工单</span><strong class="sd-stat-value">{{ myStat.all }}<span>单</span></strong><span class="sd-stat-foot">全部工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">处理中</span><strong class="sd-stat-value">{{ myStat.progress }}<span>单</span></strong><span class="sd-stat-foot">处理中工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">待我评价</span><strong class="sd-stat-value">{{ myStat.pending }}<span>单</span></strong><span class="sd-stat-foot">待确认工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">已完成</span><strong class="sd-stat-value">{{ myStat.done }}<span>单</span></strong><span class="sd-stat-foot">已完成工单</span></div>
        </div>
        <a-card size="small" class="sd-mt">
          <a-tabs class="seg-tabs" v-model:activeKey="myTab">
            <template v-for="t in myTabs" :key="t.key">
              <a-tab-pane v-if="store.can(t.perm)" :key="t.key" :tab="store.permName(t.perm, t.label)" />
            </template>
          </a-tabs>
          <div class="sd-toolbar">
            <a-input v-model:value="myTicketList.keyword" placeholder="工单号 / 标题 / 申请人 / 组织" style="width:260px" allow-clear />
            <a-select v-model:value="myCatFilter" placeholder="分类" style="width:130px" :options="catOptions" allow-clear />
            <a-select v-model:value="myTimeFilter" placeholder="时间" style="width:120px" :options="['近 30 天','近 90 天','今年'].map(v=>({value:v,label:v}))" allow-clear />
            <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" /><a-button @click="exportCsv('我的工单.csv', myTicketList.filtered, myCols)">{{ store.permName('service:ticket:list:export','导出') }}</a-button><a-button type="primary" @click="openSubmit()">{{ store.permName('service:ticket:list:create-ticket','新建工单') }}</a-button>
          </div>
          <div class="sd-table-wrap"><a-table :columns="myCols" :data-source="myTicketList.filtered" :scroll="scrollCfg" size="small" row-key="id" :pagination="myTicketList.pagination" @change="myTicketList.onChange">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'id'"><a class="sd-link" @click="openTicket(ticketIdOf(record),'ticket-detail')">{{ record.id }}</a></template>
              <template v-else-if="column.dataIndex === 'title'"><span class="cell-ellipsis">{{ record.title }}</span></template>
              <template v-else-if="column.dataIndex === 'status'"><a-tag :color="statusColor[record.status]">{{ statusText[record.status] }}</a-tag></template>
              <template v-else-if="column.dataIndex === 'priority'"><a-tag :color="priorityColor[record.priority]">{{ record.priority }}</a-tag></template>
              <template v-else-if="column.dataIndex === 'sla'"><span :style="{ color: record.slaOverdue || record.overdue ? 'var(--st-urgent)' : 'var(--st-done)' }">◷ {{ record.sla }}</span></template>
              <template v-else-if="column.key === 'action'"><a-space :size="4">
                <a-button v-if="store.can('service:detail:list')" type="link" size="small" @click="openTicket(ticketIdOf(record),'ticket-detail')">{{ store.permName('service:detail:list','详情') }}</a-button>
                <template v-if="record.status === 'pending'">
                  <a-button v-if="store.can('service:ticket:list:confirm')" type="link" size="small" @click="confirmTicket(record)">{{ store.permName('service:ticket:list:confirm','确认') }}</a-button>
                  <a-button v-if="store.can('service:ticket:list:reject')" type="link" size="small" @click="reopenTicket(record)">{{ store.permName('service:ticket:list:reject','打回') }}</a-button>
                </template>
                <template v-else-if="canRateRow(record)">
                  <a-button v-if="store.can('service:ticket:list:evaluate')" type="link" size="small" @click="openRating(record.id)">{{ store.permName('service:ticket:list:evaluate','评价') }}</a-button>
                </template>
                <a-button v-else-if="canUrge(record.status)" type="link" size="small" @click="urgeTicket(record)">{{ store.permName('service:ticket:urge','催单') }}</a-button>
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
        <a-button v-if="canUrge(currentTicket.status)" @click="urgeTicket(currentTicket)">{{ store.permName('service:ticket:urge','催单') }}</a-button>
      </section>
      <section class="ft-scroll">
        <a-card size="small" class="sd-mt">
          <div class="sd-detail-head">
            <div><div class="sd-detail-title">{{ currentTicket.title || '—' }}</div>
              <div class="sd-row" style="margin-top:8px"><a-tag :color="statusColor[currentTicket.status]">{{ statusText[currentTicket.status] }}</a-tag>
                <a-tag>{{ currentTicket.cat || '—' }}</a-tag><a-tag :color="priorityColor[currentTicket.priority]">{{ currentTicket.priority }}</a-tag><a-tag>{{ currentTicket.id || '—' }}</a-tag></div></div>
            <div style="text-align:right"><div :style="{ color: currentTicket.slaOverdue ? 'var(--st-urgent)' : 'var(--st-progress)', fontWeight: 600 }">◷ {{ currentTicket.sla }}</div>
              <div class="sd-cell-sub">阈值来自配置中心，状态由首次响应计算</div></div>
          </div>
        </a-card>
        <a-card size="small" class="sd-mt">
          <div class="sd-lifecycle"><template v-for="(s, i) in currentLifecycle" :key="s.label">
            <div class="sd-life-step" :class="{ done: s.done, active: s.active }">
              <span class="sd-life-dot" :style="{ background: s.done || s.active ? s.color : 'var(--border)' }">{{ s.done ? '✓' : i + 1 }}</span>
              <span class="sd-life-label">{{ s.label }}</span></div>
            <div v-if="i < lifeSteps.length - 1" class="sd-life-line" :style="{ background: s.done ? '#2f54eb' : 'var(--border)' }" />
          </template></div>
        </a-card>
        <div class="sd-grid-2-1 sd-mt">
          <div class="sd-stack">
            <ServiceConversationCard
              v-model="noteForm.note"
              :logs="ticketLogs"
              :description="String(currentTicket.desc || '')"
              :attachments="ticketAttachments"
              :rating="currentRating"
              :current-user-names="currentUserNames"
              :readonly="conversationReadonly"
              :can-confirm="canConfirmCurrent"
              :can-rate="canRateRow(currentTicket)"
              :rate-saving="ratingSaving"
              :tag-options="tagOptions"
              @send="saveNote"
              @draft="saveNoteDraft"
              @confirm="confirmTicket(currentTicket)"
              @reopen="reopenTicket(currentTicket)"
              @rate="submitInlineRating"
            />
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
              <div v-if="currentTicket.agent && currentTicket.agent !== '—'" class="sd-row">
                <a-avatar style="background:#2f54eb">{{ String(currentTicket.agent).slice(0, 1) }}</a-avatar>
                <div><div style="font-weight:600">{{ currentTicket.agent }}</div>
                  <div class="sd-cell-sub">{{ currentTicket.cat || '服务台' }} · 当前处理中</div></div>
                <span class="grow" /><a-tag color="processing">处理中</a-tag>
              </div>
              <div v-else class="sd-cell-sub">暂未分配处理人</div>
              <div class="sd-callout sd-mt">当前在处理 {{ activeCountOf(currentTicket.agent) }} 单</div>
            </a-card>
          </div>
        </div>
      </section>
    </template>

    <!-- ============ 工单池 ============ -->
    <template v-else-if="props.section === 'ticket-pool'">
      <section class="ft-scroll sd-fill-list">
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">待认领</span><strong class="sd-stat-value">{{ poolStat.open }}<span>单</span></strong><span class="sd-stat-foot">工单池待受理</span></div>
          <div class="sd-stat"><span class="sd-stat-label">我处理中</span><strong class="sd-stat-value">{{ poolStat.progress }}<span>单</span></strong><span class="sd-stat-foot">当前处理中</span></div>
          <div class="sd-stat"><span class="sd-stat-label">已完成</span><strong class="sd-stat-value">{{ real.done }}<span>单</span></strong><span class="sd-stat-foot">已完成工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">超时预警</span><strong class="sd-stat-value" style="color:var(--st-urgent)">{{ poolStat.urgent }}<span>单</span></strong><span class="sd-stat-foot">需立即处理</span></div>
        </div>
        <a-card size="small" class="sd-mt">
          <a-tabs class="seg-tabs" v-model:activeKey="poolTab">
            <template v-for="t in poolTabs" :key="t.key">
              <a-tab-pane v-if="store.can(t.perm)" :key="t.key" :tab="store.permName(t.perm, t.label)" />
            </template>
          </a-tabs>
          <div class="sd-toolbar">
            <a-input v-model:value="poolList.keyword" placeholder="工单号 / 标题 / 申请人 / 组织" style="width:260px" allow-clear />
            <a-select v-model:value="poolCatFilter" placeholder="服务分类" style="width:130px" :options="catOptions" allow-clear />
            <a-select v-model:value="poolPriFilter" placeholder="优先级" style="width:110px" :options="prOptions" allow-clear />
            <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" /><a-button v-if="poolTab !== 'done'" type="primary" @click="assignSelected">{{ store.permName('service:pool:list:batch-dispatch','批量派单') }}</a-button>
          </div>
          <div class="sd-table-wrap"><a-table :columns="poolCols" :data-source="poolList.filtered" :scroll="scrollCfg" size="small" row-key="id" :pagination="poolList.pagination" @change="poolList.onChange" :row-selection="{ selectedRowKeys: poolSelected, onChange: onPoolSelect, getCheckboxProps: poolCheckboxProps }">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'id'"><a class="sd-link" @click="openTicket(ticketIdOf(record),'ticket-detail')">{{ record.id }}</a></template>
              <template v-else-if="column.dataIndex === 'title'"><span class="cell-ellipsis">{{ record.title }}</span></template>
              <template v-else-if="column.dataIndex === 'status'"><a-tag :color="statusColor[record.status]">{{ statusText[record.status] }}</a-tag></template>
              <template v-else-if="column.dataIndex === 'priority'"><a-tag :color="priorityColor[record.priority]">{{ record.priority }}</a-tag></template>
              <template v-else-if="column.dataIndex === 'sla'"><span :style="{ color: record.slaOverdue || record.overdue ? 'var(--st-urgent)' : 'var(--st-done)' }">◷ {{ record.sla }}</span></template>
              <template v-else-if="column.key === 'action'"><a-space :size="4">
                <a-button v-if="store.can('service:pool:list:detail')" type="link" size="small" @click="openTicket(ticketIdOf(record),'ticket-detail')">{{ store.permName('service:pool:list:detail','详情') }}</a-button>
                <a-button v-if="store.can('service:pool:list:process') && ['open','progress','urgent'].includes(record.status) && isCurrentAgent(record)" type="link" size="small" @click="openTicket(ticketIdOf(record),'handle')">{{ store.permName('service:pool:list:process','处理') }}</a-button>
                <a-button v-if="store.can('service:pool:list:claim') && record.status === 'open'" type="primary" size="small" @click="claimTicket(record)">{{ store.permName('service:pool:list:claim','认领') }}</a-button>
                <a-button v-if="store.can('service:pool:list:dispatch') && record.status === 'open'" size="small" @click="openAssign([ticketIdOf(record)])">{{ store.permName('service:pool:list:dispatch','派单') }}</a-button>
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
        <a-button v-if="currentTicket.status === 'progress' && isCurrentAgent(currentTicket)"
                  @click="openReassign(currentTicket)">转派</a-button>
        <a-button v-if="currentTicket.status === 'progress' && isCurrentAgent(currentTicket) && store.can('service:ticket:resolve')"
                  type="primary" @click="resolveTicket">{{ store.permName('service:ticket:resolve', '标记已解决') }}</a-button>
      </section>
      <section class="ft-scroll">
        <a-card size="small" class="sd-mt">
          <div class="sd-detail-head">
            <div><div class="sd-detail-title">{{ currentTicket.title || '—' }}</div>
              <div class="sd-row sd-mt"><a-tag :color="statusColor[currentTicket.status]">{{ statusText[currentTicket.status] }}</a-tag>
                <a-tag>{{ currentTicket.priority }}</a-tag><a-tag>{{ currentTicket.id || '—' }}</a-tag><a-tag>申请人：{{ currentTicket.applicant || '—' }} · {{ currentTicket.dept || '—' }}</a-tag></div></div>
            <div style="text-align:right"><div :style="{ color: currentTicket.slaOverdue ? 'var(--st-urgent)' : 'var(--st-progress)', fontWeight: 600 }">◷ {{ currentTicket.sla }}</div><div class="sd-cell-sub">阈值来自配置中心，状态由首次响应计算</div></div>
          </div>
        </a-card>
        <a-card size="small" class="sd-mt">
          <div class="sd-lifecycle"><template v-for="(s, i) in currentLifecycle" :key="s.label">
            <div class="sd-life-step" :class="{ done: s.done, active: s.active }">
              <span class="sd-life-dot" :style="{ background: s.done || s.active ? s.color : 'var(--border)' }">{{ s.done ? '✓' : i + 1 }}</span>
              <span class="sd-life-label">{{ s.label }}</span></div>
            <div v-if="i < lifeSteps.length - 1" class="sd-life-line" :style="{ background: s.done ? '#2f54eb' : 'var(--border)' }" />
          </template></div>
        </a-card>
        <div class="sd-grid-2-1 sd-mt">
          <div class="sd-stack">
            <ServiceConversationCard
              v-model="noteForm.note"
              :logs="ticketLogs"
              :description="String(currentTicket.desc || '')"
              :attachments="ticketAttachments"
              :rating="currentRating"
              :current-user-names="currentUserNames"
              :readonly="conversationReadonly"
              @send="saveNote"
              @draft="saveNoteDraft"
            />
          </div>
          <div class="sd-stack">
            <a-card title="内部备注" size="small">
              <template #extra><a-tag color="orange">本地草稿</a-tag></template>
              <a-textarea v-model:value="noteForm.internalNote" :rows="3" placeholder="仅本页暂存，不提交服务端" />
              <a-button size="small" class="sd-mt" :disabled="!noteForm.internalNote"
                        @click="noteForm.note = noteForm.internalNote">转入公开处理记录</a-button>
              <div class="sd-callout warn sd-mt">当前没有独立的内部备注存储；需要留痕请转入上方对话区发送。</div>
            </a-card>
            <a-card title="知识沉淀候选" size="small">
              <template #extra><a-button type="link" size="small" @click="go('to-knowledge')">去沉淀</a-button></template>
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
      </section>
    </template>

    <!-- ============ 基础统计 ============ -->
    <template v-else-if="props.section === 'basic-stats'">
      <section class="ft-scroll sd-fill">
        <div class="sd-stats">
          <div v-if="store.can('service:stats:weekly')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:stats:weekly','近 7 日工单') }}</span><strong class="sd-stat-value">{{ real.weeklyTotal }}<span>单</span></strong><span class="sd-stat-foot">近 7 日工单量</span></div>
          <div v-if="store.can('service:stats:avg-response')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:stats:avg-response','平均响应') }}</span><strong class="sd-stat-value">{{ serviceStats.avgResponseMinutes ?? real.none }}<span>分钟</span></strong><span class="sd-stat-foot">{{ serviceStats.responseSample ? `基于 ${serviceStats.responseSample} 单首次受理` : '暂无响应时长统计' }}</span></div>
          <div v-if="store.can('service:stats:avg-resolve')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:stats:avg-resolve','平均解决') }}</span><strong class="sd-stat-value">{{ serviceStats.avgResolveHours ?? real.none }}<span>小时</span></strong><span class="sd-stat-foot">{{ serviceStats.resolveSample ? `基于 ${serviceStats.resolveSample} 单已解决工单` : '暂无解决时长统计' }}</span></div>
          <div v-if="store.can('service:stats:first-solve')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:stats:first-solve','一次解决率') }}</span><strong class="sd-stat-value">{{ serviceStats.firstSolveRate ?? real.none }}<span>%</span></strong><span class="sd-stat-foot">{{ serviceStats.resolveSample ? `${serviceStats.firstSolveSample}/${serviceStats.resolveSample} 单一次解决` : '暂无一次解决率统计' }}</span></div>
        </div>
        <div class="sd-grid-2 sd-mt">
          <a-card v-if="store.can('service:stats:trend')" :title="store.permName('service:stats:trend','近 7 日工单量')" size="small">
            <template #extra><span class="sd-desc">单位：单</span></template>
            <div class="sd-bars"><div v-for="(d, i) in real.weeklyBars" :key="i" class="sd-bar-col">
              <div v-if="d.value" class="sd-bar" :style="{ height: Math.max(8, d.value / real.weeklyMax * 100) + '%' }" /><div class="sd-bar-lbl">{{ d.label }}</div>
            </div></div>
          </a-card>
          <a-card :title="store.permName('service:stats:status-dist','工单状态分布')" size="small">
            <template #extra><span class="sd-desc">共 {{ real.all }} 单</span></template>
            <div class="sd-donut-wrap">
              <div class="sd-donut" :style="{ background: real.all ? donutGradient(real.statusDist) : 'conic-gradient(var(--border-subtle) 0 100%)' }"><div class="sd-donut-in"><b>{{ real.all }}</b><span>总工单</span></div></div>
              <div v-if="real.all" class="sd-legend"><div v-for="l in real.statusDist.filter((x:any)=>x.value>0)" :key="l.label" class="sd-legend-item">
                <span class="sd-legend-dot" :style="{ background: l.color }" />{{ l.label }} <b>{{ l.value }}</b></div></div>
            </div>
          </a-card>
        </div>
        <div class="sd-grid-2 sd-mt">
          <a-card v-if="store.can('service:stats:top-service')" :title="store.permName('service:stats:top-service','热门服务事项 TOP 5')" size="small">
            <template #extra><a-button type="link" size="small" @click="hotAllOpen = true">查看全部</a-button></template>
            <template v-if="hotServices.length">
              <div v-for="s in hotServices" :key="s.id" class="sd-hbar">
                <span class="sd-hbar-lbl">{{ s.name }}</span><div class="sd-hbar-track"><div class="sd-hbar-fill" :style="{ width: s.percent + '%', background: s.color }" /></div><span class="sd-hbar-val">{{ s.count }}</span>
              </div>
            </template>
            <div v-else class="sd-empty-hint">暂无工单统计</div>
          </a-card>
          <a-card :title="store.permName('service:stats:agent-workload','坐席工作量')" size="small">
            <template #extra><a-button type="link" size="small" title="按真实工单处理人统计" @click="agentAllOpen = true">查看全部</a-button></template>
            <template v-if="agentWorkload.length">
              <div v-for="a in agentWorkload" :key="a.name" class="sd-hbar">
                <span class="sd-hbar-lbl">{{ a.name }}</span><div class="sd-hbar-track"><div class="sd-hbar-fill" :style="{ width: a.percent + '%', background: a.color }" /></div><span class="sd-hbar-val">{{ a.count }} 单</span>
              </div>
            </template>
            <div v-else class="sd-empty-hint">暂无工单统计</div>
          </a-card>
        </div>
      </section>
    </template>

    <!-- ============ 二期 · SLA 时限管理 ============ -->
    <template v-else-if="props.section === 'sla'">
      <section class="ft-scroll sd-fill-list">
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">生效规则</span><strong class="sd-stat-value">{{ real.rules }}<span>条</span></strong><span class="sd-stat-foot">当前分派规则</span></div>
          <div class="sd-stat"><span class="sd-stat-label">本月达标率</span><strong class="sd-stat-value">{{ serviceStats.slaMonthRate ?? real.none }}<span>%</span></strong><span class="sd-stat-foot">{{ serviceStats.slaMonthSample ? `${serviceStats.slaMonthMet}/${serviceStats.slaMonthSample} 单按时首次响应` : '暂无达标率统计' }}</span></div>
          <div class="sd-stat"><span class="sd-stat-label">超时工单</span><strong class="sd-stat-value" style="color:var(--st-urgent)">{{ real.urgent }}<span>单</span></strong><span class="sd-stat-foot">超时/紧急工单</span></div>
          <div class="sd-stat"><span class="sd-stat-label">平均响应</span><strong class="sd-stat-value">{{ serviceStats.avgResponseMinutes ?? real.none }}<span>分钟</span></strong><span class="sd-stat-foot">{{ serviceStats.responseSample ? `基于 ${serviceStats.responseSample} 单首次受理` : '暂无响应时长统计' }}</span></div>
        </div>
        <a-card title="SLA 规则表" size="small" class="sd-mt">
          <template #extra><span class="sd-desc">按优先级从小到大匹配（数字越小越优先）</span></template>
          <div class="sd-toolbar">
            <a-input v-model:value="slaList.keyword" placeholder="规则编号 / 服务事项 / 优先级 / 超时升级" style="width:300px" allow-clear />
            <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" /><a-button type="primary" @click="message.info('SLA 规则由配置中心埋点维护')">新建 SLA 规则</a-button>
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
              <template v-else-if="column.key === 'action'"><a-space :size="4"><a-button type="link" size="small" @click="message.info('SLA 规则由配置中心埋点维护')">{{ store.permName('service:rule:list:edit','编辑') }}</a-button><a-button type="link" size="small" @click="message.info('SLA 规则由配置中心埋点维护')">{{ slaEnabled[record.id]?'停用':'启用' }}</a-button></a-space></template>
            </template>
          </a-table>
        </a-card>
        <div class="sd-callout warn sd-mt">SLA 阈值在配置中心「SLA 阈值配置」页维护，按「事项 → 服务分类 → 全局默认」逐级生效；达标口径为首次响应耗时不超过阈值。未在事项/分类配置时取全局默认（必填）。</div>
      </section>
    </template>

    <!-- ============ 二期 · 服务目录配置 ============ -->
    <template v-else-if="props.section === 'catalog-config'">
      <section class="ft-scroll sd-fill-list">
        <div class="sd-callout">分类 / 优先级 / 状态等枚举取 settings 字典（<span class="sd-mono">service.*</span>，前端经 <span class="sd-mono">fetchPublicDict</span> 读取），事项编号由 settings 编码规则 <span class="sd-mono">cfg_code_rule</span> 生成，均不在服务台自建字典表或拼号逻辑。</div>
        <div class="sd-grid-side sd-mt">
          <a-card title="服务分类" size="small">
            <template #extra><a-button type="text" size="small" @click="message.info('分类来自 settings 字典，请在配置中心维护')">新增分类</a-button></template>
            <div class="sd-cat-nav">
            <div class="sd-cat-nav-item active"><span>▦</span>全部服务<a-tag>{{ catalogCatCount.all }}</a-tag></div>
            <div class="sd-cat-nav-item"><span>▣</span>IT 服务<a-tag>{{ catalogCatCount.it }}</a-tag></div>
            <div class="sd-cat-nav-item"><span>▧</span>行政服务<a-tag>{{ catalogCatCount.ad }}</a-tag></div>
            <div class="sd-cat-nav-item"><span>◷</span>HR 服务<a-tag>{{ catalogCatCount.hr }}</a-tag></div>
            </div>
            <div class="sd-callout sd-mt">分类顺序即前台展示顺序；停用分类后其下所有事项不再出现在提交页。</div>
          </a-card>
          <a-card size="small">
            <a-tabs class="seg-tabs"><a-tab-pane v-for="t in ['全部事项','已启用','已停用']" :key="t" :tab="t" /></a-tabs>
            <div class="sd-toolbar"><a-input v-model:value="catalogCfgList.keyword" placeholder="事项名称 / 编号 / 分类 / 负责组" style="width:240px" allow-clear /><a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" /><a-button @click="message.info('事项顺序来自 settings 字典，请在配置中心维护')">保存排序</a-button><a-button type="primary" @click="message.info('服务事项来自 settings 字典，请在配置中心维护')">新增服务事项</a-button></div>
            <a-table :columns="[
              { title:'编号', dataIndex:'id', width:110 },
              { title:'服务事项', dataIndex:'name', width:170 },
              { title:'分类', dataIndex:'cat', width:95 },
              { title:'绑定 SLA', dataIndex:'sla', width:200 },
              { title:'负责组', dataIndex:'owner', width:110 },
              { title:'状态', key:'st', width:95 },
              { title:'操作', key:'action', width:120, fixed:'right' }
            ]" :data-source="catalogCfgList.filtered" :pagination="catalogCfgList.pagination" size="small" row-key="id" :scroll="{x:895}">
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'st'"><a-tag :color="catalogCfgEnabled[record.id] ? 'success' : 'default'">{{ catalogCfgEnabled[record.id] ? '已启用' : '已停用' }}</a-tag></template>
                <template v-else-if="column.key === 'action'"><a-space :size="4"><a-button type="link" size="small" @click="message.info('服务事项来自 settings 字典，请在配置中心维护')">{{ store.permName('service:rule:list:edit','编辑') }}</a-button><a-button type="link" size="small" @click="message.info('服务事项来自 settings 字典，请在配置中心维护')">{{ catalogCfgEnabled[record.id] ? '停用' : '启用' }}</a-button></a-space></template>
              </template>
            </a-table>
          </a-card>
        </div>
      </section>
    </template>

    <!-- ============ 二期 · 分派规则 ============ -->
    <template v-else-if="props.section === 'dispatch'">
      <section class="ft-scroll sd-fill-list">
        <a-card title="分派规则" size="small">
          <template #extra><span class="sd-desc">命中多条按负载派单：在手工单数少者优先 → 优先级高者优先</span></template>
          <div class="sd-toolbar">
            <a-input v-model:value="dispatchList.keyword" placeholder="规则号 / 规则名称 / 匹配条件 / 分派目标" style="width:320px" allow-clear />
            <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" /><a-button type="primary" @click="openRule()">{{ store.permName('service:rule:list:create-rule','新建规则') }}</a-button>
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
                <a-button v-if="store.can('service:rule:list:edit')" type="link" size="small" @click="openRule(record)">{{ store.permName('service:rule:list:edit','编辑') }}</a-button>
                <a-button v-if="store.can('service:rule:list:toggle')" type="link" size="small" @click="toggleRule(record)">{{ record.enabled ? store.permName('service:rule:list:toggle','停用') : store.permName('service:rule:list:toggle','启用') }}</a-button>
              </a-space></template>
            </template>
          </a-table>
        </a-card>
      </section>
    </template>

    <!-- ============ 二期 · 满意度评价 ============ -->
    <template v-else-if="props.section === 'satisfaction'">
      <section class="ft-scroll sd-fill-list">
        <div class="sd-stats">
          <div v-if="store.can('service:satisfaction:score')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:satisfaction:score','综合满意度') }}</span><strong class="sd-stat-value">{{ real.score }}<span>/ 5</span></strong><span class="sd-stat-foot">已收到 {{ real.ratings }} 条评价</span></div>
          <div v-if="store.can('service:satisfaction:coverage')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:satisfaction:coverage','评价覆盖率') }}</span><strong class="sd-stat-value">{{ real.coverage }}<span>%</span></strong><span class="sd-stat-foot">已评价 {{ real.ratedTickets }} / 工单 {{ real.all }}</span></div>
          <div v-if="store.can('service:satisfaction:five-star')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:satisfaction:five-star','五星评价') }}</span><strong class="sd-stat-value">{{ real.fiveRate }}<span>%</span></strong><span class="sd-stat-foot">五星 {{ real.fiveCount }} / 评价 {{ real.ratings }}</span></div>
          <div v-if="store.can('service:satisfaction:bad')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:satisfaction:bad','差评工单') }}</span><strong class="sd-stat-value" style="color:var(--st-urgent)">{{ real.badCount }}<span>单</span></strong><span class="sd-stat-foot">评分 1~2 星</span></div>
        </div>
        <div class="sd-grid-2 sd-mt">
          <a-card v-if="store.can('service:satisfaction:rating-dist')" :title="store.permName('service:satisfaction:rating-dist','评分分布')" size="small">
            <template v-if="scoreDist.length">
              <div v-for="l in scoreDist" :key="l[0]" class="sd-hbar">
                <span class="sd-hbar-lbl">{{ l[0] }} 星</span><div class="sd-hbar-track"><div class="sd-hbar-fill" :style="{ width:l[1]+'%', background:String(l[2]) }" /></div><span class="sd-hbar-val">{{ l[1] }}%</span>
              </div>
            </template>
            <div v-else class="sd-cell-sub">暂无评价数据</div>
          </a-card>
          <a-card v-if="store.can('service:satisfaction:group-dist')" :title="store.permName('service:satisfaction:group-dist','各服务组满意度')" size="small">
            <template v-if="groupScore.length">
              <div v-for="g in groupScore" :key="g[0]" class="sd-hbar">
                <span class="sd-hbar-lbl">{{ g[0] }}</span><div class="sd-hbar-track"><div class="sd-hbar-fill" :style="{ width:(Number(g[1])/5*100)+'%', background:'#2f54eb' }" /></div><span class="sd-hbar-val">{{ g[1] }}</span>
              </div>
            </template>
            <div v-else class="sd-cell-sub">暂无评价数据</div>
            <div class="sd-callout sd-mt">评价人按真实账号展示，仅数据范围内可见；差评自动推送至组长跟进。</div>
          </a-card>
        </div>
        <a-card v-if="store.can('service:satisfaction:detail')" :title="store.permName('service:satisfaction:detail','评价明细')" size="small" class="sd-mt">
          <template #extra><span class="sd-desc">全部评价</span></template>
          <div class="sd-toolbar">
            <a-input v-model:value="ratingList.keyword" placeholder="工单号 / 标题 / 评价人 / 评语 / 标签 / 坐席" style="width:340px" allow-clear />
            <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" /><a-button @click="exportCsv('评价明细.csv', ratingList.filtered, ratingCols)">{{ store.permName('service:satisfaction:list:export-detail','导出明细') }}</a-button>
          </div>
          <a-table :columns="[
            { title:'工单号', dataIndex:'ticket', width:165 },
            { title:'标题', dataIndex:'title', width:200 },
            { title:'评价人', dataIndex:'by', width:90 },
            { title:'评分', dataIndex:'stars', width:120 },
            { title:'标签', dataIndex:'tags', width:160 },
            { title:'评语', dataIndex:'comment', width:260 },
            { title:'处理坐席', dataIndex:'agent', width:100 },
            { title:'时间', dataIndex:'time', width:150 }
          ]" :data-source="ratingList.filtered" :pagination="ratingList.pagination" @change="ratingList.onChange" size="small" row-key="id" :scroll="{x:1245}">
            <template #bodyCell="{ column, text, record }">
              <template v-if="column.dataIndex === 'stars'"><span style="color:#e8a33d;letter-spacing:2px">{{ '★'.repeat(Math.max(0, Math.min(5, Number(text) || 0))) }}</span><span style="color:var(--border)">{{ '★'.repeat(5 - Math.max(0, Math.min(5, Number(text) || 0))) }}</span></template>
              <template v-else-if="column.dataIndex === 'tags'"><span class="cell-ellipsis">{{ ratingTagsText(record) || '—' }}</span></template>
              <template v-else-if="column.dataIndex === 'comment'"><span class="cell-ellipsis">{{ text }}</span></template>
            </template>
          </a-table>
        </a-card>
      </section>
    </template>

    <!-- ============ 二期 · 工单转知识 ============ -->
    <template v-else-if="props.section === 'to-knowledge'">
      <section class="ft-scroll sd-fill-list">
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
              <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" /><a-button @click="go('faq')">查看知识库</a-button>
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
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'st'"><a-tag :color="statusColor[record.status]">{{ statusText[record.status] }}</a-tag></template>
                <template v-else-if="column.key === 'val'"><a-tag :color="knowledgeValue(record) >= 4 ? 'blue' : 'default'">{{ knowledgeValue(record) ? `${knowledgeValue(record)} 星` : '—' }}</a-tag></template>
                <template v-else-if="column.key === 'action'">
                  <a-button v-if="['rate','done','closed'].includes(record.status)" type="primary" size="small" @click="openFaq(record.title)">转知识草稿</a-button>
                  <span v-else class="sd-muted">未解决</span>
                </template>
              </template>
            </a-table>
          </a-card>
          <a-card title="已沉淀知识" size="small">
            <template #extra><a-button type="link" size="small" @click="go('faq')">全部</a-button></template>
            <div class="sd-list"><div v-for="f in faqs.slice(0,5)" :key="f.q" class="sd-list-item">
              <div class="sd-cell-main">{{ f.q }}</div><div class="sd-cell-sub">{{ f.cat }} · {{ f.hits }} 次浏览 · 来源于工单</div></div></div>
          </a-card>
        </div>
      </section>
    </template>

    <!-- ============ 二期 · 统计报表 ============ -->
    <template v-else-if="props.section === 'reports'">
      <section class="ft-scroll sd-fill-list">
        <div class="sd-toolbar">
          <a-select placeholder="时间" style="width:110px" :options="['本月','上月','本季度','自定义'].map(v=>({value:v,label:v}))" />
          <a-select placeholder="组织" style="width:200px" :options="['全部组织', ...orgNodes.map(n => n.name)].map(v=>({value:v,label:v}))" />
          <a-select placeholder="服务分类" style="width:130px" :options="catOptions" />
          <a-button @click="refreshAll">查询</a-button>
          <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" /><a-button @click="exportAllTickets('服务台统计.csv', ticketCols)">生成报表</a-button><a-button type="primary" @click="exportAllTickets('服务台统计.csv', ticketCols)">导出 Excel</a-button>
        </div>
        <div class="sd-stats">
          <div class="sd-stat"><span class="sd-stat-label">工单总量</span><strong class="sd-stat-value">{{ real.all }}<span>单</span></strong><span class="sd-stat-foot">工单总量</span></div>
          <div class="sd-stat"><span class="sd-stat-label">SLA 达标率</span><strong class="sd-stat-value">{{ serviceStats.slaRate ?? real.none }}<span>%</span></strong><span class="sd-stat-foot">{{ serviceStats.slaSample ? `${serviceStats.slaMet}/${serviceStats.slaSample} 单按时首次响应` : '暂无达标率统计' }}</span></div>
          <div class="sd-stat"><span class="sd-stat-label">满意度</span><strong class="sd-stat-value">{{ real.score }}<span>/ 5</span></strong><span class="sd-stat-foot">已收到 {{ real.ratings }} 条评价</span></div>
          <div class="sd-stat"><span class="sd-stat-label">自助解决率</span><strong class="sd-stat-value">{{ real.none }}<span>%</span></strong><span class="sd-stat-foot">暂无自助解决率统计</span></div>
        </div>
        <div class="sd-grid-2 sd-mt">
          <a-card title="近 7 周工单趋势" size="small">
            <template #extra><span class="sd-desc">单位：单</span></template>
            <div v-if="weeklyTrend.some((d: any) => d.value)" class="sd-bars"><div v-for="(d, i) in weeklyTrend" :key="i" class="sd-bar-col">
              <div class="sd-bar" :class="{ hot: i === 5 }" :style="{ height: d.percent + '%' }" /><div class="sd-bar-lbl">{{ d.label }}</div>
            </div></div>
            <div v-else class="sd-empty-hint">暂无工单统计</div>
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
            <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" />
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
        <span class="grow" /><a-button type="primary" @click="openFaq()">{{ store.permName('service:faq:list:ask-contribute','我要提问 / 贡献知识') }}</a-button>
      </section>
      <section class="ft-scroll sd-fill">
        <div class="sd-faq-hero">
          <div class="sd-eyebrow">SELF SERVICE</div>
          <div class="sd-faq-hero-title">遇到问题？先在这里找答案</div>
          <div class="sd-desc">已沉淀 {{ faqs.length }} 条知识，默认展示 {{ featuredFaqCount }} 条常见问题；输入关键词可搜索全部（含更细分的长尾问题）</div>
          <a-input v-model:value="faqKeyword" placeholder="输入问题关键词，如「VPN 连不上」「怎么补卡」「门禁」「证明」" style="max-width:620px;margin:16px auto 0;display:block" size="large" allow-clear />
        </div>
        <div class="sd-grid-2-1 sd-mt">
          <a-card :title="faqSearching ? `搜索结果（${filteredFaqs.length}）` : `常见问题（${featuredFaqCount}）`" size="small">
            <template #extra><span class="sd-desc">按浏览量排序</span></template>
            <a-collapse :bordered="false" ghost>
              <a-collapse-panel v-for="f in pagedFaqs" :key="f.id" :header="f.q">
                <div class="sd-cell-main">{{ f.a }}</div>
                <div class="sd-row sd-mt"><a-tag>{{ f.cat }}</a-tag><span class="sd-mono sd-muted">{{ f.hits }} 次浏览</span><span class="grow" /><a-button size="small" @click="helpFaq(f)">有帮助</a-button><a-button size="small" @click="openSubmit()">没解决，提交工单</a-button></div>
                <template #extra><a-tag>{{ f.cat }}</a-tag></template>
              </a-collapse-panel>
            </a-collapse>
            <a-empty v-if="!filteredFaqs.length" :description="faqSearching ? '没有找到相关问题，可提交工单由坐席协助' : '暂无常见问题'" />
            <a-pagination v-if="filteredFaqs.length" v-bind="faqPagination" @change="onFaqPageChange" style="margin-top:12px;text-align:right" />
          </a-card>
          <div class="sd-stack">
            <a-card title="热门搜索" size="small">
              <div class="sd-list"><div v-for="(h, i) in hotSearch" :key="h[0]" class="sd-list-row">
                <span><span class="sd-mono sd-faint" style="margin-right:10px">0{{ i+1 }}</span>{{ h[0] }}</span><span class="sd-mono sd-muted">{{ h[1] }}</span>
              </div></div>
            </a-card>
            <a-card title="自助成效" size="small">
              <div class="sd-stat" style="border:0;padding:0"><span class="sd-stat-label">累计自助解决</span><strong class="sd-stat-value">{{ selfServeHits }}<span>次</span></strong><span class="sd-stat-foot">{{ faqs.length ? `基于 ${faqs.length} 条知识的有帮助反馈` : '暂无自助解决统计' }}</span></div>
            </a-card>
            <a-card title="没找到答案？" size="small">
              <div class="sd-desc">直接提交工单，坐席会在 SLA 时限内响应；高频问题会被沉淀为新知识。</div>
              <a-button type="primary" class="sd-mt" @click="openSubmit()">提交工单</a-button>
            </a-card>
          </div>
        </div>
      </section>
    </template>

    <!-- ============ 三期 · 跨组织协同 ============ -->
    <template v-else-if="props.section === 'cross-org'">
      <section class="ft-scroll sd-fill-list">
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
            <a-button v-if="canRefreshSection()" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" />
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
      <section class="ft-scroll sd-fill-list">
        <div class="sd-stats sd-mt">
          <div v-if="store.can('service:todo:all')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:todo:all','待办总数') }}</span><strong class="sd-stat-value">{{ todoStat.all }}<span>项</span></strong><span class="sd-stat-foot">当前待办</span></div>
          <div v-if="store.can('service:todo:today')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:todo:today','今日新增') }}</span><strong class="sd-stat-value" style="color:#e8a33d">{{ todoStat.dueToday }}<span>项</span></strong><span class="sd-stat-foot">提醒生成日期为今天</span></div>
          <div v-if="store.can('service:todo:waiting')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:todo:waiting','待处理') }}</span><strong class="sd-stat-value">{{ todoStat.waiting }}<span>项</span></strong><span class="sd-stat-foot">未读的工单待办</span></div>
          <div v-if="store.can('service:todo:done')" class="sd-stat"><span class="sd-stat-label">{{ store.permName('service:todo:done','已完成') }}</span><strong class="sd-stat-value">{{ todoStat.done }}<span>项</span></strong><span class="sd-stat-foot">已读的工单待办</span></div>
        </div>
        <a-card size="small" class="sd-mt">
          <a-tabs class="seg-tabs" v-model:activeKey="todoTab">
            <template v-for="t in todoTabs" :key="t.key">
              <a-tab-pane v-if="store.can(t.perm)" :key="t.key" :tab="store.permName(t.perm, t.label)" />
            </template>
          </a-tabs>
          <div class="sd-toolbar">
            <a-input v-model:value="todoList.keyword" placeholder="编号 / 待办事项 / 类型 / 来源系统" style="width:300px" allow-clear />
            <a-button v-if="canRefreshSection()" title="重新读取待办数据" @click="refreshAll">{{ sectionRefreshLabel() }}</a-button><span class="grow" />
          </div>
          <a-table :columns="[
            { title:'编号', dataIndex:'id', width:170 },
            { title:'待办事项', dataIndex:'title', width:260 },
            { title:'类型', dataIndex:'type', width:85 },
            { title:'来源系统', dataIndex:'from', width:120 },
            { title:'状态', dataIndex:'status', width:100 },
            { title:'生成时间', dataIndex:'due', width:130 },
            { title:'操作', key:'action', width:150, fixed:'right' }
          ]" :data-source="todoList.filtered" :pagination="todoList.pagination" @change="todoList.onChange" :custom-row="todoRowProps" size="small" row-key="id" :scroll="{x:1015}">
            <template #bodyCell="{ column, record }">
              <template v-if="column.dataIndex === 'id'"><a class="sd-link">{{ record.no || record.id }}</a></template>
              <template v-else-if="column.dataIndex === 'status'"><a-tag :color="record.color=== '#e05252'?'error':record.color==='#e8a33d'?'orange':record.color==='#7c5cff'?'purple':'blue'">{{ record.status }}</a-tag></template>
              <!-- 待办「已完成」只代表提醒已读，不代表工单已完结或当前账号是发起人；评价入口只在「我的工单」按 canRateRow 展示。 -->
              <template v-else-if="column.key === 'action'"><a-space :size="4">
                <a-button v-if="store.can('service:todo:list:process')" type="link" size="small" @click="openTodo(record)">{{ store.permName('service:todo:list:process', record.status === '待处理' ? '处理' : '查看') }}</a-button>
              </a-space></template>
            </template>
          </a-table>
        </a-card>
      </section>
    </template>

    <!-- ============ 真实后端交互弹窗 ============ -->
    <a-modal centered v-model:open="hotAllOpen" :width="800" :footer="null" title="热门服务事项（全部）">
      <a-table v-if="allHotServices.length" :columns="hotAllColumns" :data-source="allHotServices"
               row-key="id" size="small" :pagination="false" :scroll="{ y: 420 }">
        <template #bodyCell="{ column, record, index }">
          <template v-if="column.key === 'index'">{{ index + 1 }}</template>
          <template v-else-if="column.key === 'percent'">{{ Number(record.percent || 0).toFixed(1) }}%</template>
        </template>
      </a-table>
      <a-empty v-else description="暂无工单统计" />
    </a-modal>
    <a-modal centered v-model:open="agentAllOpen" :width="800" :footer="null" title="坐席工作量（全部）">
      <a-table v-if="allAgentWorkload.length" :columns="agentAllColumns" :data-source="allAgentWorkload"
               row-key="name" size="small" :pagination="false" :scroll="{ y: 420 }">
        <template #bodyCell="{ column, record, index }">
          <template v-if="column.key === 'index'">{{ index + 1 }}</template>
          <template v-else-if="column.key === 'percent'">{{ Number(record.percent || 0).toFixed(1) }}%</template>
        </template>
      </a-table>
      <a-empty v-else description="暂无工单统计" />
    </a-modal>
    <a-modal centered v-model:open="assignOpen" title="派单" ok-text="确认派单" @ok="doAssign">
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
    <a-modal centered v-model:open="reassignOpen" title="转派工单" ok-text="确认转派" @ok="doReassign">
      <a-form layout="vertical">
        <a-form-item label="新的处理人" required>
          <a-input v-model:value="reassignForm.handlerName" readonly class="pick-input" placeholder="点击选择处理人" @click="openPersonPicker('reassign')">
            <template #suffix><UserOutlined class="pick-icon" /></template>
          </a-input>
        </a-form-item>
        <a-form-item label="转派原因"><a-textarea v-model:value="reassignForm.note" :rows="3" placeholder="选填" /></a-form-item>
      </a-form>
    </a-modal>
    <a-modal centered v-model:open="reopenOpen" title="打回工单" ok-text="打回处理中" @ok="doReopen">
      <a-alert type="warning" show-icon message="打回后工单将退回处理中，由原坐席继续处理。" style="margin-bottom: 12px" />
      <a-form layout="vertical">
        <a-form-item label="打回原因"><a-textarea v-model:value="reopenForm.note" :rows="3" placeholder="请说明未解决的原因，便于坐席继续处理（选填）" /></a-form-item>
      </a-form>
    </a-modal>
  <a-modal centered v-model:open="ratingOpen" title="评价工单" ok-text="提交评价" @ok="saveRating">
    <a-form layout="vertical">
      <a-form-item label="评分" required><a-rate v-model:value="ratingForm.score" /></a-form-item>
      <a-form-item label="服务标签"><a-select v-model:value="ratingForm.tags" mode="multiple" placeholder="可多选" :options="tagOptions" style="width:100%" /></a-form-item>
      <a-form-item label="评语"><a-textarea v-model:value="ratingForm.comment" :rows="3" placeholder="选填" /></a-form-item>
    </a-form>
  </a-modal>
    <a-modal centered v-model:open="faqOpen" title="贡献知识" ok-text="保存知识草稿" @ok="saveFaq">
      <a-form layout="vertical">
        <a-form-item label="问题" required><a-input v-model:value="faqForm.question" placeholder="请输入常见问题" /></a-form-item>
        <a-form-item label="答案" required><a-textarea v-model:value="faqForm.answer" :rows="5" placeholder="请输入答案" /></a-form-item>
      </a-form>
    </a-modal>
    <a-modal centered v-model:open="ruleOpen" title="分派规则" ok-text="保存规则" @ok="saveRule">
      <a-form layout="vertical">
        <a-form-item label="规则名称" required><a-input v-model:value="ruleForm.name" /></a-form-item>
        <a-form-item label="事项大类" required>
          <a-select v-model:value="ruleForm.cat" :options="ruleCatOptions" placeholder="选择事项大类" @change="onRuleCatChange" />
        </a-form-item>
        <a-form-item label="负责事项" required>
          <a-select v-model:value="ruleForm.itemCodes" mode="multiple" :options="serviceTypeOptions" :max-tag-count="2" placeholder="选择该规则负责的服务事项" />
        </a-form-item>
        <a-form-item label="负责部门" required>
          <a-input v-model:value="ruleForm.deptNames" readonly class="pick-input" placeholder="点击选择负责部门" @click="openOrgPicker">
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
    <EntityPickerModal v-model:open="personPickerOpen" :title="personPickerTitle" :columns="personColumns"
                       row-key="empNo" :initial-value="personPickerValue" initial-match-key="name"
                       placeholder="姓名 / 工号" :load="loadPersonPicker" @confirm="onPersonPicked" />
    <a-modal v-model:open="orgPickerOpen" title="选择负责部门" :width="520" centered @ok="confirmOrgTree">
      <a-input v-model:value="orgTreeKeyword" placeholder="搜索部门名称 / 组织编码" allow-clear style="margin-bottom:10px" />
      <div class="org-tree-box">
        <a-tree v-if="orgTreeData.length" :checked-keys="orgTreeChecked" checkable
                block-node default-expand-all :height="360" :tree-data="orgTreeData" @check="onOrgTreeCheck" />
        <a-empty v-else description="暂无组织数据" />
      </div>
    </a-modal>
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
/* minmax(0,…) 防止子项（如正文大图）按内容撑破轨道，右侧列被挤到文字重叠 */
.sd-grid-2-1 { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 1fr); gap: 12px; }
.sd-grid-2 { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 12px; }
/* 基础统计页：内容区撑满剩余高度，卡片与图表随可用高度拉伸 */
.sd-fill.ft-scroll { display: flex; flex-direction: column; overflow: hidden; }
.sd-fill > .sd-stats { flex: 0 0 auto; }
.sd-fill > .sd-grid-2 { flex: 1 1 0; min-height: 0; }
.sd-fill > .sd-grid-2 > :deep(.ant-card) { height: 100%; }
.sd-fill > .sd-grid-2 :deep(.ant-card-body) { height: calc(100% - 38px); min-height: 0; overflow: auto; }
.sd-fill :deep(.sd-bars) { height: 100%; min-height: 180px; }
/* 工作台同款铺满：欢迎区/统计卡保持自然高度，中间卡片区吃掉剩余高度 */
.sd-fill > .sd-welcome,
.sd-fill > .sd-faq-hero { flex: 0 0 auto; }
.sd-fill > .sd-grid-2-1 { flex: 1 1 0; min-height: 0; }
.sd-fill > .sd-grid-2-1 > :deep(.ant-card),
.sd-fill > .sd-grid-2-1 > :deep(.sd-stack) { height: 100%; min-height: 0; }
.sd-fill > .sd-grid-2-1 :deep(.ant-card-body) { height: calc(100% - 38px); min-height: 0; overflow: auto; }
.sd-fill > .sd-grid-2-1 > :deep(.sd-stack) { display: flex; flex-direction: column; gap: 12px; }
/* 右侧服务公告/热门知识各占一半高度：连续的 > :deep() > :deep() 会被编译器整条丢弃，
   必须把 :deep() 提前一次，把嵌套选择器整体作为它的参数。 */
.sd-fill > .sd-grid-2-1 :deep(.sd-stack > .ant-card) { flex: 1 1 0; min-height: 0; }
.sd-fill > .sd-grid-2-1 :deep(.sd-stack > .ant-card > .ant-card-body) { height: calc(100% - 38px); min-height: 0; overflow: auto; }
.sd-fill > :deep(.ant-card:last-child) { flex: 0 0 auto; }
/* 工作台「我的待办」卡片：表格无分页、最多 3 行，空态用自然高度即可，
   不能被列表页的 calc(100vh - 320px) 撑高，否则卡片 body 出现内部滚动条。 */
.sd-fill > .sd-grid-2-1 > :deep(.sd-todo-card > .ant-card-body) { overflow: hidden; }
.sd-todo-card :deep(.ant-table-placeholder) { min-height: 0; }
.sd-todo-card :deep(.ant-table-placeholder > td) { height: 160px; min-height: 160px; padding: 0; vertical-align: middle; }
/* 点击行切换生命周期：选中行高亮，整行可点但工单号链接仍单独打开详情。 */
.sd-todo-card :deep(.ant-table-row) { cursor: pointer; }
.sd-todo-card :deep(.ant-table-row.sd-todo-selected > td) { background: rgba(47, 84, 235, .08) !important; }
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
/* 有数据时表格按内容自然高度，数据行不被拉伸；仅空态时撑满卡片让「暂无数据」铺满内容区 */
.sd-fill-list :deep(.ant-table-content > table) { height: auto; }
.sd-fill-list :deep(.ant-table-content:has(.ant-table-placeholder) > table) { height: 100%; }
.sd-fill-list :deep(.ant-table-placeholder) { min-height: 0; }
.sd-fill-list :deep(.ant-table-placeholder > td) { height: 100%; min-height: 200px; padding: 0; vertical-align: middle; }
.sd-fill-list :deep(.ant-table-pagination.ant-pagination) { flex: 0 0 auto; position: sticky; bottom: 0; z-index: 5; margin: 8px 0 0; padding: 10px 0 0; background: var(--panel-bg); }
/* 两列分栏列表页（目录配置/工单转知识/统一待办）：表格卡片在 grid 内，
   上面的 `> :deep(.ant-card)` 只命中 section 直接子卡片，故需单独让分栏容器吃掉剩余高度、
   栏内卡片 flex 撑满，表格链与分页才能沿用 sd-fill-list 规则贴底。 */
.sd-fill-list > .sd-grid-2-1,
.sd-fill-list > .sd-grid-side { flex: 1 1 0; min-height: 0; align-items: stretch; }
.sd-fill-list :deep(.sd-grid-2-1 > .ant-card),
.sd-fill-list :deep(.sd-grid-side > .ant-card) { min-height: 0; display: flex; flex-direction: column; }
.sd-fill-list :deep(.sd-grid-2-1 > .ant-card > .ant-card-body),
.sd-fill-list :deep(.sd-grid-side > .ant-card > .ant-card-body) { flex: 1 1 0; min-height: 0; display: flex; flex-direction: column; overflow: hidden; }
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
.sd-attach-links { display: flex; flex-wrap: wrap; gap: 10px; }
.sd-attach-links a { color: var(--brand); font-size: 12px; }
.sd-kv { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 6px 0; font-size: 12px; border-bottom: 1px solid var(--border-subtle); min-width: 0; }
.sd-kv > span, .sd-kv > b { min-width: 0; overflow-wrap: anywhere; }
.sd-kv > b { text-align: right; flex: 0 1 auto; }
.sd-kv:last-child { border-bottom: 0; }
.sd-detail-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; flex-wrap: wrap; }
.sd-detail-title { font-size: 17px; font-weight: 650; letter-spacing: -.02em; }
.sd-toolbar { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin: 10px 0 12px; }
.sd-table-wrap :deep(.ant-table-wrapper) { width: 100%; max-width: 100%; overflow-x: auto; }
.sd-toolbar :deep(.ant-btn-link) { padding-inline: 4px; }
/* 设计视图操作列：按钮统一左对齐、收紧按钮内边距与间距，不用 antd fixed 自带的右对齐观感。 */
.sd-design :deep(.ant-table-tbody > tr > td:last-child) { text-align: left !important; }
.sd-design :deep(.ant-table-tbody > tr > td:last-child .ant-btn) { padding-inline: 6px; }
.sd-design :deep(.ant-table-tbody > tr > td:last-child .ant-btn-link) { padding-inline: 0; margin-inline-end: 6px; }
.sd-design :deep(.ant-table-tbody > tr > td:last-child .ant-btn-link:last-child) { margin-inline-end: 0; }
.sd-design :deep(.ant-table-tbody > tr > td:last-child .ant-space) { gap: 4px; }
.sd-hint { font-size: 11px; color: var(--muted); margin-top: 4px; }
.sd-form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.sd-form-grid .sd-full { grid-column: 1 / -1; }
.sd-form-foot { display: flex; justify-content: flex-end; gap: 8px; margin-top: 12px; }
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
.sd-donut-wrap { display: flex; align-items: center; justify-content: center; gap: 28px; flex-wrap: wrap; min-height: 170px; }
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
.sd-empty-hint { min-height: 120px; display: flex; align-items: center; justify-content: center; color: var(--muted, #8a9099); font-size: 13px; }

.pick-input { cursor: pointer; }
.pick-input :deep(input) { cursor: pointer; }
.pick-icon { color: var(--muted, #8a9099); }
.org-tree-box { border: 1px solid var(--border-subtle, #eef0f4); border-radius: 8px; padding: 8px 10px; min-height: 380px; background: var(--panel-bg, #fff); }
.org-tree-box :deep(.ant-tree) { background: transparent; }
.org-tree-box :deep(.ant-tree-node-content-wrapper) { display: flex; align-items: center; }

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
