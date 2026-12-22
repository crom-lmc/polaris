<template>
  <view class="page" :class="[themeClass, { 'page-with-footer': footerVisible }]">
    <AppNavbar :title="headTitle || '审批详情'" />
    <view v-if="loading" class="state">加载中…</view>
    <view v-else-if="error" class="state error">
      <text>{{ error }}</text>
      <text class="retry" @tap="load">重试</text>
    </view>
    <template v-else-if="detail">
      <!-- 审批单头部 -->
      <view class="hero">
        <view class="hero-top">
          <text class="hero-title">{{ headTitle }}</text>
          <text class="status" :class="'s' + detail.status">{{ detail.statusName || statusText(detail.status) }}</text>
        </view>
        <view class="hero-meta">
          <text v-if="displayNo">{{ displayNo }}</text>
          <text v-if="detail.createdAt">{{ fmtTime(detail.createdAt) }} 发起</text>
        </view>
      </view>

      <!-- 按 PC 版式铺开的信息区 -->
      <view v-for="sec in sections" :key="sec.key" class="card">
        <view v-if="sec.title" class="card-title">{{ sec.title }}</view>
        <view
          v-for="row in fieldRowsOf(sec)"
          :key="row.key"
          class="field"
          :class="{ 'field-wide': row.field.format === 'table' }"
        >
          <template v-if="row.field.format === 'table'">
            <view class="field-label">{{ row.label }}</view>
            <scroll-view class="table-scroll" scroll-x>
              <view class="table">
                <view class="tr th">
                  <text v-for="c in columnsOf(row.field)" :key="c.key" class="td">{{ c.label }}</text>
                </view>
                <view v-for="(r, i) in rowsOf(row.field)" :key="i" class="tr">
                  <text v-for="c in columnsOf(row.field)" :key="c.key" class="td">{{
                    tableCellText(row.field.key, i, c.key, r, ctx?.rowLabels)
                  }}</text>
                </view>
              </view>
            </scroll-view>
          </template>
          <template v-else>
            <text class="field-label">{{ row.label }}</text>
            <view v-if="row.attachments.length" class="field-values">
              <text
                v-for="(att, i) in row.attachments"
                :key="att.fileId || i"
                class="field-value attachment-link"
                @tap="onAttachment(att)"
              >
                {{ att.name }}
              </text>
            </view>
            <text v-else class="field-value">{{ row.value }}</text>
          </template>
        </view>
      </view>
      <view v-if="!sections.length" class="card empty-card">暂无表单信息</view>

      <!-- 审批进度：发起申请 + 每个步骤的审批人 -->
      <view class="card">
        <view class="card-title">审批进度</view>
        <view v-for="grp in taskGroups" :key="grp.key" class="task-group" :style="{ marginLeft: (grp.depth || 0) * 20 + 'rpx' }">
          <view class="group-head">
            <text class="group-name">{{ grp.seq }}. {{ grp.name }}</text>
            <text v-if="grp.branchName" class="tag branch">分支 · {{ grp.branchName }}</text>
            <text v-if="grp.mode" class="tag mode">{{ modeText(grp.mode) }}</text>
            <text v-if="grp.waitingJoin" class="tag wait">已通过 · 等待汇合</text>
          </view>
          <view v-for="t in grp.tasks" :key="t.id" class="task">
            <view class="task-top">
              <AppAvatar class="who" :seed="t.approverName || '审批人'" :size="52" />
              <view class="who-main">
                <view class="name">
                  {{ t.approverName }}
                  <text v-if="t.delegateOwnerName" class="tag delegate">代 {{ t.delegateOwnerName }}</text>
                </view>
                <view class="meta">
                  <text class="task-state">{{ t.statusName }}</text>
                  <text v-if="t.time" class="time">{{ t.time }}</text>
                </view>
              </view>
            </view>
            <text v-if="t.opinion" class="opinion">意见：{{ t.opinion }}</text>
          </view>
        </view>
      </view>
    </template>

    <!-- 底部固定操作栏：审批人可通过/驳回，发起人可在审批中撤回 -->
    <view v-if="footerVisible" class="footer">
      <block v-if="canApprove">
        <text v-if="canRejectBtn" class="btn ghost" :class="{ disabled: acting }" @tap="onReject">驳回</text>
        <text v-if="canApproveBtn" class="btn primary" :class="{ disabled: acting }" @tap="onApprove">{{ acting ? '处理中…' : '通过' }}</text>
      </block>
      <text v-else-if="canWithdraw" class="btn danger" :class="{ disabled: acting }" @tap="onWithdraw">撤回申请</text>
    </view>

    <!-- 通过/驳回自定义弹层：常用意见快捷选用 + 意见输入 -->
    <view v-if="actionOpen" class="act-mask" @tap.self="actionOpen = false">
      <view class="act-panel">
        <view class="act-title">{{ actionPass ? '通过审批' : '驳回审批' }}</view>
        <view class="act-opinions">
          <view class="act-hint-row">
            <text class="act-hint">常用意见（点击填入）</text>
            <text v-if="canManageOpinion" class="act-manage" @tap="goManageOpinion">管理 ›</text>
          </view>
          <view class="act-chips">
            <text
              v-for="o in (actionPass ? approveOpinions : rejectOpinions)"
              :key="o.id"
              class="act-chip"
              @tap="pickOpinion(o.content)"
            >{{ o.content }}</text>
            <text v-if="!(actionPass ? approveOpinions : rejectOpinions).length" class="act-empty">暂无常用意见</text>
          </view>
        </view>
        <textarea
          v-model="actionNote"
          class="act-textarea"
          :placeholder="actionPass ? '审批意见（可选）' : '请填写驳回原因'"
          maxlength="500"
        />
        <view class="act-actions">
          <text class="act-btn cancel" @tap="actionOpen = false">取消</text>
          <text class="act-btn ok" :class="{ disabled: acting }" @tap="confirmAction">{{ acting ? '处理中…' : '确认' }}</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import AppAvatar from '@/components/AppAvatar.vue'

import { computed, onUnmounted, ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import {
  approveApprovalTask,
  fetchApprovalContext,
  fetchApprovalDetail,
  fetchApprovalOpinions,
  withdrawApproval,
  type ApprovalOpinion,
  type ApprovalContext,
  type ApprovalInstance,
  type ApprovalPageField,
  type ApprovalPageSection,
} from '@/services/business-api'
import {
  attachmentItemsOf,
  attachmentText,
  asRows,
  combineDateTimeRows,
  displayOf,
  instanceNoOf,
  isWideField,
  modeText,
  sectionsOf,
  statusText,
  tableCellText,
  tableColumnsOf,
  taskGroupsOf,
  titleOf,
  type AttachmentItem,
  type ValueRow,
} from '@/services/approval-render'
import { emit, EV_APPROVAL_CHANGED } from '@/shared/bus'
import { initElementAccess, isElementVisible } from '@/core/authz/element-access'

// 按钮级权限预留：默认全放行，后续服务端下发权限码即可控制显隐，无需改模板结构
const canApproveBtn = computed(() => isElementVisible('approval:todo:approve'))
const canRejectBtn = computed(() => isElementVisible('approval:todo:reject'))
const canManageOpinion = computed(() => isElementVisible('approval:opinion:manage'))
function goManageOpinion() {
  actionOpen.value = false
  uni.navigateTo({ url: '/pages/opinion-config/index' })
}

const instanceId = ref('')
const detail = ref<ApprovalInstance | null>(null)
const ctx = ref<ApprovalContext | null>(null)
const loading = ref(false)
const error = ref('')

onLoad((options) => {
  initElementAccess()
  instanceId.value = (options?.id as string) || ''
  load()
})

const sections = computed(() => sectionsOf(ctx.value, detail.value?.formData))
const values = computed(() => ctx.value?.values || detail.value?.formData || {})
const labels = computed(() => ctx.value?.labels || {})
const tableModes = computed(() => ctx.value?.tableModes || {})
const headTitle = computed(() => titleOf(ctx.value, detail.value))
/** 头部展示审批单自己的单号（SP-...）；老单无 apprNo 时降级到业务单号 */
const displayNo = computed(() => instanceNoOf(detail.value))
/** 当前登录人有待办任务即可审批；后端仍按任务归属二次校验 */
const canApprove = computed(() => !!detail.value?.myTaskId && detail.value?.status === 0)
/** 只有进行中的实例才显示撤回；服务端会再校验发起人身份 */
const canWithdraw = computed(() => detail.value?.status === 0)
const footerVisible = computed(() => canApprove.value || canWithdraw.value)
const acting = ref(false)
const taskGroups = computed(() => taskGroupsOf(detail.value))

function fmtTime(s?: string): string {
  return s ? String(s).replace('T', ' ').slice(0, 19) : ''
}

function valueOfField(field: ApprovalPageField): string {
  if (field.format === 'attachment') {
    return attachmentText(field.key, values.value, ctx.value?.attachmentUrls, tableModes.value)
  }
  return displayOf(field, values.value, labels.value, tableModes.value)
}

function columnsOf(field: ApprovalPageField) {
  return tableColumnsOf(field, asRows(values.value[field.key]))
}
function rowsOf(field: ApprovalPageField) {
  return asRows(values.value[field.key])
}

/** 浏览器端直接打开服务端签名链接，由浏览器决定预览或下载。 */
function openInBrowser(url: string): boolean {
  const w = (globalThis as any).window
  if (!w?.open) return false
  w.open(url, '_blank')
  return true
}

function saveAttachment(filePath: string) {
  uni.saveFile({
    tempFilePath: filePath,
    success: (res) => uni.showToast({ title: `已保存：${res.savedFilePath}`, icon: 'none' }),
    fail: () => uni.showToast({ title: '附件保存失败', icon: 'none' }),
  })
}

function openAttachmentFile(filePath: string, name: string) {
  const ext = (name.split('.').pop() || '').toLowerCase()
  const openable = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx']
  if (!openable.includes(ext)) {
    saveAttachment(filePath)
    return
  }
  uni.openDocument({
    filePath,
    fileType: ext as any,
    showMenu: true,
    fail: () => saveAttachment(filePath),
  })
}

/** 审批附件通用下载：优先服务端签名链接，成功后交系统预览/另存。 */
function onAttachment(att: AttachmentItem) {
  if (!att.url) {
    uni.showToast({ title: '附件签名链接不可用，请稍后重试', icon: 'none' })
    return
  }
  if (openInBrowser(att.url)) return
  uni.showLoading({ title: '下载中' })
  uni.downloadFile({
    url: att.url,
    success: (res) => {
      uni.hideLoading()
      if (res.statusCode !== 200) {
        uni.showToast({ title: `附件下载失败（${res.statusCode}）`, icon: 'none' })
        return
      }
      openAttachmentFile(res.tempFilePath, att.name)
    },
    fail: () => {
      uni.hideLoading()
      uni.showToast({ title: '附件下载失败', icon: 'none' })
    },
  })
}

interface FieldRenderRow extends ValueRow {
  field: ApprovalPageField
  attachments: AttachmentItem[]
}
/** 每个分组的渲染行：普通字段先取展示值，再按 PC 口径合并「日期 + 时间」 */
function fieldRowsOf(sec: ApprovalPageSection): FieldRenderRow[] {
  const rows: FieldRenderRow[] = (sec.fields || []).map((field) => {
    const attachments = field.format === 'attachment' || hasSignedAttachments(field.key)
      ? attachmentItemsOf(field.key, ctx.value?.attachmentUrls, values.value, tableModes.value)
      : []
    return {
      key: field.key,
      label: field.label || field.key,
      value: field.format === 'table' ? '' : valueOfField(field),
      wide: field.format === 'table' || isWideField(field),
      field,
      attachments,
    }
  })
  return combineDateTimeRows(rows)
}

function hasSignedAttachments(key: string): boolean {
  return !!ctx.value?.attachmentUrls?.[key]?.length
}

async function load() {
  if (!instanceId.value) {
    error.value = '缺少审批单号'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const d = await fetchApprovalDetail(instanceId.value)
    detail.value = d
    // 老单/无页面配置时 context 可能不可用，PC 端同样降级到 formData + 默认版式
    ctx.value = await fetchApprovalContext(instanceId.value).catch(() => null)
    uni.setNavigationBarTitle({ title: headTitle.value })
  } catch (e) {
    detail.value = null
    ctx.value = null
    error.value = (e as Error)?.message || '审批详情加载失败'
  } finally {
    loading.value = false
  }
}

function onWithdraw() {
  uni.showModal({
    title: '撤回申请',
    content: '撤回后本次审批流程终止，确认继续？',
    success: (res) => {
      if (!res.confirm) return
      void withdrawApproval(instanceId.value).then(() => {
        emit(EV_APPROVAL_CHANGED, instanceId.value)
        uni.showToast({ title: '已撤回', icon: 'none' })
        setTimeout(() => uni.navigateBack(), 600)
      }).catch((e) => {
        uni.showToast({ title: (e as Error)?.message || '撤回失败', icon: 'none' })
      })
    },
  })
}

/** 通过 / 驳回：自定义弹层，可快捷选常用意见，驳回必须填意见 */
const actionOpen = ref(false)
const actionPass = ref(true)
const actionNote = ref('')
const approveOpinions = ref<ApprovalOpinion[]>([])
const rejectOpinions = ref<ApprovalOpinion[]>([])

function onApproveAction(pass: boolean) {
  if (acting.value || !detail.value?.myTaskId) return
  actionPass.value = pass
  actionNote.value = ''
  actionOpen.value = true
  // 拉常用意见（按当前单业务类型定位应用），失败不影响手工输入
  void Promise.all([
    fetchApprovalOpinions('APPROVE', detail.value?.bizType).catch(() => []),
    fetchApprovalOpinions('REJECT', detail.value?.bizType).catch(() => []),
  ]).then(([a, r]) => {
    approveOpinions.value = a
    rejectOpinions.value = r
  })
}
function pickOpinion(text: string) {
  actionNote.value = actionNote.value ? `${actionNote.value}；${text}` : text
}
function confirmAction() {
  const taskId = detail.value?.myTaskId
  if (!taskId || acting.value) return
  const note = actionNote.value.trim()
  if (!actionPass.value && !note) {
    uni.showToast({ title: '驳回需填写原因', icon: 'none' })
    return
  }
  acting.value = true
  void approveApprovalTask(taskId, actionPass.value, note).then(() => {
    actionOpen.value = false
    emit(EV_APPROVAL_CHANGED, instanceId.value)
    uni.showToast({ title: actionPass.value ? '已通过' : '已驳回', icon: 'none' })
    setTimeout(() => uni.navigateBack(), 600)
  }).catch((e) => {
    uni.showToast({ title: (e as Error)?.message || '操作失败', icon: 'none' })
  }).finally(() => { acting.value = false })
}
function onApprove() { onApproveAction(true) }
function onReject() { onApproveAction(false) }

onUnmounted(() => { detail.value = null; ctx.value = null })

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding: 20rpx 24rpx 28rpx; }
.page-with-footer { padding-bottom: calc(140rpx + env(safe-area-inset-bottom)); }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 70vh; text-align: center; padding: 40rpx 24rpx;
  font-size: 26rpx; color:var(--text-5); gap: 20rpx;
}
.error { color:var(--danger); }
.retry { color:var(--primary); text-decoration: underline; }

.hero {
  background:var(--bg-card); border-radius:20rpx; padding: 28rpx; margin-bottom: 20rpx;
  box-shadow: 0 4rpx 16rpx rgba(0,0,0,0.03);
}
.hero-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 20rpx; }
.hero-title { flex: 1; font-size: 34rpx; font-weight: 600; color:var(--text-1); line-height: 1.4; }
.status { font-size: 22rpx; padding: 6rpx 16rpx; border-radius:20rpx; color:var(--fg-success); background:var(--tint-success); white-space: nowrap; }
.status.s2 { color:var(--danger); background:var(--tint-danger); }
.status.s3, .status.s4 { color:var(--text-4); background:var(--bg-fill); }
.hero-meta { display: flex; flex-direction: column; gap: 8rpx; margin-top: 18rpx; }
.hero-meta text { font-size: 22rpx; color:var(--text-5); word-break: break-all; }

.card {
  background:var(--bg-card); border-radius:20rpx; padding: 24rpx 28rpx; margin-bottom: 20rpx;
  box-shadow: 0 4rpx 16rpx rgba(0,0,0,0.03);
}
.card-title { font-size: 28rpx; font-weight: 600; color:var(--text-1); margin-bottom: 8rpx; }
.field { display: flex; align-items: center; padding: 18rpx 0; border-bottom:2rpx solid var(--line); gap: 20rpx; }
.field:last-child { border-bottom:none; }
.field-label { flex: 0 0 180rpx; flex-shrink: 0; font-size: 26rpx; color:var(--text-5); line-height: 1.5; }
.field-value { flex: 1; min-width: 0; font-size: 26rpx; color:var(--text-2); line-height: 1.5; word-break: break-all; text-align: right; }
.field-values { flex: 1; min-width: 0; display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 10rpx; }
.attachment-link { flex: 0 1 auto; color:var(--primary); text-decoration: underline; }
.field.field-wide { flex-direction: column; align-items: stretch; gap: 8rpx; }
.field.field-wide .field-label { flex: none; }
.field.field-wide .field-value { width: 100%; text-align: left; }
.empty-card { font-size: 24rpx; color:var(--text-5); text-align: center; }

.table-scroll { width: 100%; }
.table { display: flex; flex-direction: column; min-width: 100%; }
.tr { display: flex; border-bottom:2rpx solid var(--line); }
.th { background:var(--bg-soft); }
.td { flex: 1; min-width: 180rpx; padding: 14rpx 12rpx; font-size: 24rpx; color:var(--text-2); word-break: break-all; }
.th .td { color:var(--text-4); font-weight: 600; }

.task-group {
  border-left:6rpx solid var(--tint-brand); padding-left: 20rpx; margin: 20rpx 0 0;
}
.group-head { display: flex; align-items: center; flex-wrap: wrap; gap: 12rpx; margin-bottom: 12rpx; }
.group-name { font-size: 26rpx; font-weight: 600; color:var(--text-1); }
.tag { font-size: 20rpx; padding: 4rpx 12rpx; border-radius:20rpx; background:var(--tint-brand); color:var(--primary); }
.tag.branch { background:var(--tint-purple); color:var(--fg-purple); }
.tag.wait { background:var(--tint-warn); color:var(--fg-warn); }
.tag.delegate { background:var(--tint-purple); color:var(--fg-purple); margin-left: 10rpx; }
.task { background:var(--bg-soft); border-radius:12rpx; padding: 20rpx 24rpx; margin-bottom: 12rpx; }
.task-top { display: flex; align-items: center; gap: 16rpx; }
.who { border-radius:50%; overflow:hidden; }
.who-main { flex: 1; min-width: 0; }
.name { font-size: 26rpx; color:var(--text-1); }
.meta { display: flex; align-items: center; gap: 16rpx; margin-top: 6rpx; }
.task-state { font-size: 22rpx; color:var(--fg-success); }
.time { font-size: 22rpx; color:var(--text-5); }
.opinion { display: block; font-size: 24rpx; color:var(--text-4); margin-top: 12rpx; line-height: 1.5; }

.footer {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 20;
  background:var(--bg-card); box-shadow: 0 -4rpx 16rpx rgba(0,0,0,0.06);
  padding: 16rpx 28rpx calc(16rpx + env(safe-area-inset-bottom));
  display: flex; justify-content: flex-end; gap: 20rpx;
}
.btn { padding: 0 32rpx; height: 88rpx; font-size: 28rpx; font-weight: 600; color:var(--on-accent); background:var(--primary); border-radius:var(--radius-btn);  display: flex; align-items: center; justify-content: center; }
.btn.primary { background:var(--primary); }
.btn.ghost { background:var(--bg-card); color:var(--danger); border:2rpx solid var(--danger); }
.btn.danger { background:var(--danger); }
.btn.disabled { opacity: 0.6; }

.act-mask { position:fixed; inset:0; background:rgba(0,0,0,.5); z-index:300; display:flex; align-items:center; justify-content:center; }
.act-panel { width:600rpx; background:var(--bg-card); border-radius:24rpx; padding:32rpx; }
.act-title { font-size:28rpx; font-weight:600; color:var(--text-1); text-align:center; margin-bottom:24rpx; }
.act-hint { font-size:24rpx; color:var(--text-5); }
.act-hint-row { display:flex; align-items:center; justify-content:space-between; }
.act-manage { font-size:24rpx; color:var(--primary); padding-left:16rpx; }
.act-chips { display:flex; flex-wrap:wrap; gap:12rpx; margin:14rpx 0 20rpx; }
.act-chip { font-size:24rpx; color:var(--primary); background:var(--tint-brand); padding:10rpx 20rpx; border-radius:24rpx; }
.act-empty { font-size:24rpx; color:var(--text-5); }
.act-textarea { width:100%; box-sizing:border-box; height:160rpx; padding:18rpx 20rpx; background:var(--bg-soft); border:1rpx solid var(--line); border-radius:12rpx; font-size:26rpx; color:var(--text-1); }
.act-actions { display:flex; justify-content:flex-end; gap:20rpx; margin-top:24rpx; }
.act-btn { padding:16rpx 48rpx; font-size:26rpx; border-radius:20rpx; }
.act-btn.cancel { color:var(--text-2); background:var(--bg-soft); }
.act-btn.ok { color:var(--on-accent); background:var(--primary); }
.act-btn.disabled { opacity:0.6; }
</style>
