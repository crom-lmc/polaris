<script setup lang="ts">
/**
 * 审批单详情抽屉——与审批中心「我发起的 / 待我审批」点开的详情是同一张页面。
 * 数据走统一账号中心 /api/accounts/approvals/{id} + /context，渲染口径与 sso-web 的
 * ApprovalDetailDrawer 完全一致：表单快照 / 流程进度 / 每个步骤的审批人。
 * 资产侧不审批：不渲染通过/驳回/转办/加签；但发起人可撤回尚未结束的审批单
 * （与审批中心同款：仅进行中 + 发起人，后端再次校验，前端只控制入口显隐）。
 */
import { computed, ref, watch } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { fetchApprovalContext, fetchApprovalContextBiz, fetchApprovalDetail, fetchApprovalDetailBiz, withdrawApproval, type ApprovalContext, type ApprovalInstance, type ApprovalPageField, type ApprovalPageSection, type ApprovalTask } from '@/api/approvals'
import { useUserStore } from '@/stores/user'
import AttachmentLinks from '@shared/components/AttachmentLinks.vue'

const props = withDefaults(
  defineProps<{ open: boolean; instanceId: string | null; width?: number | string; bizMode?: boolean }>(),
  { width: 860, bizMode: false }
)
const emit = defineEmits<{ (e: 'update:open', v: boolean): void; (e: 'done'): void }>()

const store = useUserStore()

const loading = ref(false)
const detail = ref<ApprovalInstance | null>(null)
const ctx = ref<ApprovalContext | null>(null)

const values = computed<Record<string, unknown>>(() => ctx.value?.values || detail.value?.formData || {})
const tableModes = computed<Record<string, string>>(() => ctx.value?.tableModes || {})

const title = computed(() => {
  const tpl = ctx.value?.page?.titleTpl
  const inst = detail.value
  if (!inst) return '审批详情'
  if (tpl) {
    return tpl
      .replace('{bizName}', inst.bizName || '')
      .replace('{applicantName}', inst.applicantName || '')
      .replace('{bizNo}', inst.bizNo || '')
      .replace('{title}', inst.title || '')
  }
  return inst.title || inst.bizName || '审批详情'
})

/** 未配置版式时退回默认：把表单快照整体铺开，字段名做兜底翻译 */
const DEFAULT_LABELS: Record<string, string> = {
  orgPath: '所属组织', submitter: '提交人', applicantName: '发起人', bizNo: '审批单号',
  title: '标题', amount: '金额', contractNo: '合同编号', contractName: '合同名称',
  dept: '部门', partnerCode: '往来单位编码', payment: '付款阶段', stage: '付款阶段',
  blacklistId: '黑名单ID', no: '单号', partnerName: '供应商名称', reason: '原因',
  permanent: '拉黑方式', startDate: '拉黑起始日期', endDate: '拉黑结束日期',
  fileIds: '附件', applicant: '申请人', activeContractCount: '执行中合同数', releaseReason: '移出原因',
  assetNo: '资产卡片', assetName: '资产名称', useId: '领用单ID', kind: '类型',
  expectReturnDate: '预计归还日期', purpose: '用途', useDate: '领用日期'
}
/** 审批实例号属于内部技术字段，不对业务展示（配置版式与默认版式统一过滤） */
const HIDDEN_KEYS = ['instanceId', 'approvalInstanceId', 'bizId', 'instanceNo']
function hiddenField(f: { key: string }) {
  const k = String(f.key || '')
  return HIDDEN_KEYS.includes(k) || k.toLowerCase().includes('instanceid')
}
const sections = computed<ApprovalPageSection[]>(() => {
  const configured = ctx.value?.page?.sections
  if (configured && configured.length) {
    return configured.map(sec => ({ ...sec, fields: (sec.fields || []).filter(f => !hiddenField(f)) }))
  }
  const keys = Object.keys(values.value).filter((k) => {
    if (['employeeId', 'empId', 'orgId', 'exemptProbation', 'probationMonths', 'newLeaderEmployeeId'].includes(k)) return false
    if (hiddenField({ key: k })) return false
    // 服务端已把 MAIN_ROW 表铺平成「表名.列名」；原始表对象再展示一坨 JSON 既冗余又难读。
    const v = values.value[k]
    return !(v && typeof v === 'object' && !Array.isArray(v) && Object.keys(v as object).length > 5)
  })
  if (!keys.length) return []
  return [{
    key: 'default', title: '', columns: 3,
    fields: keys.map<ApprovalPageField>((k) => ({ key: k, label: DEFAULT_LABELS[k] || k, format: 'text' }))
  }]
})

const applicantLabel = computed(() => {
  const fromSnapshot = values.value.submitter
  return detail.value?.applicantName ||
    (typeof fromSnapshot === 'string' ? fromSnapshot : '') || '—'
})

interface FlowStep { key: string; name: string; state: string; description: string }
/** 流程条 = 发起申请（发起人提交）+ 后端返回的审批步骤 */
const flowSteps = computed<FlowStep[]>(() => {
  const start: FlowStep = { key: '__applicant__', name: '发起申请', state: 'DONE', description: '' }
  const rest = (detail.value?.steps || []).map((s) => ({
    key: String(s.seq), name: s.name, state: s.state,
    description: s.state === 'SKIPPED' ? '条件不满足，已跳过' : ''
  }))
  return [start, ...rest]
})
const currentStepIndex = computed(() => {
  const list = flowSteps.value
  const idx = list.findIndex((s) => s.state === 'CURRENT')
  if (idx >= 0) return idx
  return detail.value?.status === 1 ? list.length : 1
})

/** 按步骤把任务分组，同一分支多人放一起 */
const taskGroups = computed(() => {
  const tasks = detail.value?.tasks || []
  const map = new Map<number, { seq: number; name: string; mode?: string; tasks: ApprovalTask[] }>()
  for (const t of tasks) {
    const g = map.get(t.stepSeq) || { seq: t.stepSeq, name: t.stepName, mode: t.approveMode, tasks: [] }
    g.tasks.push(t)
    if (t.approveMode) g.mode = t.approveMode
    map.set(t.stepSeq, g)
  }
  return [...map.values()].sort((a, b) => a.seq - b.seq)
})

function isEmpty(v: unknown) { return v === null || v === undefined || v === '' }
function cellText(v: unknown): string {
  if (isEmpty(v)) return '—'
  if (typeof v === 'object') {
    try { return JSON.stringify(v) } catch { return String(v) }
  }
  return String(v)
}
function cellOf(column: { key?: unknown; dataIndex?: unknown }, record: Record<string, unknown>) {
  const k = String(column.dataIndex ?? column.key ?? '')
  const v = record[k]
  const tk = String(record.__tk ?? '')
  const rk = Number(record.__rk ?? -1)
  const rowLabelMap = tk && rk >= 0 ? ctx.value?.rowLabels?.[tk]?.[rk] : undefined
  const label = rowLabelMap?.[k]
  const text: string = label && !isEmpty(v) ? String(label) : cellText(v)
  return { text, empty: isEmpty(v) }
}
function descFields(sec: ApprovalPageSection) { return (sec.fields || []).filter((f) => f.format !== 'table') }
function tableFields(sec: ApprovalPageSection) { return (sec.fields || []).filter((f) => f.format === 'table') }
function asRows(v: unknown): Record<string, unknown>[] { return Array.isArray(v) ? (v as Record<string, unknown>[]) : [] }
function subColumns(rows: Record<string, unknown>[]) {
  const keys = new Set<string>()
  for (const r of rows) for (const k of Object.keys(r)) keys.add(k)
  return [...keys].map((k) => ({ title: k, dataIndex: k, key: k }))
}
function tableColumnsOf(f: ApprovalPageField, rows: Record<string, unknown>[]) {
  const cfg = f.tableColumns || []
  if (cfg.length) return cfg.map((c) => ({ title: c.label || c.key, dataIndex: c.key, key: c.key }))
  return subColumns(rows)
}
function valueOf(f: { key: string }): unknown {
  const direct = values.value[f.key]
  if (!isEmpty(direct)) return direct
  const dot = f.key.lastIndexOf('.')
  if (dot < 0) return direct
  const tableName = f.key.slice(0, dot)
  const column = f.key.slice(dot + 1)
  if (tableModes.value[tableName] === 'MAIN_ROW' || tableModes.value[tableName] === 'BIZ_ROW') return direct
  const rows = asRows(values.value[tableName])
  return rows.length ? rows[0][column] : direct
}
function displayLabel(key: string): string | undefined {
  return ctx.value?.labels?.[key]
}

function attachmentLinksOf(key: string) {
  return ctx.value?.attachmentUrls?.[key] || []
}

function attachmentFallback(key: string) {
  const v = valueOf({ key })
  const n = Array.isArray(v) ? v.length : String(v || '').split(',').filter(Boolean).length
  return n ? `${n} 个附件（签名不可用）` : '无附件'
}

function display(f: ApprovalPageField | { key: string; label: string; format?: string }) {
  const v = valueOf(f)
  if (isEmpty(v)) return '—'
  const label = displayLabel(f.key)
  if (label) return label
  if (f.format === 'money') {
    const n = Number(v)
    return Number.isFinite(n) ? n.toFixed(2) : String(v)
  }
  if (typeof v === 'boolean') return v ? '是' : '否'
  if (Array.isArray(v)) return v.join('、')
  if (typeof v === 'object') return JSON.stringify(v)
  return String(v)
}

function statusText(s?: number) {
  return ({ 0: '进行中', 1: '已通过', 2: '已驳回', 3: '已撤回', 4: '已终止' } as Record<number, string>)[s ?? -1] || '未知'
}
function statusColor(s?: number) {
  return ({ 0: 'processing', 1: 'green', 2: 'red', 3: 'default', 4: 'default' } as Record<number, string>)[s ?? -1] || 'default'
}
function taskText(s?: number) {
  return ({ 0: '待处理', 1: '已通过', 2: '已驳回', 3: '已跳过', 4: '已取消', 9: '已转办' } as Record<number, string>)[s ?? -1] || '未知'
}
function taskColor(s?: number) {
  return ({ 0: 'processing', 1: 'green', 2: 'red', 3: 'default', 4: 'default', 9: 'blue' } as Record<number, string>)[s ?? -1] || 'default'
}
function stepStatus(state: string) {
  return ({ DONE: 'finish', CURRENT: 'process', TODO: 'wait', SKIPPED: 'wait' } as Record<string, 'finish' | 'process' | 'wait'>)[state] || 'wait'
}
function modeText(mode?: string) {
  return ({ ANY: '或签（一人通过即可）', ALL: '会签（全部通过）', SEQ: '依次审批' } as Record<string, string>)[mode || ''] || ''
}
function fmtTime(v?: string | null): string {
  if (!v) return ''
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(v)) return v.replace('T', ' ').slice(0, 19)
  return v
}

const canWithdraw = computed(() => {
  const inst = detail.value
  if (!inst || inst.status !== 0) return false
  const me = store.me
  if (!me) return false
  const aid = inst.applicantId == null ? '' : String(inst.applicantId)
  const mid = me.accountId == null ? '' : String(me.accountId)
  const sameId = !!aid && !!mid && (aid === mid || Number(aid) === Number(mid))
  // 姓名口径：实例 applicantName 是中文显示名（如「王浩然」），me.username 可能是登录名，
  // 需同时比 displayName/name，避免中文姓名匹配不到导致发起人看不到撤回入口。
  const names = [store.displayName, me.username, me.name].map((v) => String(v || '').trim()).filter(Boolean)
  const sameName = !!inst.applicantName && names.includes(String(inst.applicantName).trim())
  return sameId || sameName
})
const submitting = ref(false)
async function withdraw() {
  if (!detail.value) return
  Modal.confirm({
    title: '撤回这张审批单？',
    content: '撤回后流程立即结束，单据回到可编辑状态，可以修改后重新提交。',
    okText: '撤回',
    okType: 'danger',
    onOk: async () => {
      const id = detail.value!.id
      submitting.value = true
      try {
        await withdrawApproval(id)
        message.success('已撤回')
        emit('update:open', false)
        emit('done')
      } catch (e: any) {
        message.error(e?.message || '撤回失败')
      } finally {
        submitting.value = false
      }
    }
  })
}

function isForbidden(e: unknown): boolean {
  const err = e as { code?: number | string; status?: number } | null
  return err?.status === 403 || Number(err?.code) === 403
}

async function load() {
  if (!props.instanceId) return
  loading.value = true
  try {
    const detailApi = props.bizMode ? fetchApprovalDetailBiz : fetchApprovalDetail
    const contextApi = props.bizMode ? fetchApprovalContextBiz : fetchApprovalContext
    const [d, c] = await Promise.all([
      detailApi(props.instanceId),
      contextApi(props.instanceId).catch(() => null)
    ])
    detail.value = d || null
    ctx.value = c || null
  } catch (e: any) {
    detail.value = null
    ctx.value = null
    if (!isForbidden(e)) message.error(e?.message || '审批详情加载失败')
  } finally {
    loading.value = false
  }
}

watch(() => [props.open, props.instanceId], ([o, id]) => { if (o && id) load() })
</script>

<template>
  <a-drawer
    :open="open"
    :width="width"
    :body-style="{ padding: '0' }"
    :mask-closable="true"
    @close="emit('update:open', false)"
  >
    <template #title>
      <div class="dt-title">
        <span class="tt">{{ title }}</span>
        <a-tag color="default">只读查看</a-tag>
        <a-tag v-if="detail" :color="statusColor(detail.status)">{{ detail.statusName || statusText(detail.status) }}</a-tag>
      </div>
    </template>

    <a-spin :spinning="loading">
      <div v-if="detail" class="dt-body">
        <section v-for="sec in sections" :key="sec.key" class="card form-card" :class="{ emphasis: sec.emphasis }">
          <div v-if="sec.title" class="card-title">{{ sec.title }}</div>
          <a-descriptions v-if="descFields(sec).length" :column="sec.columns || 3" size="small" :colon="false" bordered class="desc">
            <a-descriptions-item v-for="f in descFields(sec)" :key="f.key" :label="f.label" :span="f.span || 1">
              <AttachmentLinks v-if="f.format === 'attachment'"
                               :links="attachmentLinksOf(f.key)"
                               :fallback="attachmentFallback(f.key)" />
              <span v-else :class="{ muted: isEmpty(valueOf(f)) }">{{ display(f) }}</span>
            </a-descriptions-item>
          </a-descriptions>
          <template v-for="f in tableFields(sec)" :key="f.key">
            <div class="sub-table-title">{{ f.label }}</div>
            <a-table size="small" bordered table-layout="fixed" row-key="__rk" :pagination="false"
                     :locale="{ emptyText: '暂无数据' }"
                     :columns="tableColumnsOf(f, asRows(values[f.key]))"
                     :data-source="asRows(values[f.key]).map((r, i) => ({ ...r, __rk: i, __tk: f.key }))" class="sub-table">
              <template #bodyCell="{ column, record }">
                <span class="cell-val" :class="{ 'cell-empty': cellOf(column, record).empty }" :title="cellOf(column, record).text">
                  {{ cellOf(column, record).text }}
                </span>
              </template>
            </a-table>
          </template>
        </section>

        <section class="card">
          <div class="card-title">流程进度</div>
          <a-steps :current="currentStepIndex" size="small" label-placement="vertical" class="steps">
            <a-step v-for="s in flowSteps" :key="s.key" :title="s.name" :status="stepStatus(s.state)" :description="s.description" />
          </a-steps>
          <div class="applicant-row">
            <a-avatar :size="26" class="av">{{ applicantLabel.slice(0, 1) }}</a-avatar>
            <div class="who-main">
              <div class="name">{{ applicantLabel }}<a-tag color="green" class="mini-tag">已提交</a-tag></div>
              <div class="meta muted">{{ fmtTime(detail.createdAt) || '—' }}</div>
            </div>
            <span class="applicant-role">发起人</span>
          </div>
        </section>

        <section v-for="grp in taskGroups" :key="grp.seq" class="card">
          <div class="card-title">
            <span>{{ grp.seq }}. {{ grp.name }}</span>
            <a-tag v-if="grp.mode" class="mode-tag">{{ modeText(grp.mode) }}</a-tag>
          </div>
          <div class="task-list">
            <div v-for="t in grp.tasks" :key="t.id" class="task">
              <div class="who">
                <a-avatar :size="26" class="av">{{ (t.approverName || '?').slice(0, 1) }}</a-avatar>
                <div class="who-main">
                  <div class="name">
                    {{ t.approverName }}
                    <a-tag v-if="t.approverSource === 'DELEGATE'" class="mini-tag" color="purple">代 {{ t.delegateOwnerName }}</a-tag>
                  </div>
                  <div class="meta">
                    <a-tag :color="taskColor(t.status)" class="mini-tag">{{ t.statusName || taskText(t.status) }}</a-tag>
                    <span v-if="t.actedAt" class="muted">{{ fmtTime(t.actedAt) }}</span>
                  </div>
                </div>
              </div>
              <div v-if="t.opinion" class="opinion">{{ t.opinion }}</div>
            </div>
          </div>
        </section>

        <section v-if="canWithdraw" class="card action-card">
          <div class="card-title">发起人操作</div>
          <a-button danger :loading="submitting" @click="withdraw">撤回审批</a-button>
        </section>
      </div>
      <a-empty v-else-if="!loading" description="审批单不存在或无权查看" />
    </a-spin>
  </a-drawer>
</template>

<style scoped>
.dt-title { display: flex; align-items: center; gap: 10px; padding-right: 24px; }
.dt-title .tt { font-size: 15px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.dt-body { padding: 16px; }
.card { background: var(--panel-bg); border: 1px solid var(--border-subtle); border-radius: 10px; padding: 14px 16px; margin-bottom: 12px; }
.action-card .card-title { margin-bottom: 12px; }
.card.emphasis { background: linear-gradient(180deg, rgba(99, 102, 241, 0.06), transparent); border-color: rgba(99, 102, 241, 0.25); }
.card-title { display: flex; align-items: center; gap: 8px; font-size: 13px; font-weight: 600; margin-bottom: 10px; color: var(--text-base); }
.mode-tag { font-size: 11px; line-height: 18px; margin: 0; background: rgba(99, 102, 241, 0.12); border-color: transparent; color: #6366f1; }
.desc :deep(.ant-descriptions-item-label) { width: 96px; color: var(--muted); font-size: 13px; }
.desc :deep(.ant-descriptions-item-content) { color: var(--text-base); font-size: 13px; }
.form-card { background: transparent; border: none; border-radius: 0; padding: 0; margin-bottom: 16px; }
.form-card.emphasis { background: transparent; border: none; }
.form-card > .card-title { font-size: 14px; font-weight: 600; margin-bottom: 10px; }
.steps { padding-top: 4px; }
.applicant-row { display: flex; align-items: center; gap: 10px; margin-top: 14px; padding: 10px 12px; border-radius: 8px; background: var(--bg-page); }
.applicant-row .who-main { flex: 1; min-width: 0; }
.applicant-row .name { font-size: 13px; display: flex; align-items: center; gap: 6px; }
.applicant-row .meta { margin-top: 2px; font-size: 12px; }
.applicant-role { font-size: 12px; color: var(--muted); }
.task-list { display: flex; flex-direction: column; gap: 10px; }
.task { padding: 10px 12px; border-radius: 8px; background: var(--bg-page); }
.who { display: flex; align-items: center; gap: 10px; }
.av { background: rgba(99, 102, 241, 0.16); color: #6366f1; font-size: 12px; flex: none; }
.who-main { min-width: 0; }
.who-main .name { font-size: 13px; display: flex; align-items: center; gap: 6px; }
.who-main .meta { display: flex; align-items: center; gap: 8px; margin-top: 2px; font-size: 12px; }
.mini-tag { font-size: 11px; line-height: 17px; margin: 0; }
.opinion { margin-top: 8px; margin-left: 36px; font-size: 12.5px; color: var(--text-base); opacity: 0.86; white-space: pre-wrap; word-break: break-word; }
.muted { color: var(--muted); }
.sub-table-title { font-size: 13px; font-weight: 600; color: var(--text-base); margin: 14px 0 8px; }
.sub-table { margin-bottom: 10px; }
.sub-table :deep(.ant-table) { font-size: 13px; }
.sub-table :deep(.ant-table-container) { border-radius: 8px; overflow: hidden; }
.sub-table :deep(.ant-table table) { table-layout: fixed; }
.sub-table :deep(.ant-table-thead > tr > th) { background: var(--bg-page); color: var(--text-base); font-size: 13px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.sub-table :deep(.ant-table-tbody > tr > td) { font-size: 13px; }
.sub-table .cell-val { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.sub-table .cell-empty { color: var(--muted); }
</style>
