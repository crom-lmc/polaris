<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="转签配置" :show-back="true" />
    <scroll-view scroll-y class="body">
      <view class="hint">优先级：具体类型 &gt; 应用 &gt; 全局。同一维度同一时间段只能有一笔，时间范围为必填。</view>

      <!-- 正在生效 -->
      <view class="group-head">
        <view class="dot live"></view>
        <text class="group-title">正在生效</text>
        <text class="group-count">{{ activeList.length }}</text>
      </view>
      <view v-if="activeList.length" class="card">
        <view v-for="r in activeList" :key="r.id" class="item" @tap="openEdit(r)">
          <view class="item-top">
            <text class="item-title">{{ r.ownerName || r.ownerId }} → {{ r.delegateName || r.delegateId }}</text>
            <text class="badge" :class="r.enabled === 1 ? 'on' : 'off'">{{ r.enabled === 1 ? '启用' : '停用' }}</text>
          </view>
          <text class="item-time">{{ fmt(r.startTime) }} 至 {{ fmt(r.endTime) }}</text>
          <text class="tag">{{ scopeLabel(r) }}</text>
        </view>
      </view>
      <view v-else class="empty-inline">暂无生效中的转签</view>

      <!-- 已过期 -->
      <view class="group-head">
        <view class="dot expired"></view>
        <text class="group-title">已过期</text>
        <text class="group-count">{{ expiredList.length }}</text>
      </view>
      <view v-if="expiredList.length" class="card">
        <view v-for="r in expiredList" :key="r.id" class="item expired" @tap="openEdit(r)">
          <view class="item-top">
            <text class="item-title">{{ r.ownerName || r.ownerId }} → {{ r.delegateName || r.delegateId }}</text>
            <text class="badge off">已结束</text>
          </view>
          <text class="item-time">{{ fmt(r.startTime) }} 至 {{ fmt(r.endTime) }}</text>
          <text class="tag">{{ scopeLabel(r) }}</text>
        </view>
      </view>
      <view v-else class="empty-inline">暂无过期转签</view>

      <view class="add-btn" @tap="openCreate">＋ 新增转签</view>
      <view class="foot-space"></view>
    </scroll-view>

    <!-- 新增 / 编辑弹层 -->
    <view v-if="formOpen" class="mask" @tap.self="formOpen = false">
      <view class="sheet" @tap.stop>
        <view class="sheet-head">
          <text class="sheet-title">{{ editing ? '编辑转签' : '新增转签' }}</text>
          <text class="sheet-close" @tap.stop="formOpen = false">×</text>
        </view>
        <scroll-view scroll-y class="sheet-body">
          <view class="field">
            <text class="label">委托人 <text class="req">*</text></text>
            <view class="input-box tap" @tap="pickPerson('owner')">
              <text class="input-text">{{ form.ownerName || (form.ownerId ? '已选' : '点击选择') }}</text>
            </view>
          </view>
          <view class="field">
            <text class="label">被委托人 <text class="req">*</text></text>
            <view class="input-box tap" @tap="pickPerson('delegate')">
              <text class="input-text">{{ form.delegateName || (form.delegateId ? '已选' : '点击选择') }}</text>
            </view>
          </view>
          <view class="field">
            <text class="label">归属应用（可空=全局）</text>
            <picker :range="appLabels" :value="appIndex" @change="onApp">
              <view class="input-box tap"><text class="input-text">{{ appLabels[appIndex] }}</text></view>
            </picker>
          </view>
          <view class="field">
            <text class="label">审批类型（可空=全部类型）</text>
            <picker :range="bizTypeLabels" :value="bizTypeIndex" @change="onBizType">
              <view class="input-box tap"><text class="input-text">{{ bizTypeLabels[bizTypeIndex] }}</text></view>
            </picker>
            <text v-if="!hasBizTypes" class="field-hint">该应用暂无可转签的审批类型，可选「不限」按应用生效</text>
          </view>
          <view class="field-row">
            <view class="field half">
              <text class="label">开始时间 <text class="req">*</text></text>
              <picker mode="date" :value="startDate" @change="onStartDate">
                <view class="input-box tap"><text class="input-text">{{ startDate }}</text></view>
              </picker>
              <picker mode="time" :value="startTime" @change="onStartTime">
                <view class="input-box tap"><text class="input-text">{{ startTime }}</text></view>
              </picker>
            </view>
            <view class="field half">
              <text class="label">结束时间 <text class="req">*</text></text>
              <picker mode="date" :value="endDate" @change="onEndDate">
                <view class="input-box tap"><text class="input-text">{{ endDate }}</text></view>
              </picker>
              <picker mode="time" :value="endTime" @change="onEndTime">
                <view class="input-box tap"><text class="input-text">{{ endTime }}</text></view>
              </picker>
            </view>
          </view>
          <view class="field">
            <text class="label">备注</text>
            <input class="input-box" v-model="form.remark" placeholder="可选" />
          </view>
        </scroll-view>
        <view class="sheet-foot">
          <text v-if="editing && canManage" class="btn danger" @tap="remove">删除</text>
          <text class="btn cancel" @tap="formOpen = false">取消</text>
          <text class="btn primary" :class="{ disabled: saving }" @tap="save">{{ saving ? '保存中…' : '保存' }}</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import {
  fetchDelegates, saveDelegateConfig, deleteDelegateConfig, fetchApprovalApps, fetchApprovalBizTypes,
  fetchMyEmployeeProfile, APPROVAL_CFG_PERM,
  type ApprDelegateConfig, type AppBrief, type ApprovalBizType,
} from '@/services/business-api'
import { isElementVisible, elementName } from '@/core/authz/element-access'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

const canManage = computed(() => isElementVisible(APPROVAL_CFG_PERM.delegateManage))
const rows = ref<ApprDelegateConfig[]>([])
const apps = ref<AppBrief[]>([])
const scenes = ref<ApprovalBizType[]>([])
const loading = ref(false)

const now = () => Date.now()
function isExpired(r: ApprDelegateConfig) {
  const end = r.endTime ? new Date(r.endTime).getTime() : NaN
  return !Number.isNaN(end) && end < now()
}
const activeList = computed(() => rows.value.filter((r) => !isExpired(r)))
const expiredList = computed(() => rows.value.filter((r) => isExpired(r)))

function fmt(s?: string) { return s ? String(s).replace('T', ' ').slice(0, 16) : '-' }
function scopeLabel(r: ApprDelegateConfig) {
  if (r.bizType) return `指定类型：${bizTypeName(r.bizType)}`
  if (r.appCode) return `应用：${appName(r.appCode)}`
  return '全局'
}
function bizTypeName(v: string) { return scenes.value.find((b) => b.bizType === v)?.bizName || v }
function appName(code: string) { return apps.value.find((a) => a.code === code)?.name || code }

async function load() {
  loading.value = true
  try {
    rows.value = await fetchDelegates()
  } finally {
    loading.value = false
  }
}
onShow(() => { void load() })
onLoad(() => {
  void fetchApprovalApps().then((a) => { apps.value = a }).catch(() => {})
  void fetchApprovalBizTypes().then((s) => { scenes.value = s }).catch(() => {})
})

// ---- 表单 ----
const formOpen = ref(false)
const editing = ref(false)
const saving = ref(false)
const form = ref<ApprDelegateConfig>(blank())
function blank(): ApprDelegateConfig {
  return { ownerId: '', ownerName: '', delegateId: '', delegateName: '', appCode: null, bizType: null, startTime: '', endTime: '', enabled: 1, remark: '' }
}

const startDate = ref('')
const startTime = ref('09:00')
const endDate = ref('')
const endTime = ref('18:00')

const appLabels = computed(() => ['不限（全局）', ...apps.value.map((a) => a.name)])
const appIndex = ref(0)
/** 当前所选应用编码：index 0 = 全局（无应用），此时不提供具体类型 */
const selectedAppCode = computed(() => appIndex.value === 0 ? null : (apps.value[appIndex.value - 1]?.code || null))
/** 审批类型按所属应用过滤——选了应用才列出该应用下的场景类型 */
const bizTypeOptions = computed(() => {
  const code = selectedAppCode.value
  if (!code) return []
  return scenes.value.filter((s) => s.appCode === code)
})
const bizTypeLabels = computed(() => ['不限（全部类型）', ...bizTypeOptions.value.map((b) => b.bizName || b.bizType)])
const bizTypeIndex = ref(0)
const hasBizTypes = computed(() => bizTypeOptions.value.length > 0)

function openCreate() {
  editing.value = false
  form.value = blank()
  bizTypeIndex.value = 0
  appIndex.value = 0
  const today = new Date()
  startDate.value = dateStr(today)
  endDate.value = dateStr(new Date(today.getTime() + 7 * 86400000))
  startTime.value = '09:00'
  endTime.value = '18:00'
  formOpen.value = true
  void fetchMyEmployeeProfile().then((me) => {
    if (!form.value.ownerId && me?.name) { form.value.ownerName = me.name }
  }).catch(() => {})
}

function openEdit(r: ApprDelegateConfig) {
  if (!canManage.value) return
  editing.value = true
  form.value = { ...r }
  // 先定应用，再在「该应用过滤后的类型」里反查类型下标，保证两个 picker 与实际值一致
  appIndex.value = r.appCode ? Math.max(0, apps.value.findIndex((a) => a.code === r.appCode)) : 0
  const scene = r.bizType ? scenes.value.find((b) => b.bizType === r.bizType) : null
  const inScope = scene && scene.appCode === r.appCode
  bizTypeIndex.value = inScope
    ? 1 + Math.max(0, bizTypeOptions.value.findIndex((b) => b.bizType === r.bizType))
    : 0
  const s = splitTime(r.startTime)
  const e = splitTime(r.endTime)
  startDate.value = s.date
  startTime.value = s.time
  endDate.value = e.date
  endTime.value = e.time
  formOpen.value = true
}

function splitTime(iso?: string): { date: string; time: string } {
  if (!iso) return { date: '', time: '09:00' }
  const s = String(iso).replace('T', ' ')
  const [d, t] = s.split(' ')
  return { date: d || '', time: (t || '09:00').slice(0, 5) }
}
function dateStr(d: Date): string {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}
function iso(date: string, time: string): string { return `${date}T${time}:00` }

function onBizType(e: any) {
  bizTypeIndex.value = Number(e.detail.value)
  const opt = bizTypeIndex.value === 0 ? null : bizTypeOptions.value[bizTypeIndex.value - 1]
  form.value.bizType = opt ? opt.bizType : null
}
function onApp(e: any) {
  const next = Number(e.detail.value)
  // 换应用即清空已选类型：原类型属于旧应用，留着会与新应用错配（后端也会拒）
  if (next !== appIndex.value) {
    appIndex.value = next
    bizTypeIndex.value = 0
    form.value.bizType = null
  }
  form.value.appCode = appIndex.value === 0 ? null : apps.value[appIndex.value - 1].code
}
function onStartDate(e: any) { startDate.value = e.detail.value }
function onStartTime(e: any) { startTime.value = e.detail.value }
function onEndDate(e: any) { endDate.value = e.detail.value }
function onEndTime(e: any) { endTime.value = e.detail.value }

function pickPerson(which: 'owner' | 'delegate') {
  const event = `delegatePerson_${which}`
  uni.$off(event)
  uni.$once(event, (p: { id: string; name: string }) => {
    if (which === 'owner') { form.value.ownerId = p.id; form.value.ownerName = p.name }
    else { form.value.delegateId = p.id; form.value.delegateName = p.name }
  })
  uni.navigateTo({ url: `/pages/person-picker/index?event=${event}` })
}

async function save() {
  if (!canManage.value) return
  if (!form.value.ownerId || !form.value.delegateId) {
    uni.showToast({ title: '委托人与被委托人必填', icon: 'none' }); return
  }
  if (!startDate.value || !endDate.value) {
    uni.showToast({ title: '开始与结束时间必填', icon: 'none' }); return
  }
  // 审批类型必须属于所选应用：先选应用再选类型，换应用会清空类型，这里再兜一道
  if (form.value.bizType) {
    const scene = scenes.value.find((b) => b.bizType === form.value.bizType)
    if (!scene || !scene.appCode || scene.appCode !== form.value.appCode) {
      uni.showToast({ title: '审批类型不属于所选应用，请重新选择', icon: 'none' }); return
    }
  }
  form.value.startTime = iso(startDate.value, startTime.value)
  form.value.endTime = iso(endDate.value, endTime.value)
  if (new Date(form.value.endTime).getTime() <= new Date(form.value.startTime).getTime()) {
    uni.showToast({ title: '结束时间须晚于开始时间', icon: 'none' }); return
  }
  saving.value = true
  try {
    await saveDelegateConfig(form.value)
    uni.showToast({ title: '已保存', icon: 'none' })
    formOpen.value = false
    await load()
  } catch (e) {
    const code = (e as any)?.code
    const msg = code === 8218 ? '同维度时段重叠，已存在转签'
      : code === 8220 ? '审批类型不属于所选应用'
      : (e as Error)?.message || '保存失败'
    uni.showToast({ title: msg, icon: 'none' })
  } finally {
    saving.value = false
  }
}

function remove(r: ApprDelegateConfig) {
  if (!canManage.value) return
  uni.showModal({
    title: '删除转签', content: '确认删除该转签配置？',
    success: async (res) => {
      if (!res.confirm) return
      try { await deleteDelegateConfig(r.id!); formOpen.value = false; await load() }
      catch { uni.showToast({ title: '删除失败', icon: 'none' }) }
    },
  })
}
</script>

<style scoped>
.page { display: flex; flex-direction: column; height: calc(100vh - var(--nav-total-height, 64px)); background: var(--bg-page); }
.body { flex: 1; padding: 24rpx; }
.hint { font-size: 24rpx; color: var(--text-5); background: var(--bg-soft); border-radius: 12rpx; padding: 20rpx 24rpx; line-height: 1.6; margin-bottom: 20rpx; }
.group-head { display: flex; align-items: center; gap: 12rpx; margin: 24rpx 4rpx 14rpx; }
.dot { width: 16rpx; height: 16rpx; border-radius: 50%; }
.dot.live { background: var(--success, var(--fg-success)); }
.dot.expired { background: var(--text-6, var(--text-5)); }
.group-title { font-size: 28rpx; font-weight: 600; color: var(--text-1); }
.group-count { font-size: 24rpx; color: var(--text-5); }
.card { background: var(--bg-card); border-radius: 28rpx; overflow: hidden; }
.item { padding: 24rpx; border-bottom: 1rpx solid var(--line); }
.item:last-child { border-bottom: none; }
.item.expired { opacity: 0.62; }
.item-top { display: flex; align-items: center; justify-content: space-between; }
.item-title { font-size: 28rpx; font-weight: 500; color: var(--text-1); }
.badge { font-size: 22rpx; padding: 4rpx 14rpx; border-radius: 8rpx; }
.badge.on { background: rgba(82, 196, 26, 0.12); color: var(--success, var(--fg-success)); }
.badge.off { background: var(--bg-soft); color: var(--text-5); }
.item-time { display: block; font-size: 24rpx; color: var(--text-5); margin-top: 12rpx; }
.tag { display: inline-block; font-size: 22rpx; color: var(--primary); background: var(--tint-brand); padding: 4rpx 14rpx; border-radius: 8rpx; margin-top: 12rpx; }
.empty-inline { font-size: 24rpx; color: var(--text-5); text-align: center; padding: 40rpx 0; background: var(--bg-card); border-radius: 20rpx; }
.add-btn { margin-top: 28rpx; text-align: center; font-size: 28rpx; color: var(--primary); border: 2rpx dashed var(--line); border-radius: 20rpx; padding: 26rpx; }
.foot-space { height: 40rpx; }

.mask { position: fixed; inset: 0; background: rgba(0,0,0,0.45); display: flex; align-items: flex-end; z-index: 100; }
.sheet { width: 100%; max-height: 88vh; background: var(--bg-card); border-radius: 24rpx 24rpx 0 0; display: flex; flex-direction: column; }
.sheet-head { display: flex; align-items: center; justify-content: space-between; padding: 28rpx 32rpx; border-bottom: 1rpx solid var(--line); }
.sheet-title { font-size: 34rpx; font-weight: 600; color: var(--text-1); }
.sheet-close { font-size: 44rpx; color: var(--text-5); line-height: 1; }
.sheet-body { flex: 1; padding: 24rpx 32rpx; }
.field { margin-bottom: 24rpx; }
.field-row { display: flex; gap: 16rpx; }
.field.half { flex: 1; }
.label { display: block; font-size: 26rpx; color: var(--text-2); margin-bottom: 12rpx; }
.field-hint { display: block; font-size: 22rpx; color: var(--text-5); margin-top: 8rpx; line-height: 1.5; }
.req { color: var(--danger, var(--danger)); }
.input-box { height: 76rpx; background: var(--bg-soft); border-radius: var(--radius-btn); padding: 0 24rpx; font-size: 28rpx; color: var(--text-1); display: flex; align-items: center; margin-bottom: 10rpx; }
.input-box.tap { justify-content: space-between; }
.input-text { color: var(--text-1); }
.sheet-foot { display: flex; gap: 20rpx; padding: 24rpx 32rpx; border-top: 1rpx solid var(--line); }
.btn { flex: 1; text-align: center; font-size: 28rpx; padding: 0 32rpx; height: 88rpx; border-radius: 12rpx;  display: flex; align-items: center; justify-content: center; }
.btn.cancel { color: var(--text-2); background: var(--bg-soft); }
.btn.primary { color: var(--on-accent); background: var(--primary); }
.btn.danger { color: var(--danger, var(--danger)); background: var(--bg-soft); }
.btn.disabled { opacity: 0.6; }
</style>
