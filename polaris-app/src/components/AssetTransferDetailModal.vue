<template>
  <view v-if="visible && row" class="td-mask" @tap="close">
    <view class="td-sheet" @tap.stop>
      <view class="td-head">
        <text class="td-title">调拨单详情</text>
        <text class="td-close" @tap.stop="close">×</text>
      </view>

      <scroll-view scroll-y class="td-body">
        <view class="td-hero">
          <text class="td-hero-name">{{ row.assetName || '资产调拨' }}</text>
          <text class="td-badge">{{ statusName(row.status) }}</text>
        </view>

        <view class="td-card">
          <view v-for="f in rows" :key="f.label" class="td-field">
            <text class="td-k">{{ f.label }}</text>
            <text class="td-v">{{ f.value || '—' }}</text>
          </view>
        </view>

        <view v-if="canWithdraw" class="td-tip">该调拨单尚未被接收，你可以撤回，撤回后资产恢复原状。</view>
      </scroll-view>

      <view class="td-footer">
        <text class="td-btn ghost" @tap.stop="close">关闭</text>
        <text v-if="canWithdraw" class="td-btn danger" :class="{ disabled: withdrawing }" @tap.stop="doWithdraw">
          {{ withdrawing ? '撤回中…' : '撤回调拨' }}
        </text>
        <text v-if="canConfirm" class="td-btn primary" :class="{ disabled: confirming }" @tap.stop="doConfirm">
          {{ confirming ? '接收中…' : '确认接收' }}
        </text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  ASSET_TRANSFER_STATUS_NAMES,
  withdrawAssetTransfer,
  confirmAssetTransfer,
  type AssetTransferVO,
} from '@/services/business-api'

const props = withDefaults(defineProps<{
  visible: boolean
  row: AssetTransferVO | null
  /** 当前页签：out=我调出的（可撤回），in=待我接收（可确认） */
  scope?: 'out' | 'in'
  /** 当前用户名（姓名/登录名），用于判断是否本人操作 */
  myNames?: string[]
}>(), { scope: 'out', myNames: () => [] })

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'done'): void
}>()

const withdrawing = ref(false)
const confirming = ref(false)

const rows = computed(() => {
  const r = props.row
  if (!r) return [] as Array<{ label: string; value: string }>
  return [
    { label: '调拨单号', value: r.no || '' },
    { label: '资产编号', value: r.cardNo || '' },
    { label: '资产名称', value: r.assetName || '' },
    { label: '调拨日期', value: r.transferDate || '' },
    { label: '原保管人', value: r.fromCustodian || '' },
    { label: '原部门', value: r.fromDept || '' },
    { label: '接收人', value: r.custodian || '' },
    { label: '接收部门', value: r.toDept || '' },
    { label: '所属组织', value: r.orgName || '' },
    { label: '创建时间', value: (r.createdAt || '').replace('T', ' ').slice(0, 19) },
  ]
})

function statusName(code?: string): string {
  return (code && ASSET_TRANSFER_STATUS_NAMES[code]) || code || '—'
}

function isMine(name?: string): boolean {
  if (!name) return false
  // 账号名拿不到时按页签语义兜底：「我调出的」列表里的单据必属当前用户调出，服务端仍会二次校验身份。
  if (!props.myNames.length) return true
  const who = String(name).trim().toLowerCase()
  return props.myNames.some((n) => String(n || '').trim().toLowerCase() === who)
}

/** 仅「我调出的」页签 + 待接收 + 原保管人是我，才显示撤回。 */
const canWithdraw = computed(() =>
  props.scope === 'out' && props.row?.status === 'WAITING' && isMine(props.row.fromCustodian),
)
/** 仅「待我接收」页签 + 待接收 + 接收人是我，才显示确认接收。 */
const canConfirm = computed(() =>
  props.scope === 'in' && props.row?.status === 'WAITING' && isMine(props.row.custodian),
)

function close() {
  emit('close')
}

async function doWithdraw() {
  if (withdrawing.value || !props.row) return
  withdrawing.value = true
  try {
    await withdrawAssetTransfer(props.row.id)
    uni.showToast({ title: '已撤回，资产已恢复原状', icon: 'success' })
    emit('done')
    close()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '撤回失败', icon: 'none' })
  } finally {
    withdrawing.value = false
  }
}

async function doConfirm() {
  if (confirming.value || !props.row) return
  confirming.value = true
  try {
    await confirmAssetTransfer(props.row.id)
    uni.showToast({ title: '已确认接收', icon: 'success' })
    emit('done')
    close()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '确认失败', icon: 'none' })
  } finally {
    confirming.value = false
  }
}
</script>

<style scoped>
.td-mask { position: fixed; inset: 0; z-index: 100; background:rgba(0,0,0,0.45); display: flex; align-items: flex-end; }
.td-sheet { width: 100%; max-height: 86vh; background:var(--bg-card); border-radius:28rpx 28rpx 0 0; display: flex; flex-direction: column; padding-bottom: calc(20rpx + env(safe-area-inset-bottom)); }
.td-head { display: flex; align-items: center; justify-content: space-between; padding: 28rpx 32rpx 20rpx; border-bottom:2rpx solid var(--line); }
.td-title { font-size: 34rpx; font-weight: 600; color:var(--text-1); }
.td-close { font-size: 44rpx; color:var(--text-5); line-height: 1; padding: 0 8rpx; }
.td-body { padding: 0 32rpx 12rpx; }
.td-hero { display: flex; align-items: center; justify-content: space-between; gap: 16rpx; padding: 28rpx 0 16rpx; }
.td-hero-name { font-size: 34rpx; font-weight: 600; color:var(--text-1); flex: 1; }
.td-badge { font-size: 22rpx; color:var(--primary); background:var(--tint-brand); padding: 8rpx 18rpx; border-radius:20rpx; }
.td-card { background:var(--bg-soft); border-radius:20rpx; padding: 8rpx 24rpx; }
.td-field { display: flex; align-items: flex-start; gap: 20rpx; padding: 18rpx 0; border-bottom:2rpx solid var(--line); }
.td-field:last-child { border-bottom:none; }
.td-k { flex: 0 0 170rpx; font-size: 26rpx; color:var(--text-5); }
.td-v { flex: 1; min-width: 0; font-size: 26rpx; color:var(--text-2); text-align: right; word-break: break-all; }
.td-tip { margin-top: 20rpx; font-size: 24rpx; color:var(--primary); line-height: 1.6; background:var(--tint-brand); padding: 20rpx 24rpx; border-radius:12rpx; }
.td-footer { display: flex; justify-content: flex-end; gap: 16rpx; padding: 20rpx 32rpx 0; }
.td-btn { padding: 0 32rpx; height: 88rpx; font-size: 28rpx; font-weight: 600; border-radius:var(--radius-btn); text-align: center;  display: flex; align-items: center; justify-content: center; }
.td-btn.ghost { color:var(--text-4); background:var(--bg-card); border:2rpx solid var(--line); }
.td-btn.primary { color:var(--on-accent); background:var(--primary); }
.td-btn.danger { color:var(--on-accent); background:var(--danger); }
.td-btn.disabled { opacity: .6; }
</style>
