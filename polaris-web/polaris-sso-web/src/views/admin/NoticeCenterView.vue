<template>
  <div class="notice-page ft-page">
    <div class="head ft-head">
      <a-tabs v-model:activeKey="tab" class="tabs">
        <a-tab-pane v-if="store.can('messages:todo')" key="todo">
          <template #tab>
            <span class="tab">
              {{ store.permName('messages:todo', '待办') }}
              <a-badge v-if="unreadTodoCount" :count="unreadTodoCount" :overflow-count="99" class="badge" />
            </span>
          </template>
        </a-tab-pane>
        <a-tab-pane v-if="store.can('messages:message')" key="msg">
          <template #tab>
            <span class="tab">
              {{ store.permName('messages:message', '消息') }}
              <a-badge v-if="unreadMsgCount" :count="unreadMsgCount" :overflow-count="99" class="badge" />
            </span>
          </template>
        </a-tab-pane>
      </a-tabs>
    </div>

    <!-- 筛选区：待办与消息共用，参考收银待办列表 -->
    <div class="filter-row ft-head">
      <a-input v-model:value="query.subject" placeholder="主题" allow-clear class="f-subject" />
      <a-select
        v-model:value="query.app"
        placeholder="应用"
        allow-clear
        class="f-app"
        :options="appOptions"
      />
      <a-input v-model:value="query.bizNo" placeholder="业务编码" allow-clear class="f-bizno" />
      <a-input v-model:value="query.applicant" placeholder="发起人" allow-clear class="f-applicant" />
      <a-button v-if="store.can('messages:search')" type="primary" @click="applyQuery">
        {{ store.permName('messages:search', '搜索') }}
      </a-button>
      <a-button v-if="store.can('messages:reset')" @click="resetQuery">
        {{ store.permName('messages:reset', '重置') }}
      </a-button>
      <a-button
        v-if="tab === 'msg' && store.can('messages:mark-all-read')"
        class="push-right"
        :disabled="!hasUnreadMsg"
        @click="readAll"
      >
        {{ store.permName('messages:mark-all-read', '全部已读') }}
      </a-button>
    </div>

    <section class="ft-scroll ft-bottom">
      <!-- 待办 / 消息共用同一套列：序号 / 主题 / 待办类型 / 业务编码 / 发起人 / 发起时间 -->
      <a-table
        class="tbl ft-table"
        :class="{ 'tbl-empty-mode': !loading && !visibleRows.length }"
        :columns="todoColumns"
        :data-source="visibleRows"
        :loading="loading"
        :pagination="tablePagination"
        row-key="id"
        size="middle"
        :custom-row="(record: MsgItem) => ({ onClick: () => openItem(record) })"
      >
        <!-- 空态用页面级文案，避免和 antd 默认「暂无数据」叠成两层 -->
        <template #emptyText>
          <div class="tbl-empty">
            <a-empty v-if="!loading" :description="tab === 'todo' ? '没有待办事项' : '暂无消息'" />
          </div>
        </template>

        <template #bodyCell="{ column, record, index }">
          <template v-if="column.key === 'index'">{{ index + 1 }}</template>
          <template v-else-if="column.key === 'title'">
            <div class="title-cell">
              <a-tooltip v-if="record.title" :title="record.title">
                <a class="tt cell-ellipsis" :class="{ unread: !record.readAt }">{{ record.title }}</a>
              </a-tooltip>
              <a v-else class="tt" :class="{ unread: !record.readAt }">-</a>
              <a-tooltip v-if="record.content" :title="record.content"><span class="sub">{{ record.content }}</span></a-tooltip>
              <span v-if="record.attachments?.length" class="att-flag">附件 {{ record.attachments.length }}</span>
            </div>
          </template>
          <template v-else-if="column.key === 'createdAt'">
            <span class="muted">{{ fmtTime(record.createdAt) }}</span>
          </template>
          <template v-else-if="column.key === 'applicantName'">
            {{ record.applicantName || '—' }}
          </template>
          <template v-else-if="column.key === 'bizNo'">
            <span class="mono">{{ record.bizNo || '—' }}</span>
          </template>
        </template>
      </a-table>
    </section>

    <!-- 消息：弹窗查看内容，打开即置为已读 -->
    <a-modal
      v-model:open="msgOpen"
      :title="activeMsg?.title || '消息详情'"
      :footer="null"
      width="760px"
      centered
    >
      <div class="msg-detail">
        <div class="msg-meta">
          <span v-if="activeMsg?.todoType">模块：{{ activeMsg.todoType }}</span>
          <span v-if="activeMsg?.bizNo">业务编码：{{ activeMsg.bizNo }}</span>
          <span v-if="activeMsg?.createdAt">时间：{{ fmtTime(activeMsg.createdAt) }}</span>
        </div>
        <div class="msg-body">{{ activeMsg?.content || '暂无消息内容' }}</div>
        <div v-if="activeMsg?.attachments?.length" class="att-list">
          <div class="att-head">附件</div>
          <div v-for="f in activeMsg.attachments" :key="f.id" class="att-row">
            <span class="att-name" :title="f.fileName">{{ f.fileName }}</span>
            <span class="att-size">{{ fmtSize(f.size) }}</span>
            <a-button type="link" size="small" @click="downloadAttachment(f)">下载</a-button>
          </div>
        </div>
      </div>
    </a-modal>

    <!-- 待办：直接拉起审批抽屉，处理完待办自动消失 -->
    <ApprovalDetailDrawer
      v-model:open="drawerOpen"
      :instance-id="activeId"
      mode="approve"
      @done="onApproved"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { fetchEnabledApplications } from '@/api/apps'
import {
  downloadNoticeAttachment,
  fetchNoticeFeed,
  fetchUnreadNoticeCount,
  markAllNoticesRead,
  markNoticesRead,
  type NoticeAttachment,
  type NoticeFeedItem
} from '@/api/notice'
import ApprovalDetailDrawer from './components/ApprovalDetailDrawer.vue'
import { useUserStore } from '@/stores/user'

/** 列表项：后端 feed 统一结构（站内待办/消息 + 审批合成项） */
type MsgItem = NoticeFeedItem & {
  /** 站内消息ID；审批合成项 id 为负数，置空避免误调置读 */
  noticeId?: string
  /** 所属应用编码，「应用」筛选用 */
  appCode?: string
  /** 关联审批单ID：打开审批抽屉用（审批合成项 bizId 即审批单ID） */
  instId?: string
}

const loading = ref(false)
const rows = ref<MsgItem[]>([])
/** 概览数字卡带 ?kind= 进入：1 定位「待办」、2 定位「消息」，不传默认待办 */
const route = useRoute()
const tab = ref<'todo' | 'msg'>(route.query.kind === '2' ? 'msg' : 'todo')
watch(
  () => route.query.kind,
  (kind) => {
    tab.value = kind === '2' ? 'msg' : 'todo'
  }
)

/** 待办列表列：序号 / 主题 / 待办类型 / 业务编码 / 发起人 / 发起时间；消息用同一套列 */
const todoColumns = [
  { title: '序号', key: 'index', width: 70, align: 'center' },
  // 主题用百分比收窄，避免把其余列挤到最右侧；百分比合计不到 100%，余量留给序号列
  { title: '主题', key: 'title', width: '30%' },
  { title: '模块', dataIndex: 'todoType', key: 'todoType', width: '15%', ellipsis: true },
  { title: '业务编码', dataIndex: 'bizNo', key: 'bizNo', width: '20%', ellipsis: true },
  { title: '发起人', dataIndex: 'applicantName', key: 'applicantName', width: '12%', ellipsis: true },
  { title: '发起时间', key: 'createdAt', width: '15%' }
]

/* ---------------- 待办筛选：主题 / 应用 / 业务编码 / 发起人 ---------------- */

const query = reactive({ subject: '', app: undefined as string | undefined, bizNo: '', applicant: '' })
/** 点「搜索」后生效的条件快照，输入过程不实时过滤 */
const applied = reactive({ subject: '', app: undefined as string | undefined, bizNo: '', applicant: '' })

/** 「应用」下拉展示平台全部启用应用，不按登录人授权过滤（授权少的账号否则只看得到几个应用）；
 *  额外补「通用」项，对应没归属应用的待办/消息（同消息配置的「通用」分组）。
 *  接口失败时退回登录人可见应用，保证筛选仍可用。 */
const store = useUserStore()
/** 考勤异常消息：点击查看即已读，并直达 EHR「我的打卡记录」 */
const ATTENDANCE_EXCEPTION_BIZ_TYPE = 'ehr.attendance.exception'
const GENERAL_APP = '__general__'
const allApps = ref<Array<{ code: string; name: string; baseUrl?: string }>>([])
const appOptions = computed(() => [
  { value: GENERAL_APP, label: '通用' },
  ...(allApps.value.length ? allApps.value : store.appList).map((a) => ({ value: a.code, label: a.name }))
])

async function loadAllApps() {
  try {
    allApps.value = (await fetchEnabledApplications()).data || []
  } catch {
    allApps.value = []
  }
}

const drawerOpen = ref(false)
const activeId = ref<string | null>(null)
/** 抽屉里处理完的待办，回来时同步成已读 */
const activeNoticeId = ref<string>('')

/** EHR 前端兜底域名：应用注册未配置 baseUrl 时使用 */
const EHR_WEB_FALLBACK = 'https://polaris-ehr.laimengchao.site'
/** 面试待办深链：直达 EHR「我的面试」并自动打开反馈弹窗。
 *  面试数据在 EHR、接口要求 ehr 作用域令牌，不能在 SSO 用 sso 令牌直调（会被权限切面 403）。
 *  EHR 前端未登录时自动走 SSO 授权码免登并带回原路径（同考勤异常深链），无需在 SSO 换票。
 *  反馈提交后由 EHR 后端 closeNotice 置读，点击待办本身不算已读。 */
function openInterviewFeedback(m: MsgItem) {
  const interviewId = String(m.bizId || '')
  if (!interviewId) {
    message.warning('面试信息不完整，无法打开')
    return
  }
  const registered = allApps.value.find((a) => a.code === 'ehr')?.baseUrl
  const base = (registered || EHR_WEB_FALLBACK).replace(/\/+$/, '')
  window.open(`${base}/recruit?tab=interviews&interviewId=${encodeURIComponent(interviewId)}`, '_blank', 'noopener')
}

onMounted(() => {
  loadAllApps()
  load()
})

async function load() {
  loading.value = true
  try {
    // 真分页：待办/消息由后端合并去重、筛选、分页后返回，前端不再本地 slice/filter。
    // 待办已含「站内待办 + 审批待我审批」，已读项保留（主题置灰）。
    const res = await fetchNoticeFeed({
      kind: tab.value === 'todo' ? 1 : 2,
      subject: applied.subject || undefined,
      app: applied.app || undefined,
      bizNo: applied.bizNo || undefined,
      applicant: applied.applicant || undefined,
      current: pageCurrent.value,
      size: pageSize.value
    })
    rows.value = (res.records || []).map<MsgItem>((m) => {
      const numericId = Number(m.id)
      const synthetic = !Number.isFinite(numericId) || numericId < 0
      return {
        ...m,
        // 审批合成项 id 为负数，不当作 noticeId，避免误调置读接口
        noticeId: synthetic ? undefined : m.id,
        instId: synthetic ? m.bizId : undefined,
        appCode: m.groupApp || bizTypeApp(m.bizType)
      }
    })
    total.value = Number(res.total || 0)
    // 角标数字取服务端未读数（不受本页/筛选影响）
    await loadUnreadCounts()
  } catch (e: any) {
    message.error(e?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

/** 页签角标：服务端未读数，待办/消息各取一次 */
async function loadUnreadCounts() {
  const [todo, msg] = await Promise.all([
    fetchUnreadNoticeCount(1).then((r) => Number(r.data || 0)).catch(() => 0),
    fetchUnreadNoticeCount(2).then((r) => Number(r.data || 0)).catch(() => 0)
  ])
  unreadTodo.value = todo
  unreadMsg.value = msg
}

/** bizType 约定为「应用编码.业务」，取前缀作为所属应用 */
function bizTypeApp(bizType?: string) {
  if (!bizType) return undefined
  const idx = bizType.indexOf('.')
  return idx > 0 ? bizType.slice(0, idx) : bizType
}

/** 页签角标：服务端未读数 */
const unreadTodo = ref(0)
const unreadMsg = ref(0)
const unreadTodoCount = computed(() => unreadTodo.value)
const unreadMsgCount = computed(() => unreadMsg.value)

/** 服务端已按当前页签(kind)返回对应数据，前端不再本地按 kind 过滤 */
const visibleRows = computed(() => rows.value)

function applyQuery() {
  Object.assign(applied, {
    subject: query.subject,
    app: query.app,
    bizNo: query.bizNo,
    applicant: query.applicant
  })
  pageCurrent.value = 1
  load()
}

function resetQuery() {
  Object.assign(query, { subject: '', app: undefined, bizNo: '', applicant: '' })
  applyQuery()
}

/** 后端返回 ISO，列表截到分钟 */
function fmtTime(v?: string) {
  return v ? v.replace('T', ' ').slice(0, 16) : ''
}

function fmtSize(n?: number) {
  if (!n) return '—'
  return n < 1024 ? `${n} B` : n < 1024 * 1024 ? `${(n / 1024).toFixed(1)} KB` : `${(n / 1024 / 1024).toFixed(1)} MB`
}

async function downloadAttachment(f: NoticeAttachment) {
  try {
    await downloadNoticeAttachment(f.id, f.fileName)
  } catch (e: any) {
    message.error(e?.message || '下载失败')
  }
}

/** 真分页：当前页数据 + 后端总数 */
const total = ref(0)
const pageCurrent = ref(1)
const pageSize = ref(10)
const tablePagination = computed(() => ({
  current: pageCurrent.value,
  pageSize: pageSize.value,
  total: total.value,
  size: 'small',
  showSizeChanger: true,
  pageSizeOptions: ['10', '20', '50', '100'],
  hideOnSinglePage: false,
  onChange: (p: number) => { pageCurrent.value = p; load() },
  onShowSizeChange: (_p: number, size: number) => {
    pageSize.value = size
    pageCurrent.value = 1
    load()
  }
}))
// 手动点击页签切换时回到第一页并重新取数
watch(tab, () => { pageCurrent.value = 1; load() })

/** 「全部已读」只作用于消息：服务端未读消息数大于 0 时可点 */
const hasUnreadMsg = computed(() => unreadMsg.value > 0)

/** 弹窗展示的消息 */
const msgOpen = ref(false)
const activeMsg = ref<MsgItem | null>(null)

function isClickable(m: MsgItem) {
  // 待办：能打开审批抽屉即可点；消息：已读也能再点开查看
  return m.kind === 1 ? !!(m.instId || m.bizId) : true
}

async function openItem(m: MsgItem) {
  if (!isClickable(m)) return
  if (m.kind === 1 && m.bizType === 'EHR_INTERVIEW') {
    // 面试待办：直接弹出维护面试结果，不跳转 EHR
    await openInterviewFeedback(m)
    return
  }
  if (m.kind === 1 && m.link && /^https?:\/\//i.test(m.link)) {
    // 跨应用待办（如「关闭离职/减员员工账号」）：直接跳到对应应用；置读由业务处理完后服务端统一完成
    window.open(m.link, '_blank', 'noopener')
    return
  }
  if (m.kind === 1 && (m.instId || m.bizId)) {
    // 待办：打开审批抽屉，审批完成后再置读并移除；优先用审批单ID，历史 bizId 可能是业务ID
    activeId.value = m.instId || m.bizId || null
    activeNoticeId.value = m.noticeId || ''
    drawerOpen.value = true
    return
  }
  // 考勤异常消息：点击查看即置读，并直达我的打卡记录；其余消息保持弹窗查看后置读
  if (m.kind === 2 && m.bizType === ATTENDANCE_EXCEPTION_BIZ_TYPE
      && m.link && /^https?:\/\//i.test(m.link)) {
    await markRead(m)
    window.open(m.link, '_blank', 'noopener')
    return
  }
  // 消息：打开弹窗时即置为已读
  activeMsg.value = m
  msgOpen.value = true
  await markRead(m)
}

async function onApproved() {
  const target = rows.value.find((m) => m.noticeId && m.noticeId === activeNoticeId.value)
  if (target) {
    await markRead(target)
  }
  // 审批动作可能连带状态变化，重新拉一次保证角标准确
  await load()
}

/** 全部已读：后端一键已读只清消息(kind=2)、不动待办；真分页下必须全量置读而非仅本页 */
async function readAll() {
  try {
    await markAllNoticesRead()
    const now = new Date().toISOString()
    rows.value.forEach((m) => {
      if (m.kind === 2 && !m.readAt) m.readAt = now
    })
    unreadMsg.value = 0
    message.success('已全部标记为已读')
  } catch (e: any) {
    message.error(e?.message || '操作失败')
  }
}

async function markRead(m: MsgItem) {
  if (!m.noticeId || m.readAt) return
  try {
    await markNoticesRead([m.noticeId])
    m.readAt = new Date().toISOString()
  } catch (e: any) {
    message.error(e?.message || '标记已读失败')
  }
}
</script>

<style scoped>
/* 页签 + 右上角按钮：与审批中心同一套头部结构 */
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 4px;
}

.tabs {
  flex: 1;
  min-width: 0;
}

.tabs :deep(.ant-tabs-nav) {
  margin-bottom: 8px;
}

.tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.badge :deep(.ant-badge-count) {
  box-shadow: none;
  font-size: 11px;
  height: 16px;
  line-height: 16px;
  padding: 0 5px;
}

/* 筛选区：各输入固定宽度，不撑成整行 */
.filter-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.f-subject,
.f-app,
.f-bizno {
  width: 150px;
}

.f-applicant {
  width: 120px;
}

/* 全部已读靠右，跟筛选输入区分开 */
.push-right {
  margin-left: auto;
}

/* 主题 + 副标题两行，和其他页面单据列一致 */
.title-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  cursor: pointer;
}

/* 已读：浅灰、正常字重，仍然保留在列表里 */
.tt {
  color: #8c8c8c;
  font-weight: 400;
}

/* 未读：蓝色加粗，方便一眼区分 */
.tt.unread {
  color: #1677ff;
  font-weight: 600;
}

.sub {
  font-size: 12px;
  color: #8c8c8c;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.att-flag {
  align-self: flex-start;
  font-size: 11px;
  color: #1677ff;
}

.att-list {
  margin-top: 16px;
  border-top: 1px solid var(--border-color, #f0f0f0);
  padding-top: 12px;
}

.att-head {
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
}

.att-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 4px 0;
  font-size: 13px;
}

.att-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.att-size {
  color: var(--muted);
  font-size: 12px;
}

.muted {
  color: var(--muted);
}

/* 消息详情弹窗 */
.msg-detail {
  padding: 4px 0 8px;
}

.msg-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 12px;
  font-size: 12px;
  color: var(--muted);
}

.msg-body {
  min-height: 140px;
  font-size: 14px;
  line-height: 1.8;
  color: var(--text-base);
  white-space: pre-wrap;
  word-break: break-word;
}

.mono {
  font-family: Consolas, Monaco, monospace;
  color: #595959;
}

/* 本页不需要冻结末列：覆盖 ft-table 的「末列吸右」，让「发起时间」表头与其它列表头同色 */
.ft-table :deep(.ant-table-thead > tr > th:last-child) {
  position: static;
  border-left: none;
  background: var(--table-head-bg) !important;
}

.ft-table :deep(.ant-table-tbody > tr > td:last-child) {
  position: static;
  border-left: none;
  background: inherit !important;
}

/* 行 hover：所有单元格统一底色，避免末列沿用固定列的白色背景而和其它列不一致。
   底色走主题变量，深色模式下悬停不会出现白块。 */
.ft-table :deep(.ant-table-tbody > tr:hover > td),
.ft-table :deep(.ant-table-tbody > tr:hover > td:last-child) {
  background: var(--table-row-hover) !important;
}

/* 空态：撑满表格剩余高度并垂直居中（同审批中心的 tbl-empty-mode） */
.tbl-empty-mode :deep(.ant-table-container) {
  flex: 1 0 auto;
  display: flex;
  flex-direction: column;
}

.tbl-empty-mode :deep(.ant-table-content) {
  flex: 1 0 auto;
}

.tbl-empty-mode :deep(.ant-table-content > table) {
  height: 100%;
}

.tbl-empty-mode :deep(.ant-table-placeholder > td) {
  height: 100%;
  padding: 0;
  border-bottom: none;
}

.tbl-empty {
  height: 100%;
  min-height: 220px;
  display: flex;
  align-items: center;
  justify-content: center;
}
</style>
