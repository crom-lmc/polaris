<template>
  <div class="page-root">
    <div class="self-head">
      <h2>我的薪资</h2>
      <p class="muted">仅可查看本人已发放的薪资明细。</p>
    </div>
    <div class="toolbar">
      <div class="toolbar-left">
        <a-input v-model:value="period" allow-clear placeholder="核算月份 yyyy-MM" style="width: 180px" @press-enter="reload" />
        <a-button @click="reload"><template #icon><reload-outlined /></template>刷新</a-button>
      </div>
    </div>
    <section class="panel ft-grow">
      <div class="panel-body table-body ft-scroll ft-bottom">
        <a-table class="ft-table" :columns="columns" :data-source="rows" :loading="loading"
          row-key="id" size="middle" :pagination="pagination" @change="onTableChange">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'action'">
              <a @click="openDetail(record)">查看明细</a>
            </template>
          </template>
        </a-table>
      </div>
    </section>

    <a-drawer v-model:open="detailDrawer" title="我的薪资明细" :width="620" @close="detailDrawer = false">
      <a-spin :spinning="detailLoading">
        <template v-if="detail">
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="核算月份">{{ detail.period }}</a-descriptions-item>
            <a-descriptions-item label="薪资单号">{{ detail.no }}</a-descriptions-item>
            <a-descriptions-item label="发放时间">{{ detail.paidAt || '—' }}</a-descriptions-item>
          </a-descriptions>
          <h4 class="sec-title">收入项</h4>
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="基本工资">{{ money(detail.base) }}</a-descriptions-item>
            <a-descriptions-item label="岗位工资">{{ money(detail.position) }}</a-descriptions-item>
            <a-descriptions-item label="补贴">{{ money(detail.allowance) }}</a-descriptions-item>
            <a-descriptions-item label="绩效">{{ money(detail.performance) }}</a-descriptions-item>
            <a-descriptions-item label="工龄">{{ money(detail.seniority) }}</a-descriptions-item>
            <a-descriptions-item label="应发合计">{{ money(detail.gross) }}</a-descriptions-item>
          </a-descriptions>
          <h4 class="sec-title">扣款项</h4>
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="社保">{{ money(detail.social) }}</a-descriptions-item>
            <a-descriptions-item label="个税">{{ money(detail.tax) }}</a-descriptions-item>
            <a-descriptions-item label="其他">{{ money(detail.otherDeduct) }}</a-descriptions-item>
            <a-descriptions-item label="实发"><b>{{ money(detail.net) }}</b></a-descriptions-item>
          </a-descriptions>
        </template>
      </a-spin>
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { selfPage, selfDetail } from '@/api/payroll'

const period = ref('')
const rows = ref<any[]>([]), loading = ref(false)
const page = ref(1), size = ref(20), total = ref(0)
const pagination = computed(() => ({ current: page.value, pageSize: size.value, total: total.value, showTotal: (t: number) => `共 ${t} 条` }))
const columns = [
  { title: '核算月份', key: 'period', width: 140 }, { title: '标题', key: 'title' },
  { title: '薪资单号', key: 'no', width: 200 }, { title: '发放时间', key: 'paidAt', width: 190 },
  { title: '操作', key: 'action', width: 100 }
]

function money(v: unknown) {
  return Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
async function reload() {
  loading.value = true
  try {
    const res = await selfPage({ period: period.value, page: page.value, size: size.value })
    rows.value = res.list || []; total.value = res.total || 0
  } finally { loading.value = false }
}
function onTableChange(p: any) { page.value = p.current || 1; size.value = p.pageSize || 20; reload() }

const detailDrawer = ref(false), detailLoading = ref(false), detail = ref<any>(null)
async function openDetail(record: any) {
  detailDrawer.value = true; detailLoading.value = true
  try { detail.value = await selfDetail(record.id) } finally { detailLoading.value = false }
}
onMounted(reload)
</script>

<style scoped>
.page-root { display: flex; flex-direction: column; height: 100%; }
.self-head { flex: none; padding: 4px 0; }
.self-head h2 { margin: 0 0 4px; font-size: 18px; }
.muted { color: #999; font-size: 12px; margin: 0; }
.toolbar { display: flex; justify-content: space-between; align-items: center; padding: 10px 0; }
.toolbar-left { display: flex; gap: 8px; }
.panel { background: #fff; border-radius: 6px; }
.panel-body { padding: 4px 8px; }
.ft-grow { flex: 1; min-height: 0; }
.ft-scroll { overflow: auto; }
.sec-title { margin: 16px 0 8px; font-size: 14px; }
</style>
