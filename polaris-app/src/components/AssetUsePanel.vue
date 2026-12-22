<template>
  <view class="page" :class="{ 'page-form': tab === 'apply' }">
    <view class="tabs">
      <view
        v-for="t in tabs"
        :key="t.key"
        class="tab"
        :class="{ active: tab === t.key }"
        @tap="tab = t.key"
      >{{ t.label }}</view>
    </view>

    <!-- 申请领用：保留选资产交互，配色/版式对齐请假/加班 -->
    <view v-if="tab === 'apply'">
      <view class="form-card">
        <view class="form-title">{{ feature.formTitle }}</view>
        <view class="field">
          <text class="label">选择资产<text class="req"> *</text></text>
          <view class="picker-control asset-trigger" @tap="openAssetPicker">
            <text class="asset-value" :class="selected ? '' : 'ph'">
              {{ selected ? `${selected.name}（${selected.assetNo}）` : '点击搜索并选择资产' }}
            </text>
            <text class="arrow">›</text>
          </view>
        </view>

        <view class="field">
          <text class="label">领用人</text>
          <input class="control" :value="form.applicantName" placeholder="自动带出当前登录人" disabled />
        </view>
        <view class="field">
          <text class="label">使用部门</text>
          <view class="control static-control" :class="{ ph: !form.deptName }">
            {{ form.deptName || '自动带出领用人所属部门' }}
          </view>
        </view>
        <picker mode="date" :value="form.useDate" @change="onDate('useDate', $event)">
          <view class="field picker-field">
            <text class="label">领用日期<text class="req"> *</text></text>
            <view class="picker-control">
              <text :class="form.useDate ? '' : 'ph'">{{ form.useDate || '请选择领用日期' }}</text>
              <text class="arrow">▾</text>
            </view>
          </view>
        </picker>
        <view class="field">
          <text class="label">领用类型</text>
          <picker :range="KINDS" :value="kindIndex" @change="onKind">
            <view class="picker-control">
              <text>{{ form.kind }}</text><text class="arrow">▾</text>
            </view>
          </picker>
        </view>
        <picker v-if="form.kind === '借用'" mode="date" :value="form.expectReturnDate" @change="onDate('expectReturnDate', $event)">
          <view class="field picker-field">
            <text class="label">预计归还日期</text>
            <view class="picker-control">
              <text :class="form.expectReturnDate ? '' : 'ph'">{{ form.expectReturnDate || '请选择' }}</text>
              <text class="arrow">▾</text>
            </view>
          </view>
        </picker>
        <view class="field">
          <text class="label">用途<text class="req"> *</text></text>
          <picker :range="PURPOSES" :value="purposeIndex" @change="onPurpose">
            <view class="picker-control">
              <text :class="form.purpose ? '' : 'ph'">{{ form.purpose || '请选择用途' }}</text>
              <text class="arrow">▾</text>
            </view>
          </picker>
        </view>
        <input v-if="form.purpose === '其他'" class="control other-input" v-model="purposeOther" placeholder="请补充用途" />
        <view class="field column">
          <text class="label">备注</text>
          <textarea class="control textarea" v-model="form.remark" placeholder="选填" />
        </view>
      </view>
    </view>

    <view v-if="tab === 'apply'" class="form-footer">
      <view class="submit" :class="{ disabled: saving }" @tap="submit">
        {{ saving ? '提交中…' : '提交' }}
      </view>
    </view>

    <SearchPickerModal
      v-if="tab === 'apply'"
      :visible="assetPickerVisible"
      title="选择在库资产"
      placeholder="搜索资产编号、名称、规格"
      empty-text="未查询到在库资产，可换个关键词"
      :options="assetPickerOptions"
      :selected-ids="assetPickerSelectedIds"
      :loading="assetLoading"
      @close="assetPickerVisible = false"
      @search="onAssetSearch"
      @confirm="onAssetPicked"
    />

    <FeatureRecordList v-if="tab === 'records'" ref="recordList" :feature="localFeature" sticky-top="var(--sticky-search-top)" />
  </view>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { emit, EV_PULL_REFRESH_CHANGED } from '@/shared/bus'
import FeatureRecordList from '@/components/FeatureRecordList.vue'
import SearchPickerModal from '@/components/SearchPickerModal.vue'
import {
  fetchCurrentAccount,
  fetchMyEmployeeProfile,
  fetchAvailableAssets,
  createAssetUse,
  assetCategoryName,
  type AssetCardVO,
} from '@/services/business-api'
import type { FeatureDef } from '@/services/features'

const props = defineProps<{ feature: FeatureDef }>()
// 本地副本：给标准列表组件用（fields 为空，详情页按 values 渲染）
const localFeature = reactive<FeatureDef>({ ...props.feature, fields: props.feature.fields.map((f) => ({ ...f })) })

const KINDS = ['领用', '借用']
const PURPOSES = ['日常办公', '项目使用', '临时支援', '其他']

const tabs = [
  { key: 'apply', label: '发起申请' },
  { key: 'records', label: '我的记录' },
] as const
const tab = ref<'apply' | 'records'>('apply')
// 发起申请页签禁用下拉刷新，仅记录页签可下拉
watch(tab, (v) => { emit(EV_PULL_REFRESH_CHANGED, v === 'records' ? '1' : '0') }, { immediate: true })
const recordList = ref<{ reload: () => Promise<void>; loadMore: () => void } | null>(null)
const assetKeyword = ref('')
const assetOptions = ref<AssetCardVO[]>([])
const assetLoading = ref(false)
const assetPickerVisible = ref(false)
const selected = ref<AssetCardVO | null>(null)
const saving = ref(false)
const purposeOther = ref('')
const kindIndex = ref(0)
const purposeIndex = ref(-1)
const form = reactive({
  applicantName: '', deptName: '', useDate: today(), kind: '领用',
  expectReturnDate: '', purpose: '', remark: '',
})

const assetPickerOptions = computed(() => assetOptions.value
  .filter((row) => !!row.assetNo)
  .map((row) => ({
    id: String(row.assetNo),
    title: row.name,
    subtitle: [row.assetNo, assetCategoryName(row.category), row.spec || '规格未填']
      .filter(Boolean).join(' · '),
  })))

const assetPickerSelectedIds = computed(() =>
  selected.value?.assetNo ? [selected.value.assetNo] : [],
)

onMounted(() => {
  void loadIdentity()
  void searchAssets()
})

async function loadIdentity() {
  const [me, employee] = await Promise.all([
    fetchCurrentAccount().catch(() => null),
    fetchMyEmployeeProfile().catch(() => null),
  ])
  if (me) form.applicantName = me.nickname || me.username || ''
  if (employee) {
    // 领用人固定为当前登录人：姓名/部门都从 EHR 本人档案带出，与 PC 选择领用人后的口径一致
    if (employee.name) form.applicantName = employee.name
    form.deptName = employee.orgName || employee.orgPathName || ''
  }
}

function today(): string {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`.slice(0, 10)
}

async function searchAssets() {
  assetLoading.value = true
  try {
    const res = await fetchAvailableAssets(assetKeyword.value.trim(), 1, 20)
    assetOptions.value = res.list
  } catch (e) {
    uni.showToast({ title: (e as Error).message || '查询资产失败', icon: 'none' })
  } finally {
    assetLoading.value = false
  }
}

function openAssetPicker() {
  assetKeyword.value = ''
  assetPickerVisible.value = true
  void searchAssets()
}

function onAssetSearch(keyword: string) {
  assetKeyword.value = keyword
  void searchAssets()
}

function onAssetPicked(ids: string[]) {
  const no = ids[0]
  const row = assetOptions.value.find((r) => r.assetNo === no)
  if (row) selected.value = row
  assetPickerVisible.value = false
}

function onDate(key: 'useDate' | 'expectReturnDate', e: { detail?: { value?: string } }) {
  form[key] = String(e?.detail?.value ?? '')
}

function onKind(e: { detail?: { value?: string | number } }) {
  kindIndex.value = Number(e?.detail?.value ?? 0)
  form.kind = KINDS[kindIndex.value]
}

function onPurpose(e: { detail?: { value?: string | number } }) {
  purposeIndex.value = Number(e?.detail?.value ?? 0)
  form.purpose = PURPOSES[purposeIndex.value] || ''
}

async function submit() {
  if (!selected.value?.assetNo) { uni.showToast({ title: '请选择资产', icon: 'none' }); return }
  if (!form.useDate) { uni.showToast({ title: '请选择领用日期', icon: 'none' }); return }
  if (!form.purpose) { uni.showToast({ title: '请选择用途', icon: 'none' }); return }
  if (form.kind === '借用' && !form.expectReturnDate) {
    uni.showToast({ title: '借用必须填写预计归还日期', icon: 'none' }); return
  }
  const purpose = form.purpose === '其他' && purposeOther.value.trim()
    ? `其他：${purposeOther.value.trim()}` : form.purpose
  saving.value = true
  try {
    await createAssetUse({
      cardNo: selected.value.assetNo,
      applicantName: form.applicantName || undefined,
      deptName: form.deptName || undefined,
      useDate: form.useDate,
      kind: form.kind,
      expectReturnDate: form.kind === '借用' ? form.expectReturnDate : undefined,
      purpose,
      remark: form.remark || undefined,
    })
    uni.showToast({ title: '领用单已提交 · 已进入审批', icon: 'success' })
    selected.value = null
    form.remark = ''
    purposeOther.value = ''
    void searchAssets()
    tab.value = 'records'
    nextTick(() => { recordList.value?.reload() })
  } catch (e) {
    uni.showToast({ title: (e as Error).message || '提交失败', icon: 'none' })
  } finally {
    saving.value = false
  }
}

defineExpose({
  loadMore: () => recordList.value?.loadMore(),
  reload: async () => { await recordList.value?.reload() },
})
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
.page-form { padding-bottom: calc(156rpx + env(safe-area-inset-bottom)); }
.tabs {
  position: -webkit-sticky; position: sticky; top: var(--nav-total-height); z-index: 20;
  display: flex; height: var(--tabs-h); padding: 16rpx 28rpx; gap: 16rpx; align-items: center; box-sizing: border-box;
  background:var(--bg-card); border-bottom:2rpx solid var(--line);
}
.tab { flex: 1; display: flex; align-items: center; justify-content: center; text-align: center; height: 60rpx; border-radius: 16rpx; font-weight: 500; font-size: 28rpx; color:var(--text-4); position: relative; }
.tab.active { background: var(--tint-brand); color: var(--primary); font-weight: 600; }
.tab.active::after { display: none;
  content: ''; position: absolute; left: 28%; right: 28%; bottom: -2rpx;
  height: 4rpx; border-radius:4rpx; background:var(--primary);
}

.form-card {
  margin: 24rpx 28rpx; background:var(--bg-card); border-radius:var(--radius-card); padding: 28rpx;
  box-shadow: 0 6rpx 24rpx rgba(0,0,0,0.04);
}
.form-title { font-size: 28rpx; font-weight: 600; color:var(--text-1); margin-bottom: 12rpx; }
.field { margin-top: 28rpx; }
.field.column { display: block; }
.label { display: block; font-size: 26rpx; color:var(--text-3); margin-bottom: 14rpx; }
.req { color:var(--danger); }
.control {
  width: 100%; min-height: 80rpx; box-sizing: border-box;
  background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx;
  padding: 20rpx 24rpx; font-size: 28rpx; color:var(--text-1);
}
.textarea { min-height: 160rpx; line-height: 1.6; }
.static-control { display: flex; align-items: center; }
.picker-control { display: flex; align-items: center; justify-content: space-between; }
.arrow { color:var(--text-5); font-size: 26rpx; }
.ph { color:var(--text-5); }
.asset-trigger {
  min-height: 80rpx; box-sizing: border-box;
  background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx;
  padding: 20rpx 24rpx;
}
.asset-value { flex: 1; font-size: 28rpx; color:var(--text-1); line-height: 1.5; }
.other-input { margin-top: 14rpx; }

.form-footer {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 30;
  padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
  background:var(--bg-card); box-shadow: 0 -4rpx 20rpx rgba(0,0,0,0.06);
}
.submit {
  height: 88rpx; border-radius:20rpx; background:var(--primary); color:var(--on-accent);
  font-size: 28rpx; font-weight: 600; display: flex; align-items: center; justify-content: center;
}
.submit.disabled { opacity: 0.6; }
</style>
