<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="选择时段" />
    <view class="hero">
      <text class="hero-title">{{ roomName || '选择时段' }}</text>
      <text class="hero-sub">{{ date }} · 30 分钟一格</text>
    </view>

    <view v-if="loading" class="state">加载中…</view>
    <view v-else-if="error" class="state error">
      <text>{{ error }}</text>
      <text class="retry" @tap="load">重试</text>
    </view>

    <template v-else>
      <view class="tip">点开始时间，再点更晚的空闲时间确定结束</view>
      <scroll-view class="slot-list" scroll-y>
        <view
          v-for="s in slots" :key="s.start"
          class="slot-row" :class="[s.state, { chosen: isPicked(s, range) }]"
          @tap="onPick(s)"
        >
          <text class="dot" />
          <text class="time">{{ s.start }}</text>
          <text class="label">{{ slotLabel(s) }}</text>
        </view>
      </scroll-view>

      <view v-if="bannedUntil" class="alert">爽约限制期内（{{ bannedUntil }} 前）不可预约</view>
    </template>

    <view class="footer">
      <text class="picked">已选 {{ range ? `${range.start}–${range.end}` : '—' }}</text>
      <view
        class="btn" :class="{ disabled: !range || !!bannedUntil }"
        @tap="goForm"
      >去预定</view>
    </view>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import {
  fetchBookingConfig, fetchSchedule, pickRange,
  type Slot,
} from '@/services/meeting-api'
import { isPicked, slotLabel, workSlots } from '@/services/booking-utils'

const roomId = ref('')
const roomName = ref('')
const date = ref('')
const city = ref('')
const loading = ref(false)
const error = ref('')
const slots = ref<Slot[]>([])
const range = ref<{ start: string; end: string } | null>(null)
const bannedUntil = ref('')

onLoad((options) => {
  roomId.value = (options?.roomId as string) || ''
  roomName.value = decode((options?.roomName as string) || '')
  date.value = (options?.date as string) || ''
  city.value = decode((options?.city as string) || '')
  void load()
})

function decode(s: string): string {
  try { return decodeURIComponent(s) } catch { return s }
}

async function load() {
  if (!roomId.value || !date.value) {
    error.value = '缺少会议室或日期参数'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const [schedule, config] = await Promise.all([
      fetchSchedule({ date: date.value, city: city.value || undefined, roomId: roomId.value }),
      fetchBookingConfig().catch(() => null),
    ])
    const room = schedule.rooms.find((r) => r.roomId === roomId.value) || schedule.rooms[0]
    slots.value = room ? workSlots(room.slots) : []
    if (config?.bannedUntil) bannedUntil.value = String(config.bannedUntil).slice(0, 16).replace('T', ' ')
  } catch (e) {
    error.value = (e as Error)?.message || '加载档期失败'
  } finally {
    loading.value = false
  }
}

function onPick(cell: Slot) {
  const next = pickRange(slots.value, range.value || undefined, cell)
  if (next) range.value = next
  else if (cell.state === 'FREE') range.value = { start: cell.start, end: cell.end }
}

function goForm() {
  if (!range.value || bannedUntil.value || !roomId.value) return
  const q = [
    `roomId=${encodeURIComponent(roomId.value)}`,
    `roomName=${encodeURIComponent(roomName.value)}`,
    `date=${encodeURIComponent(date.value)}`,
    `start=${encodeURIComponent(range.value.start)}`,
    `end=${encodeURIComponent(range.value.end)}`,
    `city=${encodeURIComponent(city.value)}`,
  ].join('&')
  uni.navigateTo({ url: `/pages/booking-form/index?${q}` })
}

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: calc(140rpx + env(safe-area-inset-bottom)); }
.hero { background:var(--bg-card); padding: 28rpx; }
.hero-title { display: block; font-size: 34rpx; font-weight: 600; color:var(--text-1); }
.hero-sub { display: block; margin-top: 8rpx; font-size: 22rpx; color:var(--text-5); }
.tip { font-size: 22rpx; color:var(--text-5); padding: 20rpx 28rpx 8rpx; }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 70vh; text-align: center; padding: 40rpx 24rpx;
  font-size: 26rpx; color:var(--text-5); gap: 20rpx;
}
.error { color:var(--danger); }
.retry { color:var(--primary); text-decoration: underline; }

.slot-list { height: calc(100vh - 380rpx); padding: 0 28rpx; }
.slot-row {
  display: flex; align-items: center; gap: 16rpx; padding: 20rpx 4rpx;
  border-bottom:2rpx solid var(--line); font-size: 26rpx;
}
.slot-row.FREE { color:var(--text-1); }
.slot-row:not(.FREE):not(.chosen) { color:var(--text-5); }
.slot-row.chosen { background:rgba(19,168,168,0.08); }
.slot-row.chosen .time { color:var(--fg-success); font-weight: 600; }
.dot { width: 14rpx; height: 14rpx; border-radius:50%; background:var(--slot-disabled); flex: 0 0 auto; }
.slot-row.FREE .dot { background:var(--fg-success); }
.slot-row.MINE .dot { background:var(--fg-success); }
.slot-row.OTHERS .dot { background:var(--fg-brand); }
.time { width: 96rpx; flex: 0 0 auto; }
.label { flex: 1; text-align: right; padding-right: 20rpx; font-size: 22rpx; color:var(--text-5); overflow: hidden; white-space: nowrap; }
.alert { margin: 12rpx 28rpx; padding: 14rpx 18rpx; font-size: 22rpx; color:var(--danger); background:var(--tint-danger); border-radius:10rpx; }

.footer {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 20;
  background:var(--bg-card); box-shadow: 0 -4rpx 16rpx rgba(0,0,0,0.06);
  padding: 16rpx 28rpx calc(16rpx + env(safe-area-inset-bottom));
  display: flex; align-items: center; gap: 24rpx;
}
.picked { flex: 1; font-size: 24rpx; color:var(--text-4); }
.btn { padding: 0 32rpx; height: 88rpx; font-size: 28rpx; color:var(--on-accent); background:var(--primary); border-radius:var(--radius-btn); font-weight: 600;  display: flex; align-items: center; justify-content: center; }
.btn.disabled { opacity: 0.5; }
</style>
