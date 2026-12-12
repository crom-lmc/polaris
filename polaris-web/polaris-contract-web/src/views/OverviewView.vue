<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import dayjs from 'dayjs'
import { useUserStore } from '@/stores/user'
import {
  getContractStats, listContracts, listPurchasePlans, listPaymentPlansPage, listBlacklist,
  type ContractVO
} from '@/api/contract'
import { useCreatedRange } from '@/composables/useCreatedRange'
import { yuan } from '@/utils/format'
import ContractDetailDrawer from '@/components/ContractDetailDrawer.vue'

const router = useRouter()
const store = useUserStore()
const loading = ref(false)
const { createdRange, createdParams } = useCreatedRange()

const stats = ref({ total: 0, amount: 0, paidAmount: 0, inFlightAmount: 0, pendingAmount: 0 })
const planCount = ref(0)
const payCount = ref(0)
const receiptCount = ref(0)
const activeBlacklistCount = ref(0)
const rangedContracts = ref<ContractVO[]>([])
const allContracts = ref<ContractVO[]>([])

async function load() {
  loading.value = true
  try {
    const range = createdParams.value
    const [s, contracts, plans, pay, receipt, blacklist, all] = await Promise.all([
      getContractStats({ ...range }),
      listContracts({ ...range, page: 1, size: 6 }),
      listPurchasePlans({ ...range, page: 1, size: 1 }),
      listPaymentPlansPage({ direction: 'PURCHASE', ...range, page: 1, size: 1 }),
      listPaymentPlansPage({ direction: 'SALES', ...range, page: 1, size: 1 }),
      listBlacklist({ status: 'ACTIVE', ...range, page: 1, size: 1 }),
      listContracts({ page: 1, size: 200 })
    ])
    stats.value = s
    rangedContracts.value = contracts.records || []
    allContracts.value = all.records || []
    planCount.value = plans.total || 0
    payCount.value = pay.total || 0
    receiptCount.value = receipt.total || 0
    activeBlacklistCount.value = blacklist.total || 0
  } catch (e: any) {
    message.error(e?.message || '加载概览数据失败')
  } finally {
    loading.value = false
  }
}

onMounted(load)

const cards = computed(() => [
  { label: '本期合同数', value: String(stats.value.total), hint: '创建时间范围内', trend: '采购 + 销售', to: '/contract/purchase', perm: 'contract:overview:view:contract-count' },
  { label: '合同总额', value: yuan(stats.value.amount), hint: '由清单合计派生', trend: '本期创建', to: '/contract/purchase', perm: 'contract:overview:view:contract-amount' },
  { label: '已付金额', value: yuan(stats.value.paidAmount), hint: '财务回写结算额', trend: '本期合同', to: '/contract/payment', perm: 'contract:overview:view:paid-amount' },
  { label: '待付金额', value: yuan(stats.value.pendingAmount), hint: '扣已在途与已付', trend: '本期合同', to: '/contract/payment', perm: 'contract:overview:view:unpaid-amount' },
  { label: '采购计划', value: String(planCount.value), hint: '本期创建', trend: '计划转合同入口', to: '/purchase-plan', perm: 'contract:overview:view:purchase-plan' },
  { label: '付款计划', value: String(payCount.value), hint: '本期创建', trend: 'FK 付款申请', to: '/contract/payment', perm: 'contract:overview:view:payment-plan' },
  { label: '收款计划', value: String(receiptCount.value), hint: '本期创建', trend: 'SK 收款计划', to: '/contract/receipt', perm: 'contract:overview:view:receipt-plan' },
  { label: '生效黑名单', value: String(activeBlacklistCount.value), hint: '永久 + 日期区间', trend: '不阻断存量合同', to: '/blacklist', perm: 'contract:blacklist:list' }
].filter((c) => !c.perm || store.can(c.perm)))

/** 近 6 个月合同额趋势：按合同生效日期归集，全部来自合同列表真实数据 */
const months = computed(() => {
  const buckets: { label: string; purchase: number; sales: number }[] = []
  for (let i = 5; i >= 0; i--) {
    buckets.push({ label: dayjs().subtract(i, 'month').format('YYYY-MM'), purchase: 0, sales: 0 })
  }
  for (const c of allContracts.value) {
    const bucket = buckets.find((b) => b.label === (c.effectiveDate || '').slice(0, 7))
    if (!bucket) continue
    if (c.type === 'SALES') bucket.sales += Number(c.amount || 0)
    else bucket.purchase += Number(c.amount || 0)
  }
  return buckets
})
const chartMax = computed(() => Math.max(1, ...months.value.flatMap((m) => [m.purchase, m.sales])))
function barHeight(v: number) { return `${Math.max(4, Math.round((v / chartMax.value) * 100))}%` }

const statusLabel: Record<string, string> = {
  DRAFT: '草稿', PENDING: '审批中', EFFECTIVE: '已生效', EXECUTING: '执行中', COMPLETED: '已完成', TERMINATED: '已终止'
}
const statusColor: Record<string, string> = {
  DRAFT: 'default', PENDING: 'orange', EFFECTIVE: 'blue', EXECUTING: 'geekblue', COMPLETED: 'green', TERMINATED: 'red'
}
const columns = [
  { title: '合同编号', dataIndex: 'no', key: 'no', width: 220 },
  { title: '合同名称', dataIndex: 'name', key: 'name', width: 240 },
  { title: '往来单位', dataIndex: 'partnerName', key: 'partnerName', width: 180 },
  { title: '所属项目', dataIndex: 'projectName', key: 'projectName', width: 180 },
  { title: '合同金额', key: 'amount', align: 'right' as const, width: 130 },
  { title: '状态', key: 'status', align: 'center' as const, width: 100 },
  { title: '生效日期', dataIndex: 'effectiveDate', key: 'effectiveDate', width: 120 },
  { title: '操作', key: 'action', width: 90 }
]
const recentContracts = computed(() => rangedContracts.value.slice(0, 6))

const detailOpen = ref(false)
const detailId = ref<string | null>(null)
function openDetail(id: string) { detailId.value = id; detailOpen.value = true }
</script>

<template>
  <section class="ft-page">
    <section class="ft-head toolbar">
      <a-range-picker v-model:value="createdRange" value-format="YYYY-MM-DD" format="YYYY-MM-DD"
                      :placeholder="['创建起日', '创建止日']" @change="load" />
      <span class="grow" />
      <a-button v-if="store.can('contract:overview:view:refresh')" :loading="loading" @click="load">{{ store.permName('contract:overview:view:refresh', '刷新') }}</a-button>
    </section>
    <section class="ft-scroll">
      <a-spin :spinning="loading">
        <div class="stat-grid four">
          <div v-for="s in cards" :key="s.label" class="stat-card clickable" @click="router.push(s.to)">
            <span class="st-label">{{ store.permName(s.perm, s.label) }}</span>
            <strong class="st-value">{{ s.value }}</strong>
            <span class="st-foot"><b class="trend-up">{{ s.trend }}</b><span class="muted">{{ s.hint }}</span></span>
          </div>
        </div>
        <a-card v-if="store.can('contract:overview:view:contract-trend-6m')" class="panel-card" :title="store.permName('contract:overview:view:contract-trend-6m', '近 6 个月合同额趋势（按生效日期归集）')" size="small">
          <div class="chart-legend">
            <span><i class="dot income" />采购合同</span>
            <span><i class="dot expense" />销售合同</span>
          </div>
          <div class="chart">
            <div v-for="m in months" :key="m.label" class="bar-group">
              <div class="bars">
                <i class="bar income" :style="{ height: barHeight(m.purchase) }" />
                <i class="bar expense" :style="{ height: barHeight(m.sales) }" />
              </div>
              <span class="bar-label">{{ m.label }}</span>
            </div>
          </div>
        </a-card>
        <a-card class="panel-card" :title="store.permName('contract:overview:view:recent-contract','最近合同')" size="small">
          <a-table class="ft-table" style="--ft-min-width: 1260px" row-key="id" :columns="columns"
                   :data-source="recentContracts" :pagination="false" :loading="loading"
                   :class="{ 'tbl-empty-mode': !loading && !recentContracts.length }"
                   :scroll="recentContracts.length ? { x: 1260 } : undefined">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'no'">
                <a-tooltip :title="record.no"><span class="cell-ellipsis">{{ record.no }}</span></a-tooltip>
              </template>
              <template v-else-if="column.key === 'name'">
                <a-tooltip :title="record.name"><span class="cell-ellipsis">{{ record.name }}</span></a-tooltip>
              </template>
              <template v-else-if="column.key === 'partnerName'">
                <a-tooltip :title="record.partnerName || '-'"><span class="cell-ellipsis">{{ record.partnerName || '-' }}</span></a-tooltip>
              </template>
              <template v-else-if="column.key === 'projectName'">
                <a-tooltip :title="record.projectName || '-'"><span class="cell-ellipsis">{{ record.projectName || '-' }}</span></a-tooltip>
              </template>
              <template v-else-if="column.key === 'amount'">{{ yuan(record.amount) }}</template>
              <template v-else-if="column.key === 'status'">
                <a-tag :color="statusColor[record.status]">{{ statusLabel[record.status] || record.status }}</a-tag>
              </template>
              <template v-else-if="column.key === 'effectiveDate'">{{ record.effectiveDate || '-' }}</template>
              <template v-else-if="column.key === 'action'">
                <a v-if="store.can('contract:overview:view:recent-contract')" @click="openDetail(record.id)">{{ store.permName('contract:ledger:purchase:list:view', '查看') }}</a>
              </template>
            </template>
            <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="所选范围内暂无合同" /></div></template>
          </a-table>
        </a-card>
      </a-spin>
    </section>
    <ContractDetailDrawer v-model:open="detailOpen" :contract-id="detailId" />
  </section>
</template>
