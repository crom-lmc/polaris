<template>
  <view class="page" :class="themeClass">
    <!-- 页签吸顶（对齐 PC：已预约/已开始/已结束/已取消 + 角标） -->
    <view class="tabs" :style="{ top: 'var(--nav-total-height)' }">
      <view
        v-for="t in tabs" :key="t.key"
        class="tab" :class="{ active: tab === t.key }"
        @tap="switchTab(t.key)"
      >{{ t.label }}<text class="tab-cnt">{{ counts[t.key] || 0 }}</text></view>
    </view>

    <!-- 筛选栏：城市 / 状态 / 搜索 / 筛选弹层 -->
    <view class="filterbar" :style="{ top: 'var(--sticky-search-top)' }">
      <picker mode="selector" :range="cityLabels" :value="cityIndex" @change="onCityChange">
        <view class="fbtn">
          <text>{{ cityName || '全部城市' }}</text><text class="caret">▾</text>
        </view>
      </picker>
      <picker mode="selector" :range="statusLabels" :value="statusIndex" @change="onStatusChange">
        <view class="fbtn">
          <text>{{ statusName || '全部状态' }}</text><text class="caret">▾</text>
        </view>
      </picker>
      <view class="search">
        <input
          class="search-input" v-model="keyword" confirm-type="search"
          placeholder="主题 / 预定单号" placeholder-class="ph" @confirm="reload"
        />
        <text class="search-go" @tap="reload">搜索</text>
      </view>
      <text class="fiter-btn" @tap="filterOpen = true">筛选<template v-if="activeFilterCount">·{{ activeFilterCount }}</template></text>
    </view>

    <view class="hint">仅显示本人创建的预定</view>

    <view class="list">
      <view v-if="loading && !rows.length" class="state">加载中…</view>
      <view v-else-if="!rows.length" class="state empty">
        <text class="empty-big">会</text>
        <text class="empty-title">暂无预定</text>
        <text class="empty-sub">换个筛选条件或日期范围试试</text>
      </view>

      <view v-for="r in rows" :key="r.id" class="card">
        <view class="c-head">
          <text class="c-room">{{ r.roomName || '会议室' }}</text>
          <text class="status-tag" :class="statusClass(r.status)">{{ statusText(r) }}</text>
        </view>
        <view class="c-time">{{ (r.startTime || '').slice(0, 10) }} {{ timeRange(r) }}</view>
        <view class="c-title">{{ r.title }}</view>
        <view v-if="r.location" class="c-loc">{{ r.location }}</view>

        <view class="c-actions">
          <text v-if="can('meeting:booking:my-detail')" class="act" @tap="openDetail(r)">详情</text>
          <text v-if="r.status === 'PENDING' && can('meeting:booking:edit')" class="act" @tap="openEdit(r)">修改</text>
          <text v-if="r.status === 'PENDING' && can('meeting:booking:checkin')" class="act" @tap="act('checkin', r)">签到</text>
          <text v-if="r.status === 'CHECKED_IN' && can('meeting:booking:extend')" class="act" @tap="openExtend(r)">延时</text>
          <text v-if="r.status === 'PENDING' && can('meeting:booking:cancel')" class="act" @tap="act('cancel', r)">取消</text>
          <text v-if="['PENDING','CHECKED_IN'].includes(r.status) && can('meeting:booking:release')" class="act" @tap="act('release', r)">释放</text>
        </view>
      </view>

      <view v-if="rows.length && rows.length < total" class="load-more" @tap="loadMore">
        {{ loading ? '加载中…' : '加载更多' }}
      </view>
      <view v-else-if="rows.length" class="load-end">没有更多了</view>
    </view>

    <!-- 详情弹层：字段与 PC「会议详情」一致 -->
    <view v-if="detailOpen" class="mask" @tap="detailOpen = false">
      <view class="sheet" @tap.stop>
        <view class="sheet-head">
          <text class="sheet-title">会议详情</text>
          <text class="sheet-close" @tap.stop="detailOpen = false">×</text>
        </view>
        <view class="detail-row"><text class="d-label">主题</text><text class="d-value">{{ detail.title || '-' }}</text></view>
        <view class="detail-row"><text class="d-label">预定单号</text><text class="d-value">{{ detail.bookingNo || '-' }}</text></view>
        <view class="detail-row"><text class="d-label">时间</text><text class="d-value">{{ fullTime(detail) || '-' }}</text></view>
        <view class="detail-row"><text class="d-label">地点</text><text class="d-value">{{ detail.location || detail.roomName || '-' }}</text></view>
        <view class="detail-row"><text class="d-label">状态</text><text class="d-value">{{ statusText(detail) }}</text></view>
        <view class="detail-row"><text class="d-label">参会人数</text><text class="d-value">{{ detail.attendeeCount ?? '-' }}</text></view>
        <view class="detail-row"><text class="d-label">参会人</text><text class="d-value">{{ attendeeText(detail.attendeeIds) }}</text></view>
        <view class="detail-row"><text class="d-label">备注</text><text class="d-value">{{ detail.remark || '-' }}</text></view>
        <view class="sheet-footer">
          <text class="sbtn ghost" @tap.stop="detailOpen = false">关闭</text>
          <text
            v-if="detail.id && detail.status === 'PENDING' && can('meeting:booking:edit')"
            class="sbtn primary" @tap.stop="openEdit(detail as Booking)"
          >修改</text>
        </view>
      </view>
    </view>

    <!-- 延时弹层：30 分钟粒度，选晚于当前结束的时间 -->
    <view v-if="extendOpen" class="mask" @tap="extendOpen = false">
      <view class="sheet" @tap.stop>
        <view class="sheet-head">
          <text class="sheet-title">申请延时</text>
          <text class="sheet-close" @tap.stop="extendOpen = false">×</text>
        </view>
        <view class="extend-cur">当前结束：{{ editing?.endTime }}</view>
        <scroll-view class="time-list" scroll-y>
          <view
            v-for="opt in endTimeOptions" :key="opt"
            class="time-item" :class="{ picked: extendTime === opt }"
            @tap.stop="extendTime = opt"
          >{{ opt }}</view>
        </scroll-view>
        <view class="sheet-footer">
          <text class="sbtn ghost" @tap.stop="extendOpen = false">取消</text>
          <text class="sbtn primary" :class="{ disabled: saving }" @tap.stop="submitExtend">{{ saving ? '提交中…' : '确定' }}</text>
        </view>
      </view>
    </view>

    <!-- 筛选弹层：城市 / 状态 / 关键词 / 日期范围（对齐 PC 移动端筛选） -->
    <view v-if="filterOpen" class="mask" @tap="filterOpen = false">
      <view class="sheet" @tap.stop>
        <view class="sheet-head">
          <text class="sheet-title">筛选预定</text>
          <text class="sheet-close" @tap.stop="filterOpen = false">×</text>
        </view>
        <view class="f-item">
          <text class="f-label">城市</text>
          <picker mode="selector" :range="cityLabels" :value="cityIndex" @change="onCityChange">
            <view class="f-control">{{ cityName || '全部城市' }}</view>
          </picker>
        </view>
        <view class="f-item">
          <text class="f-label">状态</text>
          <picker mode="selector" :range="statusLabels" :value="statusIndex" @change="onStatusChange">
            <view class="f-control">{{ statusName || '全部状态' }}</view>
          </picker>
        </view>
        <view class="f-item">
          <text class="f-label">主题 / 预定单号</text>
          <input class="f-control" v-model="keyword" placeholder="输入关键词" placeholder-class="ph" />
        </view>
        <view class="f-item">
          <text class="f-label">开始日期</text>
          <view class="f-date-row">
            <picker class="f-date-picker" mode="date" :value="from" @change="onFromChange">
              <view class="f-control">{{ from || '不限' }}</view>
            </picker>
            <text v-if="from" class="f-clear" @tap.stop="clearFrom">×</text>
          </view>
        </view>
        <view class="f-item">
          <text class="f-label">结束日期</text>
          <view class="f-date-row">
            <picker class="f-date-picker" mode="date" :value="to" @change="onToChange">
              <view class="f-control">{{ to || '不限' }}</view>
            </picker>
            <text v-if="to" class="f-clear" @tap.stop="clearTo">×</text>
          </view>
        </view>
        <view class="sheet-footer between">
          <text class="sbtn ghost" @tap.stop="resetFilters">重置</text>
          <view class="footer-right">
            <text class="sbtn ghost" @tap.stop="filterOpen = false">取消</text>
            <text class="sbtn primary" @tap.stop="applyFilters">查看结果</text>
          </view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import { computed, onMounted, reactive, ref } from 'vue'
import {
  fetchMyBookings, fetchBookingCounts, fetchBookingDetail, fetchEmployeeNames,
  checkinBooking, cancelBooking, releaseBooking, extendBooking,
  fetchMeetingDicts, fetchMeetingMe,
  type Booking,
} from '@/services/meeting-api'
import {
  MY_BOOKING_TABS, addDays, formatDate,
  bookingStatusText, bookingStatusColor, bookingTimeRange, bookingFullTime,
} from '@/services/booking-utils'
import { emit, EV_BOOKING_CHANGED } from '@/shared/bus'

const tabs = MY_BOOKING_TABS
const tab = ref<string>('booked')
const counts = reactive<Record<string, number>>({ booked: 0, started: 0, ended: 0, cancelled: 0 })
const rows = ref<Booking[]>([])
const total = ref(0)
const page = ref(1)
const size = 20
const loading = ref(false)
const keyword = ref('')
const city = ref('')
const status = ref('')
const cityOptions = ref<Array<{ label: string; value: string }>>([])
const dicts = reactive<Record<string, Array<{ value: string; label: string }>>>({})
const permissions = ref<string[]>([])
const from = ref(formatDate(addDays(new Date(), -6)))
const to = ref(formatDate(new Date()))
const attendeeNames = ref<Record<string, string>>({})

const cityLabels = computed(() => ['全部城市', ...cityOptions.value.map((c) => c.label)])
const cityIndex = computed(() => Math.max(0, cityOptions.value.findIndex((c) => c.value === city.value) + 1))
const cityName = computed(() => cityOptions.value.find((c) => c.value === city.value)?.label || '')
const statusOptions = computed(() => dicts['meeting.booking_status'] || [])
const statusLabels = computed(() => ['全部状态', ...statusOptions.value.map((s) => s.label)])
const statusIndex = computed(() => Math.max(0, statusOptions.value.findIndex((s) => s.value === status.value) + 1))
const statusName = computed(() => statusOptions.value.find((s) => s.value === status.value)?.label || '')
const activeFilterCount = computed(() =>
  (city.value ? 1 : 0) + (status.value ? 1 : 0) + (keyword.value ? 1 : 0) +
  (from.value !== formatDate(addDays(new Date(), -6)) || to.value !== formatDate(new Date()) ? 1 : 0),
)

function can(code: string): boolean {
  // 权限列表未取到时放行，避免按钮全部消失；取到则严格按 meeting 应用权限过滤
  if (!permissions.value.length) return true
  return permissions.value.includes(code)
}

function statusLabel(value: string): string {
  return statusOptions.value.find((s) => s.value === value)?.label || value
}
function statusText(r: Partial<Booking>): string {
  return bookingStatusText(r.status || '', statusLabel(r.status || ''))
}
function statusClass(value: string): string {
  return `st-${bookingStatusColor(value)}`
}
function timeRange(r: Booking): string { return bookingTimeRange(r) }
function fullTime(r: Partial<Booking>): string {
  return bookingFullTime({ startTime: r.startTime || '', endTime: r.endTime || '' })
}
function attendeeText(ids?: string[]): string {
  return (ids || []).map((id) => attendeeNames.value[id] || id).join('、') || '-'
}
async function loadAttendeeNames(ids?: string[]) {
  const list = (ids || []).filter(Boolean)
  if (!list.length) { attendeeNames.value = {}; return }
  try { attendeeNames.value = await fetchEmployeeNames(list) } catch { attendeeNames.value = {} }
}

function onCityChange(e: unknown) {
  const idx = Number((e as { detail?: { value?: string | number } }).detail?.value ?? 0)
  city.value = idx === 0 ? '' : (cityOptions.value[idx - 1]?.value || '')
  void reload()
}
function onStatusChange(e: unknown) {
  const idx = Number((e as { detail?: { value?: string | number } }).detail?.value ?? 0)
  status.value = idx === 0 ? '' : (statusOptions.value[idx - 1]?.value || '')
  void reload()
}
function onFromChange(e: unknown) { from.value = String((e as { detail?: { value?: string } }).detail?.value || '') }
function onToChange(e: unknown) { to.value = String((e as { detail?: { value?: string } }).detail?.value || '') }
function clearFrom() { from.value = '' }
function clearTo() { to.value = '' }
function switchTab(key: string) { if (tab.value === key) return; tab.value = key; void reload() }

async function loadCounts() {
  try {
    const res = await fetchBookingCounts({
      city: city.value || undefined, status: status.value || undefined,
      keyword: keyword.value.trim() || undefined, from: from.value || undefined, to: to.value || undefined,
    })
    Object.assign(counts, res || {})
  } catch { /* 角标失败不影响列表 */ }
}
async function load(append = false) {
  if (loading.value) return
  loading.value = true
  try {
    const res = await fetchMyBookings({
      tab: tab.value, city: city.value || undefined, status: status.value || undefined,
      keyword: keyword.value.trim() || undefined, from: from.value || undefined, to: to.value || undefined,
      page: page.value, size,
    })
    const list = res?.list || []
    rows.value = append ? [...rows.value, ...list] : list
    total.value = res?.total || 0
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '加载预定失败', icon: 'none' })
  } finally { loading.value = false }
}
async function reload() { page.value = 1; await Promise.all([load(), loadCounts()]) }
function loadMore() { if (rows.value.length < total.value) { page.value += 1; void load(true) } }
function applyFilters() { filterOpen.value = false; reload() }
function resetFilters() {
  city.value = ''; status.value = ''; keyword.value = ''
  from.value = formatDate(addDays(new Date(), -6)); to.value = formatDate(new Date())
}

// ---- 详情 ----
const detailOpen = ref(false)
const detail = reactive<Partial<Booking>>({})
async function openDetail(r: Booking) {
  try {
    Object.assign(detail, await fetchBookingDetail(r.id))
    await loadAttendeeNames(detail.attendeeIds)
    detailOpen.value = true
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '加载详情失败', icon: 'none' })
  }
}

// ---- 签到 / 取消 / 释放 ----
function act(action: 'checkin' | 'cancel' | 'release', r: Booking) {
  const verbs = { checkin: '签到', cancel: '取消', release: '释放' }
  uni.showModal({
    title: `确认${verbs[action]}`,
    content: `${r.roomName || '会议室'}[${r.title}]`,
    success: async (res) => {
      if (!res.confirm) return
      try {
        if (action === 'checkin') await checkinBooking(r.id)
        if (action === 'cancel') await cancelBooking(r.id)
        if (action === 'release') await releaseBooking(r.id)
        uni.showToast({ title: `${verbs[action]}成功`, icon: 'success' })
        emit(EV_BOOKING_CHANGED, "")
        await Promise.all([load(), loadCounts()])
      } catch (e) {
        uni.showToast({ title: (e as Error)?.message || `${verbs[action]}失败`, icon: 'none' })
      }
    },
  })
}

// ---- 延时 ----
const extendOpen = ref(false)
const editing = ref<Booking>()
const extendTime = ref('')
const saving = ref(false)
const endTimeOptions = computed(() => {
  const list: string[] = []
  for (let h = 0; h < 24; h++) for (const m of ['00', '30']) list.push(`${String(h).padStart(2, '0')}:${m}`)
  list.push('24:00')
  const base = (editing.value?.endTime || '').slice(11, 16)
  return list.filter((t) => t === '24:00' || (base && t > base))
})
function openExtend(r: Booking) {
  editing.value = r
  extendTime.value = endTimeOptions.value[0] || ''
  extendOpen.value = true
}
function toEndDateTime(date: string, end: string): string {
  if (end === '24:00') {
    const [y, m, d] = date.split('-').map(Number)
    const next = new Date(y, m - 1, d + 1)
    const pad = (n: number) => String(n).padStart(2, '0')
    return `${next.getFullYear()}-${pad(next.getMonth() + 1)}-${pad(next.getDate())}T00:00:00`
  }
  return `${date}T${end}:00`
}
async function submitExtend() {
  if (!editing.value || !extendTime.value) return
  saving.value = true
  try {
    await extendBooking(editing.value.id, toEndDateTime((editing.value.startTime || '').slice(0, 10), extendTime.value))
    uni.showToast({ title: '延时成功', icon: 'success' })
    extendOpen.value = false
    emit(EV_BOOKING_CHANGED, "")
    await Promise.all([load(), loadCounts()])
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '延时失败', icon: 'none' })
  } finally { saving.value = false }
}

// ---- 修改：跳转独立页面（对齐 PC 修改抽屉） ----
function openEdit(r: Booking) {
  detailOpen.value = false
  const q = [
    `id=${encodeURIComponent(r.id)}`,
    `city=${encodeURIComponent(r.city || '')}`,
  ].join('&')
  uni.navigateTo({ url: `/pages/booking-edit/index?${q}` })
}

// ---- 筛选弹层 ----
const filterOpen = ref(false)

onMounted(async () => {
  tab.value = tabs.find((t) => t.key === 'booked')?.key || 'booked'
  try {
    const [dictMap, me] = await Promise.all([
      fetchMeetingDicts().catch(() => ({}) as Record<string, Array<{ value: string; label: string }>>),
      fetchMeetingMe().catch(() => null),
    ])
    Object.assign(dicts, dictMap)
    cityOptions.value = (dicts['ehr.job_city'] || []).map((d) => ({ label: d.label, value: d.value }))
    if (me?.city) city.value = me.city
    permissions.value = me?.permissions || []
  } catch { /* 容错：筛选降级为默认 */ }
  await Promise.all([load(), loadCounts()])
})

defineExpose({ loadMore, reload })
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: 40rpx; }
.tabs {
  position: -webkit-sticky; position: sticky; top: var(--nav-total-height);
  z-index: 20; display: flex; height: var(--tabs-h); box-sizing: border-box;
  gap: 16rpx; padding: 16rpx 28rpx;
  background:var(--bg-card); border-bottom: 2rpx solid var(--line);
}
.tab {
  flex: 1; display: flex; align-items: center; justify-content: center;
  text-align: center; height: 60rpx; font-size: 28rpx; color:var(--text-4);
  background: transparent; border-radius: 16rpx; white-space: nowrap;
}
.tab.active { color:var(--primary); background:var(--tint-brand); font-weight: 600; }
.tab-cnt { font-size: 20rpx; margin-left: 6rpx; opacity: 0.85; }

.filterbar {
  position: -webkit-sticky;
  position: sticky;
  top: var(--sticky-search-top);
  z-index: 19;
  display: flex; align-items: center; gap: 12rpx;
  padding: 16rpx 28rpx; background:var(--bg-page);
}
.fbtn {
  display: flex; align-items: center; gap: 6rpx; padding: 10rpx 16rpx;
  background:var(--bg-page); border-radius: 26rpx; font-size: 22rpx; color:var(--text-3); white-space: nowrap;
}
.caret { color:var(--text-5); font-size: 20rpx; }
.search { flex: 1; display: flex; align-items: center; gap: 8rpx; min-width: 0; }
.search-input {
  flex: 1; min-width: 0; height: 60rpx; box-sizing: border-box; padding: 0 18rpx;
  background:var(--bg-page); border-radius: 30rpx; font-size: 24rpx; color:var(--text-1);
}
.ph { color:var(--text-5); }
.search-go { flex: 0 0 auto; font-size: 24rpx; color:var(--primary); white-space: nowrap; }
.fiter-btn { flex: 0 0 auto; font-size: 22rpx; color:var(--primary); white-space: nowrap; }
.hint { padding: 4rpx 24rpx 12rpx; font-size: 20rpx; color:var(--text-5); }

.list { padding: 0 24rpx; }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 60vh; text-align: center; font-size: 26rpx; color:var(--text-5);
}
.empty-big {
  width: 112rpx; height: 112rpx; border-radius:28rpx; background:var(--tint-brand);
  color:var(--primary); font-size: 44rpx; font-weight: 700; display: flex; align-items: center; justify-content: center;
}
.empty-title { margin-top: 28rpx; font-size: 28rpx; color:var(--text-2); }
.empty-sub { margin-top: 10rpx; font-size: 24rpx; color:var(--text-5); }

.card {
  background:var(--bg-card); border:2rpx solid var(--line); border-radius:20rpx;
  padding: 22rpx 24rpx 8rpx; margin-bottom: 18rpx;
}
.c-head { display: flex; align-items: center; justify-content: space-between; gap: 12rpx; }
.c-room { font-size: 28rpx; font-weight: 600; color:var(--text-1); min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.status-tag { flex: 0 0 auto; font-size: 20rpx; padding: 4rpx 14rpx; border-radius: 20rpx; }
.st-blue { color:var(--fg-brand); background:var(--tint-brand); }
.st-green { color:var(--fg-lime); background:var(--tint-success); }
.st-default { color:var(--text-4); background:var(--bg-fill); }
.st-orange { color:var(--fg-warn); background:var(--tint-warn); }
.st-red { color:var(--danger); background:var(--tint-danger); }
.c-time { font-size: 24rpx; color:var(--text-3); margin-top: 10rpx; }
.c-title { font-size: 26rpx; color:var(--text-1b); margin-top: 8rpx; line-height: 1.4; }
.c-loc { font-size: 22rpx; color:var(--text-5); margin-top: 6rpx; }
.c-actions {
  display: flex; flex-wrap: wrap; gap: 26rpx; margin-top: 14rpx; padding: 14rpx 0 6rpx;
  border-top:2rpx solid var(--line);
}
.act { font-size: 24rpx; color:var(--primary); }
.load-more, .load-end { text-align: center; padding: 16rpx 0 32rpx; font-size: 24rpx; color:var(--text-5); }
.load-more { color:var(--primary); }

.mask {
  position: fixed; left: 0; right: 0; top: 0; bottom: 0; z-index: 200;
  display: flex; align-items: flex-end; justify-content: center; background:rgba(15,23,42,0.45);
}
.sheet {
  width: 100%; max-height: 86vh; box-sizing: border-box; display: flex; flex-direction: column;
  background:var(--bg-card); border-radius:28rpx 28rpx 0 0;
  padding: 28rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
}
.sheet-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 18rpx; }
.sheet-title { font-size: 34rpx; font-weight: 600; color:var(--text-1); }
.sheet-close { font-size: 44rpx; line-height: 44rpx; color:var(--text-5); padding: 0 8rpx; }
.detail-row { display: flex; gap: 20rpx; padding: 16rpx 0; border-bottom:2rpx solid var(--line); }
.d-label { width: 160rpx; flex: 0 0 auto; font-size: 26rpx; color:var(--text-5); }
.d-value { flex: 1; min-width: 0; font-size: 26rpx; color:var(--text-1); line-height: 1.5; word-break: break-all; }
.sheet-footer { display: flex; justify-content: flex-end; gap: 16rpx; padding-top: 24rpx; }
.sheet-footer.between { justify-content: space-between; }
.footer-right { display: flex; gap: 16rpx; }
.sbtn { font-size: 28rpx; padding: 16rpx 32rpx; border-radius:20rpx; }
.sbtn.ghost { color:var(--text-4); background:var(--bg-fill); }
.sbtn.primary { color:var(--on-accent); background:var(--primary); font-weight: 600; }
.sbtn.disabled { opacity: 0.6; }

.extend-cur { font-size: 26rpx; color:var(--text-3); padding-bottom: 14rpx; }
.time-list { max-height: 50vh; }
.time-item { padding: 20rpx; font-size: 28rpx; color:var(--text-1); border-bottom:2rpx solid var(--line); text-align: center; }
.time-item.picked { color:var(--primary); background:var(--tint-brand); font-weight: 600; }

.f-item { padding: 14rpx 0; }
.f-label { display: block; font-size: 24rpx; color:var(--text-5); margin-bottom: 10rpx; }
.f-control {
  width: 100%; box-sizing: border-box; min-height: 72rpx; padding: 14rpx 18rpx;
  background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx; font-size: 26rpx; color:var(--text-1);
}
.f-date-row { display: flex; align-items: center; gap: 12rpx; }
.f-date-picker { flex: 1; min-width: 0; }
.f-clear {
  flex: 0 0 56rpx; height: 56rpx; line-height: 52rpx; text-align: center;
  font-size: 34rpx; color:var(--text-5); background:var(--bg-soft);
  border:2rpx solid var(--line); border-radius: 50%;
}
</style>
