<template>
  <div class="ft-page">
    <section class="ft-head tabs-head">
      <div class="tabs" :class="{ 'mobile-tabs': mobile }">
        <template v-for="t in tabs" :key="t.key">
          <button v-if="store.can(t.perm)" :class="{ active: tab === t.key }" @click="switchTab(t.key)">
            {{ store.permName(t.perm, t.label) }} <em>{{ counts[t.key] || 0 }}</em>
          </button>
        </template>
      </div>
    </section>
    <section v-if="mobile" class="ft-head mobile-toolbar">
      <a-button size="small" @click="filterOpen = true">筛选<span v-if="activeFilterCount"> ·{{ activeFilterCount }}</span></a-button>
      <span class="mt-hint">仅显示本人创建的预定</span>
      <a-button v-if="store.can('meeting:booking:my-refresh')" size="small" @click="reload">{{ store.permName('meeting:booking:my-refresh', '刷新') }}</a-button>
    </section>
    <section v-else class="ft-head toolbar">
      <a-select v-model:value="city" :options="cityOptions" placeholder="城市" style="width: 120px" allow-clear @change="reload" />
      <a-select v-model:value="status" :options="statusOptions" placeholder="状态" style="width: 130px" allow-clear @change="reload" />
      <a-input-search v-model:value="keyword" placeholder="主题/预定单号" style="width: 190px" allow-clear @search="reload" />
      <a-range-picker v-model:value="rangeDates" format="YYYY-MM-DD" @change="reload" />
      <a-button v-if="store.can('meeting:booking:my-refresh')" @click="reload">{{ store.permName('meeting:booking:my-refresh', '刷新') }}</a-button>
      <span class="grow" />
      <span class="hint">仅显示本人创建的预定；被邀请人可从消息链接查看会议详情</span>
    </section>

    <!-- 移动端：卡片列表，字段与表格完全一致 -->
    <section v-if="mobile" class="ft-scroll mobile-booking-scroll">
      <div v-if="!loading && !visibleRows.length" class="mobile-empty">
        <a-empty description="暂无预定" />
      </div>
      <div v-for="record in visibleRows" :key="record.id" class="booking-card">
        <div class="bc-head">
          <strong>{{ record.roomName || '会议室' }}</strong>
          <a-tag :color="statusColor(record.status)">{{ statusText(record) }}</a-tag>
        </div>
        <div class="bc-time">{{ record.startTime?.slice(0, 10) }} {{ timeRange(record) }}</div>
        <div class="bc-title">{{ record.title }}</div>
        <div class="bc-loc" v-if="record.location">{{ record.location }}</div>
        <div class="bc-actions">
          <a v-if="store.can('meeting:booking:my-detail')" @click="openDetail(record.id)">{{ store.permName('meeting:booking:my-detail', '详情') }}</a>
          <a v-if="record.status === 'PENDING' && store.can('meeting:booking:edit')" @click="openEdit(record)">{{ store.permName('meeting:booking:edit', '修改') }}</a>
          <a v-if="record.status === 'PENDING' && store.can('meeting:booking:checkin')" @click="act('checkin', record)">{{ store.permName('meeting:booking:checkin', '签到') }}</a>
          <a v-if="record.status === 'CHECKED_IN' && store.can('meeting:booking:extend')" @click="openExtend(record)">{{ store.permName('meeting:booking:extend', '延时') }}</a>
          <a v-if="record.status === 'PENDING' && store.can('meeting:booking:cancel')" @click="act('cancel', record)">{{ store.permName('meeting:booking:cancel', '取消') }}</a>
          <a v-if="['PENDING','CHECKED_IN'].includes(record.status) && store.can('meeting:booking:release')"
             @click="act('release', record)">{{ store.permName('meeting:booking:release', '释放') }}</a>
        </div>
      </div>
      <div v-if="visibleRows.length && rows.length < total" class="load-more">
        <a-button v-if="store.can('meeting:booking:my-loadmore')" size="small" :loading="loading" @click="loadMore">{{ store.permName('meeting:booking:my-loadmore', '加载更多') }}</a-button>
      </div>
      <div v-else-if="visibleRows.length" class="load-end">没有更多了</div>
    </section>

    <section v-else class="ft-scroll ft-bottom">
      <a-table class="ft-table booking-table" row-key="id" :columns="columns" :data-source="rows"
               :class="{ 'tbl-empty-mode': !loading && !rows.length }"
               :loading="loading" :pagination="pagination" @change="onTableChange"
               :scroll="rows.length ? { x: 1390 } : undefined">
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'title'">
            <a-tooltip :title="record.title"><span class="cell-ellipsis">{{ record.title }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'bookingNo'">
            <a-tooltip :title="record.bookingNo"><span class="cell-ellipsis">{{ record.bookingNo || '-' }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'date'">
            {{ record.startTime?.slice(0, 10) }}
          </template>
          <template v-else-if="column.key === 'time'">
            {{ timeRange(record) }}
          </template>
          <template v-else-if="column.key === 'room'">
            <a-tooltip :title="record.location"><span class="cell-ellipsis">{{ record.roomName }}</span></a-tooltip>
          </template>
          <template v-else-if="column.key === 'status'">
            <a-tag :color="statusColor(record.status)">{{ statusText(record) }}</a-tag>
          </template>
          <template v-else-if="column.key === 'action'">
            <a-space :size="4">
              <a v-if="store.can('meeting:booking:my-detail')" @click="openDetail(record.id)">{{ store.permName('meeting:booking:my-detail', '详情') }}</a>
              <a v-if="record.status === 'PENDING' && store.can('meeting:booking:edit')" @click="openEdit(record)">{{ store.permName('meeting:booking:edit', '修改') }}</a>
              <a v-if="record.status === 'PENDING' && store.can('meeting:booking:checkin')" @click="act('checkin', record)">{{ store.permName('meeting:booking:checkin', '签到') }}</a>
              <a v-if="record.status === 'CHECKED_IN' && store.can('meeting:booking:extend')" @click="openExtend(record)">{{ store.permName('meeting:booking:extend', '延时') }}</a>
              <a v-if="record.status === 'PENDING' && store.can('meeting:booking:cancel')" @click="act('cancel', record)">{{ store.permName('meeting:booking:cancel', '取消') }}</a>
              <a v-if="['PENDING','CHECKED_IN'].includes(record.status) && store.can('meeting:booking:release')"
                 @click="act('release', record)">{{ store.permName('meeting:booking:release', '释放') }}</a>
            </a-space>
          </template>
        </template>
        <template #emptyText><div class="tbl-empty"><a-empty v-if="!loading" description="暂无预定" /></div></template>
      </a-table>
    </section>

    <a-modal v-model:open="detailOpen" title="会议详情" :footer="null" :width="560" centered>
      <a-descriptions :column="1" bordered size="small">
        <a-descriptions-item label="主题">{{ detail.title }}</a-descriptions-item>
        <a-descriptions-item label="预定单号">{{ detail.bookingNo }}</a-descriptions-item>
        <a-descriptions-item label="时间">{{ detail.startTime }} – {{ displayEnd(detail) }}</a-descriptions-item>
        <a-descriptions-item label="地点">{{ detail.location || detail.roomName }}</a-descriptions-item>
        <a-descriptions-item label="状态">{{ statusText(detail) }}</a-descriptions-item>
        <a-descriptions-item label="参会人数">{{ detail.attendeeCount }}</a-descriptions-item>
        <a-descriptions-item label="参会人">{{ attendeeText(detail.attendeeIds) }}</a-descriptions-item>
        <a-descriptions-item label="备注">{{ detail.remark || '-' }}</a-descriptions-item>
      </a-descriptions>
    </a-modal>

    <!-- 长表单统一用抽屉：手机端全宽展示，开始/结束时间不会被固定宽度弹窗裁掉 -->
    <a-drawer v-model:open="editOpen" title="修改预定" :width="mobile ? '100%' : 860" placement="right"
              :body-style="{ paddingBottom: 80 }">
      <a-form layout="vertical">
        <a-row :gutter="12">
          <a-col :span="mobile ? 12 : 6">
            <a-form-item label="日期">
              <a-date-picker v-model:value="editForm.date" value-format="YYYY-MM-DD" format="YYYY-MM-DD"
                             style="width: 100%" @change="onEditDateChange" />
            </a-form-item>
          </a-col>
          <a-col :span="mobile ? 12 : 6">
            <a-form-item label="会议室"><a-select v-model:value="editForm.roomId" :options="editRoomOptions" /></a-form-item>
          </a-col>
          <a-col :span="mobile ? 12 : 6">
            <a-form-item label="主题"><a-input v-model:value="editForm.title" /></a-form-item>
          </a-col>
          <a-col :span="mobile ? 12 : 6">
            <a-form-item label="参会人数">
              <a-input-number v-model:value="editForm.attendeeCount" :min="1" style="width: 100%" />
            </a-form-item>
          </a-col>
        </a-row>
        <a-row :gutter="12">
          <a-col :span="mobile ? 12 : 6">
            <a-form-item label="开始时间" required>
              <a-select v-model:value="editStart" :options="startTimeOptions" style="width: 100%" />
            </a-form-item>
          </a-col>
          <a-col :span="mobile ? 12 : 6">
            <a-form-item label="结束时间" required>
              <a-select v-model:value="editEnd" :options="endTimeOptions" style="width: 100%" />
            </a-form-item>
          </a-col>
        </a-row>
        <a-form-item :label="`选择新时段（${editRangeText}）`" required>
          <div class="slot-hint">
            <template v-if="mobile">上排 00:00–12:00，下排 12:00–24:00；</template>{{ slotHint }}
          </div>
          <div class="slot-scroll">
            <SlotGrid :slots="editSlots" selectable allow-mine hour-scale :split="mobile"
                      :mine-booking-id="editing?.id" :value="editRange" @pick="pickEditSlot" />
          </div>
        </a-form-item>
        <a-form-item label="邀请参会人">
          <a-select v-model:value="editForm.attendeeIds" mode="multiple" :options="employeeOptions"
                    :filter-option="false" @search="onEmployeeSearch" />
        </a-form-item>
      </a-form>
      <template #footer>
        <div class="drawer-footer">
          <a-button v-if="store.can('meeting:booking:cancel')" :disabled="saving" @click="editOpen = false">{{ store.permName('meeting:booking:cancel', '取消') }}</a-button>
          <a-button type="primary" :loading="saving" @click="submitEdit">确定</a-button>
        </div>
      </template>
    </a-drawer>

    <a-modal v-model:open="extendOpen" title="申请延时" :confirm-loading="saving" centered @ok="submitExtend">
      <p>当前结束：{{ editing?.endTime }}</p>
      <a-time-picker v-model:value="extendTime" format="HH:mm" :minute-step="30" :use12-hours="false" />
    </a-modal>

    <a-modal v-model:open="filterOpen" title="筛选预定" :width="'100%'" centered :footer="null">
      <a-form layout="vertical">
        <a-form-item label="会议室">
          <span v-if="roomFilter" class="filter-room">仅看当前会议室 · {{ roomNameOf(roomFilter) }}
            <a @click="roomFilter = ''">清除</a>
          </span>
          <span v-else class="muted">全部会议室</span>
        </a-form-item>
        <a-form-item label="城市">
          <a-select v-model:value="city" :options="cityOptions" placeholder="全部城市" allow-clear />
        </a-form-item>
        <a-form-item label="状态">
          <a-select v-model:value="status" :options="statusOptions" placeholder="全部状态" allow-clear />
        </a-form-item>
        <a-form-item label="主题/预定单号">
          <a-input v-model:value="keyword" placeholder="输入关键词" allow-clear />
        </a-form-item>
        <a-form-item label="日期范围">
          <a-range-picker v-model:value="rangeDates" format="YYYY-MM-DD" style="width: 100%" />
        </a-form-item>
      </a-form>
      <div class="filter-modal-footer">
        <a-button @click="resetMobileFilters">重置</a-button>
        <a-button type="primary" @click="applyMobileFilters">查看结果</a-button>
      </div>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import dayjs from 'dayjs'
import { message, Modal } from 'ant-design-vue'
import SlotGrid from '@/components/SlotGrid.vue'
import {
  getDicts, listBookings, getBookingCounts, getBooking, checkinBooking, cancelBooking,
  releaseBooking, extendBooking, updateBooking, getSchedule, searchEmployees, getEmployeeNames,
  type Booking, type DictItem, type Employee, type Slot
} from '@/api/meeting'
import { useUserStore } from '@/stores/user'

const store = useUserStore()
const route = useRoute()
/** 与 MeetingLayout / 预定页共用 767px 断点 */
const mobile = ref(false)
const mq = window.matchMedia('(max-width: 767px)')
const syncMobile = () => { mobile.value = mq.matches }
onMounted(() => { syncMobile(); mq.addEventListener('change', syncMobile) })
onBeforeUnmount(() => mq.removeEventListener('change', syncMobile))
/** 从会议室简介/时间选择页跳过来时只看该会议室的预定记录 */
const roomFilter = ref((route.query.room as string) || '')
const filterOpen = ref(false)
const tabs = [
  { key: 'booked', label: '已预约', perm: 'meeting:booking:my-tab:booked' },
  { key: 'started', label: '已开始', perm: 'meeting:booking:my-tab:started' },
  { key: 'ended', label: '已结束', perm: 'meeting:booking:my-tab:ended' },
  { key: 'cancelled', label: '已取消', perm: 'meeting:booking:my-tab:cancelled' }
]
const tab = ref(tabs.find(t => store.can(t.perm))?.key || 'booked')
const counts = reactive<Record<string, number>>({ booked: 0, started: 0, ended: 0, cancelled: 0 })
const dicts = reactive<Record<string, DictItem[]>>({})
const city = ref<string>()
const status = ref<string>()
const keyword = ref('')
/** 查询类日期范围默认最近 7 天（含今天），与平台规范一致 */
const rangeDates = ref<[dayjs.Dayjs, dayjs.Dayjs] | null>([dayjs().subtract(6, 'day').startOf('day'), dayjs()])
const rows = ref<Booking[]>([])
const visibleRows = computed(() => roomFilter.value ? rows.value.filter(r => r.roomId === roomFilter.value) : rows.value)
function roomNameOf(id: string) { return rows.value.find(r => r.roomId === id)?.roomName || id }
const activeFilterCount = computed(() => {
  const from = rangeDates.value?.[0].format('YYYY-MM-DD')
  const to = rangeDates.value?.[1].format('YYYY-MM-DD')
  const dateChanged = from !== dayjs().subtract(6, 'day').format('YYYY-MM-DD') || to !== dayjs().format('YYYY-MM-DD')
  return (city.value ? 1 : 0) + (status.value ? 1 : 0) + (keyword.value ? 1 : 0) +
    (roomFilter.value ? 1 : 0) + (dateChanged ? 1 : 0)
})
function resetMobileFilters() {
  city.value = undefined
  status.value = undefined
  keyword.value = ''
  roomFilter.value = ''
  rangeDates.value = [dayjs().subtract(6, 'day').startOf('day'), dayjs()]
}
function applyMobileFilters() { filterOpen.value = false; reload() }
function loadMore() { page.value += 1; void load(true) }
const loading = ref(false)
const saving = ref(false)
const page = ref(1)
const size = ref(20)
const total = ref(0)
const detailOpen = ref(false)
const detail = reactive<Partial<Booking>>({})
const extendOpen = ref(false)
const editing = ref<Booking>()
const extendTime = ref<dayjs.Dayjs>()
const editOpen = ref(false)
const editRange = ref<{ start: string; end: string }>()
/** 两点选时：0=未开始点选，1=已点第一格（开始），等待第二格（结束） */
const editPickStage = ref(0)
const slotHint = computed(() => editPickStage.value === 1
  ? `已选开始 ${editRange.value?.start || ''}，请点第二格，该格结束时间即最终结束`
  : '第一次点击选开始时间，第二次点击的格子计入会议（格子的结束时间即最终结束）')
const editSchedule = ref<{ rooms: Array<{ roomId: string; name: string; slots: Slot[] }> }>({ rooms: [] })
const employeeOptions = ref<Array<{ label: string; value: string }>>([])
const attendeeNames = ref<Record<string, string>>({})
function attendeeText(ids?: string[]) {
  return (ids || []).map(id => attendeeNames.value[id] || id).join('、') || '-'
}
async function loadAttendeeNames(ids?: string[]) {
  const list = (ids || []).filter(Boolean)
  if (!list.length) { attendeeNames.value = {}; return }
  try { attendeeNames.value = await getEmployeeNames(list) }
  catch { attendeeNames.value = {} }
}
const editForm = reactive({
  roomId: '', title: '', attendeeCount: 1, attendeeIds: [] as string[], remark: '', date: ''
})
const editRangeText = computed(() => editRange.value ? `${editRange.value.start}–${editRange.value.end}` : '点击空闲格重新选择')
/** 30 分钟粒度的时间点：开始 00:00~23:30，结束额外支持 24:00（后端按次日 00:00 保存） */
function buildTimeOptions(withMidnight: boolean) {
  const list: Array<{ label: string; value: string }> = []
  for (let h = 0; h < 24; h++) {
    for (const m of ['00', '30']) {
      const value = `${String(h).padStart(2, '0')}:${m}`
      list.push({ label: value, value })
    }
  }
  if (withMidnight) list.push({ label: '24:00', value: '24:00' })
  return list
}
const startTimeOptions = buildTimeOptions(false)
const endTimeOptions = buildTimeOptions(true)
/** 时间转分钟，24:00 视为 1440，便于比较先后 */
function timeToMinutes(t: string) {
  const [h, m] = t.split(':').map(Number)
  return h * 60 + m
}
/** 时间前后移动指定分钟，跨 00:00/24:00 边界归一 */
function shiftTime(t: string, delta: number) {
  const total = Math.max(0, Math.min(1440, timeToMinutes(t) + delta))
  const h = Math.floor(total / 60), m = total % 60
  return h === 24 ? '24:00' : `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`
}
/** 下拉与时段轴双向同步：选开始/结束时间后重算高亮区间 */
const editStart = computed({
  get: () => editRange.value?.start || '',
  set: v => setEditBoundary('start', v)
})
const editEnd = computed({
  get: () => editRange.value?.end || '',
  set: v => setEditBoundary('end', v)
})
function setEditBoundary(which: 'start' | 'end', value?: string) {
  if (!value) return
  const cur = editRange.value
  let start = which === 'start' ? value : (cur?.start || '')
  let end = which === 'end' ? value : (cur?.end || '')
  // 切换日期后区间被清空：单独设一端时补一个 30 分钟的默认另一端，避免出现半截区间
  if (!end) end = shiftTime(start, 30)
  if (!start) start = shiftTime(end, -30)
  if (end === start || timeToMinutes(end) < timeToMinutes(start)) {
    message.warning('结束时间必须晚于开始时间')
    return
  }
  // 当天开始时间不能早于当前时刻，与时间轴 PAST 格不可选、后端校验保持一致
  if (editForm.date === dayjs().format('YYYY-MM-DD') && start < dayjs().format('HH:mm')) {
    message.warning('已过去的时段不可预约')
    return
  }
  const slots = editSlots.value
  const from = slots.findIndex(s => s.start === start)
  const to = slots.findIndex(s => s.end === end)
  if (from < 0 || to < from || slots.slice(from, to + 1).some(s => !editableSlot(s))) {
    message.warning('所选区间包含已占用或不可用时段，请重新选择')
    return
  }
  editRange.value = { start, end }
  editPickStage.value = 0
}
const editRoomOptions = computed(() => editSchedule.value.rooms.map(r => ({ label: r.name, value: r.roomId })))
const editSlots = computed<Slot[]>(() => {
  const room = editSchedule.value.rooms.find(r => r.roomId === editForm.roomId)
  return room?.slots || []
})
const cityOptions = computed(() => (dicts['ehr.job_city'] || []).map(d => ({ label: d.label, value: d.value })))
const statusOptions = computed(() => (dicts['meeting.booking_status'] || []).map(d => ({ label: d.label, value: d.value })))
function statusLabel(value: string) { return statusOptions.value.find(o => o.value === value)?.label || value }
function statusText(record: Partial<Booking>) {
  return record.status === 'RELEASED' ? '已取消（释放）' : statusLabel(record.status || '')
}
function statusColor(value: string) {
  if (value === 'PENDING') return 'blue'
  if (value === 'CHECKED_IN') return 'green'
  if (value === 'COMPLETED') return 'default'
  return value === 'RELEASED' ? 'orange' : 'red'
}
function timeOf(v: string) { return (v || '').slice(11, 16) }
/** 结束于次日 00:00 按业务口径展示为当天 24:00，不算跨天 */
function midnightEnd(record: Partial<Booking>) {
  const s = record.startTime, e = record.endTime
  return !!s && !!e && e.slice(11, 16) === '00:00' && e.slice(0, 10) !== s.slice(0, 10)
}
function displayEnd(record: Partial<Booking>) {
  return !record.endTime ? '' : midnightEnd(record) ? `${record.startTime!.slice(0, 10)} 24:00:00` : record.endTime
}
/** 日期已在独立列展示，这里只显示时段；结束于次日 00:00 按业务口径展示为 24:00 */
function timeRange(record: Booking) {
  const end = midnightEnd(record) ? '24:00' : timeOf(record.endTime)
  return `${timeOf(record.startTime)} – ${end}`
}
function endSlotOf(record: Booking) { return midnightEnd(record) ? '24:00' : record.endTime.slice(11, 16) }
function endDateTime(date: string, end: string) {
  return end === '24:00'
    ? `${dayjs(date).add(1, 'day').format('YYYY-MM-DD')}T00:00:00`
    : `${date}T${end}:00`
}
const columns = [
  { title: '主题', key: 'title', width: 200 },
  { title: '预定单号', key: 'bookingNo', width: 190 },
  { title: '日期', key: 'date', width: 120 },
  { title: '时间', key: 'time', width: 220 },
  { title: '会议室', key: 'room', width: 180 },
  { title: '状态', key: 'status', align: 'center', width: 130 },
  { title: '操作', key: 'action', align: 'left', width: 300 }
]
const pagination = computed(() => ({
  current: page.value, pageSize: size.value, total: total.value,
  showSizeChanger: true, showTotal: (t: number) => `共 ${t} 条`
}))

async function loadCounts() {
  try {
    Object.assign(counts, await getBookingCounts({
      city: city.value || undefined, status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
      from: rangeDates.value?.[0].format('YYYY-MM-DD'), to: rangeDates.value?.[1].format('YYYY-MM-DD')
    }))
  } catch { /* 角标失败不影响列表 */ }
}
async function load(append = false) {
  loading.value = true
  try {
    const res = await listBookings({
      tab: tab.value, city: city.value, status: status.value, keyword: keyword.value || undefined,
      from: rangeDates.value?.[0].format('YYYY-MM-DD'), to: rangeDates.value?.[1].format('YYYY-MM-DD'),
      page: page.value, size: size.value
    })
    const list = res.list || []
    rows.value = append ? [...rows.value, ...list] : list
    total.value = res.total || 0
  } catch (e: any) { message.error(e?.message || '加载预定失败') }
  finally { loading.value = false }
}
function reload() { page.value = 1; void Promise.all([load(), loadCounts()]) }
function switchTab(key: string) { tab.value = key; reload() }
function onTableChange(p: any) { page.value = p.current; size.value = p.pageSize; void load() }

async function openDetail(id: string) {
  try {
    Object.assign(detail, await getBooking(id))
    await loadAttendeeNames(detail.attendeeIds)
    detailOpen.value = true
  } catch (e: any) { message.error(e?.message || '加载详情失败') }
}
function act(action: string, record: Booking) {
  const verbs: Record<string, string> = { checkin: '签到', cancel: '取消', release: '释放' }
  Modal.confirm({
    title: `确认${verbs[action]}`,
    content: `${record.roomName || '会议室'}[${record.title}]`,
    centered: true,
    onOk: async () => {
      try {
        if (action === 'checkin') await checkinBooking(record.id)
        if (action === 'cancel') await cancelBooking(record.id)
        if (action === 'release') await releaseBooking(record.id)
        message.success(`${verbs[action]}成功`)
        await Promise.all([load(), loadCounts()])
      } catch (e: any) { message.error(e?.message || `${verbs[action]}失败`); throw e }
    }
  })
}
function openExtend(record: Booking) {
  editing.value = record
  extendTime.value = dayjs(record.endTime.replace(' ', 'T'))
  extendOpen.value = true
}
async function submitExtend() {
  if (!editing.value || !extendTime.value) return
  saving.value = true
  try {
    // 结束基准取当前结束时间；选 00:00 表示延到当天 24:00（次日 00:00）
    const base = dayjs(editing.value.endTime.replace(' ', 'T'))
    let target = base.hour(extendTime.value.hour()).minute(extendTime.value.minute()).second(0).millisecond(0)
    if (!target.isAfter(base)) target = target.add(1, 'day')
    const endTime = target.format('YYYY-MM-DDTHH:mm:ss')
    await extendBooking(editing.value.id, endTime)
    message.success('延时成功')
    extendOpen.value = false
    await load()
  } catch (e: any) { message.error(e?.message || '延时失败') }
  finally { saving.value = false }
}
async function openEdit(record: Booking) {
  editing.value = record
  editForm.roomId = record.roomId
  editForm.title = record.title
  editForm.attendeeCount = record.attendeeCount
  editForm.attendeeIds = [...(record.attendeeIds || [])]
  editForm.remark = record.remark || ''
  editForm.date = record.startTime.slice(0, 10)
  editRange.value = { start: record.startTime.slice(11, 16), end: endSlotOf(record) }
  editPickStage.value = 0
  await loadAttendeeNames(editForm.attendeeIds)
  // 空关键词也拉默认员工列表，避免「邀请参会人」一打开就显示暂无数据
  await onEmployeeSearch('')
  try {
    editSchedule.value = await getSchedule({ date: editForm.date, city: record.city })
  } catch { editSchedule.value = { rooms: [] } }
  editOpen.value = true
}
/** 修改弹窗里本人当前预定的格子可重新选择；他人/其他预定仍视为占用 */
function editableSlot(s: Slot) {
  return s.state === 'FREE' || (s.state === 'MINE' && !!editing.value && s.bookingId === editing.value.id)
}
function pickEditSlot(cell: Slot) {
  const slots = editSlots.value
  const cur = editRange.value
  // 第一格：无论原来是什么时段，都直接以它作为新起点（格子的起点即开始时间）
  if (!cur || editPickStage.value !== 1) {
    editRange.value = { start: cell.start, end: cell.end }
    editPickStage.value = 1
    return
  }
  // 点到了更早的格子：以它作为新的第一格，重新等第二格
  if (timeToMinutes(cell.start) < timeToMinutes(cur.start)) {
    editRange.value = { start: cell.start, end: cell.end }
    return
  }
  // 第二格本身计入会议，取它的结束时间作为最终结束（点 17:00–17:30 → 17:30）
  const endBoundary = cell.end
  const from = slots.findIndex(s => s.start === cur.start)
  const to = slots.findIndex(s => s.start === cell.start)
  if (from < 0 || to < from || timeToMinutes(endBoundary) <= timeToMinutes(cur.start)) {
    message.warning('结束时间必须晚于开始时间')
    editRange.value = { start: cell.start, end: cell.end }
    return
  }
  if (slots.slice(from, to + 1).some(s => !editableSlot(s))) {
    message.warning('所选区间包含已占用时段，请重新选择起点')
    editRange.value = { start: cell.start, end: cell.end }
    return
  }
  editRange.value = { start: cur.start, end: endBoundary }
  editPickStage.value = 0
}
async function onEditDateChange() {
  editRange.value = undefined
  editPickStage.value = 0
  if (!editForm.date) { editSchedule.value = { rooms: [] }; return }
  try {
    editSchedule.value = await getSchedule({ date: editForm.date, city: editing.value?.city })
  } catch { editSchedule.value = { rooms: [] } }
}
async function onEmployeeSearch(kw: string) {
  // 与新建预定一致：空关键词也拉默认名单；已选参会人始终置顶，避免搜索时被过滤掉
  const selected = editForm.attendeeIds.map(id => ({ label: attendeeNames.value[id] || id, value: id }))
  try {
    const list: Employee[] = await searchEmployees(kw?.trim() || '')
    const found = list.map(e => ({ label: `${e.name}（${e.empNo}）`, value: e.accountId }))
    employeeOptions.value = [
      ...selected,
      ...found.filter(o => !selected.some(s => s.value === o.value))
    ]
  } catch { employeeOptions.value = selected }
}
async function submitEdit() {
  if (!editing.value || !editRange.value) { message.warning('请重新选择时段'); return }
  saving.value = true
  try {
    await updateBooking(editing.value.id, {
      roomId: editForm.roomId, title: editForm.title,
      startTime: `${editForm.date}T${editRange.value.start}:00`,
      endTime: endDateTime(editForm.date, editRange.value.end),
      attendeeCount: editForm.attendeeCount, attendeeIds: editForm.attendeeIds, remark: editForm.remark
    })
    message.success('修改成功')
    editOpen.value = false
    await Promise.all([load(), loadCounts()])
  } catch (e: any) { message.error(e?.message || '修改失败') }
  finally { saving.value = false }
}

onMounted(async () => {
  try {
    Object.assign(dicts, await getDicts())
    await Promise.all([loadCounts(), load()])
    const id = route.query.detail as string
    if (id) await openDetail(id)
  } catch (e: any) { message.error(e?.message || '初始化我的预定失败') }
})
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; flex-wrap: wrap; }
.tabs-head { margin-bottom: 12px; }
.grow { flex: 1 1 auto; }
.hint { font-size: 11px; color: var(--text-secondary, #8c8c8c); }
.tabs { display: flex; gap: 20px; border-bottom: 1px solid var(--border, #eee); }
.tabs button {
  border: 0; background: transparent; padding: 8px 2px; cursor: pointer;
  color: var(--text-secondary, #8c8c8c); font-size: 14px; border-bottom: 2px solid transparent;
}
.tabs button.active { color: var(--primary, #2f54eb); border-bottom-color: var(--primary, #2f54eb); font-weight: 600; }
.tabs em { font-style: normal; font-size: 11px; margin-left: 4px; }
.booking-table { min-width: 1200px; }
/* 空态无横向数据：去掉最小宽度，避免底部出现横向滚动条 */
.booking-table.tbl-empty-mode { min-width: 0; }
/* 与新建预定一致：宽屏弹窗内 48 格无需滚动，避免 overflow-x:auto 裁掉格子的时间提示 */
.slot-scroll { overflow: visible; }
.slot-hint {
  font-size: 11px; line-height: 16px; color: var(--text-secondary, #8c8c8c);
  margin-bottom: 6px;
}
.drawer-footer { display: flex; justify-content: flex-end; gap: 8px; }
/* ===== 移动端卡片列表：与表格字段同源，页签角标口径不变 ===== */
.mobile-tabs { gap: 14px; overflow-x: auto; white-space: nowrap; scrollbar-width: none; }
.mobile-tabs::-webkit-scrollbar { display: none; }
.mobile-tabs button { flex: 0 0 auto; font-size: 13px; }
.mobile-toolbar { display: flex; align-items: center; gap: 8px; padding: 8px 0 10px; }
.mt-hint {
  flex: 1 1 auto; min-width: 0; font-size: 11px; color: var(--text-secondary, #8c8c8c);
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.mobile-booking-scroll { padding: 0 2px; }
.booking-card {
  background: var(--panel-bg, var(--header-bg)); border: 1px solid var(--border-subtle, #f0f0f0);
  border-radius: 8px; padding: 10px 12px; margin-bottom: 10px;
}
.bc-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.bc-head strong {
  font-size: 14px; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.bc-head .ant-tag { margin: 0; flex: 0 0 auto; }
.bc-time { font-size: 12px; color: var(--text-secondary, #8c8c8c); margin-top: 4px; }
.bc-title {
  font-size: 13px; margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.bc-loc {
  font-size: 11px; color: var(--text-secondary, #8c8c8c); margin-top: 2px;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.bc-actions {
  display: flex; gap: 14px; margin-top: 8px; padding-top: 8px; font-size: 12px;
  border-top: 1px dashed var(--border-subtle, #f0f0f0);
}
.mobile-empty { padding: 40px 0; }
.load-more, .load-end {
  text-align: center; padding: 10px 0 16px; font-size: 12px; color: var(--text-secondary, #8c8c8c);
}
.filter-room { font-size: 13px; }
.filter-modal-footer { display: flex; gap: 8px; }
.filter-modal-footer .ant-btn { flex: 1 1 0; }
</style>
