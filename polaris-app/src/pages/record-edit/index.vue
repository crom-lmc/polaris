<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="编辑草稿" />
    <view v-if="!record" class="state">
      <text>记录已失效，请返回列表重新打开</text>
    </view>
    <template v-else>
      <view class="form-card">
        <view class="form-title">{{ isRevoked ? '重新编辑申请' : '编辑草稿' }}</view>
        <view v-for="(row, ri) in rows" :key="ri" class="field">
          <text class="label">{{ rowLabel(row) }}<text v-if="row.some((f) => f.required)" class="req"> *</text></text>
          <view class="field-row">
            <view v-for="field in row" :key="field.key" class="field-cell">
              <picker
                v-if="field.type === 'select'"
                mode="selector" :range="optionLabels(field)" :value="optionIndex(field)"
                @change="onSelect(field, $event)"
              >
                <view class="control picker-control">
                  <text :class="form[field.key] ? '' : 'ph'">{{ optionLabelOf(field) || `请选择${field.label}` }}</text>
                  <text class="arrow">▾</text>
                </view>
              </picker>
              <picker v-else-if="field.type === 'date'" mode="date" :value="form[field.key]" @change="onDate(field, $event)">
                <view class="control picker-control">
                  <text :class="form[field.key] ? '' : 'ph'">{{ form[field.key] || `请选择${field.label}` }}</text>
                  <text class="arrow">▾</text>
                </view>
              </picker>
              <picker v-else-if="field.type === 'time'" mode="time" :value="form[field.key]" @change="onDate(field, $event)">
                <view class="control picker-control">
                  <text :class="form[field.key] ? '' : 'ph'">{{ form[field.key] || (field.placeholder || `请选择${field.label}`) }}</text>
                  <text class="arrow">▾</text>
                </view>
              </picker>
              <textarea
                v-else-if="field.type === 'textarea'"
                class="control textarea" v-model="form[field.key]"
                :placeholder="field.placeholder || `请输入${field.label}`" placeholder-class="ph"
              />
              <input
                v-else class="control" :type="field.type === 'number' ? 'number' : 'text'"
                v-model="form[field.key]"
                :placeholder="field.placeholder || `请输入${field.label}`" placeholder-class="ph"
              />
            </view>
          </view>
        </view>
      </view>
    </template>

    <view v-if="record" class="form-footer">
      <view class="btn-draft" :class="{ disabled: saving || submitting }" @tap="onSaveDraft">
        {{ saving ? '保存中…' : '保存' }}
      </view>
      <view class="submit" :class="{ disabled: saving || submitting }" @tap="onSubmit">
        {{ submitting ? '提交中…' : '提交' }}
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { computed, onUnmounted, ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { fieldRows, findFeature, optionsOf, rowLabel, type FormField } from '@/services/features'
import { getRecord } from '@/services/record-store'
import { loadFeatureContext, useFeatureContext, type FeatureContext } from '@/services/feature-context'
import { saveDraftFeatureRecord, submitFeatureRecord, isEditableRecord } from '@/services/business-api'
import { emit, EV_APPROVAL_CHANGED } from '@/shared/bus'
import type { FeatureRecord } from '@/services/demo-features'

const recordId = ref('')
const record = ref<(FeatureRecord & { featureCode?: string }) | null>(null)
const form = ref<Record<string, string>>({})
const localFields = ref<FormField[]>([])
const rows = computed(() => fieldRows(localFields.value))
const saving = ref(false)
const submitting = ref(false)
let ctx: FeatureContext | null = null

/** 草稿续提交带原单 id；已撤销单据重新编辑按新单提交（后端草稿校验只认 status=9）。 */
const resubmitDraftId = computed(() => {
  const r = record.value
  if (!r || !r.draft) return undefined
  return r.id
})
const isRevoked = computed(() => {
  const r = record.value
  return !!r && !r.draft && isEditableRecord(r.featureCode || '', r.rawStatus, r.draft)
})

onLoad((options) => {
  recordId.value = (options?.id as string) || ''
  const r = getRecord(recordId.value) || null
  record.value = r
  if (!r) return
  const def = findFeature(r.featureCode || '')
  if (!def) return
  localFields.value = def.fields.map((f) => ({ ...f }))
  // 优先用原始编码值回填，缺省时回退展示值
  const src = r.rawValues || r.values
  const init: Record<string, string> = {}
  for (const f of def.fields) init[f.key] = src[f.key] || ''
  form.value = init
  ctx = useFeatureContext(def)
  void loadCtx(def)
})

async function loadCtx(def: ReturnType<typeof findFeature>) {
  if (!ctx || !def) return
  await loadFeatureContext(def, ctx)
  for (const field of localFields.value) {
    const dynamic = ctx.options[field.key]
    if (dynamic && dynamic.length) field.options = dynamic
  }
  // 回填值若不在动态选项内，纠正为第一项，避免 picker 显示空白
  for (const field of localFields.value) {
    if (field.type === 'select') {
      const opts = optionsOf(field)
      if (opts.length && !opts.some((o) => o.value === form.value[field.key])) {
        form.value[field.key] = opts[0].value
      }
    }
  }
}

function optionLabels(field: FormField): string[] {
  return optionsOf(field).map((o) => o.label)
}
function optionLabelOf(field: FormField): string {
  const hit = optionsOf(field).find((o) => o.value === form.value[field.key])
  return hit ? hit.label : ''
}
function optionIndex(field: FormField): number {
  const idx = optionsOf(field).findIndex((o) => o.value === form.value[field.key])
  return idx < 0 ? 0 : idx
}
function onSelect(field: FormField, e: unknown) {
  const idx = Number((e as { detail?: { value?: string | number } }).detail?.value ?? 0)
  const opt = optionsOf(field)[idx]
  if (opt) form.value[field.key] = opt.value
}
function onDate(field: FormField, e: unknown) {
  const v = (e as { detail?: { value?: string } }).detail?.value
  if (v) form.value[field.key] = v
}

function contextArgs() {
  return { expenseProfile: ctx?.expenseProfile || undefined, serviceCatalog: ctx?.serviceCatalog || undefined }
}

function validate(): boolean {
  for (const field of localFields.value) {
    if (field.required && !String(form.value[field.key] ?? '').trim()) {
      uni.showToast({ title: `请填写${field.label}`, icon: 'none' })
      return false
    }
  }
  return true
}

function finish(message: string) {
  emit(EV_APPROVAL_CHANGED, recordId.value)
  uni.showToast({ title: message, icon: 'success' })
  setTimeout(() => uni.navigateBack(), 600)
}

async function onSaveDraft() {
  if (saving.value || submitting.value || !record.value) return
  saving.value = true
  try {
    const ok = await saveDraftFeatureRecord(record.value.featureCode || '', { ...form.value }, contextArgs(), resubmitDraftId.value)
    if (!ok) { uni.showToast({ title: '当前功能不支持保存草稿', icon: 'none' }); return }
    finish('草稿已更新')
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '保存失败', icon: 'none' })
  } finally { saving.value = false }
}

async function onSubmit() {
  if (!validate() || saving.value || submitting.value || !record.value) return
  submitting.value = true
  try {
    const ok = await submitFeatureRecord(record.value.featureCode || '', { ...form.value }, contextArgs(), resubmitDraftId.value)
    if (!ok) { uni.showToast({ title: '当前功能不支持提交', icon: 'none' }); return }
    finish(isRevoked.value ? '已重新提交 · 进入审批' : '提交成功 · 已进入审批')
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '提交失败', icon: 'none' })
  } finally { submitting.value = false }
}

onUnmounted(() => { record.value = null })

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: calc(156rpx + env(safe-area-inset-bottom)); }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 70vh; text-align: center; padding: 40rpx;
  font-size: 26rpx; color:var(--text-5);
}
.form-card { margin: 24rpx; background:var(--bg-card); border-radius:20rpx; padding: 32rpx 28rpx; }
.form-title { font-size: 30rpx; font-weight: 600; color:var(--text-1); margin-bottom: 12rpx; }
.field { margin-top: 28rpx; }
.label { display: block; font-size: 26rpx; color:var(--text-3); margin-bottom: 14rpx; }
.req { color:#cf1322; }
.field-row { display: flex; gap: 20rpx; }
.field-cell { flex: 1; min-width: 0; }
.control {
  width: 100%; min-height: 80rpx; box-sizing: border-box;
  background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx;
  padding: 18rpx 20rpx; font-size: 28rpx; color:var(--text-1);
}
.textarea { min-height: 180rpx; line-height: 1.6; }
.picker-control { display: flex; align-items: center; justify-content: space-between; }
.arrow { color:var(--text-5); font-size: 26rpx; }
.ph { color:var(--text-5); }
.form-footer {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 30;
  padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
  background:var(--bg-card); box-shadow: 0 -4rpx 20rpx rgba(0,0,0,0.06);
  display: flex; gap: 20rpx;
}
.btn-draft {
  flex: 1; height: 88rpx; border-radius:44rpx;
  background:var(--bg-card); color:#2f54eb; font-size: 30rpx; font-weight: 600;
  border:2rpx solid #2f54eb; box-sizing: border-box;
  display: flex; align-items: center; justify-content: center;
}
.submit {
  flex: 1; height: 88rpx; border-radius:44rpx;
  background:#2f54eb; color:#fff; font-size: 30rpx; font-weight: 600;
  display: flex; align-items: center; justify-content: center;
}
.btn-draft.disabled, .submit.disabled { opacity: 0.6; }
</style>
