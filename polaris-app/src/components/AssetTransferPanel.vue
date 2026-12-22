<template>
  <view class="page">
    <view class="tabs">
      <view class="tab" :class="{ active: tab === 'apply' }" @tap="tab = 'apply'">发起调拨</view>
      <view class="tab" :class="{ active: tab === 'out' }" @tap="switchTab('out')">我调出的</view>
      <view class="tab" :class="{ active: tab === 'in' }" @tap="switchTab('in')">待我接收</view>
    </view>

    <!-- 发起调拨：从「我的资产」中多选 -->
    <view v-if="tab === 'apply'" class="section">
      <view class="notice">调拨 = 把我名下的资产划给另一名保管人。提交后为「待接收」，接收人确认后卡片归属才变更。</view>

      <view class="card">
        <view class="card-head">① 选择我的资产（可多选）</view>
        <view class="picker-trigger" @tap="openAssetPicker">
          <text class="picker-trigger-label">已选 {{ picked.length }} 项</text>
          <text class="picker-trigger-action">搜索并选择 ›</text>
        </view>
        <view v-if="picked.length" class="picked-list">
          <view v-for="row in picked" :key="row.assetNo || row.id" class="picked-item">
            <view class="picked-item-main">
              <view class="picked-name">{{ row.name }}</view>
              <view class="picked-sub">{{ row.assetNo }}</view>
            </view>
            <text class="picked-remove" @tap.stop="removeAsset(row)">×</text>
          </view>
        </view>
        <view v-else class="hint">尚未选择资产，点击上方搜索</view>
      </view>

      <view class="card">
        <view class="card-head">② 接收人</view>
        <view class="field">
          <text class="label">原保管人</text>
          <input class="input" :value="myName" placeholder="自动带出当前登录人" disabled />
        </view>
        <view class="picker-trigger" @tap="openPeoplePicker">
          <text class="picker-trigger-label" :class="receiver ? '' : 'ph'">
            {{ receiver ? `${receiver.title} · ${receiverDept}` : '搜索并选择接收人' }}
          </text>
          <text class="picker-trigger-action">选择 ›</text>
        </view>
        <picker mode="date" :value="form.transferDate" @change="onDate">
          <view class="field picker-field">
            <text class="label">调拨日期</text>
            <view class="picker-value">{{ form.transferDate || '请选择' }}<text class="arrow">›</text></view>
          </view>
        </picker>
        <view class="submit" :class="{ disabled: saving }" @tap="submit">提交调拨单</view>
      </view>
    </view>

    <SearchPickerModal
      v-if="tab === 'apply'"
      :visible="assetPickerVisible"
      title="选择我的资产（可多选）"
      placeholder="搜索资产编号、名称、规格"
      empty-text="当前筛选下没有资产"
      :options="assetPickerOptions"
      :selected-ids="assetPickerSelectedIds"
      :filters="ASSET_FILTERS"
      :active-filter="assetStatus"
      :loading="assetLoading"
      multiple
      @close="assetPickerVisible = false"
      @search="onAssetSearch"
      @filter="setAssetStatus"
      @confirm="onAssetsPicked"
    />

    <SearchPickerModal
      v-if="tab === 'apply'"
      :visible="peoplePickerVisible"
      title="选择接收人"
      placeholder="搜索接收人姓名或工号"
      empty-text="未找到人员，换个关键词试试"
      :options="peoplePickerOptions"
      :selected-ids="receiver ? [receiver.id] : []"
      :loading="peopleLoading"
      @close="peoplePickerVisible = false"
      @search="onPeopleSearch"
      @confirm="onReceiverPicked"
    />

    <!-- 调拨记录 -->
    <view v-if="tab !== 'apply'" class="section">
      <view class="hint center state-block" v-if="loading && !items.length">正在加载调拨记录…</view>
      <view class="hint center error state-block" v-else-if="error && !items.length">{{ error }}</view>
      <view class="hint center state-block" v-else-if="empty">暂无{{ tab === 'out' ? '调出' : '接收' }}记录</view>
      <view v-else class="list">
        <view v-for="row in items" :key="row.id" class="record">
          <view class="record-top">
            <text class="record-title">{{ row.assetName || '资产调拨' }}</text>
            <text class="badge">{{ statusName(row.status) }}</text>
          </view>
          <view class="record-line">单号：{{ row.no || '—' }}</view>
          <view class="record-line">资产编号：{{ row.cardNo || '—' }} · 调拨日期：{{ row.transferDate || '—' }}</view>
          <view class="record-line">{{ row.fromCustodian || '—' }} → {{ row.custodian || '—' }}</view>
          <view class="record-line" v-if="row.toDept">接收部门：{{ row.toDept }}</view>
          <view class="record-actions">
            <text class="record-link" @tap="openDetail(row)">查看</text>
            <text v-if="tab === 'in' && row.status === 'WAITING'" class="record-link" @tap="doConfirm(row)">确认接收</text>
          </view>
        </view>
      </view>
      <view v-if="loadingMore" class="hint center small">加载更多中…</view>
      <view v-else-if="finished && items.length" class="hint center small">已加载全部记录</view>
      <view v-if="error && items.length" class="hint center error small" @tap="reload">加载失败，点击重试</view>
    </view>

    <AssetTransferDetailModal
      :visible="detailVisible"
      :row="detailRow"
      :scope="tab === 'in' ? 'in' : 'out'"
      :my-names="myNames"
      @close="detailVisible = false"
      @done="onDetailDone"
    />
  </view>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, computed, watch } from 'vue'
import { emit, EV_PULL_REFRESH_CHANGED } from '@/shared/bus'
import SearchPickerModal from '@/components/SearchPickerModal.vue'
import AssetTransferDetailModal from '@/components/AssetTransferDetailModal.vue'
import {
  fetchCurrentAccount,
  fetchMyAssetCards,
  fetchContacts,
  fetchAssetTransfers,
  createAssetTransferBatch,
  confirmAssetTransfer,
  assetCategoryName,
  ASSET_TRANSFER_STATUS_NAMES,
  type AssetCardVO,
  type AssetTransferVO,
} from '@/services/business-api'
import type { InfoRow } from '@/services/demo-features'
import { usePagedList } from '@/shared/use-paged-list'

const ASSET_FILTERS = [
  { value: 'IN_USE', label: '在用资产' },
  { value: '', label: '全部资产' },
]

const tab = ref<'apply' | 'out' | 'in'>('apply')
// 发起调拨页签禁用下拉刷新，列表页签可下拉
watch(tab, (v) => { emit(EV_PULL_REFRESH_CHANGED, v === 'apply' ? '0' : '1') }, { immediate: true })
const assetKeyword = ref('')
const assetStatus = ref('IN_USE')
const assetOptions = ref<AssetCardVO[]>([])
const assetLoading = ref(false)
const assetPickerVisible = ref(false)
const picked = ref<AssetCardVO[]>([])
const peopleKeyword = ref('')
const peopleOptions = ref<InfoRow[]>([])
const peopleLoading = ref(false)
const peoplePickerVisible = ref(false)
const receiver = ref<InfoRow | null>(null)
const myName = ref('')
const myNames = ref<string[]>([])
const saving = ref(false)
const form = reactive({ transferDate: today() })
const detailVisible = ref(false)
const detailRow = ref<AssetTransferVO | null>(null)

const receiverDept = computed(() =>
  receiver.value?.fields?.find((f) => f.label === '部门')?.value || receiver.value?.subtitle || '',
)

const assetPickerOptions = computed(() => assetOptions.value
  .filter((row) => !!row.assetNo)
  .map((row) => ({
    id: String(row.assetNo),
    title: row.name,
    subtitle: [row.assetNo, assetCategoryName(row.category), row.spec || '规格未填']
      .filter(Boolean).join(' · '),
  })))

const assetPickerSelectedIds = computed(() =>
  picked.value.filter((row) => !!row.assetNo).map((row) => String(row.assetNo)),
)

const peoplePickerOptions = computed(() => peopleOptions.value.map((row) => ({
  id: row.id,
  title: row.title,
  subtitle: row.subtitle,
})))

const {
  items, keyword, type, loading, loadingMore, error, finished, empty,
  reload, loadMore,
} = usePagedList<AssetTransferVO>((params) =>
  fetchAssetTransfers(params, tab.value === 'in' ? 'in' : 'out'),
{ size: 10, debounce: 300 })

onMounted(() => {
  void loadIdentity()
  void searchMyAssets()
  void reload()
})

async function loadIdentity() {
  try {
    const me = await fetchCurrentAccount()
    myName.value = me.nickname || me.username || ''
    myNames.value = [me.nickname, me.username].filter((n): n is string => !!n)
  } catch { /* 用户名为空时服务端按身份兜底 */ }
}

function today(): string {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`.slice(0, 10)
}

async function searchMyAssets() {
  assetLoading.value = true
  try {
    const res = await fetchMyAssetCards(assetKeyword.value.trim(), assetStatus.value, 1, 50)
    assetOptions.value = res.list
  } catch (e) {
    uni.showToast({ title: (e as Error).message || '查询资产失败', icon: 'none' })
  } finally {
    assetLoading.value = false
  }
}

function setAssetStatus(value: string) {
  assetStatus.value = value
  void searchMyAssets()
}

function openAssetPicker() {
  assetKeyword.value = ''
  assetPickerVisible.value = true
  void searchMyAssets()
}

function onAssetSearch(keyword: string) {
  assetKeyword.value = keyword
  void searchMyAssets()
}

function onAssetsPicked(ids: string[]) {
  const known = new Map<string, AssetCardVO>()
  for (const row of [...picked.value, ...assetOptions.value]) {
    if (row.assetNo) known.set(row.assetNo, row)
  }
  picked.value = ids.map((no) => known.get(no)).filter((row): row is AssetCardVO => !!row)
  assetPickerVisible.value = false
}

function removeAsset(row: AssetCardVO) {
  const i = picked.value.findIndex((r) => r.assetNo === row.assetNo)
  if (i >= 0) picked.value.splice(i, 1)
}

async function searchPeople(keyword = peopleKeyword.value) {
  peopleKeyword.value = keyword
  peopleLoading.value = true
  try {
    const res = await fetchContacts({ page: 1, size: 20, keyword: keyword.trim(), type: '' })
    peopleOptions.value = res.list
  } catch (e) {
    uni.showToast({ title: (e as Error).message || '查询人员失败', icon: 'none' })
  } finally {
    peopleLoading.value = false
  }
}

function openPeoplePicker() {
  peopleKeyword.value = ''
  peoplePickerVisible.value = true
  void searchPeople('')
}

function onPeopleSearch(keyword: string) {
  void searchPeople(keyword)
}

function onReceiverPicked(ids: string[]) {
  const id = ids[0]
  if (id) {
    const row = peopleOptions.value.find((r) => r.id === id)
    if (row) receiver.value = row
  }
  peoplePickerVisible.value = false
}

function onDate(e: { detail?: { value?: string } }) {
  form.transferDate = String(e?.detail?.value ?? '')
}

function statusName(code?: string): string {
  return (code && ASSET_TRANSFER_STATUS_NAMES[code]) || code || '—'
}

function switchTab(next: 'out' | 'in') {
  tab.value = next
  void reload()
}

async function submit() {
  if (!picked.value.length) { uni.showToast({ title: '请选择至少一项资产', icon: 'none' }); return }
  if (!receiver.value) { uni.showToast({ title: '请选择接收人', icon: 'none' }); return }
  if (myName.value && myName.value === receiver.value.title) {
    uni.showToast({ title: '接收人不能是当前保管人', icon: 'none' }); return
  }
  saving.value = true
  try {
    const count = await createAssetTransferBatch({
      cardNos: picked.value.map((r) => String(r.assetNo)),
      fromCustodian: myName.value || undefined,
      toCustodian: receiver.value.title,
      toDept: receiverDept.value || undefined,
      transferDate: form.transferDate,
    })
    uni.showToast({ title: `已生成 ${count} 张调拨单`, icon: 'success' })
    picked.value = []
    receiver.value = null
    tab.value = 'out'
    await reload()
  } catch (e) {
    uni.showToast({ title: (e as Error).message || '提交失败', icon: 'none' })
  } finally {
    saving.value = false
  }
}

async function doConfirm(row: AssetTransferVO) {
  try {
    await confirmAssetTransfer(row.id)
    uni.showToast({ title: '已确认接收', icon: 'success' })
    await reload()
    void searchMyAssets()
  } catch (e) {
    uni.showToast({ title: (e as Error).message || '确认失败', icon: 'none' })
  }
}

function openDetail(row: AssetTransferVO) {
  detailRow.value = row
  detailVisible.value = true
}

async function onDetailDone() {
  await reload()
  void searchMyAssets()
}

defineExpose({ loadMore, reload })
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding: 20rpx 24rpx 40rpx; }
.tabs {
  position: -webkit-sticky; position: sticky; top: var(--nav-total-height); z-index: 20;
  display: flex; height: var(--tabs-h); padding: 16rpx 28rpx; gap: 16rpx; align-items: center; box-sizing: border-box;
  background:var(--bg-card); border-bottom:2rpx solid var(--line);
  margin: -20rpx -24rpx 20rpx;
}
.tab { flex: 1; display: flex; align-items: center; justify-content: center; text-align: center; height: 60rpx; border-radius: 16rpx; font-weight: 500; font-size: 28rpx; color:var(--text-4); position: relative; }
.tab.active { background: var(--tint-brand); color: var(--primary); font-weight: 600; }
.tab.active::after { display: none;
  content: ''; position: absolute; left: 28%; right: 28%; bottom: -2rpx;
  height: 4rpx; border-radius:4rpx; background:var(--primary);
}
.notice { background:var(--tint-brand); color:var(--primary); font-size: 24rpx; line-height: 1.6; padding: 20rpx 24rpx; border-radius:20rpx; margin-bottom: 20rpx; }
.card { background:var(--bg-card); border-radius:20rpx; padding: 26rpx 28rpx; margin-bottom: 20rpx; box-shadow: 0 4rpx 18rpx rgba(0,0,0,0.03); }
.card-head { font-size: 28rpx; font-weight: 600; color:var(--text-1); margin-bottom: 18rpx; }
.ph { color:var(--text-5); }
.picker-trigger {
  display: flex; align-items: center; justify-content: space-between; gap: 16rpx;
  min-height: 76rpx; box-sizing: border-box; padding: 16rpx 20rpx;
  background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx;
}
.picker-trigger-label { flex: 1; font-size: 26rpx; color:var(--text-1b); line-height: 1.5; }
.picker-trigger-action { color:var(--primary); font-size: 26rpx; font-weight: 600; white-space: nowrap; }
.picked-list { margin-top: 16rpx; }
.picked-item {
  display: flex; align-items: center; gap: 16rpx;
  padding: 16rpx 20rpx; margin-bottom: 10rpx;
  border:2rpx solid var(--line); border-radius:12rpx; background:var(--bg-soft);
}
.picked-item-main { flex: 1; min-width: 0; }
.picked-name { font-size: 26rpx; color:var(--text-1b); font-weight: 600; }
.picked-sub { font-size: 22rpx; color:var(--text-5); margin-top: 6rpx; }
.picked-remove { color:var(--fg-danger); font-size: 34rpx; line-height: 36rpx; padding: 0 8rpx; }
.field { display: flex; align-items: center; justify-content: space-between; padding: 18rpx 0; border-bottom:2rpx solid var(--line); }
.label { font-size: 26rpx; color:var(--text-2); min-width: 160rpx; }
.input { flex: 1; font-size: 26rpx; color:var(--text-1b); text-align: right; }
.picker-value { font-size: 26rpx; color:var(--text-1b); }
.arrow { color:var(--text-5); margin-left: 10rpx; }
.submit { margin-top: 28rpx; text-align: center; padding: 22rpx; border-radius:20rpx; background:var(--primary); color:var(--on-accent); font-size: 28rpx; font-weight: 600; }
.submit.disabled { opacity: .6; }
.hint { font-size: 24rpx; color:var(--text-5); padding: 24rpx 8rpx; line-height: 1.6; }
.hint.center { text-align: center; }
.hint.center.state-block {
  display: flex; align-items: center; justify-content: center;
  min-height: 60vh; text-align: center;
}
.hint.small { font-size: 22rpx; }
.hint.error { color:var(--fg-danger); }
.record { background:var(--bg-card); border-radius:20rpx; padding: 24rpx 28rpx; margin-bottom: 16rpx; }
.record-top { display: flex; align-items: center; justify-content: space-between; }
.record-title { font-size: 28rpx; font-weight: 600; color:var(--text-1); }
.badge { font-size: 22rpx; color:var(--primary); background:var(--tint-brand); padding: 6rpx 16rpx; border-radius:20rpx; }
.record-line { margin-top: 12rpx; font-size: 24rpx; color:var(--text-4); line-height: 1.5; }
.record-actions { margin-top: 18rpx; display: flex; justify-content: flex-end; gap: 28rpx; }
.record-link { font-size: 26rpx; color:var(--primary); font-weight: 600; padding: 4rpx 8rpx; }
</style>
