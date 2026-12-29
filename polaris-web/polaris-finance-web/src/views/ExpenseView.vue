<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { consumeAiDraft } from '@shared/utils/aiDraft'
import dayjs, { type Dayjs } from 'dayjs'
import { message, Modal } from 'ant-design-vue'
import {
  listExpenses, getExpense, createExpense, submitExpense,
  postExpense, payExpense, deleteExpense,
  fetchExpenseProfile, fetchExpenseTypeOptions, fetchPublicDict, fetchExpenseApprovalInfo, uploadExpenseAttachment,
  type ExpenseVO, type ExpenseSave, type ExpenseTypeOption, type DictOption
} from '@/api/finance'
import { useUserStore } from '@/stores/user'
import { useOrgDirectory, filterOption as orgFilterOption } from '@/composables/useOrgDirectory'
import { dateOf, fmtDate, statusColor, statusLabel, yuan } from '@/utils/format'
import ApprovalDetailDrawer from '@/components/ApprovalDetailDrawer.vue'
import VoucherDetailDrawer from '@/components/VoucherDetailDrawer.vue'
import { useApprovalWithdraw } from '@/composables/useApprovalWithdraw'
import { useDebouncedWatch } from '@/composables/useDebouncedWatch'

const store = useUserStore()
const route = useRoute()
const { orgNodes, employees, deptOptions, load: loadOrgDirectory } = useOrgDirectory()
const filterOption = orgFilterOption
const canCreate = () => store.can('finance:expense:create')
const canAudit = () => store.can('finance:expense:audit')

const loading = ref(false)
const rows = ref<ExpenseVO[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const keyword = ref('')
const status = ref<string>()
const dept = ref<string>()
/** 报销列表默认近一个月（同日回溯一个月，含今天）；清空后查全部 */
function defaultRange(): [Dayjs, Dayjs] {
  return [dayjs().subtract(1, 'month').startOf('day'), dayjs()]
}
const range = ref<[Dayjs, Dayjs] | null>(defaultRange())

/** 报销类型来自 settings 字典；remark 承载「类型 → 会计科目」映射 */
const expenseTypes = ref<ExpenseTypeOption[]>([])
const invoiceTypeOptions = ref<{ label: string; value: string }[]>([])
const taxRateOptions = ref<{ label: string; value: number }[]>([])
const statusOptions = [
  { label: '草稿', value: 'DRAFT' }, { label: '待审批', value: 'PENDING' },
  { label: '已通过', value: 'APPROVED' }, { label: '已驳回', value: 'REJECTED' },
  { label: '已入账', value: 'POSTED' }, { label: '已付款', value: 'PAID' }
]

const columns = [
  { title: '单号', dataIndex: 'no', key: 'no', width: 170 },
  { title: '申请人', dataIndex: 'applicant', key: 'applicant', width: 100 },
  { title: '报销类型', key: 'expenseType', width: 110 },
  { title: '事由', key: 'reason', width: 240 },
  { title: '金额', key: 'amount', align: 'right' as const, width: 120 },
  { title: '会计科目', key: 'subject', width: 140 },
  { title: '归属部门', dataIndex: 'dept', key: 'dept', width: 110 },
  { title: '报销凭证', key: 'attachments', width: 110 },
  { title: '关联凭证', key: 'voucher', width: 170 },
  { title: '状态', key: 'status', align: 'center' as const, width: 100 },
  { title: '报销日期', dataIndex: 'date', key: 'date', width: 110 },
  { title: '操作', key: 'action', width: 365 }
]
async function load() {
  loading.value = true
  try {
    const res = await listExpenses({
      keyword: keyword.value || undefined, status: status.value, dept: dept.value,
      from: dateOf(range.value?.[0]), to: dateOf(range.value?.[1]),
      page: page.value, size: size.value
    })
    rows.value = res.list || []
    total.value = res.total
  } catch (e: any) { message.error(e?.message || '加载报销单失败') }
  finally { loading.value = false }
}
function onPageChange(current: number, pageSize: number) {
  // change 同时覆盖翻页与切每页条数；切条数时 antd 会把 current 重置为 1
  page.value = current
  size.value = pageSize
  load()
}
function reset() {
  keyword.value = ''; status.value = undefined; dept.value = undefined; range.value = defaultRange()
  page.value = 1; load()
}
watch([status, dept, range], () => { page.value = 1; load() })
useDebouncedWatch(keyword, () => { page.value = 1; load() })

onMounted(async () => {
  try { expenseTypes.value = await fetchExpenseTypeOptions() } catch { /* 字典可空，后端仍会校验报销类型 */ }
  try {
    const invoices: DictOption[] = await fetchPublicDict('finance.invoice_type') || []
    invoiceTypeOptions.value = invoices.map((d) => ({ label: d.label, value: d.value }))
  } catch { /* 字典可空，不阻断列表 */ }
  try {
    const rates: DictOption[] = await fetchPublicDict('finance.tax_rate') || []
    taxRateOptions.value = rates.map((d) => ({ label: d.label, value: Number(d.value) }))
  } catch { /* 字典可空，不阻断列表 */ }
  await loadOrgDirectory()
  load()
  // 待办深链：?no=单据号 → 按单号定位并弹出详情抽屉
  void openFromTodoLink()
  // AI 助手带过来的报销草稿：直达报销页并自动打开「发起报销申请」预填
  const draft = consumeAiDraft('expense')
  if (draft) {
    await openCreate()
    const f = draft.fields
    const rawType = String(f.expenseType || '')
    const matched = expenseTypes.value.find(t => t.label === rawType || t.value === rawType)
    if (matched) form.expenseType = matched.value
    if (f.amount) form.amount = Number(f.amount) || 0
    if (f.reason) form.reason = String(f.reason)
    if (f.invoiceType) {
      const inv = invoiceTypeOptions.value.find(t => t.label === String(f.invoiceType) || t.value === String(f.invoiceType))
      form.invoiceType = inv ? inv.value : String(f.invoiceType)
    }
    if (f.taxRate) {
      const rate = taxRateOptions.value.find(t => t.label === String(f.taxRate) || String(t.value) === String(f.taxRate))
      form.taxRate = rate ? rate.value : (Number(f.taxRate) || undefined)
    }
  }
})

/** 待办跳转：读取 ?no= 单号，清掉默认近一月范围避免漏单，定位后弹出查看抽屉 */
async function openFromTodoLink() {
  const no = typeof route.query.no === 'string' ? route.query.no.trim() : ''
  if (!no) return
  keyword.value = no
  range.value = null
  await load()
  const hit = rows.value.find((r) => r.no === no)
  if (hit) openDetail(hit)
}

async function act(row: ExpenseVO, fn: (id: string) => Promise<unknown>, ok: string) {
  try { await fn(row.id); message.success(ok); load() }
  catch (e: any) { message.error(e?.message || '操作失败') }
}
function onDelete(row: ExpenseVO) {
  Modal.confirm({
    title: '删除报销单', content: `确定删除报销单 ${row.no} 吗？删除后不可恢复。`, centered: true,
    onOk: async () => {
      try { await deleteExpense(row.id); message.success('已删除'); load() }
      catch (e: any) { message.error(e?.message || '删除失败') }
    }
  })
}

/* 单据详情：只读抽屉，待办深链 / 列表「详情」共用；getExpense 由后端做数据范围校验 */
const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<ExpenseVO | null>(null)
async function openDetail(row: ExpenseVO) {
  detailOpen.value = true
  detailLoading.value = true
  detail.value = null
  try { detail.value = await getExpense(row.id) }
  catch (e: any) { message.error(e?.message || '加载报销单详情失败') }
  finally { detailLoading.value = false }
}

/* 查看审批：打开与审批中心同款详情；业务域薄接口反查 instanceId，撤回成功后刷新列表 */
const approvalOpen = ref(false)
const approvalInstanceId = ref<string | null>(null)
async function openApproval(row: ExpenseVO) {
  try {
    const info = await fetchExpenseApprovalInfo(row.id)
    if (!info?.id) { message.warning('该报销单尚未发起审批'); return }
    approvalInstanceId.value = info.id
    approvalOpen.value = true
  } catch (e: any) { message.error(e?.message || '审批信息加载失败') }
}
/* 撤回：审批中 + 发起人，详情抽屉里的撤回按钮是同一入口；列表只给本人单据显示 */
const { withdraw, withdrawing } = useApprovalWithdraw(fetchExpenseApprovalInfo, load)

/** 关联凭证：点击凭证号直接打开凭证信息抽屉 */
const voucherOpen = ref(false)
const voucherNo = ref<string | undefined>()
function openVoucher(no?: string) {
  if (!no) return
  voucherNo.value = no
  voucherOpen.value = true
}

const drawerOpen = ref(false)
const saving = ref(false)
const form = reactive<ExpenseSave>({
  applicant: '', expenseType: '', reason: '', amount: 0, dept: '',
  invoiceType: '', taxRate: undefined, taxAmount: 0,
  date: dayjs().format('YYYY-MM-DD'), fileIds: []
})
/** 税额 = 金额 × 税率（字典值为百分数，如 3 表示 3%），金额或税率变化即重算；税额不允许手填 */
function calcTaxAmount(): number {
  const amount = Number(form.amount) || 0
  const rate = Number(form.taxRate) || 0
  return Number((amount * rate / 100).toFixed(2))
}
watch([() => form.amount, () => form.taxRate], () => {
  form.taxAmount = calcTaxAmount()
}, { immediate: true })
/** 上传态：只保留 file_id 与签名预览 URL，文件本体不落业务库 */
interface Attachment { uid: string; fileId: string; url: string; name: string }
const attachments = ref<Attachment[]>([])
const uploadFileList = ref<any[]>([])

/** 旧逻辑兜底：EHR 未返回默认部门时，仍尽量用本地组织目录推导 */
const currentApplicant = computed(() => {
  const me = store.me
  const id = me?.accountId == null ? '' : String(me.accountId)
  return employees.value.find((e) => e.id === id)?.name || store.displayName || ''
})
/** 撤回只给本人单据显示；后端审批中心按 Long 精确校验发起人，这里只做入口收敛 */
const isMine = (row: ExpenseVO) => !!currentApplicant.value && row.applicant === currentApplicant.value
const currentDept = computed(() => {
  const me = store.me
  const id = me?.accountId == null ? '' : String(me.accountId)
  const emp = employees.value.find((e) => e.id === id)
  return emp?.orgId ? (orgNodes.value.find((n) => n.id === emp.orgId)?.name || '') : ''
})

function subjectOf(option?: ExpenseTypeOption): { code: string; name: string } | null {
  if (!option?.remark) return null
  try {
    const parsed = JSON.parse(option.remark)
    if (parsed && typeof parsed === 'object') {
      return { code: String(parsed.subjectCode || ''), name: String(parsed.subjectName || '') }
    }
  } catch { /* 兼容 remark 直接写科目编码的历史配置 */ }
  return { code: option.remark, name: '' }
}
const selectedType = computed(() => expenseTypes.value.find((t) => t.value === form.expenseType))
const derivedSubject = computed(() => subjectOf(selectedType.value))
const subjectText = computed(() => {
  const s = derivedSubject.value
  return s ? `${s.code} ${s.name}`.trim() : ''
})
function typeName(row: ExpenseVO) {
  return row.expenseTypeName || row.expenseType || '-'
}

async function openCreate() {
  let profile: { applicant: string; dept: string } | null = null
  try { profile = await fetchExpenseProfile() } catch { /* EHR 不可用时回退本地目录 */ }
  Object.assign(form, {
    applicant: profile?.applicant || currentApplicant.value,
    expenseType: '', reason: '', amount: 0,
    invoiceType: '', taxRate: undefined, taxAmount: 0,
    dept: profile?.dept || currentDept.value,
    date: dayjs().format('YYYY-MM-DD'),
    fileIds: []
  })
  attachments.value = []
  uploadFileList.value = []
  drawerOpen.value = true
}

async function onUpload(option: any) {
  try {
    const file = option.file as File
    const res = await uploadExpenseAttachment(file)
    attachments.value.push({
      uid: String((option.file as any).uid || `${Date.now()}-${Math.random()}`),
      fileId: res.fileId, url: res.url, name: file.name
    })
    option.onSuccess?.({} as never)
  } catch (e: any) {
    option.onError?.(e)
    message.error(e?.message || '凭证上传失败')
  }
}
function onRemove(file: any) {
  attachments.value = attachments.value.filter((a) => a.uid !== String(file.uid))
  return true
}

function validateForm(): boolean {
  if (!form.applicant?.trim() || !form.reason?.trim() || !form.amount || form.amount <= 0 || !form.date) {
    message.warning('请填写申请人、费用事由、金额与报销日期')
    return false
  }
  if (!form.expenseType) { message.warning('请选择报销类型'); return false }
  if (!attachments.value.length) { message.warning('请上传报销凭证附件'); return false }
  return true
}
function buildPayload() {
  return {
    ...form,
    applicant: form.applicant || currentApplicant.value,
    dept: form.dept || currentDept.value,
    amount: Number(form.amount),
    taxAmount: calcTaxAmount(),
    fileIds: attachments.value.map((a) => a.fileId)
  }
}
async function submit() {
  if (!validateForm()) return
  saving.value = true
  try {
    await createExpense(buildPayload())
    drawerOpen.value = false
    message.success('报销单已创建，可在列表提交审批')
    page.value = 1; load()
  } catch (e: any) { message.error(e?.message || '发起报销失败') }
  finally { saving.value = false }
}
/** 保存后立即提交审批；提交失败时草稿已落库，提示到列表重试 */
async function saveAndSubmit() {
  if (!validateForm()) return
  saving.value = true
  try {
    const created = await createExpense(buildPayload())
    try {
      await submitExpense(created.id)
      message.success('报销单已保存并提交审批，可在「审批信息」查看进度')
    } catch (e: any) {
      message.warning(`报销单已保存，但提交审批失败：${e?.message || '请在列表中重试'}`)
    }
    drawerOpen.value = false
    page.value = 1; load()
  } catch (e: any) { message.error(e?.message || '发起报销失败') }
  finally { saving.value = false }
}
</script>

<template>
  <section class="ft-page">
    <section class="ft-head toolbar">
      <a-input-search v-model:value="keyword" placeholder="单号 / 申请人 / 事由" style="width: 220px" allow-clear />
      <a-select v-model:value="status" :options="statusOptions" placeholder="状态" style="width: 110px" allow-clear />
      <a-select v-model:value="dept" :options="deptOptions" placeholder="归属部门" style="width: 160px" allow-clear show-search :filter-option="filterOption" />
      <a-range-picker v-model:value="range" format="YYYY-MM-DD" />
      <a-button v-if="store.can('finance:expense:reset')" @click="reset">{{ store.permName('finance:expense:reset', '重置') }}</a-button>
      <span class="grow" />
      <a-button v-if="canCreate()" type="primary" @click="openCreate">{{ store.permName('finance:expense:create', '＋ 发起报销') }}</a-button>
    </section>
    <section class="ft-scroll ft-bottom" v-top-scrollbar>
      <a-table class="ft-table" style="--ft-min-width: 1865px" row-key="id" :columns="columns" :data-source="rows"
               :loading="loading" :pagination="false"
               :class="{ 'tbl-empty-mode': !loading && !rows.length }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'no'">
            <a-tooltip :title="record.no"><span class="cell-ellipsis">{{ record.no }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'expenseType'">{{ typeName(record) }}</template>
          <template v-else-if="column.key === 'reason'">
            <a-tooltip :title="record.reason"><span class="cell-ellipsis">{{ record.reason }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'amount'">{{ yuan(record.amount) }}</template>
          <template v-else-if="column.key === 'subject'">
            <a-tooltip v-if="record.subject" :title="`${record.subjectCode || ''} ${record.subject}`.trim()">
              <span class="cell-ellipsis">{{ record.subject }}</span>
            </a-tooltip>
            <span v-else class="muted">-</span>
          </template>
          <template v-else-if="column.key === 'attachments'">
            <a v-if="record.attachmentUrls?.length" :href="record.attachmentUrls[0]" target="_blank" rel="noopener">
              凭证（{{ record.attachmentUrls.length }}）
            </a>
            <span v-else class="muted">-</span>
          </template>
          <template v-else-if="column.key === 'status'">
            <a-tag :color="statusColor(record.status)">{{ statusLabel(record.status) }}</a-tag>
          </template>
          <template v-else-if="column.key === 'voucher'">
            <a-tooltip v-if="record.voucherNo" :title="record.voucherNo">
              <a class="cell-ellipsis" @click="openVoucher(record.voucherNo)">{{ record.voucherNo }}</a>
            </a-tooltip>
            <span v-else class="muted">未生成</span>
          </template>
          <template v-else-if="column.key === 'date'">{{ fmtDate(record.date) }}</template>
          <template v-else-if="column.key === 'action'">
            <a-space :size="4">
              <a v-if="store.can('finance:expense:list')" @click="openDetail(record)">详情</a>
              <a v-if="store.can('finance:expense:approval') && record.status !== 'DRAFT'" @click="openApproval(record)">{{ store.permName('finance:expense:approval', '审批信息') }}</a>
              <a v-if="store.can('finance:expense:withdraw') && record.status === 'PENDING' && isMine(record)" :class="{ 'link-disabled': withdrawing === record.id }" @click="withdraw(record)">{{ store.permName('finance:expense:withdraw', '撤回') }}</a>
              <a v-if="canCreate() && store.can('finance:expense:submit') && record.status === 'DRAFT'" @click="act(record, submitExpense, `报销单 ${record.no} 已提交`)">{{ store.permName('finance:expense:submit', '提交') }}</a>
              <template v-if="canAudit()">
                <a v-if="store.can('finance:expense:post') && record.status === 'APPROVED'" @click="act(record, postExpense, `已为 ${record.no} 生成凭证并过账`)">{{ store.permName('finance:expense:post', '生成凭证并过账') }}</a>
                <a v-if="store.can('finance:expense:pay') && record.status === 'POSTED'" @click="act(record, payExpense, `报销单 ${record.no} 已付款`)">{{ store.permName('finance:expense:pay', '付款') }}</a>
              </template>
              <a v-if="canCreate() && store.can('finance:expense:delete') && record.canDelete" @click="onDelete(record)">{{ store.permName('finance:expense:delete', '删除') }}</a>
            </a-space>
          </template>
        </template>
        <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="暂无报销单" /></div></template>
      </a-table>
    </section>
    <div class="list-pager">
      <a-pagination
        :current="page"
        :page-size="size"
        :total="total"
        :page-size-options="['10', '20', '50', '100']"
        :show-total="(t: number) => `共 ${t} 条`"
        show-size-changer
        size="small"
        @change="onPageChange"
      />
    </div>

    <a-drawer v-model:open="drawerOpen" title="发起报销申请" :width="620" placement="right">
      <a-form layout="vertical">
        <a-form-item label="申请人" required>
          <a-input :value="form.applicant" readonly placeholder="自动取当前登录人" />
        </a-form-item>
        <a-form-item label="报销类型" required>
          <a-select v-model:value="form.expenseType"
                    :options="expenseTypes.map((t) => ({ label: t.label, value: t.value }))"
                    show-search option-filter-prop="label" placeholder="请选择报销类型" />
        </a-form-item>
        <a-row :gutter="12">
          <a-col :span="12">
            <a-form-item label="金额" required>
              <a-input-number v-model:value="form.amount" :min="0" :precision="2" style="width: 100%" />
            </a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item label="归属部门" required>
              <a-input :value="form.dept" readonly placeholder="自动取当前登录人所在部门" />
            </a-form-item>
          </a-col>
        </a-row>
        <a-form-item label="会计科目">
          <a-input :value="subjectText" readonly placeholder="选择报销类型后自动带出" />
          <template #extra>科目由报销类型映射带出，非财务人员无需选择；如需调整请联系财务在配置中心维护。</template>
        </a-form-item>
        <a-form-item label="费用事由" required>
          <a-textarea v-model:value="form.reason" :rows="3" placeholder="请输入报销事由" />
        </a-form-item>
        <a-form-item label="发票类型">
          <a-select v-model:value="form.invoiceType" :options="invoiceTypeOptions" placeholder="从字典选择（选填）"
                    allow-clear show-search option-filter-prop="label" style="width: 100%" />
        </a-form-item>
        <a-row :gutter="12">
          <a-col :span="12">
            <a-form-item label="税率">
              <a-select v-model:value="form.taxRate" :options="taxRateOptions" placeholder="从字典选择（选填）"
                        allow-clear style="width: 100%" />
            </a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item label="税额">
              <a-input-number :value="form.taxAmount" readonly :precision="2" style="width: 100%" addon-before="¥" />
              <template #extra>由金额 × 税率自动计算，不允许手输</template>
            </a-form-item>
          </a-col>
        </a-row>
        <a-form-item label="报销日期" required>
          <a-date-picker v-model:value="form.date" value-format="YYYY-MM-DD" style="width: 100%" />
        </a-form-item>
        <a-form-item label="报销凭证" required>
          <a-upload v-model:file-list="uploadFileList" :custom-request="onUpload" :on-remove="onRemove"
                    accept=".jpg,.jpeg,.png,.pdf,.ofd,.doc,.docx,.xls,.xlsx,.zip" multiple>
            <a-button>上传凭证</a-button>
          </a-upload>
          <template #extra>支持 jpg/png/pdf/doc/xls/zip，单文件不超过 20MB；附件由统一文件服务托管。</template>
        </a-form-item>
      </a-form>
      <template #footer>
        <div class="drawer-footer">
          <a-button @click="drawerOpen = false">取消</a-button>
          <a-button :loading="saving" @click="submit">保存草稿</a-button>
          <a-button v-if="store.can('finance:expense:create')" type="primary" :loading="saving" @click="saveAndSubmit">{{ store.permName('finance:expense:create', '保存并提交审批') }}</a-button>
        </div>
      </template>
    </a-drawer>

    <a-drawer v-model:open="detailOpen" :title="detail ? `单据详情 · ${detail.no}` : '单据详情'" :width="640" placement="right">
      <a-spin :spinning="detailLoading">
        <a-descriptions :column="2" bordered size="small" v-if="detail">
          <a-descriptions-item label="单号" :span="2">{{ detail.no }}</a-descriptions-item>
          <a-descriptions-item label="申请人">{{ detail.applicant }}</a-descriptions-item>
          <a-descriptions-item label="归属部门">{{ detail.dept || '-' }}</a-descriptions-item>
          <a-descriptions-item label="报销类型">{{ detail.expenseTypeName || detail.expenseType }}</a-descriptions-item>
          <a-descriptions-item label="状态">
            <a-tag :color="statusColor(detail.status)">{{ statusLabel(detail.status) }}</a-tag>
          </a-descriptions-item>
          <a-descriptions-item label="金额" :span="2">{{ yuan(detail.amount) }}</a-descriptions-item>
          <a-descriptions-item label="会计科目" :span="2">{{ detail.subject || '-' }}</a-descriptions-item>
          <a-descriptions-item label="发票类型">{{ detail.invoiceType || '-' }}</a-descriptions-item>
          <a-descriptions-item label="税率">{{ detail.taxRate == null ? '-' : `${detail.taxRate}%` }}</a-descriptions-item>
          <a-descriptions-item label="税额">{{ detail.taxAmount == null ? '-' : yuan(detail.taxAmount) }}</a-descriptions-item>
          <a-descriptions-item label="报销日期">{{ fmtDate(detail.date) }}</a-descriptions-item>
          <a-descriptions-item label="关联凭证">
            <a v-if="detail.voucherNo" @click="openVoucher(detail.voucherNo)">{{ detail.voucherNo }}</a>
            <span v-else>-</span>
          </a-descriptions-item>
          <a-descriptions-item label="事由" :span="2">{{ detail.reason || '-' }}</a-descriptions-item>
          <a-descriptions-item label="报销凭证" :span="2">
            <a v-for="(u, i) in detail.attachmentUrls || []" :key="i" :href="u" target="_blank" rel="noopener" style="margin-right: 12px">凭证 {{ i + 1 }}</a>
            <span v-if="!detail.attachmentUrls?.length">无附件</span>
          </a-descriptions-item>
        </a-descriptions>
      </a-spin>
      <template #footer>
        <div class="drawer-footer">
          <a-button @click="detailOpen = false">关闭</a-button>
        </div>
      </template>
    </a-drawer>

    <ApprovalDetailDrawer v-model:open="approvalOpen" :instance-id="approvalInstanceId" :width="860" @done="load" />
    <VoucherDetailDrawer v-model:open="voucherOpen" :voucher-no="voucherNo" />
  </section>
</template>
