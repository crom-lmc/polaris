<template>
  <div class="page-root">
    <div class="toolbar">
      <div class="toolbar-left">
        <a-date-picker v-model:value="period" picker="month" value-format="YYYY-MM" allow-clear
          placeholder="选择核算月份" style="width: 180px" @change="reload" />
        <a-button @click="reload"><template #icon><reload-outlined /></template>刷新</a-button>
      </div>
    </div>
    <section class="panel ft-grow">
      <div class="panel-body table-body ft-scroll ft-bottom">
        <a-table class="ft-table" :class="{ 'table-empty': !rows.length && !loading }" :columns="columns" :data-source="rows" :loading="loading"
          row-key="id" size="middle" :pagination="pagination" @change="onTableChange">
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'confirm'">
              <a-tag v-if="record.confirmStatus === 'CONFIRMED'" color="green">已确认</a-tag>
              <a-tag v-else-if="record.confirmStatus === 'AUTO_CONFIRMED'" color="blue">自动确认</a-tag>
              <a-tag v-else color="orange">待确认</a-tag>
            </template>
            <template v-if="column.key === 'action'">
              <a-space :size="8">
                <a @click="openDetail(record)">查看明细</a>
                <a v-if="canConfirm && record.confirmStatus !== 'CONFIRMED' && record.confirmStatus !== 'AUTO_CONFIRMED'"
                   @click="confirmRecord(record)">确认</a>
              </a-space>
            </template>
          </template>
        </a-table>
      </div>
    </section>

    <a-drawer v-model:open="detailDrawer" title="我的薪资明细" :width="620" @close="detailDrawer = false">
      <a-spin :spinning="detailLoading">
        <template v-if="detail">
          <a-descriptions class="detail-desc" :column="2" bordered size="small">
            <a-descriptions-item label="核算月份">{{ detail.period }}</a-descriptions-item>
            <a-descriptions-item label="薪资单号">{{ detail.no }}</a-descriptions-item>
            <a-descriptions-item label="发放时间">{{ detail.paidAt || '—' }}</a-descriptions-item>
            <a-descriptions-item label="确认状态">
              <a-tag v-if="detail.confirmStatus === 'CONFIRMED'" color="green">本人已确认</a-tag>
              <a-tag v-else-if="detail.confirmStatus === 'AUTO_CONFIRMED'" color="blue">已自动确认</a-tag>
              <a-tag v-else color="orange">待确认</a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="确认时间">{{ detail.confirmedAt || '—' }}</a-descriptions-item>
          </a-descriptions>
          <div v-if="detail.confirmStatus === 'PENDING'" class="confirm-bar">
            <a-textarea v-model:value="confirmRemark" :rows="2" placeholder="如有异议请填写说明（选填）" />
            <a-button type="primary" :loading="confirming" @click="confirmCurrent">确认该月薪资</a-button>
          </div>
          <h4 class="sec-title">收入项</h4>
          <a-descriptions class="detail-desc" :column="2" bordered size="small">
            <a-descriptions-item label="基本工资">{{ money(detail.base) }}</a-descriptions-item>
            <a-descriptions-item label="岗位工资">{{ money(detail.position) }}</a-descriptions-item>
            <a-descriptions-item label="补贴">{{ money(detail.allowance) }}</a-descriptions-item>
            <a-descriptions-item label="绩效">{{ money(detail.performance) }}</a-descriptions-item>
            <a-descriptions-item label="工龄">{{ money(detail.seniority) }}</a-descriptions-item>
            <a-descriptions-item label="奖金/补发">{{ money(detail.bonus) }}</a-descriptions-item>
            <a-descriptions-item label="调整（多发扣回等）">{{ money(detail.adjustment) }}</a-descriptions-item>
            <a-descriptions-item label="应发合计">{{ money(detail.gross) }}</a-descriptions-item>
          </a-descriptions>
          <div v-if="detail.changeRemark" class="change-note">薪资异动说明：{{ detail.changeRemark }}</div>
          <a-descriptions v-if="detail.confirmRemark" :column="1" bordered size="small">
            <a-descriptions-item label="确认备注">{{ detail.confirmRemark }}</a-descriptions-item>
          </a-descriptions>
          <h4 class="sec-title">扣款项</h4>
          <a-descriptions class="detail-desc" :column="2" bordered size="small">
            <a-descriptions-item label="社保（个人）">{{ money(detail.social) }}</a-descriptions-item>
            <a-descriptions-item label="个税（累计预扣）">{{ money(detail.tax) }}</a-descriptions-item>
            <a-descriptions-item label="社保分项" :span="2">
              <span v-if="socialItems.length" class="social-detail">
                <template v-for="it in socialItems" :key="it.name">
                  <span class="social-detail-name">{{ it.name }}</span><span class="social-detail-amt">{{ money(it.amount) }}</span>
                </template>
              </span>
              <span v-else>—</span>
            </a-descriptions-item>
            <a-descriptions-item label="考勤扣款">
              {{ money(detail.attendanceDeduct) }}
              <span v-if="detail.absentMinutes" class="muted">（缺勤 {{ detail.absentMinutes }} 分钟）</span>
            </a-descriptions-item>
            <a-descriptions-item label="其他">{{ money(detail.otherDeduct) }}</a-descriptions-item>
            <a-descriptions-item label="实发" :span="2"><b>{{ money(detail.net) }}</b></a-descriptions-item>
          </a-descriptions>
        </template>
      </a-spin>
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { selfPage, selfDetail, selfConfirmPayroll } from '@/api/payroll'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const route = useRoute()
const canConfirm = computed(() => store.can('payroll:self:confirm'))

const period = ref<string | undefined>('')
const rows = ref<any[]>([]), loading = ref(false)
const page = ref(1), size = ref(20), total = ref(0)
const pagination = computed(() => ({ current: page.value, pageSize: size.value, total: total.value, showTotal: (t: number) => `共 ${t} 条` }))
const columns = [
  { title: '核算月份', dataIndex: 'period', key: 'period', width: 140 },
  { title: '标题', dataIndex: 'title', key: 'title' },
  { title: '薪资单号', dataIndex: 'no', key: 'no', width: 200 },
  { title: '发放时间', dataIndex: 'paidAt', key: 'paidAt', width: 190 },
  { title: '确认状态', dataIndex: 'confirmStatus', key: 'confirm', width: 110 },
  { title: '操作', key: 'action', width: 150 }
]

function money(v: unknown) {
  return Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
/** 社保分项是 JSON 字符串（如 {"养老":877.9,"医疗":192.47,"失业":42.17}），
 *  解析成 {name, amount} 数组按两列对齐展示；兼容已是对象的场景，解析失败返回空。 */
const socialItems = computed(() => {
  const raw: any = detail.value?.socialDetail
  if (!raw) return [] as { name: string; amount: number }[]
  try {
    const obj = typeof raw === 'string' ? JSON.parse(raw) : raw
    if (!obj || typeof obj !== 'object') return []
    return Object.keys(obj).map((name) => ({ name, amount: Number(obj[name]) || 0 }))
  } catch {
    return []
  }
})
async function reload() {
  loading.value = true
  try {
    const res = await selfPage({ period: period.value, page: page.value, size: size.value })
    rows.value = res.list || []; total.value = res.total || 0
  } finally { loading.value = false }
}
function onTableChange(p: any) { page.value = p.current || 1; size.value = p.pageSize || 20; reload() }

const detailDrawer = ref(false), detailLoading = ref(false), detail = ref<any>(null)
const confirmRemark = ref(''), confirming = ref(false)
async function openDetail(record: any) {
  detailDrawer.value = true; detailLoading.value = true; confirmRemark.value = ''
  try { detail.value = await selfDetail(record.id) } finally { detailLoading.value = false }
}
async function doConfirm(id: string) {
  if (!canConfirm.value) { message.warning('暂无确认本人薪资的权限'); return }
  confirming.value = true
  try {
    const res = await selfConfirmPayroll(id, confirmRemark.value)
    detail.value = { ...(detail.value || {}), ...res }
    confirmRemark.value = ''
    message.success('已确认'); reload()
  } catch (e: any) { message.error(e?.message || '确认失败') }
  finally { confirming.value = false }
}
/** 列表中的「确认」先打开明细，由员工在抽屉里填写备注后确认 */
function confirmRecord(record: any) {
  if (record.confirmStatus === 'CONFIRMED' || record.confirmStatus === 'AUTO_CONFIRMED') return
  openDetail(record)
}
function confirmCurrent() { if (detail.value) doConfirm(detail.value.id) }

async function openFromLink() {
  const no = String(route.query.no || '')
  if (!no) return
  period.value = undefined
  await reload()
  const hit = rows.value.find((r) => r.no === no)
  if (hit) await openDetail(hit)
}
onMounted(() => { reload(); openFromLink() })
</script>

<style scoped>
.page-root { display: flex; flex-direction: column; height: 100%; }
.muted { color: #999; font-size: 12px; margin: 0; }
.toolbar { display: flex; justify-content: space-between; align-items: center; padding: 10px 0 12px; }
.toolbar-left { display: flex; gap: 8px; }
.panel { background: #fff; border-radius: 6px; }
.panel-body { padding: 4px 8px; }
.ft-grow { flex: 1; min-height: 0; }
.ft-scroll { overflow: auto; }
.sec-title { margin: 16px 0 8px; font-size: 14px; }
.confirm-bar { display: flex; flex-direction: column; gap: 8px; margin: 12px 0; padding: 12px; background: #fffbe6; border: 1px solid #ffe58f; border-radius: 4px; }
.change-note { margin: 8px 0; padding: 8px 12px; background: #f6ffed; border: 1px solid #b7eb8f; border-radius: 4px; font-size: 12px; color: #389e0d; }
/* 无数据时让空状态占位行铺满内容区，避免「暂无数据」贴表头、下方大片留白 */
.table-empty :deep(.ant-table-placeholder td) { height: calc(100vh - 210px); vertical-align: middle; }
.table-empty :deep(.ant-table-placeholder .ant-empty) { margin: 0 auto; }
/* 明细里三个描述区块（基本信息/收入项/扣款项）都是 column=2，即每行 4 格：
   label / 值 / label / 值。默认 table 按内容自适应列宽，三个区块之间同一列会错位。
   统一固定布局 + 固定 label 宽度，让 4 列上下严格对齐。 */
.detail-desc :deep(.ant-descriptions-view table) { table-layout: fixed; width: 100%; }
.detail-desc :deep(.ant-descriptions-row > .ant-descriptions-item-label) {
  width: 92px;
  min-width: 92px;
  white-space: normal;
  word-break: break-word;
  overflow-wrap: anywhere;
  vertical-align: middle;
}
.detail-desc :deep(.ant-descriptions-row > .ant-descriptions-item-content) {
  word-break: break-word;
  overflow-wrap: anywhere;
}
/* 社保分项：险种名与金额两列上下对齐 */
.social-detail { display: inline-grid; grid-template-columns: auto auto; column-gap: 24px; row-gap: 4px; }
.social-detail-name { color: #666; }
.social-detail-amt { text-align: right; }
</style>
