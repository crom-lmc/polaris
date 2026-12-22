<template>
  <view class="booking-page">
    <!-- 顶部：城市 + 日期 chips + 类型筛选（吸顶） -->
    <view class="toolbar">
      <view class="tool-row">
        <picker mode="selector" :range="cityLabels" :value="cityIndex" @change="onCityChange">
          <view class="city-pick">
            <text>{{ cityName || '选择城市' }}</text>
            <text class="caret">▾</text>
          </view>
        </picker>
        <text class="range-hint">可约 {{ today }} ~ {{ maxDate }}</text>
      </view>
      <scroll-view class="date-chips" scroll-x>
        <view class="date-row">
          <view
            v-for="d in dateOptions" :key="d.value"
            class="date-chip" :class="{ active: date === d.value }"
            @tap="selectDate(d.value)"
          >{{ d.label }}</view>
        </view>
      </scroll-view>
      <scroll-view class="type-chips" scroll-x>
        <view class="type-row">
          <view class="type-chip" :class="{ active: !filterType }" @tap="filterType = ''">全部类型</view>
          <view
            v-for="t in roomTypeOptions" :key="t.value"
            class="type-chip" :class="{ active: filterType === t.value }"
            @tap="filterType = t.value"
          >{{ t.label }}</view>
        </view>
      </scroll-view>
    </view>

    <view v-if="bannedUntil" class="alert">爽约次数达到限制，{{ bannedUntil }} 前不可预约会议室</view>
    <view v-if="error" class="alert error">{{ error }} · <text class="retry" @tap="loadAll">重试</text></view>

    <!-- 会议室卡片列表：每间一行 08:00–22:00 时间条，点空闲格进全屏选时页 -->
    <view class="list">
      <view v-if="loading" class="state">加载中…</view>
      <view v-else-if="!visibleRooms.length" class="state empty">
        <text class="empty-big">会</text>
        <text class="empty-title">没有符合条件的会议室</text>
        <text class="empty-sub">换个类型或日期试试</text>
      </view>
      <view v-for="room in visibleRooms" :key="room.roomId" class="room-card">
        <view class="rc-head">
          <view class="rc-title">
            <text class="rc-name">{{ room.name }}</text>
            <text v-if="roomTypeLabel(room)" class="tag orange">{{ roomTypeLabel(room) }}</text>
            <text v-if="needApproval(room)" class="tag blue">需审批</text>
          </view>
          <text class="rc-link" @tap="openIntro(room)">简介</text>
        </view>
        <view class="rc-sub">{{ room.maxCapacity }} 人 · {{ deviceText(room) }}</view>
        <view class="rc-slots">
          <view
            v-for="s in workSlots(room.slots)" :key="s.start"
            class="rc-slot" :class="s.state"
            @tap="onSlotTap(room, s)"
          />
        </view>
        <view class="rc-legend">
          <text><i class="dot free" />空闲</text>
          <text><i class="dot mine" />我的</text>
          <text><i class="dot others" />已约</text>
          <text><i class="dot past" />过期</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import {
  fetchBookingConfig, fetchMeetingDicts, fetchMeetingMe,
  fetchRooms, fetchSchedule,
  type DictItem, type RoomMeta, type RoomSchedule, type Slot,
} from '@/services/meeting-api'
import { addDays, formatDate, workSlots } from '@/services/booking-utils'
import { on, EV_BOOKING_CHANGED } from '@/shared/bus'

const today = formatDate(new Date())
const city = ref('')
const cityOptions = ref<Array<{ label: string; value: string }>>([])
const date = ref(today)
const maxDays = ref(7)
const bannedUntil = ref('')
const filterType = ref('')
const dicts = reactive<Record<string, DictItem[]>>({})
const schedule = reactive<{ date: string; rooms: RoomSchedule[] }>({ date: today, rooms: [] })
const roomMeta = reactive<Record<string, RoomMeta>>({})

const loading = ref(false)
const error = ref('')
const maxDate = computed(() => formatDate(addDays(new Date(), maxDays.value)))
const cityLabels = computed(() => cityOptions.value.map((c) => c.label))
const cityIndex = computed(() => Math.max(0, cityOptions.value.findIndex((c) => c.value === city.value)))
const cityName = computed(() => cityOptions.value.find((c) => c.value === city.value)?.label || '')

const dateOptions = computed(() => Array.from({ length: maxDays.value + 1 }, (_, i) => {
  const d = addDays(new Date(), i)
  const value = formatDate(d)
  const label = i === 0 ? '今天' : i === 1 ? '明天' : `${d.getMonth() + 1}/${d.getDate()}`
  return { label, value }
}))
const roomTypeOptions = computed(() => dicts['meeting.room_type'] || [])
const deviceDict = computed(() => dicts['meeting.device'] || [])

const visibleRooms = computed(() => schedule.rooms.filter((r) => {
  if (!filterType.value) return true
  return metaOf(r)?.roomType === filterType.value
}))

function metaOf(room?: RoomSchedule | null): RoomMeta | undefined {
  return room ? roomMeta[room.roomId] : undefined
}
function roomTypeLabel(room: RoomSchedule): string {
  return dictLabel('meeting.room_type', metaOf(room)?.roomType || '')
}
function needApproval(room: RoomSchedule): boolean {
  return !!metaOf(room)?.needApproval
}
function dictLabel(type: string, value?: string): string {
  if (!value) return '—'
  return (dicts[type] || []).find((d) => d.value === value)?.label || value
}
function deviceText(room: RoomSchedule): string {
  const codes = room.devices || metaOf(room)?.devices?.map((d) => d.deviceCode) || []
  if (!codes.length) return '暂无设备'
  return codes.map((c) => `${deviceDict.value.find((d) => d.value === c)?.label || c}√`).join(' ')
}

function onCityChange(e: unknown) {
  const idx = Number((e as { detail?: { value?: string | number } }).detail?.value ?? 0)
  const opt = cityOptions.value[idx]
  if (opt && opt.value !== city.value) { city.value = opt.value; void loadSchedule() }
}
function selectDate(value: string) {
  if (date.value === value) return
  date.value = value
  void loadSchedule()
}

async function loadAll() {
  error.value = ''
  loading.value = true
  try {
    const [me, config, dictMap] = await Promise.all([
      fetchMeetingMe(), fetchBookingConfig(), fetchMeetingDicts(),
    ])
    Object.assign(dicts, dictMap)
    maxDays.value = config.maxDays || 7
    bannedUntil.value = config.bannedUntil ? String(config.bannedUntil).slice(0, 16).replace('T', ' ') : ''
    const cityDict = dicts['ehr.job_city'] || []
    cityOptions.value = cityDict.map((d) => ({ label: d.label, value: d.value }))
    city.value = me.city || cityOptions.value[0]?.value || ''
    await loadSchedule()
  } catch (e) {
    error.value = (e as Error)?.message || '加载会议室失败'
  } finally {
    loading.value = false
  }
}

async function loadSchedule() {
  if (!city.value) { schedule.rooms = []; return }
  try {
    const [data, rooms] = await Promise.all([
      fetchSchedule({ date: date.value, city: city.value }),
      fetchRooms(city.value).catch(() => [] as RoomMeta[]),
    ])
    schedule.date = data.date
    schedule.rooms = data.rooms || []
    for (const r of rooms) roomMeta[r.id] = r
  } catch (e) {
    error.value = (e as Error)?.message || '加载档期失败'
  }
}

// ---- 全屏页面跳转 ----
function onSlotTap(room: RoomSchedule, cell: Slot) {
  if (cell.state !== 'FREE') return
  const q = [
    `roomId=${encodeURIComponent(room.roomId)}`,
    `roomName=${encodeURIComponent(room.name)}`,
    `date=${encodeURIComponent(date.value)}`,
    `city=${encodeURIComponent(city.value)}`,
    `start=${encodeURIComponent(cell.start)}`,
  ].join('&')
  uni.navigateTo({ url: `/pages/booking-slot/index?${q}` })
}
function openIntro(room: RoomSchedule) {
  const q = [
    `roomId=${encodeURIComponent(room.roomId)}`,
    `city=${encodeURIComponent(city.value)}`,
  ].join('&')
  uni.navigateTo({ url: `/pages/room-intro/index?${q}` })
}

// 预定成功后（表单页发事件）刷新档期，返回后能看到最新占用
const offBooking = on(EV_BOOKING_CHANGED, () => { void loadSchedule() })

onMounted(() => { void loadAll() })
onUnmounted(() => { offBooking() })

/** 下拉刷新：重新拉取会议室配置与档期 */
defineExpose({ reload: loadAll })
</script>

<style scoped>
.booking-page { min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }

.toolbar {
  position: sticky; top: var(--nav-total-height); z-index: 10; background:var(--bg-card);
  padding: 16rpx 24rpx 12rpx; box-shadow: 0 2rpx 12rpx rgba(0,0,0,0.04);
}
.tool-row { display: flex; align-items: center; justify-content: space-between; }
.city-pick {
  display: flex; align-items: center; gap: 10rpx; padding: 10rpx 20rpx;
  background:var(--bg-page); border-radius:28rpx; font-size: 26rpx; color:var(--text-1);
}
.caret { color:var(--text-5); font-size: 22rpx; }
.range-hint { font-size: 20rpx; color:var(--text-5); }
.date-chips, .type-chips { margin-top: 14rpx; white-space: nowrap; }
.date-row, .type-row { display: inline-flex; gap: 14rpx; padding-bottom: 4rpx; }
.date-chip, .type-chip {
  padding: 10rpx 22rpx; font-size: 24rpx; color:var(--text-4);
  background:var(--bg-page); border-radius:28rpx;
}
.date-chip.active, .type-chip.active { color:var(--on-accent); background:var(--primary); }

.alert {
  margin: 16rpx 24rpx 0; padding: 16rpx 20rpx; font-size: 22rpx; color:var(--fg-warn);
  background:var(--tint-warn); border-radius:10rpx;
}
.alert.error { color:var(--danger); background:var(--tint-danger); }
.retry { text-decoration: underline; }

.list { padding: 20rpx 24rpx 0; }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 60vh; text-align: center; padding: 40rpx 0;
  font-size: 26rpx; color:var(--text-5);
}
.state.empty { display: flex; flex-direction: column; align-items: center; justify-content: center; }
.empty-big {
  width: 112rpx; height: 112rpx; border-radius:28rpx; background:var(--tint-brand);
  color:var(--primary); font-size: 44rpx; font-weight: 700;
  display: flex; align-items: center; justify-content: center;
}
.empty-title { margin-top: 28rpx; font-size: 28rpx; color:var(--text-2); }
.empty-sub { margin-top: 10rpx; font-size: 24rpx; color:var(--text-5); }

.room-card {
  background:var(--bg-card); border-radius:20rpx; padding: 24rpx 24rpx 20rpx;
  margin-bottom: 20rpx; box-shadow: 0 4rpx 16rpx rgba(0,0,0,0.03);
}
.rc-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12rpx; }
.rc-title { display: flex; align-items: center; flex-wrap: wrap; gap: 10rpx; min-width: 0; }
.rc-name { font-size: 28rpx; font-weight: 600; color:var(--text-1); }
.tag { font-size: 20rpx; padding: 4rpx 12rpx; border-radius:20rpx; }
.tag.orange { color:var(--fg-warn); background:var(--tint-warn); }
.tag.blue { color:var(--fg-brand); background:var(--tint-brand); }
.rc-link { flex: 0 0 auto; font-size: 22rpx; color:var(--primary); }
.rc-sub { font-size: 22rpx; color:var(--text-4); margin: 10rpx 0 16rpx; }
.rc-slots {
  display: grid; grid-template-columns: repeat(28, minmax(0, 1fr)); gap: 2rpx;
  background:var(--line-soft); padding: 2rpx; border-radius:6rpx; overflow: hidden;
}
.rc-slot { height: 30rpx; background:var(--bg-card); }
.rc-slot.FREE { background:var(--tint-success); }
.rc-slot.MINE { background:var(--fg-success); }
.rc-slot.OTHERS { background:var(--fg-brand); }
.rc-slot.PAST { background:repeating-linear-gradient(45deg, var(--slot-past) 0 4rpx, var(--slot-past-alt) 4rpx 8rpx); }
.rc-slot.DISABLED, .rc-slot.UNSELECTABLE { background:var(--slot-disabled); }
.rc-legend { display: flex; gap: 24rpx; margin-top: 16rpx; font-size: 20rpx; color:var(--text-5); }
.rc-legend text { display: inline-flex; align-items: center; gap: 6rpx; }
.dot { width: 14rpx; height: 14rpx; border-radius:4rpx; display: inline-block; }
.dot.free { background:var(--tint-success); } .dot.mine { background:var(--fg-success); }
.dot.others { background:var(--fg-brand); }
.dot.past { background:repeating-linear-gradient(45deg, var(--slot-past) 0 3rpx, var(--slot-past-alt) 3rpx 6rpx); }
</style>
