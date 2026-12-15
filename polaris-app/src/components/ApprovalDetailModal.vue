<template>
  <view v-if="visible" class="mask" @tap="onClose">
    <view class="modal" @tap.stop>
      <view class="modal-head">
        <text class="modal-title">审批详情</text>
        <text class="modal-close" @tap="onClose">×</text>
      </view>

      <scroll-view class="modal-body" scroll-y>
        <view v-if="loading" class="state">加载中…</view>
        <view v-else-if="error" class="state error">{{ error }}</view>
        <template v-else-if="detail">
          <view class="section-title">基本信息</view>
          <view class="kv"><text class="k">标题</text><text class="v">{{ detail.title || '—' }}</text></view>
          <view class="kv"><text class="k">审批单号</text><text class="v">{{ detail.id }}</text></view>
          <view class="kv"><text class="k">业务单号</text><text class="v">{{ detail.bizNo || detail.bizId || '—' }}</text></view>
          <view class="kv"><text class="k">发起人</text><text class="v">{{ detail.applicantName || '—' }}</text></view>
          <view class="kv"><text class="k">状态</text><text class="v">{{ detail.statusName || statusText(detail.status) }}</text></view>
          <view v-if="detail.totalStep" class="kv">
            <text class="k">当前节点</text><text class="v">第 {{ detail.currentStep || 1 }} / {{ detail.totalStep }} 步</text>
          </view>
          <view v-if="detail.createdAt" class="kv"><text class="k">发起时间</text><text class="v">{{ detail.createdAt }}</text></view>

          <view class="section-title">审批进度</view>
          <view v-if="!taskRows.length" class="state small">暂无审批记录</view>
          <view v-for="(row, i) in taskRows" :key="i" class="task">
            <view class="task-top">
              <text class="task-name">{{ row.name }}</text>
              <text class="task-state">{{ row.state }}</text>
            </view>
            <text v-if="row.approver" class="task-line">审批人：{{ row.approver }}</text>
            <text v-if="row.opinion" class="task-line">意见：{{ row.opinion }}</text>
            <text v-if="row.time" class="task-line">时间：{{ row.time }}</text>
          </view>

          <view class="section-title">表单快照</view>
          <view v-if="!formRows.length" class="state small">暂无表单信息</view>
          <view v-for="row in formRows" :key="row.label" class="kv">
            <text class="k">{{ row.label }}</text><text class="v">{{ row.value }}</text>
          </view>
        </template>
      </scroll-view>

      <view class="modal-foot">
        <text v-if="canWithdraw" class="btn danger" @tap="onWithdraw">撤回申请</text>
        <text class="btn" @tap="onClose">关闭</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  fetchApprovalContext,
  fetchApprovalDetail,
  type ApprovalContext,
  type ApprovalInstance,
} from '@/services/business-api'

const props = defineProps<{
  visible: boolean
  instanceId: string
  canWithdraw?: boolean
}>()
const emit = defineEmits<{ close: []; withdraw: [] }>()

const detail = ref<ApprovalInstance | null>(null)
const context = ref<ApprovalContext | null>(null)
const loading = ref(false)
const error = ref('')

const APPROVAL_STATE: Record<number, string> = {
  0: '审批中', 1: '已通过', 2: '已驳回', 3: '已撤回', 4: '已终止',
}
function statusText(v?: number): string {
  return v === undefined ? '—' : (APPROVAL_STATE[v] || `状态${v}`)
}

const taskRows = computed(() => {
  const tasks = detail.value?.tasks || []
  if (tasks.length) {
    return tasks.map((t) => ({
      name: t.stepName || `第 ${t.stepSeq} 步`,
      state: t.statusName || statusText(t.status),
      approver: t.delegateOwnerName ? `${t.approverName}（${t.delegateOwnerName} 代）` : t.approverName,
      opinion: t.opinion || '',
      time: (t.actedAt || '').slice(0, 16).replace('T', ' '),
    }))
  }
  return (detail.value?.steps || []).map((s) => ({
    name: s.name || `第 ${s.seq} 步`,
    state: { DONE: '已完成', CURRENT: '审批中', TODO: '待处理', SKIPPED: '已跳过' }[s.state] || s.state,
    approver: '',
    opinion: s.conditionDesc || '',
    time: '',
  }))
})

function textOf(v: unknown): string {
  if (v === null || v === undefined) return ''
  if (Array.isArray(v)) return v.map(textOf).filter(Boolean).join('、')
  if (typeof v === 'object') return JSON.stringify(v)
  return String(v)
}

const formRows = computed(() => {
  const ctx = context.value
  const values = ctx?.values || detail.value?.formData || {}
  const labels = ctx?.labels || {}
  return Object.keys(values).map((key) => ({
    label: labels[key] || key,
    value: textOf(values[key]),
  }))
})

async function load() {
  detail.value = null
  context.value = null
  error.value = ''
  if (!props.visible || !props.instanceId) return
  loading.value = true
  try {
    const [d, c] = await Promise.all([
      fetchApprovalDetail(props.instanceId),
      fetchApprovalContext(props.instanceId),
    ])
    detail.value = d
    context.value = c
  } catch (e) {
    error.value = (e as Error)?.message || '审批详情加载失败'
  } finally {
    loading.value = false
  }
}

watch(() => [props.visible, props.instanceId], load, { immediate: true })

function onClose() {
  emit('close')
}
function onWithdraw() {
  emit('withdraw')
}
</script>

<style scoped>
.mask {
  position: fixed; left: 0; top: 0; right: 0; bottom: 0;
  background: rgba(17, 24, 39, 0.45);
  display: flex; align-items: center; justify-content: center;
  z-index: 1100;
}
.modal {
  width: 90%; max-height: 82vh; background: #fff; border-radius: 20rpx;
  display: flex; flex-direction: column; overflow: hidden;
}
.modal-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 26rpx 32rpx; border-bottom: 2rpx solid #eef0f4;
}
.modal-title { font-size: 30rpx; font-weight: 600; color: #111827; }
.modal-close { font-size: 44rpx; color: #9ca3af; line-height: 1; }
.modal-body { padding: 8rpx 32rpx 20rpx; max-height: 58vh; }
.section-title {
  font-size: 24rpx; font-weight: 600; color: #2f54eb;
  padding: 24rpx 0 6rpx;
}
.kv { display: flex; padding: 16rpx 0; border-bottom: 2rpx solid #f5f6f8; }
.kv:last-child { border-bottom: none; }
.k { width: 180rpx; flex-shrink: 0; font-size: 25rpx; color: #9ca3af; }
.v { flex: 1; font-size: 25rpx; color: #374151; line-height: 1.5; word-break: break-all; }
.task {
  background: #f8f9fb; border-radius: 12rpx; padding: 18rpx 20rpx; margin: 12rpx 0;
}
.task-top { display: flex; justify-content: space-between; align-items: center; }
.task-name { font-size: 26rpx; font-weight: 600; color: #111827; }
.task-state { font-size: 22rpx; color: #2f54eb; }
.task-line { display: block; font-size: 23rpx; color: #6b7280; margin-top: 8rpx; line-height: 1.5; }
.state { text-align: center; padding: 56rpx 0; font-size: 26rpx; color: #9ca3af; }
.state.small { padding: 20rpx 0; font-size: 23rpx; }
.error { color: #cf1322; }
.modal-foot {
  display: flex; align-items: center; justify-content: flex-end; gap: 16rpx;
  padding: 20rpx 32rpx 28rpx; border-top: 2rpx solid #eef0f4;
}
.btn {
  padding: 14rpx 40rpx; font-size: 26rpx; color: #fff;
  background: #2f54eb; border-radius: 32rpx;
}
.btn.danger { background: #cf1322; }
</style>
