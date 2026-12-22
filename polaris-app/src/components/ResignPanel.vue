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

    <view v-if="tab === 'apply'">
      <view class="form-card">
        <view class="form-title">{{ editing ? '重新编辑离职申请' : feature.formTitle }}</view>

        <picker mode="date" :value="form.resignDate" @change="onDate">
          <view class="field picker-field">
            <text class="label">拟离职日期<text class="req"> *</text></text>
            <view class="picker-control">
              <text :class="form.resignDate ? '' : 'ph'">{{ form.resignDate || '请选择拟离职日期' }}</text>
              <text class="arrow">▾</text>
            </view>
          </view>
        </picker>

        <view class="field">
          <text class="label">离职原因<text class="req"> *</text></text>
          <textarea class="control textarea" v-model="form.reason" placeholder="请填写离职原因" placeholder-class="ph" />
        </view>

        <view class="field">
          <text class="label">交接说明</text>
          <textarea class="control textarea-sm" v-model="form.handover" placeholder="整体交接说明（选填）" placeholder-class="ph" />
        </view>

        <view class="field">
          <text class="label">无需交接</text>
          <view class="switch-row" @tap="noHandover = !noHandover">
            <text class="switch-desc">确实没有在办事项时勾选，跳过交接环节</text>
            <view class="switch" :class="{ on: noHandover }"><view class="switch-knob" /></view>
          </view>
        </view>

        <template v-if="!noHandover">
          <view class="field">
            <text class="label">交接人<text class="req"> *</text></text>
            <view class="picker-control person-trigger" @tap="openPersonPicker">
              <text :class="handoverPerson ? '' : 'ph'">
                {{ handoverPerson ? `${handoverPerson.name}（${handoverPerson.empNo}）` : '点击搜索并选择交接人' }}
              </text>
              <text class="arrow">›</text>
            </view>
          </view>

          <view class="field">
            <text class="label">交接事项<text class="req"> *</text>（最多 20 项）</text>
            <view v-for="(item, idx) in items" :key="idx" class="handover-row">
              <text class="handover-no">{{ idx + 1 }}</text>
              <input
                class="control handover-input"
                :value="item"
                :placeholder="`第 ${idx + 1} 项交接内容`"
                placeholder-class="ph"
                @input="onItemInput(idx, $event)"
              />
              <text class="handover-del" @tap="removeItem(idx)">删除</text>
            </view>
            <view class="add-item" :class="{ disabled: items.length >= 20 }" @tap="addItem">+ 添加交接事项</view>
          </view>
        </template>
      </view>
    </view>

    <view v-if="tab === 'apply'" class="form-footer">
      <view class="btn-draft" :class="{ disabled: saving || submitting }" @tap="onSaveDraft">
        {{ saving ? '保存中…' : '保存草稿' }}
      </view>
      <view class="submit" :class="{ disabled: saving || submitting }" @tap="onSubmit">
        {{ submitting ? '提交中…' : '提交' }}
      </view>
    </view>

    <FeatureRecordList v-if="tab === 'records'" ref="recordList" :feature="localFeature" sticky-top="var(--sticky-search-top)" />
  </view>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { emit, EV_PULL_REFRESH_CHANGED } from '@/shared/bus'
import FeatureRecordList from '@/components/FeatureRecordList.vue'
import { submitResign, saveDraftFeatureRecord } from '@/services/business-api'
import type { FeatureDef } from '@/services/features'
import { getRecord } from '@/services/record-store'
import { invalidateCache } from '@/core/network/api-client'

const props = defineProps<{ feature: FeatureDef }>()
const localFeature = reactive<FeatureDef>({ ...props.feature, fields: props.feature.fields.map((f) => ({ ...f })) })

const tabs = [
  { key: 'apply', label: '发起申请' },
  { key: 'records', label: '我的离职' },
] as const
const tab = ref<'apply' | 'records'>('apply')
// 发起申请页签禁用下拉刷新，仅「我的离职」页签可下拉
watch(tab, (v) => { emit(EV_PULL_REFRESH_CHANGED, v === 'records' ? '1' : '0') }, { immediate: true })
const recordList = ref<{ reload: () => Promise<void>; loadMore: () => void } | null>(null)
const saving = ref(false)
const submitting = ref(false)

const form = reactive({ resignDate: '', reason: '', handover: '' })
const handoverPerson = ref<{ id: string; name: string; empNo: string } | null>(null)
const items = ref<string[]>([''])
const noHandover = ref(false)

/** 编辑回填：草稿/驳回重提时由 record-detail 传入记录 id，onLoad 从缓存取回。 */
const editing = ref(false)
const editId = ref<string | undefined>(undefined)
const editResubmit = ref(false)

function onDate(e: unknown) {
  const v = (e as { detail?: { value?: string } }).detail?.value
  if (v) form.resignDate = v
}
function onItemInput(idx: number, e: unknown) {
  items.value[idx] = String((e as { detail?: { value?: string } }).detail?.value ?? '')
}
function addItem() {
  if (items.value.length >= 20) return
  items.value.push('')
}
function removeItem(idx: number) {
  if (items.value.length === 1) { items.value = ['']; return }
  items.value.splice(idx, 1)
}

function openPersonPicker() {
  const event = 'resign-handover-picked'
  uni.$off(event)
  uni.$on(event, (p: { id: string; name: string; empNo: string }) => {
    handoverPerson.value = p
    uni.$off(event)
  })
  uni.navigateTo({ url: `/pages/person-picker/index?event=${event}` })
}

function values() {
  return {
    resignDate: form.resignDate,
    reason: form.reason,
    handover: form.handover,
    handoverEmployeeId: handoverPerson.value?.id || '',
    items: JSON.stringify(items.value.map((s) => s.trim()).filter(Boolean)),
    noHandover: noHandover.value ? 'true' : '',
  }
}

function reset() {
  form.resignDate = ''
  form.reason = ''
  form.handover = ''
  handoverPerson.value = null
  items.value = ['']
  noHandover.value = false
  editing.value = false
  editId.value = undefined
  editResubmit.value = false
}

function validate(): boolean {
  if (!form.resignDate) { uni.showToast({ title: '请选择拟离职日期', icon: 'none' }); return false }
  if (!form.reason.trim()) { uni.showToast({ title: '请填写离职原因', icon: 'none' }); return false }
  if (!noHandover.value) {
    if (!handoverPerson.value) { uni.showToast({ title: '请选择交接人', icon: 'none' }); return false }
    if (!items.value.some((s) => s.trim())) { uni.showToast({ title: '请至少填写一项交接事项', icon: 'none' }); return false }
  }
  return true
}

async function onSaveDraft() {
  if (saving.value || submitting.value) return
  saving.value = true
  try {
    await saveDraftFeatureRecord('resign', values(), undefined, editing.value && !editResubmit.value ? editId.value : undefined)
    uni.showToast({ title: '草稿已保存', icon: 'success' })
    reset()
    tab.value = 'records'
    nextTick(() => recordList.value?.reload())
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '保存失败', icon: 'none' })
  } finally { saving.value = false }
}

async function onSubmit() {
  if (!validate() || saving.value || submitting.value) return
  submitting.value = true
  try {
    await submitResign(values(), false, editId.value, editResubmit.value)
    uni.showToast({ title: editResubmit.value ? '已重新提交' : '提交成功', icon: 'success' })
    reset()
    tab.value = 'records'
    nextTick(() => recordList.value?.reload())
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '提交失败', icon: 'none' })
  } finally { submitting.value = false }
}

/** 由 feature 页在 onLoad 调用：带编辑记录 id 时回填表单 */
function loadEdit(recordId: string) {
  const r = getRecord(recordId)
  if (!r) return
  const v = r.rawValues || r.values || {}
  form.resignDate = v.resignDate || ''
  form.reason = v.reason || ''
  form.handover = v.handover || ''
  if (v.handoverName) handoverPerson.value = { id: v.handoverEmployeeId || '', name: v.handoverName, empNo: '' }
  try { items.value = JSON.parse(v.items || v.handoverItems || '[]') } catch { items.value = [] }
  if (!items.value.length) items.value = ['']
  noHandover.value = v.noHandover === 'true' || v.noHandover === '1'
  editing.value = true
  editId.value = recordId
  editResubmit.value = !r.draft
  tab.value = 'apply'
}

onMounted(() => { invalidateCache() })
defineExpose({
  loadEdit,
  loadMore: () => recordList.value?.loadMore(),
  reload: async () => { await recordList.value?.reload() },
})
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background: var(--bg-page); padding-bottom: 28rpx; }
.page-form { padding-bottom: calc(180rpx + env(safe-area-inset-bottom)); }
.tabs {
  position: sticky; top: var(--nav-total-height); z-index: 20;
  display: flex; height: var(--tabs-h); padding: 16rpx 28rpx; gap: 16rpx; align-items: center; box-sizing: border-box;
  background: var(--bg-card); border-bottom: 2rpx solid var(--line);
}
.tab { flex: 1; display: flex; align-items: center; justify-content: center; text-align: center; height: 60rpx; border-radius: 16rpx; font-weight: 500; font-size: 28rpx; color: var(--text-4); position: relative; }
.tab.active { background: var(--tint-brand); color: var(--primary); font-weight: 600; }
.tab.active::after { display: none;
  content: ''; position: absolute; left: 28%; right: 28%; bottom: -2rpx;
  height: 4rpx; border-radius: 4rpx; background: var(--primary);
}
.form-card { margin: 24rpx 28rpx; background: var(--bg-card); border-radius: 20rpx; padding: 28rpx; }
.form-title { font-size: 28rpx; font-weight: 600; color: var(--text-1); margin-bottom: 12rpx; }
.field { margin-top: 28rpx; }
.label { display: block; font-size: 26rpx; color: var(--text-3); margin-bottom: 14rpx; }
.req { color: var(--danger); }
.control {
  width: 100%; min-height: 80rpx; box-sizing: border-box;
  background: var(--bg-soft); border: 2rpx solid var(--line); border-radius: 12rpx;
  padding: 20rpx 24rpx; font-size: 28rpx; color: var(--text-1);
}
.textarea { min-height: 180rpx; line-height: 1.6; }
.textarea-sm { min-height: 120rpx; line-height: 1.6; }
.picker-control {
  display: flex; align-items: center; justify-content: space-between;
  min-height: 80rpx; background: var(--bg-soft); border: 2rpx solid var(--line);
  border-radius: 12rpx; padding: 20rpx 24rpx; font-size: 28rpx; color: var(--text-1);
}
.person-trigger { cursor: pointer; }
.arrow { color: var(--text-5); font-size: 26rpx; }
.ph { color: var(--text-5); }
.switch-row { display: flex; align-items: center; justify-content: space-between; gap: 20rpx; }
.switch-desc { flex: 1; font-size: 24rpx; color: var(--text-4); }
.switch { width: 88rpx; height: 48rpx; border-radius: 24rpx; background: var(--line); position: relative; transition: background .2s; }
.switch.on { background: var(--primary); }
.switch-knob { position: absolute; top: 4rpx; left: 4rpx; width: 40rpx; height: 40rpx; border-radius: 50%; background: var(--on-accent); transition: left .2s; }
.switch.on .switch-knob { left: 44rpx; }
.handover-row { display: flex; align-items: center; gap: 12rpx; margin-bottom: 16rpx; }
.handover-no { width: 36rpx; height: 36rpx; border-radius: 50%; background: var(--tint-brand); color: var(--primary); font-size: 22rpx; text-align: center; line-height: 36rpx; flex-shrink: 0; }
.handover-input { flex: 1; min-width: 0; }
.handover-del { color: var(--danger); font-size: 24rpx; flex-shrink: 0; }
.add-item { margin-top: 8rpx; text-align: center; color: var(--primary); font-size: 26rpx; padding: 20rpx; border: 2rpx dashed var(--line); border-radius: 12rpx; }
.add-item.disabled { opacity: .5; }
.form-footer {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 30;
  padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
  background: var(--bg-card); box-shadow: 0 -4rpx 20rpx rgba(0,0,0,0.06);
  display: flex; gap: 20rpx;
}
.btn-draft, .submit {
  flex: 1; height: 88rpx; border-radius: 20rpx; font-size: 28rpx; font-weight: 600;
  display: flex; align-items: center; justify-content: center;
}
.btn-draft { background: var(--bg-card); color: var(--primary); border: 2rpx solid var(--primary); box-sizing: border-box; }
.submit { background: var(--primary); color: var(--on-accent); }
.btn-draft.disabled, .submit.disabled { opacity: .6; }
</style>
