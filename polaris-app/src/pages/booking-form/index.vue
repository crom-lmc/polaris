<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="新建预定" />
    <view class="hero">
      <text class="hero-title">新建预定</text>
      <text class="hero-sub">{{ roomName }} · {{ date }} {{ start }}–{{ end }}</text>
    </view>

    <view class="card">
      <view class="f-item">
        <text class="f-label">会议室</text>
        <view class="f-value">{{ roomName }}</view>
      </view>
      <view class="f-item">
        <text class="f-label">日期 / 时段</text>
        <view class="f-value">{{ date }} · {{ start }}–{{ end }}</view>
      </view>
      <view class="f-item">
        <text class="f-label">会议主题 <text class="req">*</text></text>
        <input class="f-input" v-model="title" placeholder="请输入会议主题" placeholder-class="ph" />
      </view>
      <view class="f-item">
        <text class="f-label">参会人数 <text class="req">*</text></text>
        <input class="f-input" type="number" v-model="countText" placeholder="请输入人数" placeholder-class="ph" />
        <text v-if="overCapacity" class="f-warn">超过舒适人数，建议换更大房间</text>
      </view>
      <view class="f-item">
        <text class="f-label">邀请参会人（可选）</text>
        <input class="f-input" v-model="keyword" placeholder="输入姓名/工号搜索" placeholder-class="ph" @confirm="searchEmployees" />
        <view class="emp-results" v-if="employees.length">
          <view
            v-for="e in employees" :key="e.accountId"
            class="emp-row" :class="{ picked: attendeeIds.includes(e.accountId) }"
            @tap="toggleAttendee(e.accountId)"
          >
            <text>{{ e.name }}（{{ e.empNo }}）</text>
            <text class="emp-check">{{ attendeeIds.includes(e.accountId) ? '✓' : '+' }}</text>
          </view>
        </view>
        <view v-if="attendeeIds.length" class="attendee-tags">
          <text v-for="id in attendeeIds" :key="id" class="attendee-tag" @tap="toggleAttendee(id)">
            {{ attendeeName(id) }} ✕
          </text>
        </view>
      </view>
      <view class="f-item">
        <text class="f-label">备注</text>
        <textarea class="f-textarea" v-model="remark" placeholder="补充说明（可选）" placeholder-class="ph" />
      </view>
    </view>

    <view class="footer">
      <view class="btn ghost" @tap="goBack">取消</view>
      <view class="btn primary" :class="{ disabled: saving }" @tap="submit">
        {{ saving ? '提交中…' : '确定预定' }}
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { computed, onMounted, ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import {
  bookingEndDateTime, createBooking, fetchBookingConfig, fetchRooms, fetchSchedule,
  searchMeetingEmployees, selectedMinutes,
  type EmployeeOption, type RoomMeta, type Slot,
} from '@/services/meeting-api'
import { workSlots } from '@/services/booking-utils'
import { emit, EV_BOOKING_CHANGED } from '@/shared/bus'

const roomId = ref('')
const roomName = ref('')
const date = ref('')
const start = ref('')
const end = ref('')
const city = ref('')

const title = ref('')
const attendeeCount = ref(1)
const remark = ref('')
const attendeeIds = ref<string[]>([])
const keyword = ref('')
const employees = ref<EmployeeOption[]>([])
/** 全体员工缓存：搜索结果不足 5 条时用于补足，保证至少展示 5 人 */
const allEmployees = ref<EmployeeOption[]>([])
const roomMeta = ref<RoomMeta | null>(null)
const roomSlots = ref<Slot[]>([])
const maxMinutes = ref(0)
const bannedUntil = ref('')
const saving = ref(false)

const countText = computed({
  get: () => String(attendeeCount.value),
  set: (v) => { attendeeCount.value = Math.max(1, Number(v) || 1) },
})
const overCapacity = computed(() => {
  const c = roomMeta.value?.comfortCapacity
  return !!c && attendeeCount.value > c
})
const durationExceeded = computed(() => {
  if (!maxMinutes.value || !start.value || !end.value) return false
  return selectedMinutes(roomSlots.value, start.value, end.value) > maxMinutes.value
})

function decode(s: string): string {
  try { return decodeURIComponent(s) } catch { return s }
}

onLoad((options) => {
  roomId.value = (options?.roomId as string) || ''
  roomName.value = decode((options?.roomName as string) || '')
  date.value = (options?.date as string) || ''
  start.value = (options?.start as string) || ''
  end.value = (options?.end as string) || ''
  city.value = decode((options?.city as string) || '')
})

onMounted(() => { void loadMeta() })

async function loadMeta() {
  try {
    const [, rooms, slots] = await Promise.all([
      fetchBookingConfig().then((c) => {
        maxMinutes.value = c.maxMinutes || 0
        if (c.bannedUntil) bannedUntil.value = String(c.bannedUntil).slice(0, 16).replace('T', ' ')
      }).catch(() => undefined),
      fetchRooms(city.value || undefined).catch(() => [] as RoomMeta[]),
      roomId.value && date.value
        ? fetchScheduleSlots().catch(() => [] as Slot[])
        : Promise.resolve([] as Slot[]),
    ])
    roomMeta.value = rooms.find((r) => r.id === roomId.value) || null
    roomSlots.value = slots
    await searchEmployees()
  } catch { /* 容错：表单仍可填，时长校验降级为不检查 */ }
}

async function fetchScheduleSlots(): Promise<Slot[]> {
  const schedule = await fetchSchedule({ date: date.value, city: city.value || undefined, roomId: roomId.value })
  const room = schedule.rooms.find((r) => r.roomId === roomId.value) || schedule.rooms[0]
  return room ? workSlots(room.slots) : []
}

const MIN_ATTENDEE_OPTIONS = 5

async function searchEmployees() {
  try {
    const kw = keyword.value.trim()
    // 首次加载先缓存一份全体员工（空关键词），用于搜索结果过少时补足
    if (!allEmployees.value.length) {
      try { allEmployees.value = await searchMeetingEmployees('') } catch { allEmployees.value = [] }
    }
    // 空关键词直接用缓存，避免重复请求
    let list = kw ? (await searchMeetingEmployees(kw) || []) : [...allEmployees.value]
    // 关键词命中不足 5 条时，用全体员工里未命中的补到 5 条，保证列表至少展示 5 人
    if (list.length < MIN_ATTENDEE_OPTIONS && allEmployees.value.length) {
      const picked = new Set(list.map((e) => e.accountId))
      const seen = picked
      for (const e of allEmployees.value) {
        if (list.length >= MIN_ATTENDEE_OPTIONS) break
        if (seen.has(e.accountId)) continue
        list.push(e)
        seen.add(e.accountId)
      }
    }
    employees.value = list
  } catch {
    employees.value = []
  }
}
function toggleAttendee(id: string) {
  const i = attendeeIds.value.indexOf(id)
  if (i >= 0) attendeeIds.value.splice(i, 1)
  else attendeeIds.value.push(id)
}
function attendeeName(id: string): string {
  return employees.value.find((e) => e.accountId === id)?.name || id
}

function goBack() { uni.navigateBack() }

async function submit() {
  if (!title.value.trim()) { uni.showToast({ title: '请输入会议主题', icon: 'none' }); return }
  if (!roomId.value || !start.value || !end.value) { uni.showToast({ title: '缺少会议室或时段', icon: 'none' }); return }
  if (bannedUntil.value) { uni.showToast({ title: '爽约限制期内不可预约', icon: 'none' }); return }
  if (durationExceeded.value) {
    uni.showToast({ title: `单次最长 ${maxMinutes.value} 分钟`, icon: 'none' }); return
  }
  saving.value = true
  try {
    await createBooking({
      roomId: roomId.value,
      title: title.value.trim(),
      startTime: `${date.value}T${start.value}:00`,
      endTime: bookingEndDateTime(date.value, end.value),
      attendeeCount: attendeeCount.value,
      attendeeIds: [...attendeeIds.value],
      remark: remark.value.trim() || undefined,
    })
    emit(EV_BOOKING_CHANGED, roomId.value)
    uni.showToast({ title: '预定成功', icon: 'success' })
    setTimeout(() => {
      // 列表页在两页之前（选时页 → 表单页）；返回两级回到档期列表
      uni.navigateBack({ delta: 2, fail: () => uni.navigateBack() })
    }, 600)
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '预定失败', icon: 'none' })
  } finally {
    saving.value = false
  }
}

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: calc(148rpx + env(safe-area-inset-bottom)); }
.hero { background:var(--bg-card); padding: 28rpx; }
.hero-title { display: block; font-size: 34rpx; font-weight: 600; color:var(--text-1); }
.hero-sub { display: block; margin-top: 8rpx; font-size: 24rpx; color:var(--text-4); }
.card { background:var(--bg-card); margin-top: 20rpx; padding: 0 28rpx; }
.f-item { padding: 20rpx 0; border-bottom:2rpx solid var(--line); }
.f-label { display: block; font-size: 26rpx; color:var(--text-3); margin-bottom: 12rpx; }
.req { color:var(--danger); }
.f-value { font-size: 28rpx; color:var(--text-1); padding: 4rpx 0; }
.f-input {
  width: 100%; box-sizing: border-box; min-height: 76rpx; padding: 14rpx 18rpx;
  background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx; font-size: 28rpx;
}
.f-textarea { width: 100%; box-sizing: border-box; min-height: 140rpx; padding: 14rpx 18rpx; background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx; font-size: 28rpx; }
.ph { color:var(--text-5); }
.f-warn { display: block; margin-top: 10rpx; font-size: 22rpx; color:var(--fg-warn); }
.emp-results { margin-top: 12rpx; max-height: 400rpx; overflow: auto; border:2rpx solid var(--line); border-radius:12rpx; }
.emp-row { display: flex; align-items: center; justify-content: space-between; padding: 20rpx 18rpx; font-size: 26rpx; border-bottom:2rpx solid var(--line); }
.emp-row.picked { color:var(--primary); background:var(--tint-brand); }
.emp-check { font-size: 28rpx; }
.attendee-tags { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.attendee-tag { padding: 8rpx 16rpx; font-size: 22rpx; color:var(--primary); background:var(--tint-brand); border-radius:20rpx; }

.footer {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 20;
  background:var(--bg-card); box-shadow: 0 -4rpx 16rpx rgba(0,0,0,0.06);
  padding: 16rpx 28rpx calc(16rpx + env(safe-area-inset-bottom));
  display: flex; gap: 20rpx;
}
.btn { height: 88rpx; border-radius:20rpx; font-size: 28rpx; display: flex; align-items: center; justify-content: center; }
.btn.ghost { flex: 0 0 28%; background:var(--bg-page); color:var(--text-3); }
.btn.primary { flex: 1; background:var(--primary); color:var(--on-accent); font-weight: 600; }
.btn.disabled { opacity: 0.6; }
</style>
