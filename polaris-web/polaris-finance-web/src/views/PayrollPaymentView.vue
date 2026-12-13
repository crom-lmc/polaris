<template>
  <div class="page-root">
    <div class="head">
      <h2>发薪付款</h2>
      <p class="muted">HR 薪资核算审批通过后生成的付款单（来源单号为薪资单号 PAY-…）。可在此标记已支付并跳转到 EHR 查看发薪单。</p>
    </div>
    <div class="toolbar">
      <div class="toolbar-left">
        <a-input v-model:value="keyword" allow-clear placeholder="薪资单号 / 付款单号" style="width: 220px" @press-enter="reload" />
        <a-select v-model:value="status" allow-clear placeholder="状态" style="width: 130px" :options="statusOptions" @change="reload" />
        <a-button @click="reload"><template #icon><reload-outlined /></template>刷新</a-button>
      </div>
    </div>
    <section class="panel ft-grow">
      <div class="panel-body table-body ft-scroll ft-bottom">
        <a-table class="ft-table" :columns="columns" :data-source="rows" :loading="loading"
          row-key="id" size="middle" :pagination="pagination" @change="onTableChange">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'amount'">{{ money(record.amount) }}</template>
            <template v-if="column.key === 'status'">
              <a-tag :color="record.status === 'PAID' ? 'green' : record.status === 'CANCELLED' ? 'red' : 'processing'">
                {{ statusName(record.status) }}
              </a-tag>
            </template>
            <template v-if="column.key === 'action'">
              <a-space :size="8">
                <a v-if="record.sourceDocNo" @click="openEhr(record)">查看发薪单</a>
                <a v-if="record.status === 'PENDING' && canMark" @click="markPaid(record)">标记已支付</a>
              </a-space>
            </template>
          </template>
        </a-table>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Modal, message } from 'ant-design-vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { useUserStore } from '@/stores/user'
import { listPayments, payPayment, type PaymentVO } from '@/api/finance'

const store = useUserStore()
const canMark = computed(() => store.can('finance:payroll:payment:mark'))
// EHR 前端地址：优先环境变量，回退到生产域名；本地联调可配 VITE_EHR_ORIGIN
const ehrOrigin = (import.meta as any).env?.VITE_EHR_ORIGIN || 'https://polaris-ehr.laimengchao.site'

const keyword = ref('PAY-'), status = ref<string | undefined>(undefined)
const rows = ref<PaymentVO[]>([]), loading = ref(false)
const page = ref(1), size = ref(20), total = ref(0)
const pagination = computed(() => ({ current: page.value, pageSize: size.value, total: total.value, showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条` }))
const statusOptions = [
  { label: '待付款', value: 'PENDING' }, { label: '已支付', value: 'PAID' }, { label: '已取消', value: 'CANCELLED' }
]
const columns = [
  { title: '薪资单号', key: 'sourceDocNo', width: 180 }, { title: '付款单号', key: 'no', width: 180 },
  { title: '付款抬头', key: 'party', width: 160 }, { title: '金额', key: 'amount', width: 130 },
  { title: '付款事由', key: 'summary' }, { title: '状态', key: 'status', width: 100 },
  { title: '操作', key: 'action', width: 200 }
]

function money(v: unknown) {
  return Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
function statusName(s: string) {
  return ({ PENDING: '待付款', PAID: '已支付', CANCELLED: '已取消' } as Record<string, string>)[s] || s
}
async function reload() {
  loading.value = true
  try {
    const res = await listPayments({ keyword: keyword.value, status: status.value, page: page.value, size: size.value })
    rows.value = res.list || []; total.value = res.total || 0
  } finally { loading.value = false }
}
function onTableChange(p: any) { page.value = p.current || 1; size.value = p.pageSize || 20; reload() }
function markPaid(record: PaymentVO) {
  Modal.confirm({ title: '标记已支付', content: `确认付款单 ${record.no} 已支付？`, onOk: async () => {
    await payPayment(record.id); message.success('已标记支付'); reload()
  }})
}
function openEhr(record: PaymentVO) {
  if (!record.sourceDocNo) return
  window.open(`${ehrOrigin}/payroll?no=${encodeURIComponent(record.sourceDocNo)}`, '_blank')
}
onMounted(reload)
</script>

<style scoped>
.page-root { display: flex; flex-direction: column; height: 100%; }
.head { flex: none; padding: 4px 0; }
.head h2 { margin: 0 0 4px; font-size: 18px; }
.muted { color: #999; font-size: 12px; margin: 0; }
.toolbar { display: flex; justify-content: space-between; align-items: center; padding: 10px 0; }
.toolbar-left { display: flex; gap: 8px; }
.panel { background: #fff; border-radius: 6px; }
.panel-body { padding: 4px 8px; }
.ft-grow { flex: 1; min-height: 0; }
.ft-scroll { overflow: auto; }
</style>
