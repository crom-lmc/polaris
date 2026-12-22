<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="记录详情" />
    <TicketDetailPanel v-if="isTicket && record" :id="record.id" />
    <view v-else-if="!record" class="state">
      <text>记录已失效，请返回列表重新打开</text>
    </view>
    <template v-else>
      <view class="hero">
        <view class="hero-top">
          <text class="hero-title">{{ record.title }}</text>
          <text class="status">{{ displayStatus(featureCode, record.status) }}</text>
        </view>
        <view class="hero-meta">
          <text v-if="record.no">{{ record.no }}</text>
          <text v-if="record.time">{{ record.time }} 提交</text>
        </view>
      </view>

      <view class="card">
        <view class="card-title">基本信息</view>
        <view v-for="row in rows" :key="row.label" class="field">
          <text class="k">{{ row.label }}</text>
          <text class="v">{{ row.value || '—' }}</text>
        </view>
      </view>

      <view v-if="attachments.length" class="card">
        <view class="card-title">附件（{{ attachments.length }}）</view>
        <view
          v-for="(att, i) in attachments"
          :key="att.fileId || i"
          class="field attach-field"
          @tap="onAttachment(att)"
        >
          <text class="k">附件 {{ i + 1 }}</text>
          <text class="v attach-name">{{ att.name }}</text>
        </view>
      </view>
    </template>

    <view v-if="record && footerVisible && !isTicket" class="footer">
      <text v-if="record.draft" class="btn ghost" @tap="onDelete">删除</text>
      <text v-if="canReturn" class="btn primary" :class="{ disabled: acting }" @tap="onReturn">归还资产</text>
      <text v-if="canWithdraw" class="btn danger" :class="{ disabled: acting }" @tap="onWithdraw">撤回审批</text>
      <text v-if="record.approvalInstanceId" class="btn primary" @tap="onApproval">查看审批</text>
      <text v-if="canEdit" class="btn primary" @tap="onEdit">编辑</text>
    </view>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { computed, onUnmounted, ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import TicketDetailPanel from '@/components/TicketDetailPanel.vue'
import { findFeature, optionsOf } from '@/services/features'
import { getRecord, removeRecord } from '@/services/record-store'
import {
  displayStatus, deleteFeatureRecord, withdrawApproval, isEditableRecord,
  fetchRecordAttachments, returnAssetUse, type RecordAttachment,
} from '@/services/business-api'
import { combineDateTimeRows, isWideField, type ValueRow } from '@/services/approval-render'
import { downloadAttachment } from '@/shared/attachment-download'
import { emit, EV_APPROVAL_CHANGED } from '@/shared/bus'
import type { FeatureRecord } from '@/services/demo-features'

const recordId = ref('')
const record = ref<(FeatureRecord & { featureCode?: string }) | null>(null)
const acting = ref(false)

onLoad((options) => {
  recordId.value = (options?.id as string) || ''
  record.value = getRecord(recordId.value) || null
  if (record.value?.title) uni.setNavigationBarTitle({ title: '记录详情' })
  void loadAttachments()
})

const attachments = ref<RecordAttachment[]>([])
async function loadAttachments() {
  const r = record.value
  if (!r) return
  attachments.value = await fetchRecordAttachments(featureCode.value, r.id, r.approvalInstanceId)
}

function onAttachment(att: RecordAttachment) {
  downloadAttachment(att.url, att.name)
}

const featureCode = computed(() => record.value?.featureCode || '')
/** 工单走专用详情组件（工单信息 + 处理记录对话 + 消息/附件/评价/关单） */
const isTicket = computed(() => featureCode.value === 'ticket')
const feature = computed(() => findFeature(featureCode.value))
/** 领用单已领用状态可归还（业务特有操作，放到详情页底部） */
const isAssetUse = computed(() => featureCode.value === 'asset-use')
const canReturn = computed(() => isAssetUse.value && record.value?.rawStatus === 'IN_USE')
const canWithdraw = computed(() => !!record.value?.approvalInstanceId && record.value?.approvalStatus === 0)
const canEdit = computed(() => {
  const r = record.value
  return !!r && isEditableRecord(featureCode.value, r.rawStatus, r.draft)
})
const footerVisible = computed(() => !!record.value && (
  canEdit.value || canWithdraw.value || canReturn.value || !!record.value.approvalInstanceId
))

const rows = computed(() => {
  const r = record.value
  if (!r) return [] as Array<ValueRow>
  const out: Array<ValueRow> = [
    { key: 'category', label: '类型', value: r.categoryName, wide: false },
    { key: 'status', label: '状态', value: displayStatus(featureCode.value, r.status), wide: false },
    { key: 'time', label: '提交时间', value: r.time, wide: false },
  ]
  const def = feature.value
  if (def && def.fields.length) {
    for (const field of def.fields) {
      const raw = r.values[field.key] || ''
      const label = field.type === 'select'
        ? (optionsOf(field).find((o) => o.value === raw)?.label || raw)
        : raw
      out.push({
        key: field.key,
        label: field.label,
        value: label,
        wide: field.type === 'textarea' || isWideField({ key: field.key }),
      })
    }
  } else {
    // 自定义面板类功能（如领用单）无静态 fields，直接展示 values（key 即中文字段名）
    for (const [key, value] of Object.entries(r.values || {})) {
      out.push({ key, label: key, value, wide: isWideField({ key }) })
    }
  }
  return combineDateTimeRows(out)
})

function onApproval() {
  const id = record.value?.approvalInstanceId
  if (id) uni.navigateTo({ url: `/pages/approval-detail/index?id=${encodeURIComponent(id)}` })
}

function onEdit() {
  const r = record.value
  if (!r) return
  // 离职含交接人/交接项动态列表，走专用面板回填；其余走通用编辑页
  if (featureCode.value === 'resign') {
    uni.navigateTo({ url: `/pages/feature/index?code=resign&editId=${encodeURIComponent(r.id)}` })
    return
  }
  uni.navigateTo({ url: `/pages/record-edit/index?id=${encodeURIComponent(r.id)}` })
}

function onDelete() {
  const r = record.value
  if (acting.value || !r?.draft) return
  uni.showModal({
    title: '删除草稿', content: '删除后不可恢复，确认删除？',
    success: (res) => {
      if (!res.confirm) return
      acting.value = true
      void deleteFeatureRecord(featureCode.value, r.id).then(() => {
        removeRecord(r.id)
        emit(EV_APPROVAL_CHANGED, r.id)
        uni.showToast({ title: '已删除', icon: 'none' })
        setTimeout(() => uni.navigateBack(), 600)
      }).catch((e) => {
        uni.showToast({ title: (e as Error)?.message || '删除失败', icon: 'none' })
      }).finally(() => { acting.value = false })
    },
  })
}

function onWithdraw() {
  const r = record.value
  if (acting.value || !r?.approvalInstanceId) return
  uni.showModal({
    title: '撤回审批', content: '撤回后审批流程终止，确认继续？',
    success: (res) => {
      if (!res.confirm) return
      acting.value = true
      void withdrawApproval(r.approvalInstanceId as string).then(() => {
        emit(EV_APPROVAL_CHANGED, r.approvalInstanceId as string)
        uni.showToast({ title: '已撤回', icon: 'none' })
        setTimeout(() => uni.navigateBack(), 600)
      }).catch((e) => {
        uni.showToast({ title: (e as Error)?.message || '撤回失败', icon: 'none' })
      }).finally(() => { acting.value = false })
    },
  })
}

function onReturn() {
  const r = record.value
  if (acting.value || !r || !canReturn.value) return
  uni.showModal({
    title: '归还资产', content: '确认已将该资产归还？',
    success: (res) => {
      if (!res.confirm) return
      acting.value = true
      void returnAssetUse(r.id).then(() => {
        emit(EV_APPROVAL_CHANGED, r.id)
        uni.showToast({ title: '已归还', icon: 'success' })
        setTimeout(() => uni.navigateBack(), 600)
      }).catch((e) => {
        uni.showToast({ title: (e as Error)?.message || '归还失败', icon: 'none' })
      }).finally(() => { acting.value = false })
    },
  })
}

onUnmounted(() => { record.value = null })

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: calc(140rpx + env(safe-area-inset-bottom)); }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 70vh; text-align: center; padding: 40rpx;
  font-size: 26rpx; color:var(--text-5);
}
.hero { background:var(--bg-card); padding: 28rpx; }
.hero-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 20rpx; }
.hero-title { flex: 1; font-size: 34rpx; font-weight: 600; color:var(--text-1); line-height: 1.4; }
.status { flex: 0 0 auto; font-size: 22rpx; color:var(--fg-success); background:rgba(19,168,168,0.1); padding: 6rpx 16rpx; border-radius:20rpx; }
.hero-meta { margin-top: 16rpx; display: flex; flex-direction: column; gap: 8rpx; }
.hero-meta text { font-size: 22rpx; color:var(--text-5); }
.card { background:var(--bg-card); margin-top: 20rpx; padding: 8rpx 28rpx 20rpx; }
.card-title { font-size: 28rpx; font-weight: 600; color:var(--text-1); padding: 20rpx 0; }
.field { display: flex; align-items: center; gap: 20rpx; padding: 18rpx 0; border-bottom:2rpx solid var(--line); }
.field:last-child { border-bottom:none; }
.attach-field:active { background:var(--bg-page); }
.attach-name { color:var(--primary); text-decoration: underline; }
.k { flex: 0 0 180rpx; flex-shrink: 0; font-size: 26rpx; color:var(--text-5); line-height: 1.5; }
.v { flex: 1; min-width: 0; font-size: 26rpx; color:var(--text-2); line-height: 1.5; word-break: break-all; text-align: right; }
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
</style>
