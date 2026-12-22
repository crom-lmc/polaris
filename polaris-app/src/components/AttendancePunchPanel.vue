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
          <text class="punch-hint">{{ locationError || punchAction.reason || statusText }}</text>
          <view v-if="config?.configured" class="location">
            <text class="location-name">{{ config.locationName || '当前办公点' }}</text>
            <text class="location-distance">{{ distanceText }}</text>
          </view>
          <text v-if="config?.configured" class="source-tag">{{ sourceText }}</text>
          <text v-if="lastRefreshAt" class="refresh-time">位置已自动更新 {{ lastRefreshAt }}</text>
          <text v-if="config?.configured && config.distanceMeters < 0" class="relink" @tap="loadConfig">重新定位</text>
        </view>
        <text class="punch-button" :class="{ disabled: punchAction.disabled }" @tap="onPunch">
          {{ punchAction.label }}
        </text>
      </view>
    </view>

    <view v-if="config?.configured" class="map-card">
      <view class="map-card-head">
        <view class="map-card-title">
          <text class="map-title">打卡位置</text>
          <text class="map-sub">{{ config.locationName || '当前办公点' }}</text>
        </view>
        <text class="map-action" @tap="toggleFocus">{{ mapFocus === 'office' ? '查看我的位置' : '回到打卡点' }}</text>
      </view>

      <view v-if="!mapKeyReady" class="map-placeholder">
        <!-- #ifdef H5 -->
        <text>地图未配置：请在 polaris-app/.env.local 设置 VITE_TMAP_KEY 后重启预览</text>
        <!-- #endif -->
        <!-- #ifndef H5 -->
        <text>地图未配置：请在 manifest.json 的 sdkConfigs.maps.tencent.key 填入腾讯地图 App Key 后重新打包</text>
        <!-- #endif -->
      </view>
      <map
        v-else
        class="map"
        :latitude="mapCenter.latitude"
        :longitude="mapCenter.longitude"
        :scale="mapScale"
        :markers="markers"
        :circles="circles"
        :enable-zoom="true"
        :enable-scroll="true"
        :show-location="false"
      />

      <view class="map-legend">
        <view class="legend-item"><text class="legend-dot office" /><text>打卡点</text></view>
        <view v-if="position" class="legend-item"><text class="legend-dot current" /><text>当前位置</text></view>
        <text v-if="config.radiusMeters" class="legend-radius">范围 {{ config.radiusMeters }} 米</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { onHide, onShow } from '@dcloudio/uni-app'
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

const mapFocus = ref<'office' | 'current'>('office')
const mapScale = ref(15)
const mapCenter = ref({ latitude: 34.3628546, longitude: 108.9285062 })
const mapKeyReady = ref(false)
const locationError = ref('')
const TMAP_KEY_PLACEHOLDER = 'Please apply for your own key at Tencent LBS Open Platform and replace this placeholder'

const officePoint = computed(() => {
  const c = config.value
  if (!c?.configured || c.latitude == null || c.longitude == null) return null
  const latitude = Number(c.latitude)
  const longitude = Number(c.longitude)
  return Number.isFinite(latitude) && Number.isFinite(longitude) ? { latitude, longitude } : null
})

const markers = computed(() => {
  const rows: Array<Record<string, unknown>> = []
  const office = officePoint.value
  if (office) {
    rows.push({
      id: 1,
      latitude: office.latitude,
      longitude: office.longitude,
      iconPath: '/static/map/office-pin.png',
      width: 24,
      height: 32,
      callout: {
        content: config.value?.locationName || '打卡点',
        color: '#ffffff',
        bgColor: '#2f54eb',
        fontSize: 12,
        padding: 6,
        borderRadius: 4,
        display: 'ALWAYS',
      },
    })
  }
  if (position.value) {
    rows.push({
      id: 2,
      latitude: position.value.latitude,
      longitude: position.value.longitude,
      iconPath: '/static/map/current-pin.png',
      width: 24,
      height: 32,
      callout: {
        content: '当前位置',
        color: '#ffffff',
        bgColor: '#e5484d',
        fontSize: 12,
        padding: 6,
        borderRadius: 4,
        display: 'ALWAYS',
      },
    })
  }
  return rows
})

const circles = computed(() => {
  const office = officePoint.value
  const radius = Number(config.value?.radiusMeters || 0)
  if (!office || radius <= 0) return []
  return [{
    latitude: office.latitude,
    longitude: office.longitude,
    radius,
    color: '#2f54eb99',
    fillColor: '#2f54eb22',
    strokeWidth: 2,
  }]
})

watch(officePoint, (point) => {
  mapFocus.value = 'office'
  mapScale.value = 15
  if (point) mapCenter.value = { ...point }
}, { immediate: true })

function toggleFocus() {
  if (mapFocus.value === 'office') {
    if (!position.value) return
    mapFocus.value = 'current'
    mapCenter.value = { ...position.value }
    mapScale.value = 15
    return
  }
  mapFocus.value = 'office'
  mapScale.value = 15
  if (officePoint.value) mapCenter.value = { ...officePoint.value }
}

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
  if (c.source === 'EMPLOYEE') return '个人打卡点'
  return c.source === 'DEPT' && c.orgName ? `部门打卡点 · ${c.orgName}` : '城市默认打卡点'
})

/** 定位失败原因直接展示给用户，避免只提示“请先获取定位”却无法判断是否未授权/未开启定位/Key 不匹配。 */
function locationFailMessage(err: any): string {
  const raw = String(err?.errMsg || err?.message || '定位失败')
  if (/auth|permission|denied|未授权|权限/i.test(raw)) return '定位权限未开启，请在系统设置中允许本应用使用位置'
  if (/not.*open|disabled|未开启|关闭/i.test(raw)) return '手机定位服务未开启，请下拉通知栏打开 GPS/定位'
  if (/timeout|超时/i.test(raw)) return '定位超时，请到室外或打开 WLAN 后点“重新定位”'
  if (/key|config|1505605/i.test(raw)) return '定位 SDK Key 与包名/签名不匹配，请联系管理员'
  return raw
}

function currentPosition(): Promise<PunchCoordinate> {
  return new Promise((resolve, reject) => {
    // App 端 type=gcj02 走腾讯定位 SDK；不强制高精度，避免室内 GPS 久搜不到导致超时。
    uni.getLocation({
      type: 'gcj02',
      success: (res: any) => {
        const latitude = Number(res.latitude)
        const longitude = Number(res.longitude)
        if (Number.isFinite(latitude) && Number.isFinite(longitude)) {
          resolve({ latitude, longitude })
        } else {
          reject(new Error('定位返回了无效坐标'))
        }
      },
      fail: (err: any) => reject(new Error(locationFailMessage(err))),
    })
  })
}

async function loadConfig() {
  try {
    const base = await fetchAttendancePunchConfig()
    config.value = base
    position.value = null
    locationError.value = ''
    if (!base.configured) return
    try {
      const coord = await currentPosition()
      position.value = coord
      config.value = await fetchAttendancePunchConfig(coord)
    } catch (e) {
      position.value = null
      locationError.value = e instanceof Error ? e.message : '定位失败'
    }
  } catch {
    config.value = null
    position.value = null
    locationError.value = '打卡配置加载失败，请稍后重试'
  }
}

/** 定时刷新周期：15 秒。兼顾位置变化响应速度与电量和接口开销。 */
const LOCATION_REFRESH_MS = 15_000
let locationRefreshTimer: ReturnType<typeof setInterval> | null = null
const lastRefreshAt = ref('')

/** 静默刷新位置：只更新坐标与范围判定，不重置 config（避免按钮/地图闪烁），失败保留上次结果。 */
async function refreshLocationSilently() {
  try {
    const coord = await currentPosition()
    const next = await fetchAttendancePunchConfig(coord)
    position.value = coord
    config.value = next
    locationError.value = ''
    const d = new Date()
    const pad = (n: number) => String(n).padStart(2, '0')
    lastRefreshAt.value = `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
  } catch {
    // 定位/接口失败：静默保留上一次的判定，不打断用户
  }
}

function startLocationRefresh() {
  stopLocationRefresh()
  locationRefreshTimer = setInterval(() => { void refreshLocationSilently() }, LOCATION_REFRESH_MS)
}
function stopLocationRefresh() {
  if (locationRefreshTimer) {
    clearInterval(locationRefreshTimer)
    locationRefreshTimer = null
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
    uni.showToast({ title: locationError.value || punchAction.value.reason || '暂不能打卡', icon: 'none', duration: 3000 })
    return
  }
  if (!position.value) {
    await loadConfig()
    if (!position.value) {
      uni.showToast({ title: locationError.value || '请先获取定位', icon: 'none', duration: 3000 })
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
  // H5：App.vue 在 onLaunch 把 .env.local 的 VITE_TMAP_KEY 注入 window.__uniConfig.qqMapKey，
  // 这里读取并排除占位符；未配置时显示提示卡片，避免内置 <map> 白屏。
  // #ifdef H5
  try {
    const runtime = window as unknown as { __uniConfig?: { qqMapKey?: string } }
    const key = String(runtime.__uniConfig?.qqMapKey || '')
    mapKeyReady.value = !!key && key !== TMAP_KEY_PLACEHOLDER
  } catch {
    mapKeyReady.value = false
  }
  // #endif
  // #ifdef APP-PLUS
  // App 端逻辑层没有 window 对象，无法（也无需）运行时读取 __uniConfig：
  // 原生 <map> 会自行读取 manifest.json 编译进的 sdkConfigs.maps.tencent.key。
  // Key 已在打包时写入 manifest，直接放行；若真没配，原生地图会自行报鉴权失败。
  mapKeyReady.value = true
  // #endif
  void load()
  void loadConfig()
  startLocationRefresh()
})

// 页面显示/隐藏：首次进入由 onMounted 的 loadConfig 完成定位；
// 从后台恢复时才立即刷新一次并恢复定时，离开时暂停，避免后台定位耗电与重复定位。
let pageHidden = false
onShow(() => {
  startLocationRefresh()
  if (pageHidden) {
    void refreshLocationSilently()
    pageHidden = false
  }
})
onHide(() => {
  pageHidden = true
  stopLocationRefresh()
})
onUnmounted(() => { stopLocationRefresh() })
</script>

<style scoped>
.page { min-height: 100vh; box-sizing: border-box; background:var(--bg-page); padding: 28rpx 0 40rpx; }
.hero {
  margin: 0 28rpx 28rpx; padding: 36rpx 28rpx 32rpx; border-radius:20rpx;
  background:linear-gradient(135deg, var(--primary) 0%, #1d39c4 100%); color:#fff;
}
.hero-label { font-size: 26rpx; opacity: 0.9; }
.clocks { display: flex; margin-top: 36rpx; }
.clock { flex: 1; display: flex; flex-direction: column; align-items: center; }
.clock + .clock { border-left:2rpx solid rgba(255,255,255,0.24); }
.clock-label { font-size: 22rpx; opacity: 0.82; }
.clock-value { font-size: 44rpx; font-weight: 600; margin-top: 10rpx; }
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
  align-self: flex-start; font-size: 20rpx; line-height: 1.4; opacity: 0.75;
  padding: 2rpx 10rpx; border:2rpx solid rgba(255,255,255,0.35); border-radius:12rpx;
}
.refresh-time { align-self: flex-start; font-size: 20rpx; line-height: 1.4; opacity: 0.7; }
.relink { align-self: flex-start; font-size: 20rpx; text-decoration: underline; opacity: 0.9; }
.punch-button {
  flex: 0 0 auto; min-width: 200rpx; text-align: center; padding: 16rpx 28rpx; border-radius:32rpx;
  background:var(--bg-card); color:var(--primary); font-size: 26rpx; font-weight: 600;
}
.punch-button.disabled { background:rgba(255,255,255,0.25); color:rgba(255,255,255,0.7); }

.map-card {
  margin: 0 28rpx; padding: 24rpx; border-radius:20rpx;
  background:var(--bg-card); box-shadow: 0 6rpx 24rpx rgba(0,0,0,0.04);
}
.map-card-head { display: flex; align-items: center; justify-content: space-between; gap: 16rpx; margin-bottom: 20rpx; }
.map-card-title { display: flex; flex-direction: column; gap: 6rpx; min-width: 0; }
.map-title { font-size: 28rpx; font-weight: 600; color:var(--text-1); }
.map-sub { font-size: 22rpx; color:var(--text-4); overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.map-action { flex: 0 0 auto; font-size: 22rpx; color:var(--primary); padding: 8rpx 16rpx; border:2rpx solid rgba(47,84,235,0.35); border-radius:24rpx; }
.map { width: 100%; height: 420rpx; border-radius:20rpx; overflow: hidden; }
.map-placeholder {
  height: 200rpx; display: flex; align-items: center; justify-content: center; padding: 0 24rpx;
  border:2rpx dashed var(--line); border-radius:20rpx; color:var(--text-4); font-size: 22rpx; text-align: center;
}
.map-legend { display: flex; align-items: center; flex-wrap: wrap; gap: 24rpx; margin-top: 18rpx; font-size: 20rpx; color:var(--text-4); }
.legend-item { display: flex; align-items: center; gap: 8rpx; }
.legend-dot { width: 16rpx; height: 16rpx; border-radius:50%; }
.legend-dot.office { background:var(--primary); }
.legend-dot.current { background:#e5484d; }
.legend-radius { margin-left: auto; }
</style>
