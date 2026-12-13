<template>
  <div class="page-root">
    <div class="att-head">
      <a-tabs v-model:active-key="tab" class="tabs">
        <a-tab-pane v-if="canArchive" key="archive" tab="薪资档案" />
        <a-tab-pane key="payroll" :tab="store.permName('payroll', '薪资核算')" />
      </a-tabs>
    </div>

    <!-- ============ 薪资档案 ============ -->
    <template v-if="tab === 'archive' && canArchive">
      <div class="toolbar">
        <div class="toolbar-left">
          <a-input v-model:value="archiveKeyword" allow-clear placeholder="姓名 / 工号" style="width: 200px" @press-enter="reloadArchive" />
          <a-button @click="reloadArchive"><template #icon><reload-outlined /></template>刷新</a-button>
        </div>
        <div class="toolbar-right">
          <a-button type="primary" @click="openArchive()"><template #icon><plus-outlined /></template>新增档案</a-button>
        </div>
      </div>
      <section class="panel ft-grow">
        <div class="panel-body table-body ft-scroll ft-bottom">
          <a-table class="ft-table" :columns="archiveColumns" :data-source="archiveRows" :loading="archiveLoading"
            row-key="id" size="middle" :pagination="archivePagination" @change="onArchiveChange">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'salary'">
                {{ money(record.baseSalary) }} / {{ money(record.positionSalary) }} / {{ money(record.allowance) }} / {{ money(record.performanceSalary) }} / {{ money(record.senioritySalary) }}
              </template>
              <template v-if="column.key === 'bank'">{{ record.bankName }} {{ record.bankAccount }}</template>
              <template v-if="column.key === 'action'">
                <a-space>
                  <a @click="openArchive(record)">编辑</a>
                  <a style="color:#ff4d4f" @click="removeArchive(record)">删除</a>
                </a-space>
              </template>
            </template>
          </a-table>
        </div>
      </section>
    </template>

    <!-- ============ 薪资核算 ============ -->
    <template v-if="tab === 'payroll'">
      <div class="toolbar">
        <div class="toolbar-left">
          <a-input v-model:value="keyword" allow-clear placeholder="单号 / 标题" style="width: 190px" @press-enter="reload" />
          <a-input v-model:value="period" allow-clear placeholder="核算月份 yyyy-MM" style="width: 160px" @press-enter="reload" />
          <a-select v-model:value="status" allow-clear placeholder="状态" style="width: 130px" :options="statusOptions" @change="reload" />
          <a-button @click="reload"><template #icon><reload-outlined /></template>刷新</a-button>
        </div>
        <div class="toolbar-right">
          <a-button v-if="canCreate" type="primary" @click="openPayroll()"><template #icon><plus-outlined /></template>新建核算单</a-button>
        </div>
      </div>
      <section class="panel ft-grow">
        <div class="panel-body table-body ft-scroll ft-bottom">
          <a-table class="ft-table" :columns="payrollColumns" :data-source="rows" :loading="loading"
            row-key="id" size="middle" :pagination="pagination" @change="onTableChange">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'status'">
                <a-tag :color="statusColor(record.status)">{{ statusName(record.status) }}</a-tag>
              </template>
              <template v-if="column.key === 'finance'">
                <a-tag v-if="record.financeStatus === 'SUCCESS'" color="green">已发放</a-tag>
                <a-tag v-else-if="record.financeStatus === 'FAILED' || record.financeStatus === 'FINANCE_FAILED'" color="red">失败</a-tag>
                <a-tag v-else-if="record.financeStatus === 'PENDING'" color="processing">处理中</a-tag>
                <a-tag v-else color="default">未开始</a-tag>
              </template>
              <template v-if="column.key === 'action'">
                <a-space :size="8">
                  <a @click="openDetail(record)">查看</a>
                  <a v-if="record.canSubmit" @click="submit(record)">{{ store.permName('payroll:submit', '提交审批') }}</a>
                  <a v-if="record.canWithdraw" @click="withdraw(record)">{{ store.permName('payroll:withdraw', '撤回') }}</a>
                  <a v-if="record.canApprovalDetail && canApprovalDetail" @click="openApproval(record)">
                    {{ store.permName('payroll:approval-detail', '查看审批') }}
                  </a>
                  <a v-if="record.status === 'FINANCE_FAILED'" @click="retry(record)">重试财务</a>
                  <a v-if="record.canDelete" style="color:#ff4d4f" @click="removePayroll(record)">删除</a>
                </a-space>
              </template>
            </template>
          </a-table>
        </div>
      </section>
    </template>

    <!-- ============ 档案编辑抽屉 ============ -->
    <a-drawer v-model:open="archiveDrawer" :title="archiveForm.id ? '编辑薪资档案' : '新增薪资档案'" :width="520" @close="archiveDrawer = false">
      <a-form layout="vertical">
        <a-form-item label="员工">
          <a-select v-model:value="archiveForm.employeeId" show-search :options="employeeOptions"
            :filter-option="filterOption" placeholder="选择员工" :disabled="!!archiveForm.id" />
        </a-form-item>
        <a-row :gutter="12">
          <a-col :span="12"><a-form-item label="基本工资"><a-input-number v-model:value="archiveForm.baseSalary" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="岗位工资"><a-input-number v-model:value="archiveForm.positionSalary" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="补贴"><a-input-number v-model:value="archiveForm.allowance" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="绩效"><a-input-number v-model:value="archiveForm.performanceSalary" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="工龄"><a-input-number v-model:value="archiveForm.senioritySalary" :min="0" :precision="2" style="width:100%" /></a-form-item></a-col>
          <a-col :span="12"><a-form-item label="生效日期"><a-date-picker v-model:value="archiveForm.effectiveFrom" value-format="YYYY-MM-DD" style="width:100%" /></a-form-item></a-col>
        </a-row>
        <a-form-item label="工资卡号（留空自动带出）"><a-input v-model:value="archiveForm.bankAccount" placeholder="工资卡号" /></a-form-item>
        <a-form-item label="开户行"><a-input v-model:value="archiveForm.bankName" placeholder="开户行" /></a-form-item>
      </a-form>
      <template #footer>
        <a-space><a-button @click="archiveDrawer = false">取消</a-button>
          <a-button type="primary" :loading="saving" @click="saveArchive">保存</a-button></a-space>
      </template>
    </a-drawer>

    <!-- ============ 核算单编辑抽屉 ============ -->
    <a-drawer v-model:open="formDrawer" :title="form.id ? '编辑核算单' : '新建核算单'" :width="1020" @close="formDrawer = false">
      <a-form layout="vertical">
        <a-row :gutter="12">
          <a-col :span="8"><a-form-item label="核算月份"><a-input v-model:value="form.period" placeholder="yyyy-MM" /></a-form-item></a-col>
          <a-col :span="16"><a-form-item label="标题"><a-input v-model:value="form.title" placeholder="如 2026-12 薪资核算" /></a-form-item></a-col>
        </a-row>
      </a-form>
      <div class="items-head">
        <span>薪资明细</span>
        <a-space>
          <a-button size="small" @click="fillFromArchive"><template #icon><import-outlined /></template>从薪资档案带入</a-button>
          <a-button size="small" type="dashed" @click="addItem"><template #icon><plus-outlined /></template>添加行</a-button>
        </a-space>
      </div>
      <a-table :columns="itemColumns" :data-source="form.items" row-key="rowKey" size="small" :pagination="false">
        <template #bodyCell="{ column, record, index }">
          <template v-if="column.key === 'employee'">
            <a-select v-model:value="record.employeeId" show-search :options="employeeOptions" :filter-option="filterOption"
              placeholder="选择员工" style="width:150px" @change="onItemEmployee(record)" />
          </template>
          <template v-else-if="['base','position','allowance','performance','seniority','social','tax','otherDeduct'].includes(column.key)">
            <a-input-number v-model:value="record[column.key]" :min="0" :precision="2" style="width:88px" @change="recalc(record)" />
          </template>
          <template v-else-if="column.key === 'gross'">{{ money(record.gross) }}</template>
          <template v-else-if="column.key === 'net'">{{ money(record.net) }}</template>
          <template v-else-if="column.key === 'action'"><a style="color:#ff4d4f" @click="removeItem(index)">删除</a></template>
        </template>
      </a-table>
      <div class="totals">
        <span>人数：<b>{{ form.items.length }}</b></span>
        <span>应发合计：<b>{{ money(totals.gross) }}</b></span>
        <span>扣款合计：<b>{{ money(totals.deduct) }}</b></span>
        <span>实发合计：<b>{{ money(totals.net) }}</b></span>
      </div>
      <template #footer>
        <a-space><a-button @click="formDrawer = false">取消</a-button>
          <a-button type="primary" :loading="saving" @click="savePayroll">保存</a-button></a-space>
      </template>
    </a-drawer>

    <!-- ============ 详情抽屉 ============ -->
    <a-drawer v-model:open="detailDrawer" title="薪资核算单详情" :width="900" @close="detailDrawer = false">
      <a-spin :spinning="detailLoading">
        <template v-if="detail">
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="单号">{{ detail.no }}</a-descriptions-item>
            <a-descriptions-item label="核算月份">{{ detail.period }}</a-descriptions-item>
            <a-descriptions-item label="标题">{{ detail.title }}</a-descriptions-item>
            <a-descriptions-item label="状态"><a-tag :color="statusColor(detail.status)">{{ statusName(detail.status) }}</a-tag></a-descriptions-item>
            <a-descriptions-item label="人数">{{ detail.headCount }}</a-descriptions-item>
            <a-descriptions-item label="制单人">{{ detail.applicantName }}</a-descriptions-item>
            <a-descriptions-item label="应发合计">{{ money(detail.totalGross) }}</a-descriptions-item>
            <a-descriptions-item label="扣款合计">{{ money(detail.totalDeduct) }}</a-descriptions-item>
            <a-descriptions-item label="实发合计">{{ money(detail.totalNet) }}</a-descriptions-item>
            <a-descriptions-item label="财务状态">{{ detail.financeStatus }}</a-descriptions-item>
          </a-descriptions>
          <div v-if="detail.financeError" class="err-box">财务处理失败：{{ detail.financeError }}</div>
          <h4 class="sec-title">薪资明细</h4>
          <a-table :columns="detailItemColumns" :data-source="detail.items || []" row-key="id" size="small" :pagination="false" />
          <h4 class="sec-title">财务闭环</h4>
          <a-descriptions :column="2" bordered size="small">
            <a-descriptions-item label="应付单号">{{ detail.payableNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="付款单号">{{ detail.paymentNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="工资费用凭证">{{ detail.voucherNo || '—' }}</a-descriptions-item>
            <a-descriptions-item label="社保费用凭证">{{ detail.voucherSsNo || '—' }}</a-descriptions-item>
          </a-descriptions>
        </template>
      </a-spin>
    </a-drawer>

    <ApprovalDetailDrawer v-model:open="approvalOpen" :instance-id="approvalId" :biz-mode="true" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { message, Modal } from 'ant-design-vue'
import { PlusOutlined, ReloadOutlined, ImportOutlined } from '@ant-design/icons-vue'
import { useUserStore } from '@/stores/user'
import ApprovalDetailDrawer from '@/components/ApprovalDetailDrawer.vue'
import {
  pageArchives, listArchiveOptions, saveArchive as apiSaveArchive, deleteArchive as apiDeleteArchive,
  pagePayrolls, payrollDetail, savePayroll as apiSavePayroll, submitPayroll as apiSubmit,
  withdrawPayroll as apiWithdraw, financeRetry as apiRetry, deletePayroll as apiDelete,
  type Payroll, type SalaryArchive
} from '@/api/payroll'
import { pageEmployees } from '@/api/ehr'

const store = useUserStore()
const canArchive = computed(() => store.can('payroll:archive:manage'))
const canCreate = computed(() => store.can('payroll:create'))
const canApprovalDetail = computed(() => store.can('payroll:approval-detail'))
const tab = ref(canArchive.value ? 'archive' : 'payroll')

const statusOptions = [
  { label: '草稿', value: 'DRAFT' }, { label: '审批中', value: 'APPROVING' },
  { label: '已驳回', value: 'REJECTED' }, { label: '财务处理中', value: 'FINANCE_PROCESSING' },
  { label: '财务失败', value: 'FINANCE_FAILED' }, { label: '已发放', value: 'PAID' }
]

function statusName(s: string) {
  return ({ DRAFT: '草稿', APPROVING: '审批中', REJECTED: '已驳回/撤回', FINANCE_PROCESSING: '财务处理中',
    FINANCE_FAILED: '财务失败', PAID: '已发放' } as Record<string, string>)[s] || s
}
function statusColor(s: string) {
  if (s === 'PAID') return 'green'
  if (s === 'APPROVING' || s === 'FINANCE_PROCESSING') return 'processing'
  if (s === 'REJECTED' || s === 'FINANCE_FAILED') return 'red'
  return 'default'
}
function money(v: unknown) {
  return Number(v || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
function filterOption(input: string, option: any) {
  return String(option?.label || '').toLowerCase().includes(input.toLowerCase())
}

/* ---------------- 员工选项 ---------------- */
const employeeOptions = ref<Array<{ label: string; value: string }>>([])
async function loadEmployeeOptions() {
  try {
    const res = await pageEmployees({ page: 1, size: 500 })
    employeeOptions.value = (res.list || []).map((e: any) => ({ label: `${e.name}（${e.empNo}）`, value: String(e.id) }))
  } catch { /* ignore */ }
}

/* ---------------- 薪资档案 ---------------- */
const archiveKeyword = ref('')
const archiveRows = ref<SalaryArchive[]>([])
const archiveLoading = ref(false)
const archivePage = ref(1), archiveSize = ref(20), archiveTotal = ref(0)
const archivePagination = computed(() => ({
  current: archivePage.value, pageSize: archiveSize.value, total: archiveTotal.value,
  showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`
}))
const archiveColumns = [
  { title: '工号', key: 'empNo', width: 90 }, { title: '姓名', key: 'name', width: 100 },
  { title: '部门编码', key: 'orgCode', width: 150 },
  { title: '基本/岗位/补贴/绩效/工龄', key: 'salary' },
  { title: '工资卡', key: 'bank' }, { title: '状态', key: 'status', width: 80 },
  { title: '操作', key: 'action', width: 120 }
]
const archiveDrawer = ref(false)
const archiveForm = reactive<any>({})

async function reloadArchive() {
  archiveLoading.value = true
  try {
    const res = await pageArchives({ keyword: archiveKeyword.value, page: archivePage.value, size: archiveSize.value })
    archiveRows.value = res.list || []; archiveTotal.value = res.total || 0
  } finally { archiveLoading.value = false }
}
function onArchiveChange(p: any) { archivePage.value = p.current || 1; archiveSize.value = p.pageSize || 20; reloadArchive() }
function openArchive(record?: any) {
  archiveForm.id = record?.id || ''
  archiveForm.employeeId = record?.employeeId || undefined
  archiveForm.baseSalary = record?.baseSalary ?? 0
  archiveForm.positionSalary = record?.positionSalary ?? 0
  archiveForm.allowance = record?.allowance ?? 0
  archiveForm.performanceSalary = record?.performanceSalary ?? 0
  archiveForm.senioritySalary = record?.senioritySalary ?? 0
  archiveForm.effectiveFrom = record?.effectiveFrom || undefined
  archiveForm.bankAccount = record?.bankAccount || ''
  archiveForm.bankName = record?.bankName || ''
  archiveDrawer.value = true
}
const saving = ref(false)
async function saveArchive() {
  if (!archiveForm.employeeId) { message.warning('请选择员工'); return }
  saving.value = true
  try {
    await apiSaveArchive({ ...archiveForm }); message.success('已保存'); archiveDrawer.value = false; reloadArchive()
  } finally { saving.value = false }
}
function removeArchive(record: any) {
  Modal.confirm({ title: '确认删除', content: `删除 ${record.name} 的薪资档案？`, onOk: async () => {
    await apiDeleteArchive(record.id); message.success('已删除'); reloadArchive()
  }})
}

/* ---------------- 薪资核算 ---------------- */
const keyword = ref(''), period = ref(''), status = ref<string | undefined>(undefined)
const rows = ref<Payroll[]>([]), loading = ref(false)
const page = ref(1), size = ref(20), total = ref(0)
const pagination = computed(() => ({
  current: page.value, pageSize: size.value, total: total.value,
  showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`
}))
const payrollColumns = [
  { title: '单号', key: 'no', width: 170 }, { title: '核算月份', key: 'period', width: 110 },
  { title: '标题', key: 'title' }, { title: '人数', key: 'headCount', width: 70 },
  { title: '应发合计', key: 'totalGross', width: 120 }, { title: '实发合计', key: 'totalNet', width: 120 },
  { title: '状态', key: 'status', width: 120 }, { title: '财务', key: 'finance', width: 100 },
  { title: '操作', key: 'action', width: 300 }
]

async function reload() {
  loading.value = true
  try {
    const res = await pagePayrolls({ keyword: keyword.value, period: period.value, status: status.value, page: page.value, size: size.value })
    rows.value = res.list || []; total.value = res.total || 0
  } finally { loading.value = false }
}
function onTableChange(p: any) { page.value = p.current || 1; size.value = p.pageSize || 20; reload() }

const form = reactive<any>({ id: '', period: '', title: '', items: [] })
const formDrawer = ref(false)
const itemColumns = [
  { title: '员工', key: 'employee', width: 160 },
  { title: '基本', key: 'base', width: 92 }, { title: '岗位', key: 'position', width: 92 },
  { title: '补贴', key: 'allowance', width: 92 }, { title: '绩效', key: 'performance', width: 92 },
  { title: '工龄', key: 'seniority', width: 92 }, { title: '应发', key: 'gross', width: 100 },
  { title: '社保', key: 'social', width: 92 }, { title: '个税', key: 'tax', width: 92 },
  { title: '其他扣款', key: 'otherDeduct', width: 100 }, { title: '实发', key: 'net', width: 100 },
  { title: '操作', key: 'action', width: 60 }
]
function blankItem(): any {
  return { rowKey: String(Date.now()) + Math.random(), employeeId: undefined, empNo: '', name: '',
    base: 0, position: 0, allowance: 0, performance: 0, seniority: 0,
    social: 0, tax: 0, otherDeduct: 0, gross: 0, net: 0 }
}
function openPayroll(record?: any) {
  form.id = record?.id || ''
  form.period = record?.period || new Date().toISOString().slice(0, 7)
  form.title = record?.title || ''
  form.items = record ? (record.items || []).map((it: any) => ({ ...it, rowKey: String(it.id) })) : [blankItem()]
  formDrawer.value = true
}
async function fillFromArchive() {
  const opts = await listArchiveOptions()
  if (!opts?.length) { message.warning('暂无薪资档案，请先维护薪资档案'); return }
  form.items = opts.map((a: any) => ({
    rowKey: String(a.employeeId), employeeId: String(a.employeeId), empNo: a.empNo, name: a.name,
    base: a.base || 0, position: a.position || 0, allowance: a.allowance || 0,
    performance: a.performance || 0, seniority: a.seniority || 0,
    social: 0, tax: 0, otherDeduct: 0, gross: 0, net: 0
  }))
  form.items.forEach((it: any) => recalc(it))
}
function addItem() { form.items.push(blankItem()) }
function removeItem(index: number) { form.items.splice(index, 1) }
function onItemEmployee(record: any) {
  const opt = employeeOptions.value.find(o => o.value === record.employeeId)
  if (opt) { const m = String(opt.label).match(/^(.*)（(.*)）$/); if (m) { record.name = m[1]; record.empNo = m[2] } }
}
function recalc(record: any) {
  const gross = Number(record.base||0) + Number(record.position||0) + Number(record.allowance||0) + Number(record.performance||0) + Number(record.seniority||0)
  record.gross = gross; record.net = gross - (Number(record.social||0) + Number(record.tax||0) + Number(record.otherDeduct||0))
}
const totals = computed(() => form.items.reduce((acc: any, it: any) => {
  acc.gross += Number(it.gross||0)
  acc.deduct += Number(it.social||0)+Number(it.tax||0)+Number(it.otherDeduct||0)
  acc.net += Number(it.net||0)
  return acc
}, { gross: 0, deduct: 0, net: 0 }))

async function savePayroll() {
  if (!form.period || !/^\d{4}-\d{2}$/.test(form.period)) { message.warning('请填写核算月份 yyyy-MM'); return }
  if (!form.items.length || form.items.some((i: any) => !i.employeeId)) { message.warning('请为每行选择员工'); return }
  saving.value = true
  try {
    await apiSavePayroll({
      id: form.id || undefined, period: form.period, title: form.title,
      items: form.items.map((i: any) => ({
        id: i.id || undefined, employeeId: i.employeeId, empNo: i.empNo, name: i.name, orgCode: i.orgCode,
        base: i.base, position: i.position, allowance: i.allowance, performance: i.performance, seniority: i.seniority,
        gross: i.gross, social: i.social, tax: i.tax, otherDeduct: i.otherDeduct, net: i.net,
        bankAccount: i.bankAccount, bankName: i.bankName
      }))
    })
    message.success('已保存'); formDrawer.value = false; reload()
  } finally { saving.value = false }
}
async function submit(record: Payroll) { await apiSubmit(record.id); message.success('已提交审批'); reload() }
function withdraw(record: Payroll) {
  Modal.confirm({ title: '撤回审批', content: `确认撤回 ${record.no}？`, onOk: async () => { await apiWithdraw(record.id); message.success('已撤回'); reload() } })
}
function removePayroll(record: Payroll) {
  Modal.confirm({ title: '确认删除', content: `删除 ${record.no}？`, onOk: async () => { await apiDelete(record.id); message.success('已删除'); reload() } })
}
async function retry(record: Payroll) { await apiRetry(record.id); message.success('已重新触发财务处理'); reload() }

const detailDrawer = ref(false), detailLoading = ref(false), detail = ref<Payroll | null>(null)
const detailItemColumns = [
  { title: '工号', key: 'empNo', width: 90 }, { title: '姓名', key: 'name', width: 90 },
  { title: '应发', key: 'gross', width: 110 }, { title: '社保', key: 'social', width: 90 },
  { title: '个税', key: 'tax', width: 90 }, { title: '其他', key: 'otherDeduct', width: 90 },
  { title: '实发', key: 'net', width: 110 }, { title: '发放状态', key: 'paymentStatus', width: 100 }
]
async function openDetail(record: Payroll) {
  detailDrawer.value = true; detailLoading.value = true
  try { detail.value = await payrollDetail(record.id) } finally { detailLoading.value = false }
}

const approvalOpen = ref(false), approvalId = ref<string | null>(null)
function openApproval(record: Payroll) { approvalId.value = record.approvalInstanceId; approvalOpen.value = true }

async function openFromLink() {
  const no = String(route.query.no || '')
  if (!no) return
  tab.value = 'payroll'; period.value = ''; keyword.value = no
  await reload()
  const hit = rows.value.find((r) => r.no === no)
  if (hit) await openDetail(hit)
}

const route = useRoute()
onMounted(() => { if (canArchive.value) reloadArchive(); reload(); loadEmployeeOptions(); openFromLink() })
</script>

<style scoped>
.page-root { display: flex; flex-direction: column; height: 100%; }
.att-head { flex: none; }
.toolbar { display: flex; justify-content: space-between; align-items: center; padding: 8px 0; gap: 12px; }
.toolbar-left, .toolbar-right { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.panel { background: #fff; border-radius: 6px; }
.panel-body { padding: 4px 8px; }
.ft-grow { flex: 1; min-height: 0; }
.ft-scroll { overflow: auto; }
.items-head { display: flex; justify-content: space-between; align-items: center; margin: 12px 0 8px; font-weight: 600; }
.totals { display: flex; gap: 24px; margin-top: 12px; padding: 10px; background: #f5f5f5; border-radius: 4px; }
.sec-title { margin: 16px 0 8px; font-size: 14px; }
.err-box { color: #ff4d4f; background: #fff2f0; padding: 8px 12px; border-radius: 4px; margin-top: 12px; }
</style>
