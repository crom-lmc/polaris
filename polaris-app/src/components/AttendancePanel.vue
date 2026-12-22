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
        <view v-if="!displayRecords.length" class="records-state">暂无考勤记录</view>
        <template v-else>
          <view class="table-head">
            <text class="col day">日期</text>
            <text class="col">上班</text>
            <text class="col">下班</text>
            <text class="col">时长</text>
            <text class="col status">状态</text>
          </view>
          <view v-for="row in displayRecords" :key="row.date" class="table-row">
            <text class="col day">{{ row.date }}</text>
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
import {
  currentMonth,
  fetchAttendanceRecords,
  fetchAttendanceSnapshot,
  fetchMyEmployeeProfile,
} from '@/services/business-api'

/** 初始值用空快照，避免接口返回前闪现演示数据；全部数据来自后端。 */
const emptySnapshot = (): AttendanceSnapshot => ({
  date: '', clockIn: '', clockOut: '', clockedOut: false, exceptionCount: 0, week: [],
})

function buildMonthOptions(current: string): string[] {
  const [year, mm] = current.split('-').map(Number)
  const options: string[] = []
  for (let y = year; y >= 1970; y--) {
    const maxMonth = y === year ? mm : 12
    for (let m = maxMonth; m >= 1; m--) {
      options.push(`${y}-${String(m).padStart(2, '0')}`)
    }
  }
  return options
}

function isWarnStatus(status: string): boolean {
  return ['未到', '缺卡', '迟到', '早退', '异常'].includes(status)
}

const initialMonth = currentMonth()
/** 当前月份及之前的所有月份均可选择，不设年份上限，也不允许选未来月份 */
const monthOptions = buildMonthOptions(initialMonth)
const selectedMonth = ref(initialMonth)
const monthIndex = computed(() => Math.max(0, monthOptions.indexOf(selectedMonth.value)))
const snapshot = ref<AttendanceSnapshot>(emptySnapshot())
/** 当前员工入职日期：用于限定考勤展示起点，入职前不误判「缺卡」 */
const hireDate = ref('')
const records = ref<AttendanceDay[]>([])
/** 今日考勤卡片单独展示当天状态；本月记录列表不重复展示今天这一行。 */
const displayRecords = computed(() => records.value.filter((row) => row.date !== snapshot.value.date))
const loading = ref(true)
const recordsLoading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const profile = await fetchMyEmployeeProfile().catch(() => null)
    hireDate.value = profile?.hireDate || ''
    const next = await fetchAttendanceSnapshot(hireDate.value)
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
    records.value = await fetchAttendanceRecords(selectedMonth.value, hireDate.value)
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

/** 下拉刷新：重置到初始月并重新拉取快照与记录 */
defineExpose({ reload: load })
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
  margin: 0 28rpx 28rpx; padding: 32rpx 28rpx; border-radius:var(--radius-card);
  background:var(--tint-brand); border:2rpx solid var(--line-brand); color:var(--text-1);
}
.today-label { font-size: 26rpx; color: var(--text-4); }
.clocks { display: flex; margin-top: 32rpx; }
.clock {
  flex: 1; display: flex; flex-direction: column; align-items: center;
}
.clock + .clock { border-left:2rpx solid var(--line-brand); }
.clock-label { font-size: 22rpx; color: var(--text-5); }
.clock-value { font-size: 44rpx; font-weight: 600; margin-top: 10rpx; color: var(--primary); }
.clock-value.pending { color: var(--text-5); }
.clock-tag { font-size: 20rpx; margin-top: 10rpx; color: var(--text-4); }
.notice {
  display: flex; align-items: center; margin: 0 28rpx;
  background:var(--tint-warn); border-radius:20rpx; padding: 22rpx 24rpx;
}
.notice-mark {
  width: 36rpx; height: 36rpx; border-radius:50%; background:var(--warning); color:var(--on-accent);
  font-size: 22rpx; font-weight: 700; text-align: center; line-height: 36rpx; margin-right: 16rpx;
}
.notice-text { flex: 1; font-size: 24rpx; color:var(--fg-warn); line-height: 1.5; }

.section {
  margin: 0 28rpx; background:var(--bg-card); border-radius:var(--radius-card);
  padding: 28rpx 24rpx; box-shadow: 0 6rpx 24rpx rgba(0,0,0,0.04);
}
.section-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 20rpx; }
.section-head text { font-size: 28rpx; font-weight: 600; color:var(--text-1); }
.section-head .month-picker {
  display: flex; align-items: center; font-size: 26rpx; font-weight: 500; color:var(--primary);
  padding: 8rpx 16rpx; border-radius:12rpx; background:var(--tint-brand);
}
.section-head .month-picker text { font-size: 26rpx; font-weight: 500; color:var(--primary); }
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
.col.day { flex: 1.4; font-size: 22rpx; }
.col.status { flex: 0.8; color:var(--fg-success); }
.col.status.warn { color:var(--danger); }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 60vh; text-align: center; padding: 40rpx 0;
  font-size: 26rpx; color:var(--text-5);
}
.error { color:var(--danger); }
.retry { text-decoration: underline; color:var(--primary); }
</style>
