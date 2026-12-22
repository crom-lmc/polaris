<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="修改预定" />
    <view v-if="loading" class="state">加载中…</view>
    <view v-else-if="error" class="state error">
      <text>{{ error }}</text>
      <text class="retry" @tap="load">重试</text>
    </view>

    <template v-else>
      <view class="hero">
        <text class="hero-title">{{ form.title || '修改预定' }}</text>
        <text class="hero-sub">{{ detail.bookingNo }} · {{ cityName }}</text>
      </view>

      <view class="card">
        <view class="f-item">
          <text class="f-label">日期 <text class="req">*</text></text>
          <picker mode="date" :value="form.date" :start="minDate" @change="onDateChange">
            <view class="f-value pick">{{ form.date || '请选择日期' }} <text class="arrow">▾</text></view>
          </picker>
        </view>
        <view class="f-item">
          <text class="f-label">会议室 <text class="req">*</text></text>
          <picker mode="selector" :range="roomLabels" :value="roomIndex" @change="onRoomChange">
            <view class="f-value pick">{{ roomName || '请选择会议室' }} <text class="arrow">▾</text></view>
          </picker>
        </view>
        <view class="f-item">
          <text class="f-label">会议主题 <text class="req">*</text></text>
          <input class="f-input" v-model="form.title" placeholder="请输入会议主题" placeholder-class="ph" />
        </view>
        <view class="f-item">
          <text class="f-label">参会人数 <text class="req">*</text></text>
          <input class="f-input" type="number" v-model="countText" placeholder="请输入人数" placeholder-class="ph" />
          <text v-if="overCapacity" class="f-warn">超过舒适人数，建议换更大房间</text>
        </view>
      </view>

      <!-- 选时段：与选时页同源，第一次点选起点、第二次点更晚的格子计入会议 -->
      <view class="card">
        <view class="f-item">
          <text class="f-label">开始 / 结束时间 <text class="req">*</text></text>
          <view class="range-val">{{ range ? `${range.start} – ${range.end}` : '点击下方空闲时段选择' }}</view>
          <view class="slot-hint">{{ pickStage === 1 ? `已选开始 ${range?.start || ''}，请点第二格` : '第一次点选开始，第二次点的格子计入会议（取该格结束时间）' }}</view>
        </view>
        <view v-if="slotLoading" class="state inline">档期加载中…</view>
        <scroll-view v-else class="slot-list" scroll-y>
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
      </view>

      <view class="card">
        <view class="f-item">
          <text class="f-label">邀请参会人（可选）</text>
          <input class="f-input" v-model="keyword" placeholder="输入姓名/工号搜索" placeholder-class="ph" @confirm="searchEmployees" />
          <view class="emp-results" v-if="employees.length">
            <view
              v-for="e in employees" :key="e.accountId"
              class="emp-row" :class="{ picked: form.attendeeIds.includes(e.accountId) }"
              @tap="toggleAttendee(e.accountId)"
            >
              <text>{{ e.name }}（{{ e.empNo }}）</text>
              <text class="emp-check">{{ form.attendeeIds.includes(e.accountId) ? '✓' : '+' }}</text>
            </view>
          </view>
          <view v-if="form.attendeeIds.length" class="attendee-tags">
            <text v-for="id in form.attendeeIds" :key="id" class="attendee-tag" @tap="toggleAttendee(id)">
              {{ attendeeName(id) }} ✕
            </text>
          </view>
        </view>
        <view class="f-item">
          <text class="f-label">备注</text>
          <textarea class="f-textarea" v-model="form.remark" placeholder="补充说明（可选）" placeholder-class="ph" />
        </view>
      </view>
    </template>

    <view class="footer">
      <view class="btn ghost" @tap="goBack">取消</view>
      <view class="btn primary" :class="{ disabled: saving }" @tap="submit">{{ saving ? '保存中…' : '保存修改' }}</view>
    </view>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { computed, reactive, ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import {
  fetchBookingDetail, fetchRooms, fetchSchedule, fetchMeetingMe,
  searchMeetingEmployees, fetchEmployeeNames, updateBooking,
  bookingEndDateTime, type Booking, type EmployeeOption, type RoomMeta, type Slot,
} from '@/services/meeting-api'
import { isPicked, slotLabel, workSlots, formatDate } from '@/services/booking-utils'
import { emit, EV_BOOKING_CHANGED } from '@/shared/bus'

const id = ref('')
const city = ref('')
const cityName = ref('')
const loading = ref(true)
const slotLoading = ref(false)
const saving = ref(false)
const error = ref('')

const detail = reactive<Partial<Booking>>({})
const form = reactive({
  title: '', date: '', roomId: '', attendeeCount: 1, attendeeIds: [] as string[], remark: '',
})
const minDate = formatDate(new Date())
const rooms = ref<RoomMeta[]>([])
const slots = ref<Slot[]>([])
const range = ref<{ start: string; end: string } | null>(null)
/** 0=未选，1=已选起点等第二格 */
const pickStage = ref(0)
const keyword = ref('')
const employees = ref<EmployeeOption[]>([])
const allEmployees = ref<EmployeeOption[]>([])
const attendeeNames = ref<Record<string, string>>({})

const countText = computed({
  get: () => String(form.attendeeCount),
  set: (v) => { form.attendeeCount = Math.max(1, Number(v) || 1) },
})
const roomLabels = computed(() => rooms.value.map((r) => r.name))
const roomIndex = computed(() => Math.max(0, rooms.value.findIndex((r) => r.id === form.roomId)))
const roomName = computed(() => rooms.value.find((r) => r.id === form.roomId)?.name || '')
const overCapacity = computed(() => {
  const c = rooms.value.find((r) => r.id === form.roomId)?.comfortCapacity
  return !!c && form.attendeeCount > c
})

function decode(s: string): string { try { return decodeURIComponent(s) } catch { return s } }

onLoad((options) => {
  id.value = (options?.id as string) || ''
  city.value = decode((options?.city as string) || '')
  void load()
})

function timeToMinutes(t: string): number {
  const [h, m] = t.split(':').map(Number)
  return h * 60 + m
}

async function load() {
  if (!id.value) { error.value = '缺少预定参数'; loading.value = false; return }
  loading.value = true
  error.value = ''
  try {
    const b = await fetchBookingDetail(id.value)
    Object.assign(detail, b)
    form.title = b.title || ''
    form.date = (b.startTime || '').slice(0, 10)
    form.roomId = b.roomId || ''
    form.attendeeCount = b.attendeeCount || 1
    form.attendeeIds = [...(b.attendeeIds || [])]
    form.remark = b.remark || ''
    city.value = b.city || city.value
    const start = (b.startTime || '').slice(11, 16)
    const end = (b.endTime || '').slice(11, 16) === '00:00' && (b.endTime || '').slice(0, 10) !== form.date
      ? '24:00' : (b.endTime || '').slice(11, 16)
    range.value = { start, end }
    pickStage.value = 0
    Object.assign(attendeeNames.value, await fetchEmployeeNames(form.attendeeIds).catch(() => ({})))
    // 城市中文名（用于副标题）
    try {
      const me = await fetchMeetingMe().catch(() => null)
      cityName.value = me?.city === city.value ? (me?.name || city.value) : city.value
    } catch { cityName.value = city.value }

    const list = await fetchRooms(city.value || undefined).catch(() => [] as RoomMeta[])
    rooms.value = list
    await Promise.all([loadSlots(), searchEmployees()])
  } catch (e) {
    error.value = (e as Error)?.message || '加载预定失败'
  } finally { loading.value = false }
}

async function loadSlots() {
  if (!form.date || !form.roomId) { slots.value = []; return }
  slotLoading.value = true
  try {
    const schedule = await fetchSchedule({ date: form.date, city: city.value || undefined, roomId: form.roomId })
    const room = schedule.rooms.find((r) => r.roomId === form.roomId) || schedule.rooms[0]
    slots.value = room ? workSlots(room.slots) : []
  } catch { slots.value = [] }
  finally { slotLoading.value = false }
}

function onDateChange(e: unknown) {
  const v = String((e as { detail?: { value?: string } }).detail?.value || '')
  if (!v || v === form.date) return
  form.date = v
  range.value = null
  pickStage.value = 0
  void loadSlots()
}
function onRoomChange(e: unknown) {
  const idx = Number((e as { detail?: { value?: string | number } }).detail?.value ?? 0)
  const r = rooms.value[idx]
  if (!r || r.id === form.roomId) return
  form.roomId = r.id
  range.value = null
  pickStage.value = 0
  void loadSlots()
}

/** 本人当前预定的格子可重新选择；他人/其他预定仍视为占用。 */
function editable(s: Slot): boolean {
  return s.state === 'FREE' || (s.state === 'MINE' && !!s.bookingId && s.bookingId === id.value)
}
function onPick(cell: Slot) {
  if (!editable(cell)) return
  const cur = range.value
  if (!cur || pickStage.value !== 1) {
    range.value = { start: cell.start, end: cell.end }
    pickStage.value = 1
    return
  }
  if (timeToMinutes(cell.start) < timeToMinutes(cur.start)) {
    range.value = { start: cell.start, end: cell.end }
    return
  }
  const from = slots.value.findIndex((s) => s.start === cur.start)
  const to = slots.value.findIndex((s) => s.start === cell.start)
  const endBoundary = cell.end
  if (from < 0 || to < from || timeToMinutes(endBoundary) <= timeToMinutes(cur.start)) {
    uni.showToast({ title: '结束时间必须晚于开始时间', icon: 'none' })
    return
  }
  if (slots.value.slice(from, to + 1).some((s) => !editable(s))) {
    uni.showToast({ title: '所选区间含已占用或不可用时段', icon: 'none' })
    return
  }
  range.value = { start: cur.start, end: endBoundary }
  pickStage.value = 0
}

async function searchEmployees() {
  try {
    const kw = keyword.value.trim()
    if (!allEmployees.value.length) {
      try { allEmployees.value = await searchMeetingEmployees('') } catch { allEmployees.value = [] }
    }
    let list = kw ? (await searchMeetingEmployees(kw) || []) : [...allEmployees.value]
    if (list.length < 5 && allEmployees.value.length) {
      const seen = new Set(list.map((e) => e.accountId))
      for (const e of allEmployees.value) {
        if (list.length >= 5) break
        if (seen.has(e.accountId)) continue
        list.push(e); seen.add(e.accountId)
      }
    }
    employees.value = list
    for (const id0 of form.attendeeIds) {
      const n = list.find((e) => e.accountId === id0)?.name || attendeeNames.value[id0]
      if (n) attendeeNames.value[id0] = n
    }
  } catch { employees.value = [] }
}
function toggleAttendee(aid: string) {
  const i = form.attendeeIds.indexOf(aid)
  if (i >= 0) form.attendeeIds.splice(i, 1)
  else form.attendeeIds.push(aid)
}
function attendeeName(aid: string): string {
  return employees.value.find((e) => e.accountId === aid)?.name || attendeeNames.value[aid] || aid
}

function goBack() { uni.navigateBack() }

async function submit() {
  if (!form.title.trim()) { uni.showToast({ title: '请输入会议主题', icon: 'none' }); return }
  if (!form.roomId || !form.date || !range.value) { uni.showToast({ title: '请选择会议室、日期与时段', icon: 'none' }); return }
  saving.value = true
  try {
    await updateBooking(id.value, {
      roomId: form.roomId,
      title: form.title.trim(),
      startTime: `${form.date}T${range.value.start}:00`,
      endTime: bookingEndDateTime(form.date, range.value.end),
      attendeeCount: form.attendeeCount,
      attendeeIds: [...form.attendeeIds],
      remark: form.remark.trim() || undefined,
    })
    emit(EV_BOOKING_CHANGED, form.roomId)
    uni.showToast({ title: '修改成功', icon: 'success' })
    setTimeout(() => uni.navigateBack(), 600)
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '修改失败', icon: 'none' })
  } finally { saving.value = false }
}

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: calc(148rpx + env(safe-area-inset-bottom)); }
.hero { background:var(--bg-card); padding: 28rpx; }
.hero-title { display: block; font-size: 34rpx; font-weight: 600; color:var(--text-1); }
.hero-sub { display: block; margin-top: 8rpx; font-size: 24rpx; color:var(--text-4); }
.state { display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 70vh; text-align: center; padding: 40rpx 24rpx; font-size: 26rpx; color:var(--text-5); gap: 20rpx; }
.state.error { color:var(--danger); }
.state.inline { min-height: 120rpx; }
.retry { color:var(--primary); text-decoration: underline; }
.card { background:var(--bg-card); margin-top: 20rpx; padding: 0 28rpx; }
.f-item { padding: 20rpx 0; border-bottom:2rpx solid var(--line); }
.f-item:last-child { border-bottom: none; }
.f-label { display: block; font-size: 26rpx; color:var(--text-3); margin-bottom: 12rpx; }
.req { color:var(--danger); }
.f-value { font-size: 28rpx; color:var(--text-1); padding: 4rpx 0; }
.f-value.pick { display: flex; align-items: center; justify-content: space-between; }
.arrow { color:var(--text-5); font-size: 24rpx; }
.f-input { width: 100%; box-sizing: border-box; min-height: 76rpx; padding: 14rpx 18rpx; background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx; font-size: 28rpx; }
.f-textarea { width: 100%; box-sizing: border-box; min-height: 140rpx; padding: 14rpx 18rpx; background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx; font-size: 28rpx; }
.ph { color:var(--text-5); }
.f-warn { display: block; margin-top: 10rpx; font-size: 22rpx; color:var(--fg-warn); }
.range-val { font-size: 28rpx; color:var(--fg-success); font-weight: 600; }
.slot-hint { font-size: 22rpx; color:var(--text-5); margin-top: 8rpx; line-height: 1.5; }
.slot-list { max-height: 460rpx; }
.slot-row { display: flex; align-items: center; gap: 16rpx; padding: 16rpx 4rpx; border-bottom:2rpx solid var(--line); font-size: 26rpx; }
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
.emp-results { margin-top: 12rpx; max-height: 400rpx; overflow: auto; border:2rpx solid var(--line); border-radius:12rpx; }
.emp-row { display: flex; align-items: center; justify-content: space-between; padding: 20rpx 18rpx; font-size: 26rpx; border-bottom:2rpx solid var(--line); }
.emp-row.picked { color:var(--primary); background:var(--tint-brand); }
.emp-check { font-size: 28rpx; }
.attendee-tags { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.attendee-tag { padding: 8rpx 16rpx; font-size: 22rpx; color:var(--primary); background:var(--tint-brand); border-radius:20rpx; }
.footer { position: fixed; left: 0; right: 0; bottom: 0; z-index: 20; background:var(--bg-card); box-shadow: 0 -4rpx 16rpx rgba(0,0,0,0.06); padding: 16rpx 28rpx calc(16rpx + env(safe-area-inset-bottom)); display: flex; gap: 20rpx; }
.btn { height: 88rpx; border-radius:20rpx; font-size: 28rpx; display: flex; align-items: center; justify-content: center; }
.btn.ghost { flex: 0 0 28%; background:var(--bg-page); color:var(--text-3); }
.btn.primary { flex: 1; background:var(--primary); color:var(--on-accent); font-weight: 600; }
.btn.disabled { opacity: 0.6; }
</style>
