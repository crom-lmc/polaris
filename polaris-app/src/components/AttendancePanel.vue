<template>
  <view class="page">
    <view class="today">
      <text class="today-label">今日考勤 · {{ snapshot.date }}</text>
      <view class="clocks">
        <view class="clock">
          <text class="clock-label">上班打卡</text>
          <text class="clock-value">{{ snapshot.clockIn }}</text>
          <text class="clock-tag">已打卡</text>
        </view>
        <view class="clock">
          <text class="clock-label">下班打卡</text>
          <text class="clock-value" :class="{ pending: !snapshot.clockOut }">{{ snapshot.clockOut || '--:--' }}</text>
          <text v-if="snapshot.clockOut" class="clock-tag">已打卡</text>
          <text v-else class="clock-cta" @tap="onClockOut">点击打卡</text>
        </view>
      </view>
    </view>

    <view v-if="snapshot.exceptionCount > 0" class="notice">
      <text class="notice-mark">!</text>
      <text class="notice-text">本周有 {{ snapshot.exceptionCount }} 条考勤异常，请在周报提交前确认。</text>
    </view>

    <view v-if="loading" class="state">加载中…</view>
    <view v-else-if="error" class="state error">{{ error }} · <text class="retry" @tap="load">重试</text></view>
    <view v-else class="section">
      <view class="section-head"><text>本月记录</text></view>
      <view class="table-head">
        <text class="col day">日期</text>
        <text class="col">上班</text>
        <text class="col">下班</text>
        <text class="col">时长</text>
        <text class="col status">状态</text>
      </view>
      <view v-for="row in snapshot.week" :key="row.date" class="table-row">
        <text class="col day"><text class="day-line">{{ row.day }}</text><text class="day-line day-date">{{ row.date }}</text></text>
        <text class="col">{{ row.clockIn }}</text>
        <text class="col">{{ row.clockOut }}</text>
        <text class="col">{{ row.hours }}</text>
        <text class="col status" :class="{ warn: row.status === '未到' }">{{ row.status }}</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { clockOut as demoClockOut, getAttendanceSnapshot, type AttendanceSnapshot } from '@/services/demo-features'
import { clockOut, fetchAttendanceSnapshot } from '@/services/business-api'

const snapshot = ref<AttendanceSnapshot>(getAttendanceSnapshot())
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    snapshot.value = await fetchAttendanceSnapshot()
  } catch (e) {
    error.value = (e as Error)?.message || '考勤加载失败'
  } finally {
    loading.value = false
  }
}

async function onClockOut() {
  try {
    snapshot.value = await clockOut()
    uni.showToast({ title: '下班打卡成功', icon: 'success' })
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '打卡失败', icon: 'none' })
  }
}

onMounted(() => { void load() })
// demoClockOut 保留引用仅为对比未来回退，避免 tree-shaking 误删演示数据服务
void demoClockOut
</script>

<style scoped>
.page { min-height: 100vh; background: #f5f6f8; padding-bottom: 28rpx; }
.today {
  margin: 28rpx; padding: 32rpx 28rpx; border-radius: 20rpx;
  background: linear-gradient(135deg, #2f54eb 0%, #1d39c4 100%); color: #fff;
}
.today-label { font-size: 26rpx; opacity: 0.9; }
.clocks { display: flex; margin-top: 32rpx; }
.clock {
  flex: 1; display: flex; flex-direction: column; align-items: center;
}
.clock + .clock { border-left: 2rpx solid rgba(255,255,255,0.24); }
.clock-label { font-size: 22rpx; opacity: 0.82; }
.clock-value { font-size: 48rpx; font-weight: 600; margin-top: 10rpx; }
.clock-value.pending { opacity: 0.6; }
.clock-tag { font-size: 20rpx; margin-top: 10rpx; opacity: 0.82; }
.clock-cta {
  font-size: 20rpx; margin-top: 12rpx; padding: 8rpx 20rpx;
  border-radius: 24rpx; background: #fff; color: #2f54eb;
}

.notice {
  display: flex; align-items: center; margin: 0 28rpx 24rpx;
  background: #fff7e6; border-radius: 14rpx; padding: 22rpx 24rpx;
}
.notice-mark {
  width: 36rpx; height: 36rpx; border-radius: 50%; background: #fa8c16; color: #fff;
  font-size: 22rpx; font-weight: 700; text-align: center; line-height: 36rpx; margin-right: 16rpx;
}
.notice-text { flex: 1; font-size: 24rpx; color: #ad4e00; line-height: 1.5; }

.section {
  margin: 0 28rpx; background: #fff; border-radius: 20rpx;
  padding: 28rpx 24rpx; box-shadow: 0 6rpx 24rpx rgba(0,0,0,0.04);
}
.section-head { display: flex; justify-content: space-between; margin-bottom: 20rpx; }
.section-head text { font-size: 28rpx; font-weight: 600; color: #111827; }
.table-head, .table-row { display: flex; align-items: center; }
.table-head {
  padding: 14rpx 0; background: #f8f9fb; border-radius: 10rpx;
  font-size: 22rpx; color: #9ca3af;
}
.table-row { padding: 22rpx 0; border-bottom: 2rpx solid #f5f6f8; font-size: 24rpx; color: #374151; }
.table-row:last-child { border-bottom: none; }
.col { flex: 1; text-align: center; }
.col.day { flex: 1.3; font-size: 22rpx; }
.day-line { display: block; }
.day-date { color: #9ca3af; font-size: 20rpx; margin-top: 4rpx; }
.col.status { flex: 0.8; color: #13a8a8; }
.col.status.warn { color: #cf1322; }
.state { text-align: center; padding: 80rpx 0; font-size: 26rpx; color: #9ca3af; }
.error { color: #cf1322; }
.retry { text-decoration: underline; color: #2f54eb; }
</style>
