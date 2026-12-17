<template>
  <view class="page">
    <view class="sticky-head">
      <view class="today">
        <text class="today-label">今日考勤 · {{ snapshot.date || '—' }}</text>
        <view class="clocks">
          <view class="clock">
            <text class="clock-label">上班打卡</text>
            <text class="clock-value">{{ snapshot.clockIn || '--' }}</text>
            <text v-if="snapshot.clockIn && snapshot.clockIn !== '--'" class="clock-tag">已打卡</text>
          </view>
          <view class="clock">
            <text class="clock-label">下班打卡</text>
            <text class="clock-value" :class="{ pending: !snapshot.clockOut || snapshot.clockOut === '--' }">{{ snapshot.clockOut || '--:--' }}</text>
            <text v-if="snapshot.clockOut && snapshot.clockOut !== '--'" class="clock-tag">已打卡</text>
          </view>
        </view>
      </view>

      <view v-if="snapshot.exceptionCount > 0" class="notice">
        <text class="notice-mark">!</text>
        <text class="notice-text">本月有 {{ snapshot.exceptionCount }} 条考勤异常，请尽快处理！</text>
      </view>
    </view>

    <view v-if="loading" class="state">加载中…</view>
    <view v-else-if="error" class="state error">{{ error }} · <text class="retry" @tap="load">重试</text></view>
    <view v-else class="section">
      <view class="section-head">
        <text>本月记录</text>
        <picker mode="selector" :range="monthOptions" :value="monthIndex" @change="onMonthChange">
          <view class="month-picker">{{ selectedMonth }}<text class="month-arrow">▾</text></view>
        </picker>
      </view>
      <view v-if="recordsLoading" class="records-state">加载中…</view>
      <template v-else>
        <view v-if="!records.length" class="records-state">暂无考勤记录</view>
        <template v-else>
          <view class="table-head">
            <text class="col day">日期</text>
            <text class="col">上班</text>
            <text class="col">下班</text>
            <text class="col">时长</text>
            <text class="col status">状态</text>
          </view>
          <view v-for="row in records" :key="row.date" class="table-row">
            <text class="col day"><text class="day-line">{{ row.day }}</text><text class="day-line day-date">{{ row.date }}</text></text>
            <text class="col">{{ row.clockIn }}</text>
            <text class="col">{{ row.clockOut }}</text>
            <text class="col">{{ row.hours }}</text>
            <text class="col status" :class="{ warn: isWarnStatus(row.status) }">{{ row.status }}</text>
          </view>
        </template>
      </template>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { AttendanceDay, AttendanceSnapshot } from '@/services/demo-features'
import { currentMonth, fetchAttendanceRecords, fetchAttendanceSnapshot } from '@/services/business-api'

/** 初始值用空快照，避免接口返回前闪现演示数据；全部数据来自后端。 */
const emptySnapshot = (): AttendanceSnapshot => ({
  date: '', clockIn: '', clockOut: '', clockedOut: false, exceptionCount: 0, week: [],
})

function shiftMonth(month: string, delta: number): string {
  const [year, mm] = month.split('-').map(Number)
  const d = new Date(year, mm - 1 + delta, 1)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}

function isWarnStatus(status: string): boolean {
  return ['未到', '缺卡', '迟到', '早退', '异常'].includes(status)
}

const initialMonth = currentMonth()
const monthOptions = Array.from({ length: 12 }, (_, i) => shiftMonth(initialMonth, -i))
const selectedMonth = ref(initialMonth)
const monthIndex = computed(() => Math.max(0, monthOptions.indexOf(selectedMonth.value)))
const snapshot = ref<AttendanceSnapshot>(emptySnapshot())
const records = ref<AttendanceDay[]>([])
const loading = ref(true)
const recordsLoading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const next = await fetchAttendanceSnapshot()
    snapshot.value = next
    selectedMonth.value = initialMonth
    records.value = next.week
  } catch (e) {
    error.value = (e as Error)?.message || '考勤加载失败'
  } finally {
    loading.value = false
  }
}

async function loadRecords() {
  recordsLoading.value = true
  try {
    records.value = await fetchAttendanceRecords(selectedMonth.value)
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '考勤记录加载失败', icon: 'none' })
  } finally {
    recordsLoading.value = false
  }
}

function onMonthChange(e: { detail: { value: number } }) {
  const month = monthOptions[Number(e.detail.value)]
  if (!month || month === selectedMonth.value) return
  selectedMonth.value = month
  void loadRecords()
}

onMounted(() => {
  void load()
})
</script>

<style scoped>
.page { min-height: 100vh; box-sizing: border-box; background:var(--bg-page); padding-bottom: 28rpx; }
.sticky-head {
  position: sticky;
  top: var(--nav-total-height);
  z-index: 10;
  background:var(--bg-page);
  padding: 28rpx 0 24rpx;
}
.today {
  margin: 0 28rpx 28rpx; padding: 32rpx 28rpx; border-radius:20rpx;
  background:linear-gradient(135deg, #2f54eb 0%, #1d39c4 100%); color:#fff;
}
.today-label { font-size: 26rpx; opacity: 0.9; }
.clocks { display: flex; margin-top: 32rpx; }
.clock {
  flex: 1; display: flex; flex-direction: column; align-items: center;
}
.clock + .clock { border-left:2rpx solid rgba(255,255,255,0.24); }
.clock-label { font-size: 22rpx; opacity: 0.82; }
.clock-value { font-size: 48rpx; font-weight: 600; margin-top: 10rpx; }
.clock-value.pending { opacity: 0.6; }
.clock-tag { font-size: 20rpx; margin-top: 10rpx; opacity: 0.82; }
.notice {
  display: flex; align-items: center; margin: 0 28rpx;
  background:var(--tint-warn); border-radius:14rpx; padding: 22rpx 24rpx;
}
.notice-mark {
  width: 36rpx; height: 36rpx; border-radius:50%; background:#fa8c16; color:#fff;
  font-size: 22rpx; font-weight: 700; text-align: center; line-height: 36rpx; margin-right: 16rpx;
}
.notice-text { flex: 1; font-size: 24rpx; color:#ad4e00; line-height: 1.5; }

.section {
  margin: 0 28rpx; background:var(--bg-card); border-radius:20rpx;
  padding: 28rpx 24rpx; box-shadow: 0 6rpx 24rpx rgba(0,0,0,0.04);
}
.section-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 20rpx; }
.section-head text { font-size: 28rpx; font-weight: 600; color:var(--text-1); }
.section-head .month-picker {
  display: flex; align-items: center; font-size: 26rpx; font-weight: 500; color:#2f54eb;
  padding: 8rpx 16rpx; border-radius:12rpx; background:var(--tint-brand);
}
.section-head .month-picker text { font-size: 26rpx; font-weight: 500; color:#2f54eb; }
.section-head .month-arrow { margin-left: 8rpx; font-size: 20rpx; }
.records-state { padding: 60rpx 0; text-align: center; font-size: 24rpx; color:var(--text-5); }
.table-head, .table-row { display: flex; align-items: center; }
.table-head {
  padding: 14rpx 0; background:var(--bg-soft); border-radius:10rpx;
  font-size: 22rpx; color:var(--text-5);
}
.table-row { padding: 22rpx 0; border-bottom:2rpx solid var(--line); font-size: 24rpx; color:var(--text-2); }
.table-row:last-child { border-bottom:none; }
.col { flex: 1; text-align: center; }
.col.day { flex: 1.3; font-size: 22rpx; }
.day-line { display: block; }
.day-date { color:var(--text-5); font-size: 20rpx; margin-top: 4rpx; }
.col.status { flex: 0.8; color:#13a8a8; }
.col.status.warn { color:#cf1322; }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 60vh; text-align: center; padding: 40rpx 0;
  font-size: 26rpx; color:var(--text-5);
}
.error { color:#cf1322; }
.retry { text-decoration: underline; color:#2f54eb; }
</style>
