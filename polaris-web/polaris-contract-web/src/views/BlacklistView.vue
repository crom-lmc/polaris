<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import dayjs from 'dayjs'
import { useUserStore } from '@/stores/user'
import { useIsMobile } from '@/composables/useIsMobile'
import { useCreatedRange } from '@/composables/useCreatedRange'
import { useApprovalWithdraw } from '@/composables/useApprovalWithdraw'
import {
  listBlacklist, saveBlacklist, updateBlacklist, submitBlacklist, releaseBlacklist,
  listPartners, fetchBlacklistApprovalInfo,
  type BlacklistVO, type BlacklistSave, type PartnerVO
} from '@/api/contract'
import ApprovalDetailDrawer from '@/components/ApprovalDetailDrawer.vue'
import EntityPickerModal, {
  type PickerColumn, type PickerRow, type PickerLoadParams, type PickerResult
} from '@shared/components/EntityPickerModal.vue'

const store = useUserStore()
const isMobile = useIsMobile()
const loading = ref(false)
const { createdRange, createdParams, resetCreatedRange } = useCreatedRange()
const query = reactive({ keyword: '', status: undefined as string | undefined, page: 1, size: 20 })
const rows = ref<BlacklistVO[]>([])
const total = ref(0)
const counts = reactive({ total: 0, active: 0, pending: 0, released: 0 })

const statusLabel: Record<string, string> = {
  DRAFT: '草稿', PENDING: '移入审批中', ACTIVE: '生效中', REJECTED: '已驳回',
  RELEASING: '移出审批中', RELEASED: '已移出'
}
const statusColor: Record<string, string> = {
  DRAFT: 'default', PENDING: 'orange', ACTIVE: 'red', REJECTED: 'grey',
  RELEASING: 'blue', RELEASED: 'green'
}
const expiryText = (row: BlacklistVO) => row.permanent ? '永久' : `${row.startDate || '-'} ~ ${row.endDate || '-'}`
const fmtTime = (v?: string) => v ? v.replace('T', ' ').slice(0, 16) : '-'

async function load() {
  loading.value = true
  try {
    const range = createdParams.value
    const [res, all, active, pending, released] = await Promise.all([
      listBlacklist({ keyword: query.keyword || undefined, status: query.status, ...range, page: query.page, size: query.size }),
      listBlacklist({ ...range, page: 1, size: 1 }),
      listBlacklist({ status: 'ACTIVE', ...range, page: 1, size: 1 }),
      listBlacklist({ status: 'PENDING', ...range, page: 1, size: 1 }),
      listBlacklist({ status: 'RELEASED', ...range, page: 1, size: 1 })
    ])
    rows.value = res.records || []
    total.value = res.total || 0
    counts.total = all.total || 0
    counts.active = active.total || 0
    counts.pending = pending.total || 0
    counts.released = released.total || 0
  } catch (e: any) {
    message.error(e?.message || '加载黑名单失败')
  } finally {
    loading.value = false
  }
}
function resetAndLoad() { query.page = 1; load() }
function reset() {
  query.keyword = ''
  query.status = undefined
  resetCreatedRange()
  resetAndLoad()
}
const pagination = computed(() => ({
  current: query.page, pageSize: query.size, total: total.value,
  showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`,
  onChange: (p: number, size: number) => { query.page = p; query.size = size; load() }
}))

/* ---------- 移入 / 编辑 ---------- */
const drawerOpen = ref(false)
const editing = ref<BlacklistVO | null>(null)
const saving = ref(false)
const form = reactive<BlacklistSave>({
  partnerCode: '', reason: '', permanent: true, startDate: null, endDate: null, fileIds: []
})
const partnerName = ref('')

function openCreate() {
  editing.value = null
  Object.assign(form, { partnerCode: '', reason: '', permanent: true, startDate: null, endDate: null, fileIds: [] })
  partnerName.value = ''
  drawerOpen.value = true
}
function openEdit(row: BlacklistVO) {
  editing.value = row
  Object.assign(form, {
    partnerCode: row.partnerCode, reason: row.reason, permanent: row.permanent,
    startDate: row.startDate || null, endDate: row.endDate || null, fileIds: row.fileIds || []
  })
  partnerName.value = row.partnerName
  drawerOpen.value = true
}
function closeDrawer() { drawerOpen.value = false }

const partnerColumns: PickerColumn[] = [
  { title: '编码', dataIndex: 'code', width: 150 },
  { title: '名称', dataIndex: 'name', ellipsis: true },
  { title: '角色', dataIndex: 'roleLabel', width: 90 },
  { title: '状态', dataIndex: 'statusLabel', width: 90 }
]
const partnerPickerOpen = ref(false)
async function loadPartnerPicker(params: PickerLoadParams): Promise<PickerResult> {
  try {
    const res = await listPartners({
      role: 'SUPPLIER', status: 'COOPERATING', keyword: params.keyword || undefined,
      excludeBlacklisted: true, page: params.page, size: params.size
    })
    return {
      records: (res.records || []).map((p: PartnerVO) => ({
        code: p.code, name: p.name, roleLabel: p.role === 'BOTH' ? '供应商/客户' : '供应商',
        statusLabel: '合作中', raw: p
      })),
      total: res.total || 0
    }
  } catch { return { records: [], total: 0 } }
}
function onPartnerPicked(row: PickerRow) { form.partnerCode = row.code; partnerName.value = row.name }

function validateForm(): boolean {
  if (!form.partnerCode) { message.warning('请选择要拉黑的供应商'); return false }
  if (!form.reason?.trim()) { message.warning('请填写拉黑原因'); return false }
  if (!form.permanent) {
    if (!form.startDate || !form.endDate) { message.warning('按日期拉黑必须选择起止日期'); return false }
    if (dayjs(form.endDate).isBefore(dayjs(form.startDate))) { message.warning('结束日期不能早于开始日期'); return false }
  }
  return true
}
/** 保存申请的统一载荷；新增返回带 id 的 VO，编辑返回 void */
function buildPayload(): BlacklistSave {
  return {
    ...form, permanent: form.permanent,
    startDate: form.permanent ? null : form.startDate,
    endDate: form.permanent ? null : form.endDate
  }
}
async function save() {
  if (!validateForm()) return
  saving.value = true
  try {
    const payload = buildPayload()
    if (editing.value) await updateBlacklist(editing.value.id, payload)
    else await saveBlacklist(payload)
    message.success(editing.value ? '黑名单申请已更新' : '黑名单申请已保存为草稿，请提交审批')
    drawerOpen.value = false
    resetAndLoad()
  } catch (e: any) { message.error(e?.message || '保存失败') }
  finally { saving.value = false }
}
/** 保存后立即提交审批：保存失败则不提交；提交失败时草稿已落库，提示到列表重试 */
async function saveAndSubmit() {
  if (!validateForm()) return
  saving.value = true
  try {
    const payload = buildPayload()
    let id: string
    if (editing.value) {
      await updateBlacklist(editing.value.id, payload)
      id = editing.value.id
    } else {
      const saved = await saveBlacklist(payload)
      id = saved.id
    }
    try {
      await submitBlacklist(id)
      message.success('黑名单申请已保存并提交审批，可在「审批信息」查看进度')
    } catch (e: any) {
      message.warning(`申请已保存，但提交审批失败：${e?.message || '请在列表中重试'}`)
    }
    drawerOpen.value = false
    resetAndLoad()
  } catch (e: any) { message.error(e?.message || '保存失败') }
  finally { saving.value = false }
}

function submit(row: BlacklistVO) {
  Modal.confirm({
    centered: true, title: '提交移入审批',
    content: `确认提交「${row.partnerName}」移入黑名单审批吗？审批通过后才会禁止新合同引用；执行中合同及其下游单据不受影响。`,
    onOk: async () => {
      try { await submitBlacklist(row.id); message.success('已提交审批'); load() }
      catch (e: any) { message.error(e?.message || '提交审批失败') }
    }
  })
}
function release(row: BlacklistVO) {
  Modal.confirm({
    centered: true, title: '申请移出黑名单',
    content: `确认申请将「${row.partnerName}」移出黑名单吗？移出审批通过后新合同才可引用，执行中合同及其下游单据不受影响。`,
    onOk: async () => {
      try { await releaseBlacklist(row.id, `移出 ${row.partnerName}`); message.success('移出申请已提交审批'); load() }
      catch (e: any) { message.error(e?.message || '申请移出失败') }
    }
  })
}

/* ---------- 审批信息 / 撤回 ---------- */
const approvalOpen = ref(false)
const approvalInstanceId = ref<string | null>(null)
async function openApproval(row: BlacklistVO) {
  try {
    const info = await fetchBlacklistApprovalInfo(row.id)
    if (!info?.id) { message.warning('该单据尚未发起审批'); return }
    approvalInstanceId.value = info.id
    approvalOpen.value = true
  } catch (e: any) { message.error(e?.message || '审批信息加载失败') }
}
const { withdraw, withdrawing } = useApprovalWithdraw(fetchBlacklistApprovalInfo, load)

const columns = [
  { title: '单号', dataIndex: 'no', key: 'no', width: 180 },
  { title: '供应商', key: 'partner', width: 230 },
  { title: '拉黑期限', key: 'expiry', width: 200 },
  { title: '原因', key: 'reason', width: 220 },
  { title: '状态', key: 'status', align: 'center' as const, width: 120 },
  { title: '发起人', dataIndex: 'applicantName', key: 'applicantName', width: 100 },
  { title: '执行中合同', key: 'activeContractCount', align: 'right' as const, width: 110 },
  { title: '创建时间', key: 'createdAt', width: 150 },
  { title: '操作', key: 'action', width: 300 }
]

onMounted(load)
</script>

<template>
  <section class="ft-page">
    <section class="ft-head toolbar">
      <a-input v-model:value="query.keyword" allow-clear placeholder="单号 / 供应商编码 / 名称" style="width: 260px"
               @press-enter="resetAndLoad" />
      <a-select v-model:value="query.status" allow-clear placeholder="状态" style="width: 140px"
                :options="Object.entries(statusLabel).map(([value, label]) => ({ value, label }))" />
      <a-range-picker v-model:value="createdRange" value-format="YYYY-MM-DD" format="YYYY-MM-DD"
                      :placeholder="['创建起日', '创建止日']" @change="load" />
      <a-button v-if="store.can('contract:blacklist:list:reset')" @click="reset">{{ store.permName('contract:blacklist:list:reset', '重置') }}</a-button>
      <span class="grow" />
      <a-button v-if="store.can('contract:blacklist:edit')" type="primary" @click="openCreate">{{ store.permName('contract:blacklist:edit', '移入黑名单') }}</a-button>
      <a-button v-if="store.can('contract:blacklist:list:refresh')" :loading="loading" @click="load">
        {{ store.permName('contract:blacklist:list:refresh', '刷新') }}
      </a-button>
    </section>
    <section class="ft-scroll ft-bottom">
      <div class="stat-grid four">
        <div class="stat-card"><span class="st-label">黑名单总数</span><strong class="st-value">{{ counts.total }}</strong></div>
        <div class="stat-card"><span class="st-label">生效中</span><strong class="st-value">{{ counts.active }}</strong></div>
        <div class="stat-card"><span class="st-label">审批中</span><strong class="st-value">{{ counts.pending }}</strong></div>
        <div class="stat-card"><span class="st-label">已移出</span><strong class="st-value">{{ counts.released }}</strong></div>
      </div>
      <a-table class="ft-table" style="--ft-min-width: 1690px" row-key="id" :columns="columns"
               :data-source="rows" :pagination="pagination" :loading="loading"
               :class="{ 'tbl-empty-mode': !loading && !rows.length }"
               :scroll="{ x: 1690 }">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'no'">
            <a-tooltip :title="record.no"><span class="cell-ellipsis">{{ record.no }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'partner'">
            <a-tooltip :title="`${record.partnerCode} · ${record.partnerName}`">
              <span class="cell-ellipsis">{{ record.partnerCode }} · {{ record.partnerName }}</span>
            </a-tooltip>
          </template>
          <template v-else-if="column.key === 'expiry'">{{ expiryText(record) }}</template>
          <template v-else-if="column.key === 'reason'">
            <a-tooltip :title="record.reason"><span class="cell-ellipsis">{{ record.reason }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'status'">
            <a-tooltip v-if="record.releaseReason" :title="`移出说明：${record.releaseReason}`">
              <a-tag :color="statusColor[record.status]">{{ statusLabel[record.status] || record.status }}</a-tag>
            </a-tooltip>
            <a-tag v-else :color="statusColor[record.status]">{{ statusLabel[record.status] || record.status }}</a-tag>
          </template>
          <template v-else-if="column.key === 'createdAt'">{{ fmtTime(record.createdAt) }}</template>
          <template v-else-if="column.key === 'action'">
            <span class="action-links">
              <a v-if="store.can('contract:blacklist:list:approval')" @click="openApproval(record)">{{ store.permName('contract:blacklist:list:approval', '审批信息') }}</a>
              <a v-if="store.can('contract:blacklist:edit') && (record.status === 'DRAFT' || record.status === 'REJECTED')"
                 @click="openEdit(record)">{{ store.permName('contract:blacklist:edit:edit', '编辑') }}</a>
              <a v-if="store.can('contract:blacklist:submit') && (record.status === 'DRAFT' || record.status === 'REJECTED')"
                 @click="submit(record)">{{ store.permName('contract:blacklist:submit', '提交审批') }}</a>
              <a v-if="store.can('contract:blacklist:list:withdraw') && (record.status === 'PENDING' || record.status === 'RELEASING')"
                 :class="{ 'link-disabled': withdrawing === record.id }" @click="withdraw(record)">{{ store.permName('contract:blacklist:list:withdraw', '撤回') }}</a>
              <a v-if="store.can('contract:blacklist:release') && record.status === 'ACTIVE'" @click="release(record)">{{ store.permName('contract:blacklist:release', '申请移出') }}</a>
            </span>
          </template>
        </template>
        <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="所选范围内暂无黑名单记录" /></div></template>
      </a-table>
    </section>

    <a-drawer v-model:open="drawerOpen" :title="editing ? '编辑黑名单申请' : '移入供应商黑名单'"
              :width="isMobile ? '100%' : 560" placement="right">
      <a-form layout="vertical">
        <a-form-item label="供应商" required>
          <a-input v-model:value="form.partnerCode" readonly placeholder="点击选择供应商"
                   style="cursor: pointer" @click="partnerPickerOpen = true" />
        </a-form-item>
        <div v-if="partnerName" class="muted" style="margin-top: -12px; margin-bottom: 12px">{{ partnerName }}</div>
        <a-form-item label="拉黑方式" required>
          <a-switch v-model:checked="form.permanent" checked-children="永久" un-checked-children="按日期" />
        </a-form-item>
        <a-row v-if="!form.permanent" :gutter="12">
          <a-col :span="12">
            <a-form-item label="起始日期" required>
              <a-date-picker v-model:value="form.startDate" value-format="YYYY-MM-DD" format="YYYY-MM-DD" style="width: 100%" />
            </a-form-item>
          </a-col>
          <a-col :span="12">
            <a-form-item label="结束日期" required>
              <a-date-picker v-model:value="form.endDate" value-format="YYYY-MM-DD" format="YYYY-MM-DD" style="width: 100%" />
            </a-form-item>
          </a-col>
        </a-row>
        <a-form-item label="拉黑原因" required>
          <a-textarea v-model:value="form.reason" :rows="4" :maxlength="500" show-count placeholder="请填写拉黑原因，审批详情会展示" />
        </a-form-item>
      </a-form>
      <template #footer>
        <div class="drawer-footer">
          <a-button @click="closeDrawer">取消</a-button>
          <a-button :loading="saving" @click="save">{{ editing ? '保存修改' : '保存申请' }}</a-button>
          <a-button v-if="store.can('contract:blacklist:submit')" type="primary" :loading="saving" @click="saveAndSubmit">{{ store.permName('contract:blacklist:submit', '保存并提交审批') }}</a-button>
        </div>
      </template>
    </a-drawer>

    <EntityPickerModal v-model:open="partnerPickerOpen" title="选择供应商" :columns="partnerColumns"
                       row-key="code" :initial-value="form.partnerCode" placeholder="编码 / 名称"
                       :load="loadPartnerPicker" @confirm="onPartnerPicked" />
    <ApprovalDetailDrawer v-model:open="approvalOpen" :instance-id="approvalInstanceId"
                          :width="isMobile ? '100%' : 860" @done="load" />
  </section>
</template>
