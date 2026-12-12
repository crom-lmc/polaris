<script setup lang="ts">
import { useUserStore } from '@/stores/user'
const store = useUserStore()
import { computed, onMounted, ref } from 'vue'
import dayjs, { type Dayjs } from 'dayjs'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  listVouchers, listExpenses, listArAp, listBudgets, getVoucher, subjectOptions, listVoucherMonthly, getArApStats,
  type VoucherVO, type ArApVO, type BudgetVO, type SubjectVO, type VoucherMonthVO, type ArApStatsVO
} from '@/api/finance'
import { dateOf, fmtDate, sourceLabel, statusColor, statusLabel, subjectName, yuan, yuanOrMasked } from '@/utils/format'

const router = useRouter()
const loading = ref(false)
const range = ref<[Dayjs, Dayjs] | null>([dayjs().subtract(1, 'month').startOf('day'), dayjs()])
/** 月度收支趋势所属年份，独立于顶部近一月筛选，默认今年 */
const chartYear = ref<number>(dayjs().year())
const yearOptions = computed(() => {
  const now = dayjs().year()
  return Array.from({ length: 6 }, (_, i) => now - i)
})

const allVouchers = ref<VoucherVO[]>([])
const voucherMonths = ref<VoucherMonthVO[]>([])
const arAps = ref<ArApVO[]>([])
const budgets = ref<BudgetVO[]>([])
const subjects = ref<SubjectVO[]>([])
const subjectLabel = (v?: string | null) => subjectName(v, subjects.value)
const subjectTip = (v?: string | null) => (v && v !== subjectLabel(v) ? `${v} · ${subjectLabel(v)}` : subjectLabel(v))
const voucherTotal = ref(0)
const expensePending = ref(0)
/** 往来余额卡：后端按当前登录人可见范围全量聚合，不受近一月筛选与 200 条分页上限影响 */
const arapStats = ref<ArApStatsVO>({ arBalance: 0, apBalance: 0, overdue: 0, arCount: 0, apCount: 0 })

async function load() {
  loading.value = true
  try {
    // 日期范围下推后端过滤（不再拉全量前端过滤）；size 与服务端分页上限一致，避免无效请求
    const from = dateOf(range.value?.[0])
    const to = dateOf(range.value?.[1])
    const [v, pending, a, b, monthly, stats] = await Promise.all([
      listVouchers({ page: 1, size: 200, from, to }),
      listExpenses({ page: 1, size: 1, status: 'PENDING' }),
      listArAp({ page: 1, size: 200, from, to }),
      listBudgets({ page: 1, size: 200, year: dayjs().year() }),
      listVoucherMonthly(chartYear.value),
      getArApStats({})
    ])
    allVouchers.value = v.list || []
    voucherTotal.value = v.total
    expensePending.value = pending.total
    arAps.value = a.list || []
    budgets.value = b.list || []
    voucherMonths.value = monthly || []
    arapStats.value = stats
  } catch (e: any) {
    message.error(e?.message || '加载概览数据失败')
  } finally {
    loading.value = false
  }
}

/** 仅刷新趋势图（切换年度时用，不影响顶部近一月列表与统计卡） */
async function loadYearOnly() {
  try {
    voucherMonths.value = await listVoucherMonthly(chartYear.value) || []
  } catch (e: any) {
    message.error(e?.message || '加载月度收支失败')
  }
}

onMounted(async () => {
  try { subjects.value = await subjectOptions() } catch { /* 科目兜底可空，不阻断概览 */ }
  await load()
})

const inRange = (d?: string) => {
  if (!d) return false
  const from = dateOf(range.value?.[0])
  const to = dateOf(range.value?.[1])
  return (!from || d >= from) && (!to || d <= to)
}
const rangedVouchers = computed(() => allVouchers.value.filter((v) => inRange(v.date)))

/** 月度收支：来自后端 SQL 聚合（POSTED 凭证按来源），全年 12 个月，不受顶部近一月筛选影响 */
const months = computed(() => voucherMonths.value.map((m) => ({
  label: m.month,
  income: Number(m.income || 0),
  expense: Number(m.expense || 0)
})))
const chartMax = computed(() => Math.max(1, ...months.value.flatMap((m) => [m.income, m.expense])))
function barHeight(v: number) { return `${Math.max(4, Math.round((v / chartMax.value) * 100))}%` }

/** 收支卡片取所选年份最后一个有数据的月份，避免当前月尚未过账时展示 0 */
const latestMonth = computed(() => {
  const filled = [...months.value].reverse().find((m) => Number(m.income || 0) > 0 || Number(m.expense || 0) > 0)
  return filled || months.value[currentMonthIndex.value]
})
/** 余额与逾期由后端 SQL 全量聚合，避免只统计近一月 200 条导致显示 0 */
const arBalance = computed(() => Number(arapStats.value.arBalance || 0))
const apBalance = computed(() => Number(arapStats.value.apBalance || 0))
const overdue = computed(() => Number(arapStats.value.overdue || 0))
const pendingCount = computed(() => expensePending.value + arAps.value.filter((a) => a.status === 'PENDING').length)
const budgetAmount = computed(() => budgets.value.reduce((sum, b) => sum + Number(b.amount || 0), 0))
const budgetUsed = computed(() => budgets.value.reduce((sum, b) => sum + Number(b.used || 0), 0))
const budgetRate = computed(() => budgetAmount.value ? Math.round((budgetUsed.value / budgetAmount.value) * 100) : 0)

/** 当前自然月在那一年 12 个月数组里的下标（非今年则取 12 月，展示全年末月） */
const currentMonthIndex = computed(() =>
  chartYear.value === dayjs().year() ? dayjs().month() : 11)
const cards = computed(() => [
  { perm: 'finance:overview:income', label: '本期收入', value: yuan(latestMonth.value?.income), hint: `AR 来源凭证 · ${latestMonth.value?.label || '当月'}`, trend: `全年 12 个月趋势`, to: '/ar-ap' },
  { perm: 'finance:overview:expense', label: '本期支出', value: yuan(latestMonth.value?.expense), hint: `非 AR 凭证 · ${latestMonth.value?.label || '当月'}`, trend: `${voucherTotal.value} 张凭证`, to: '/voucher' },
  { perm: 'finance:overview:pending', label: '待审批单据', value: String(pendingCount.value), hint: '报销 + 应收应付', trend: '需财务处理', to: '/expense' },
  { perm: 'finance:overview:overdue-ar', label: '逾期应收', value: yuanOrMasked(overdue.value), hint: '账龄 > 30 天', trend: '需催收', to: '/ar-ap' },
  { perm: 'finance:overview:ar-balance', label: '应收余额', value: yuanOrMasked(arBalance.value), hint: '未核销 · 全部可见数据', trend: `${arapStats.value.arCount} 笔在途`, to: '/ar-ap' },
  { perm: 'finance:overview:ap-balance', label: '应付余额', value: yuanOrMasked(apBalance.value), hint: '未付款 · 全部可见数据', trend: `${arapStats.value.apCount} 笔在途`, to: '/ar-ap' },
  { perm: 'finance:overview:budget-rate', label: '预算执行率', value: `${budgetRate.value}%`, hint: '已用 / 年度额度', trend: `${budgets.value.length} 个部门`, to: '/budget' },
  { perm: 'finance:overview:budget-used', label: '预算已用', value: yuan(budgetUsed.value), hint: `年度额度 ${yuan(budgetAmount.value)}`, trend: '含历史归档', to: '/budget' }
])

const columns = [
  { title: '凭证号', dataIndex: 'no', key: 'no', width: 170 },
  { title: '摘要', key: 'summary', width: 240 },
  { title: '来源单据', key: 'source', width: 190 },
  { title: '会计科目', dataIndex: 'subject', key: 'subject', width: 160 },
  { title: '金额', key: 'amount', align: 'right' as const, width: 120 },
  { title: '状态', key: 'status', align: 'center' as const, width: 100 },
  { title: '制单人', dataIndex: 'creator', key: 'creator', width: 90 },
  { title: '日期', dataIndex: 'date', key: 'date', width: 110 },
  { title: '操作', key: 'action', width: 100 }
]
const recentVouchers = computed(() => rangedVouchers.value.slice(0, 5))

const traceOpen = ref(false)
const traceLoading = ref(false)
const trace = ref<VoucherVO | null>(null)
async function openTrace(id: string) {
  traceOpen.value = true
  traceLoading.value = true
  try {
    trace.value = await getVoucher(id)
  } catch (e: any) {
    message.error(e?.message || '加载凭证详情失败')
    trace.value = null
  } finally {
    traceLoading.value = false
  }
}
function goTraceSource() {
  const no = trace.value?.sourceNo
  if (!no) return
  traceOpen.value = false
  router.push({ path: '/voucher', query: { keyword: no } })
}
</script>

<template>
  <section class="ft-page">
    <section class="ft-head toolbar">
      <a-range-picker v-model:value="range" format="YYYY-MM-DD" @change="load" />
      <span class="grow" />
      <a-button v-if="store.can('finance:overview:view:refresh')" :loading="loading" @click="load">{{ store.permName('finance:overview:view:refresh', '刷新') }}</a-button>
    </section>
    <section class="ft-scroll">
      <a-spin :spinning="loading">
        <div class="stat-grid four">
          <template v-for="s in cards" :key="s.perm">
            <div v-if="store.can(s.perm)" class="stat-card clickable" @click="router.push(s.to)">
              <span class="st-label">{{ store.permName(s.perm, s.label) }}</span>
              <strong class="st-value">{{ s.value }}</strong>
              <span class="st-foot"><b class="trend-up">{{ s.trend }}</b><span class="muted">{{ s.hint }}</span></span>
            </div>
          </template>
        </div>
        <a-card v-if="store.can('finance:overview:monthly-trend')" class="panel-card"
                :title="store.permName('finance:overview:monthly-trend', '月度收支趋势（全年，由已过账凭证按来源汇总）')" size="small">
          <template #extra>
            <a-select v-model:value="chartYear" size="small" style="width: 92px" @change="loadYearOnly">
              <a-select-option v-for="y in yearOptions" :key="y" :value="y">{{ y }} 年</a-select-option>
            </a-select>
          </template>
          <div class="chart-legend">
            <span><i class="dot income" />收入（AR 来源凭证）</span>
            <span><i class="dot expense" />支出（其它来源凭证）</span>
          </div>
          <div class="chart">
            <div v-for="m in months" :key="m.label" class="bar-group">
              <div class="bars">
                <i class="bar income" :style="{ height: barHeight(m.income) }" />
                <i class="bar expense" :style="{ height: barHeight(m.expense) }" />
              </div>
              <span class="bar-label">{{ m.label.slice(5) }}月</span>
            </div>
          </div>
        </a-card>
        <a-card v-if="store.can('finance:overview:recent-voucher')" class="panel-card"
                :title="store.permName('finance:overview:recent-voucher', '最近凭证（点击来源可追溯到源单据 / 合同）')" size="small">
          <a-table class="ft-table" style="--ft-min-width: 1290px" row-key="id" :columns="columns"
                   :data-source="recentVouchers" :pagination="false" :loading="loading"
                   :class="{ 'tbl-empty-mode': !loading && !recentVouchers.length }"
                   :scroll="recentVouchers.length ? { x: 1290 } : undefined">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'no'">
                <a-tooltip :title="record.no"><span class="cell-ellipsis">{{ record.no }}</span></a-tooltip>
              </template>
              <template v-else-if="column.key === 'summary'">
                <a-tooltip :title="record.summary"><span class="cell-ellipsis">{{ record.summary }}</span></a-tooltip>
              </template>
              <template v-else-if="column.key === 'amount'">{{ yuan(record.amount) }}</template>
              <template v-else-if="column.key === 'status'">
                <a-tag :color="statusColor(record.status)">{{ statusLabel(record.status) }}</a-tag>
              </template>
              <template v-else-if="column.key === 'source'">
                <a-tooltip v-if="record.sourceNo" :title="`${sourceLabel(record.sourceType)} · ${record.sourceNo}`">
                  <a v-if="store.can('finance:voucher:trace')" class="cell-ellipsis" @click="openTrace(record.id)">{{ sourceLabel(record.sourceType) }} · {{ record.sourceNo }}</a>
                  <span v-else class="cell-ellipsis">{{ sourceLabel(record.sourceType) }} · {{ record.sourceNo }}</span>
                </a-tooltip>
                <span v-else class="muted">{{ sourceLabel(record.sourceType) }}</span>
              </template>
              <template v-else-if="column.key === 'subject'">
                <a-tooltip :title="subjectTip(record.subject)"><span class="cell-ellipsis">{{ subjectLabel(record.subject) }}</span></a-tooltip>
              </template>
              <template v-else-if="column.key === 'date'">{{ fmtDate(record.date) }}</template>
              <template v-else-if="column.key === 'action'"><a v-if="store.can('finance:voucher:trace')" @click="openTrace(record.id)">{{ store.permName('finance:voucher:trace', '查看') }}</a></template>
            </template>
            <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="所选范围内暂无凭证" /></div></template>
          </a-table>
        </a-card>
      </a-spin>
    </section>

    <a-drawer v-model:open="traceOpen" title="凭证来源追溯" :width="520" placement="right">
      <a-spin :spinning="traceLoading">
      <a-descriptions v-if="trace" :column="1" bordered size="small">
        <a-descriptions-item label="凭证号">{{ trace.no }}</a-descriptions-item>
        <a-descriptions-item label="来源类型">{{ sourceLabel(trace.sourceType) }}</a-descriptions-item>
        <a-descriptions-item label="来源单据">{{ trace.sourceNo || '-' }}</a-descriptions-item>
        <a-descriptions-item label="摘要">{{ trace.summary }}</a-descriptions-item>
        <a-descriptions-item label="会计科目">{{ subjectLabel(trace.subject) }}</a-descriptions-item>
        <a-descriptions-item label="金额">{{ yuan(trace.amount) }}</a-descriptions-item>
        <a-descriptions-item label="状态">{{ statusLabel(trace.status) }}</a-descriptions-item>
        <a-descriptions-item label="关联合同">{{ trace.contractNo || '-' }}</a-descriptions-item>
        <a-descriptions-item label="归属部门">{{ trace.dept || '-' }}</a-descriptions-item>
        <a-descriptions-item label="制单人">{{ trace.creator || '-' }}</a-descriptions-item>
        <a-descriptions-item label="日期">{{ fmtDate(trace.date) }}</a-descriptions-item>
      </a-descriptions>
      </a-spin>
      <template #footer>
        <div class="drawer-footer">
          <a-button v-if="trace?.sourceNo" @click="goTraceSource">查看来源单据</a-button>
          <a-button type="primary" @click="traceOpen = false">关闭</a-button>
        </div>
      </template>
    </a-drawer>
  </section>
</template>
