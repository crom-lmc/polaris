<template>
  <view class="page">
    <view class="hero">
      <text class="hero-label">今日打卡 · {{ snapshot.date || '—' }}</text>
      <view class="clocks">
        <view class="clock">
          <text class="clock-label">上班打卡</text>
          <text class="clock-value">{{ snapshot.clockIn || '--:--' }}</text>
          <text v-if="snapshot.clockIn && snapshot.clockIn !== '--'" class="clock-tag">已打卡</text>
        </view>
        <view class="clock">
          <text class="clock-label">下班打卡</text>
          <text class="clock-value" :class="{ pending: !snapshot.clockOut || snapshot.clockOut === '--' }">
            {{ snapshot.clockOut || '--:--' }}
          </text>
          <text v-if="snapshot.clockOut && snapshot.clockOut !== '--'" class="clock-tag">已打卡</text>
        </view>
      </view>

      <view class="punch-bar">
        <view class="punch-info">
          <text class="punch-hint">{{ punchAction.reason || statusText }}</text>
          <view v-if="config?.configured" class="location">
            <text class="location-name">{{ config.locationName || '当前办公点' }}</text>
            <text class="location-distance">{{ distanceText }}</text>
          </view>
          <text v-if="config?.configured" class="source-tag">{{ sourceText }}</text>
          <text v-if="config?.configured && config.distanceMeters < 0" class="relink" @tap="loadConfig">重新定位</text>
        </view>
        <text class="punch-button" :class="{ disabled: punchAction.disabled }" @tap="onPunch">
          {{ punchAction.label }}
        </text>
      </view>
    </view>

    <view class="tips">
      <view class="tip-title">打卡规则</view>
      <view class="tip-row">12:00 前未打上班卡可打上班卡，之后只能打下班卡。</view>
      <view class="tip-row">上班卡取当天最早一笔，下班卡取当天最后一笔。</view>
      <view class="tip-row">范围外仅当城市开启外勤打卡时可打卡。</view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { AttendanceSnapshot } from '@/services/demo-features'
import {
  fetchAttendancePunchConfig,
  fetchAttendanceSnapshot,
  resolvePunchAction,
  submitAttendancePunch,
  type AttendancePunchConfig,
  type PunchCoordinate,
} from '@/services/business-api'

const emptySnapshot = (): AttendanceSnapshot => ({
  date: '', clockIn: '', clockOut: '', clockedOut: false, exceptionCount: 0, week: [],
})

const snapshot = ref<AttendanceSnapshot>(emptySnapshot())
const config = ref<AttendancePunchConfig | null>(null)
const position = ref<PunchCoordinate | null>(null)

const punchAction = computed(() => resolvePunchAction(config.value, snapshot.value.clockIn))
const statusText = computed(() => {
  const c = config.value
  if (!c?.configured) return '打卡时间以服务器为准'
  if (c.distanceMeters < 0) return '未获取到当前位置'
  if (c.withinRange) return `已在打卡范围内 · 半径 ${c.radiusMeters ?? 0} 米`
  return c.allowFieldwork ? '当前在范围外，可外勤打卡' : '当前在范围外，暂不可打卡'
})
const distanceText = computed(() => {
  const c = config.value
  if (!c?.configured || c.distanceMeters < 0) return ''
  return `距最近办公点 ${c.distanceMeters} 米`
})
const sourceText = computed(() => {
  const c = config.value
  if (!c?.configured) return ''
  return c.source === 'DEPT' && c.orgName ? `部门打卡点 · ${c.orgName}` : '城市默认打卡点'
})

function currentPosition(): Promise<PunchCoordinate> {
  return new Promise((resolve, reject) => {
    uni.getLocation({
      type: 'gcj02',
      success: (res: any) => resolve({ longitude: Number(res.longitude), latitude: Number(res.latitude) }),
      fail: (err: any) => reject(new Error(err?.errMsg || '定位失败')),
    })
  })
}

async function loadConfig() {
  try {
    const base = await fetchAttendancePunchConfig()
    config.value = base
    position.value = null
    if (!base.configured) return
    try {
      const coord = await currentPosition()
      position.value = coord
      config.value = await fetchAttendancePunchConfig(coord)
    } catch {
      position.value = null
    }
  } catch {
    config.value = null
    position.value = null
  }
}

async function load() {
  try {
    snapshot.value = await fetchAttendanceSnapshot()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '打卡信息加载失败', icon: 'none' })
  }
}

async function onPunch() {
  if (punchAction.value.disabled) {
    uni.showToast({ title: punchAction.value.reason || '暂不能打卡', icon: 'none' })
    return
  }
  if (!position.value) {
    await loadConfig()
    if (!position.value) {
      uni.showToast({ title: '请先获取定位', icon: 'none' })
      return
    }
  }
  const label = punchAction.value.label
  try {
    snapshot.value = await submitAttendancePunch(position.value)
    await loadConfig()
    uni.showToast({ title: `${label}成功`, icon: 'success' })
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '打卡失败', icon: 'none' })
  }
}

onMounted(() => {
  void load()
  void loadConfig()
})
</script>

<style scoped>
.page { min-height: 100vh; box-sizing: border-box; background:var(--bg-page); padding: 28rpx 0 40rpx; }
.hero {
  margin: 0 28rpx 28rpx; padding: 36rpx 28rpx 32rpx; border-radius:20rpx;
  background:linear-gradient(135deg, #2f54eb 0%, #1d39c4 100%); color:#fff;
}
.hero-label { font-size: 26rpx; opacity: 0.9; }
.clocks { display: flex; margin-top: 36rpx; }
.clock { flex: 1; display: flex; flex-direction: column; align-items: center; }
.clock + .clock { border-left:2rpx solid rgba(255,255,255,0.24); }
.clock-label { font-size: 22rpx; opacity: 0.82; }
.clock-value { font-size: 52rpx; font-weight: 600; margin-top: 10rpx; }
.clock-value.pending { opacity: 0.6; }
.clock-tag { font-size: 20rpx; margin-top: 8rpx; opacity: 0.82; }
.punch-bar {
  display: flex; align-items: center; gap: 20rpx;
  margin-top: 36rpx; padding-top: 28rpx; border-top:2rpx solid rgba(255,255,255,0.24);
}
.punch-info { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 8rpx; }
.punch-hint { font-size: 22rpx; opacity: 0.9; line-height: 1.4; }
.location { display: flex; align-items: center; gap: 12rpx; font-size: 20rpx; opacity: 0.82; }
.location-name { max-width: 280rpx; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.location-distance { flex: 0 0 auto; }
.source-tag {
  align-self: flex-start; font-size: 18rpx; line-height: 1.4; opacity: 0.75;
  padding: 2rpx 10rpx; border:2rpx solid rgba(255,255,255,0.35); border-radius:12rpx;
}
.relink { align-self: flex-start; font-size: 20rpx; text-decoration: underline; opacity: 0.9; }
.punch-button {
  flex: 0 0 auto; min-width: 200rpx; text-align: center; padding: 16rpx 28rpx; border-radius:32rpx;
  background:var(--bg-card); color:#2f54eb; font-size: 26rpx; font-weight: 600;
}
.punch-button.disabled { background:rgba(255,255,255,0.25); color:rgba(255,255,255,0.7); }

.tips {
  margin: 0 28rpx; padding: 28rpx; border-radius:20rpx;
  background:var(--bg-card); box-shadow: 0 6rpx 24rpx rgba(0,0,0,0.04);
}
.tip-title { font-size: 28rpx; font-weight: 600; color:var(--text-1); margin-bottom: 16rpx; }
.tip-row { font-size: 24rpx; color:var(--text-4); line-height: 1.7; }
</style>
