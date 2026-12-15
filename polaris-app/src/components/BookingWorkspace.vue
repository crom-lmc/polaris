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

    <!-- 会议室卡片列表：每间一行 08:00–22:00 时间条，点空闲格进选时弹窗 -->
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
            v-for="s in workSlots(room)" :key="s.start"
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

    <!-- 选时弹窗：垂直 30 分钟刻度，点起点再点更晚的空闲格 -->
    <view v-if="pickerOpen" class="mask" @tap="pickerOpen = false">
      <view class="sheet" @tap.stop>
        <view class="sheet-head">
          <text class="sheet-title">{{ pickerRoom?.name }} · {{ pickerDate }}</text>
          <text class="sheet-close" @tap="pickerOpen = false">✕</text>
        </view>
        <view class="picker-tip">点开始时间，再点更晚的空闲时间确定结束（30 分钟一格）</view>
        <scroll-view class="picker-list" scroll-y>
          <view
            v-for="s in pickerSlots" :key="s.start"
            class="picker-row" :class="[s.state, { chosen: isPicked(s) }]"
            @tap="onPickSlot(s)"
          >
            <text class="pr-dot" />
            <text class="pr-time">{{ s.start }}</text>
            <text class="pr-label">{{ slotLabel(s) }}</text>
          </view>
        </scroll-view>
        <view class="picker-footer">
          <text class="pf-text">已选 {{ pickerDate }} {{ pickerRangeText || '—' }}</text>
          <view class="btn-primary small" :class="{ disabled: !pickerRange }" @tap="confirmPicker">去预定</view>
        </view>
      </view>
    </view>

    <!-- 新建预定表单：会议室/日期/时段只读，主题/人数/参会人/备注可填 -->
    <view v-if="formOpen" class="form-mask">
      <view class="form-sheet">
        <view class="sheet-head">
          <text class="sheet-title">新建预定</text>
          <text class="sheet-close" @tap="formOpen = false">✕</text>
        </view>
        <scroll-view class="form-body" scroll-y>
          <view class="f-item">
            <text class="f-label">会议室</text>
            <view class="f-value">{{ selectedRoomName }}</view>
          </view>
          <view class="f-item">
            <text class="f-label">日期 / 时段</text>
            <view class="f-value">{{ form.date }} · {{ rangeText }}</view>
          </view>
          <view class="f-item">
            <text class="f-label">会议主题 <text class="req">*</text></text>
            <input class="f-input" v-model="form.title" placeholder="请输入会议主题" placeholder-class="ph" />
          </view>
          <view class="f-item">
            <text class="f-label">参会人数 <text class="req">*</text></text>
            <input class="f-input" type="number" v-model="attendeeCountText" placeholder="请输入人数" placeholder-class="ph" />
            <text v-if="overCapacity" class="f-warn">超过舒适人数，建议换更大房间</text>
          </view>
          <view class="f-item">
            <text class="f-label">邀请参会人（可选）</text>
            <input class="f-input" v-model="employeeKeyword" placeholder="输入姓名/工号搜索" placeholder-class="ph" @confirm="searchEmployees" />
            <view class="emp-results" v-if="employeeOptions.length">
              <view
                v-for="e in employeeOptions" :key="e.accountId"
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
        </scroll-view>
        <view class="form-footer">
          <view class="btn-ghost" @tap="formOpen = false">取消</view>
          <view class="btn-primary" :class="{ disabled: saving }" @tap="submit">
            {{ saving ? '提交中…' : '确定预定' }}
          </view>
        </view>
      </view>
    </view>

    <!-- 会议室简介弹窗 -->
    <view v-if="introOpen" class="mask" @tap="introOpen = false">
      <view class="sheet intro-sheet" @tap.stop>
        <view class="sheet-head">
          <text class="sheet-title">会议室简介</text>
          <text class="sheet-close" @tap="introOpen = false">✕</text>
        </view>
        <scroll-view class="intro-body" scroll-y>
          <template v-if="introRoom">
            <view class="intro-title">{{ introRoom.name }}<text v-if="introRoom.roomNo">（{{ introRoom.roomNo }}）</text></view>
            <view class="intro-kv"><text class="ik">位置</text><text class="iv">{{ [introRoom.buildingName, introRoom.floorNo].filter(Boolean).join(' · ') || '—' }}</text></view>
            <view class="intro-kv"><text class="ik">类型</text><text class="iv">{{ dictLabel('meeting.room_type', introRoom.roomType) }}</text></view>
            <view class="intro-kv"><text class="ik">容量</text><text class="iv">最多 {{ introRoom.maxCapacity }} 人（舒适 {{ introRoom.comfortCapacity || '—' }} 人）</text></view>
            <view class="intro-kv"><text class="ik">设备</text><text class="iv">{{ introDeviceText(introRoom) }}</text></view>
            <view v-if="introRoom.remark" class="intro-remark">{{ introRoom.remark }}</view>
          </template>
          <view v-else class="state">加载中…</view>
        </scroll-view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  bookingEndDateTime, createBooking, fetchBookingConfig, fetchMeetingDicts, fetchMeetingMe,
  fetchRooms, fetchSchedule, pickRange, searchMeetingEmployees, selectedMinutes,
  type BookingConfig, type DictItem, type EmployeeOption, type RoomMeta, type RoomSchedule, type Slot,
} from '@/services/meeting-api'

const today = formatDate(new Date())
const city = ref('')
const cityOptions = ref<Array<{ label: string; value: string }>>([])
const date = ref(today)
const maxDays = ref(7)
const maxMinutes = ref(0)
const bannedUntil = ref('')
const filterType = ref('')
const dicts = reactive<Record<string, DictItem[]>>({})
const schedule = reactive<{ date: string; rooms: RoomSchedule[] }>({ date: today, rooms: [] })
const roomMeta = reactive<Record<string, RoomMeta>>({})
const employees = ref<EmployeeOption[]>([])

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
function workSlots(room: RoomSchedule): Slot[] {
  return room.slots.filter((s) => s.start >= '08:00' && s.start < '22:00')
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
    maxMinutes.value = config.maxMinutes || 0
    bannedUntil.value = config.bannedUntil ? String(config.bannedUntil).slice(0, 16).replace('T', ' ') : ''
    const cityDict = dicts['ehr.job_city'] || []
    cityOptions.value = cityDict.map((d) => ({ label: d.label, value: d.value }))
    city.value = me.city || cityOptions.value[0]?.value || ''
    // 员工默认列表预拉一次，参会人下拉一点就有数据
    void searchEmployees()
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

// ---- 选时弹窗 ----
const pickerOpen = ref(false)
const pickerRoom = ref<RoomSchedule | null>(null)
const pickerDate = ref('')
const pickerRange = ref<{ start: string; end: string } | null>(null)
const pickerSlots = computed<Slot[]>(() => pickerRoom.value ? workSlots(pickerRoom.value) : [])
const pickerRangeText = computed(() => pickerRange.value ? `${pickerRange.value.start}–${pickerRange.value.end}` : '')

function slotLabel(s: Slot): string {
  if (s.state === 'FREE') return '空闲'
  if (s.state === 'MINE') return `我的预约${s.title ? ' · ' + s.title : ''}`
  if (s.state === 'OTHERS') {
    const who = (s.creatorName || '他人').replace(/（[^）]*）$/, '')
    return `${who}预约的${s.title || '会议'}`
  }
  if (s.state === 'PAST') return '已过去'
  if (s.state === 'DISABLED') return '房间不可用'
  return '不可选'
}
function isPicked(s: Slot): boolean {
  const r = pickerRange.value
  return !!r && s.start >= r.start && s.start < r.end
}
function onSlotTap(room: RoomSchedule, cell: Slot) {
  if (cell.state !== 'FREE') return
  pickerRoom.value = room
  pickerDate.value = date.value
  pickerRange.value = { start: cell.start, end: cell.end }
  pickerOpen.value = true
}
function onPickSlot(cell: Slot) {
  const next = pickRange(pickerSlots.value, pickerRange.value || undefined, cell)
  if (next) pickerRange.value = next
  else if (cell.state === 'FREE') pickerRange.value = { start: cell.start, end: cell.end }
}

// ---- 新建预定表单 ----
const formOpen = ref(false)
const saving = ref(false)
const form = reactive({
  roomId: '', date: '', title: '', attendeeCount: 1, attendeeIds: [] as string[], remark: '',
})
const range = ref<{ start: string; end: string } | null>(null)
const rangeText = computed(() => range.value ? `${range.value.start}–${range.value.end}` : '—')
const attendeeCountText = computed({
  get: () => String(form.attendeeCount),
  set: (v) => { form.attendeeCount = Math.max(1, Number(v) || 1) },
})
const selectedRoom = computed(() => schedule.rooms.find((r) => r.roomId === form.roomId))
const selectedRoomName = computed(() => selectedRoom.value?.name || form.roomId)
const overCapacity = computed(() => {
  const c = metaOf(selectedRoom.value)?.comfortCapacity
  return !!c && form.attendeeCount > c
})
const durationExceeded = computed(() => {
  if (!range.value || !maxMinutes.value) return false
  return selectedMinutes(selectedRoom.value?.slots || [], range.value.start, range.value.end) > maxMinutes.value
})

const employeeKeyword = ref('')
const employeeOptions = ref<EmployeeOption[]>([])
async function searchEmployees() {
  try { employeeOptions.value = await searchMeetingEmployees(employeeKeyword.value) }
  catch { employeeOptions.value = [] }
}
function toggleAttendee(id: string) {
  const i = form.attendeeIds.indexOf(id)
  if (i >= 0) form.attendeeIds.splice(i, 1)
  else form.attendeeIds.push(id)
}
function attendeeName(id: string): string {
  return employeeOptions.value.find((e) => e.accountId === id)?.name || id
}

function confirmPicker() {
  if (!pickerRoom.value || !pickerRange.value) return
  if (bannedUntil.value) {
    uni.showToast({ title: '爽约限制期内不可预约', icon: 'none' }); return
  }
  form.roomId = pickerRoom.value.roomId
  form.date = pickerDate.value
  range.value = { ...pickerRange.value }
  form.title = ''
  form.attendeeCount = 1
  form.attendeeIds = []
  form.remark = ''
  pickerOpen.value = false
  formOpen.value = true
  void searchEmployees()
}

async function submit() {
  if (!form.title.trim()) { uni.showToast({ title: '请输入会议主题', icon: 'none' }); return }
  if (!range.value) { uni.showToast({ title: '请选择时段', icon: 'none' }); return }
  if (durationExceeded.value) {
    uni.showToast({ title: `单次最长 ${maxMinutes.value} 分钟`, icon: 'none' }); return
  }
  saving.value = true
  try {
    await createBooking({
      roomId: form.roomId,
      title: form.title.trim(),
      startTime: `${form.date}T${range.value.start}:00`,
      endTime: bookingEndDateTime(form.date, range.value.end),
      attendeeCount: form.attendeeCount,
      attendeeIds: form.attendeeIds,
      remark: form.remark.trim() || undefined,
    })
    formOpen.value = false
    uni.showToast({ title: '预定成功', icon: 'success' })
    await loadSchedule()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '预定失败', icon: 'none' })
  } finally {
    saving.value = false
  }
}

// ---- 会议室简介 ----
const introOpen = ref(false)
const introRoom = ref<RoomMeta | null>(null)
function openIntro(room: RoomSchedule) {
  const meta = metaOf(room)
  introRoom.value = meta || {
    id: room.roomId, name: room.name, maxCapacity: room.maxCapacity,
    comfortCapacity: room.comfortCapacity, devices: room.devices?.map((code) => ({ deviceCode: code, qty: 1 })),
  }
  introOpen.value = true
}
function introDeviceText(room: RoomMeta): string {
  const list = room.devices || []
  if (!list.length) return '暂无设备'
  return list.map((d) => `${deviceDict.value.find((x) => x.value === d.deviceCode)?.label || d.deviceCode} ×${d.qty}`).join('，')
}

// ---- 日期工具（不依赖 dayjs，App 端避免多余依赖）----
function formatDate(d: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}
function addDays(base: Date, n: number): Date {
  const d = new Date(base.getFullYear(), base.getMonth(), base.getDate())
  d.setDate(d.getDate() + n)
  return d
}

onMounted(() => { void loadAll() })
</script>

<style scoped>
.booking-page { min-height: 100vh; background: #f5f6f8; padding-bottom: 28rpx; }

.toolbar {
  position: sticky; top: 0; z-index: 10; background: #fff;
  padding: 16rpx 24rpx 12rpx; box-shadow: 0 2rpx 12rpx rgba(0,0,0,0.04);
}
.tool-row { display: flex; align-items: center; justify-content: space-between; }
.city-pick {
  display: flex; align-items: center; gap: 10rpx; padding: 10rpx 20rpx;
  background: #f5f6f8; border-radius: 28rpx; font-size: 26rpx; color: #111827;
}
.caret { color: #9ca3af; font-size: 22rpx; }
.range-hint { font-size: 20rpx; color: #9ca3af; }
.date-chips, .type-chips { margin-top: 14rpx; white-space: nowrap; }
.date-row, .type-row { display: inline-flex; gap: 14rpx; padding-bottom: 4rpx; }
.date-chip, .type-chip {
  padding: 10rpx 22rpx; font-size: 24rpx; color: #6b7280;
  background: #f5f6f8; border-radius: 28rpx;
}
.date-chip.active, .type-chip.active { color: #fff; background: #2f54eb; }

.alert {
  margin: 16rpx 24rpx 0; padding: 16rpx 20rpx; font-size: 22rpx; color: #ad4e00;
  background: #fff7e6; border-radius: 10rpx;
}
.alert.error { color: #cf1322; background: #fff1f0; }
.retry { text-decoration: underline; }

.list { padding: 20rpx 24rpx 0; }
.state { text-align: center; padding: 100rpx 0; font-size: 26rpx; color: #9ca3af; }
.state.empty { display: flex; flex-direction: column; align-items: center; }
.empty-big {
  width: 112rpx; height: 112rpx; border-radius: 28rpx; background: #eef2ff;
  color: #2f54eb; font-size: 44rpx; font-weight: 700;
  display: flex; align-items: center; justify-content: center;
}
.empty-title { margin-top: 28rpx; font-size: 28rpx; color: #374151; }
.empty-sub { margin-top: 10rpx; font-size: 24rpx; color: #9ca3af; }

.room-card {
  background: #fff; border-radius: 16rpx; padding: 24rpx 24rpx 20rpx;
  margin-bottom: 20rpx; box-shadow: 0 4rpx 16rpx rgba(0,0,0,0.03);
}
.rc-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12rpx; }
.rc-title { display: flex; align-items: center; flex-wrap: wrap; gap: 10rpx; min-width: 0; }
.rc-name { font-size: 28rpx; font-weight: 600; color: #111827; }
.tag { font-size: 20rpx; padding: 4rpx 12rpx; border-radius: 20rpx; }
.tag.orange { color: #d46b08; background: #fff7e6; }
.tag.blue { color: #0958d9; background: #e6f4ff; }
.rc-link { flex: 0 0 auto; font-size: 22rpx; color: #2f54eb; }
.rc-sub { font-size: 22rpx; color: #6b7280; margin: 10rpx 0 16rpx; }
.rc-slots {
  display: grid; grid-template-columns: repeat(28, minmax(0, 1fr)); gap: 2rpx;
  background: #e5e6eb; padding: 2rpx; border-radius: 6rpx; overflow: hidden;
}
.rc-slot { height: 30rpx; background: #fff; }
.rc-slot.FREE { background: #e8f7ee; }
.rc-slot.MINE { background: #13a8a8; }
.rc-slot.OTHERS { background: #4c8dff; }
.rc-slot.PAST { background: repeating-linear-gradient(45deg, #f0f0f0 0 4rpx, #dedede 4rpx 8rpx); }
.rc-slot.DISABLED, .rc-slot.UNSELECTABLE { background: #bfbfbf; }
.rc-legend { display: flex; gap: 24rpx; margin-top: 16rpx; font-size: 20rpx; color: #9ca3af; }
.rc-legend text { display: inline-flex; align-items: center; gap: 6rpx; }
.dot { width: 14rpx; height: 14rpx; border-radius: 4rpx; display: inline-block; }
.dot.free { background: #e8f7ee; } .dot.mine { background: #13a8a8; }
.dot.others { background: #4c8dff; }
.dot.past { background: repeating-linear-gradient(45deg, #f0f0f0 0 3rpx, #dedede 3rpx 6rpx); }

.mask, .form-mask {
  position: fixed; inset: 0; z-index: 100; background: rgba(0,0,0,0.45);
  display: flex; align-items: flex-end;
}
.sheet, .form-sheet {
  width: 100%; background: #fff; border-radius: 24rpx 24rpx 0 0;
  max-height: 88vh; display: flex; flex-direction: column;
}
.form-sheet { height: 88vh; }
.sheet-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 28rpx 28rpx 20rpx; border-bottom: 2rpx solid #f0f0f0;
}
.sheet-title { font-size: 30rpx; font-weight: 600; color: #111827; }
.sheet-close { font-size: 28rpx; color: #9ca3af; padding: 0 8rpx; }
.picker-tip { font-size: 22rpx; color: #9ca3af; padding: 16rpx 28rpx 8rpx; }
.picker-list { flex: 1; min-height: 200rpx; padding: 0 28rpx; }
.picker-row {
  display: flex; align-items: center; gap: 16rpx; padding: 20rpx 4rpx;
  border-bottom: 2rpx solid #f5f6f8; font-size: 26rpx;
}
.picker-row.FREE { color: #111827; }
.picker-row:not(.FREE):not(.chosen) { color: #9ca3af; }
.picker-row.chosen { background: rgba(19,168,168,0.08); }
.picker-row.chosen .pr-time { color: #13a8a8; font-weight: 600; }
.pr-dot { width: 14rpx; height: 14rpx; border-radius: 50%; background: #bfbfbf; flex: 0 0 auto; }
.picker-row.FREE .pr-dot { background: #52c41a; }
.picker-row.MINE .pr-dot { background: #13a8a8; }
.picker-row.OTHERS .pr-dot { background: #4c8dff; }
.pr-time { width: 96rpx; flex: 0 0 auto; }
.pr-label { flex: 1; text-align: right; font-size: 22rpx; color: #9ca3af; overflow: hidden; white-space: nowrap; }
.picker-footer, .form-footer {
  display: flex; align-items: center; gap: 20rpx;
  padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
  border-top: 2rpx solid #f0f0f0; background: #fff;
}
.pf-text { flex: 1; font-size: 22rpx; color: #6b7280; }

.form-body { flex: 1; padding: 8rpx 28rpx; }
.f-item { padding: 20rpx 0; border-bottom: 2rpx solid #f5f6f8; }
.f-label { display: block; font-size: 26rpx; color: #4b5563; margin-bottom: 12rpx; }
.req { color: #cf1322; }
.f-value { font-size: 28rpx; color: #111827; padding: 12rpx 0; }
.f-input {
  width: 100%; box-sizing: border-box; min-height: 76rpx; padding: 14rpx 18rpx;
  background: #f8f9fb; border: 2rpx solid #eef0f4; border-radius: 12rpx; font-size: 28rpx;
}
.f-textarea { width: 100%; box-sizing: border-box; min-height: 140rpx; padding: 14rpx 18rpx; background: #f8f9fb; border: 2rpx solid #eef0f4; border-radius: 12rpx; font-size: 28rpx; }
.ph { color: #9ca3af; }
.f-warn { display: block; margin-top: 10rpx; font-size: 22rpx; color: #ad4e00; }
.emp-results { margin-top: 12rpx; max-height: 240rpx; overflow: auto; border: 2rpx solid #eef0f4; border-radius: 12rpx; }
.emp-row { display: flex; align-items: center; justify-content: space-between; padding: 16rpx 18rpx; font-size: 26rpx; border-bottom: 2rpx solid #f5f6f8; }
.emp-row.picked { color: #2f54eb; background: #eef2ff; }
.emp-check { font-size: 28rpx; }
.attendee-tags { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 12rpx; }
.attendee-tag { padding: 8rpx 16rpx; font-size: 22rpx; color: #2f54eb; background: #eef2ff; border-radius: 20rpx; }

.btn-primary {
  flex: 1; height: 88rpx; border-radius: 44rpx; background: #2f54eb; color: #fff;
  font-size: 30rpx; font-weight: 600; display: flex; align-items: center; justify-content: center;
}
.btn-primary.small { flex: 0 0 auto; padding: 0 40rpx; height: 72rpx; font-size: 26rpx; }
.btn-primary.disabled, .btn-ghost.disabled { opacity: 0.6; }
.btn-ghost {
  flex: 0 0 28%; height: 88rpx; border-radius: 44rpx; background: #f5f6f8; color: #4b5563;
  font-size: 30rpx; display: flex; align-items: center; justify-content: center;
}

.intro-sheet { max-height: 80vh; }
.intro-body { padding: 24rpx 28rpx; }
.intro-title { font-size: 32rpx; font-weight: 600; color: #111827; margin-bottom: 20rpx; }
.intro-title text { font-size: 24rpx; font-weight: 400; color: #9ca3af; }
.intro-kv { display: flex; gap: 20rpx; padding: 14rpx 0; border-bottom: 2rpx solid #f5f6f8; font-size: 26rpx; }
.ik { flex: 0 0 120rpx; color: #9ca3af; }
.iv { flex: 1; color: #374151; }
.intro-remark { margin-top: 20rpx; font-size: 26rpx; color: #4b5563; line-height: 1.6; white-space: pre-wrap; }
</style>
