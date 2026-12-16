<template>
  <view class="page" :class="{ 'page-form': tab === 'form' }">
    <view class="tabs">
      <view
        v-for="t in tabs"
        :key="t.key"
        class="tab"
        :class="{ active: tab === t.key }"
        @tap="tab = t.key"
      >{{ t.label }}</view>
    </view>

    <view v-if="tab === 'form'" class="form-card">
      <view class="form-title">{{ feature.formTitle }}</view>
      <view v-for="(row, ri) in rows" :key="ri" class="field">
        <text class="label">{{ rowLabel(row) }}<text v-if="row.some((f) => f.required)" class="req"> *</text></text>
        <view class="field-row">
          <view v-for="field in row" :key="field.key" class="field-cell">
            <picker
              v-if="field.type === 'select'"
              mode="selector"
              :range="optionLabels(field)"
              :value="optionIndex(field)"
              @change="onSelect(field, $event)"
            >
              <view class="control picker-control">
                <text :class="form[field.key] ? '' : 'ph'">{{ optionLabelOf(field) || `请选择${field.label}` }}</text>
                <text class="arrow">▾</text>
              </view>
            </picker>

            <picker
              v-else-if="field.type === 'date'"
              mode="date"
              :value="form[field.key]"
              @change="onDate(field, $event)"
            >
              <view class="control picker-control">
                <text :class="form[field.key] ? '' : 'ph'">{{ form[field.key] || `请选择${field.label}` }}</text>
                <text class="arrow">▾</text>
              </view>
            </picker>

            <picker
              v-else-if="field.type === 'time'"
              mode="time"
              :value="form[field.key]"
              @change="onDate(field, $event)"
            >
              <view class="control picker-control">
                <text :class="form[field.key] ? '' : 'ph'">{{ form[field.key] || (field.placeholder || `请选择${field.label}`) }}</text>
                <text class="arrow">▾</text>
              </view>
            </picker>

            <textarea
              v-else-if="field.type === 'textarea'"
              class="control textarea"
              v-model="form[field.key]"
              :placeholder="field.placeholder || `请输入${field.label}`"
              placeholder-class="ph"
            />

            <input
              v-else
              class="control"
              :type="field.type === 'number' ? 'number' : 'text'"
              v-model="form[field.key]"
              :placeholder="field.placeholder || `请输入${field.label}`"
              placeholder-class="ph"
            />
          </view>
        </view>
      </view>

      <view v-if="ctx.error.value && feature.api" class="form-warn">{{ ctx.error.value }}</view>
    </view>

    <view v-if="tab === 'form'" class="form-footer">
      <view v-if="feature.api" class="actions">
        <view class="btn-draft" :class="{ disabled: submitting }" @tap="onSaveDraft">
          {{ saving ? '保存中…' : '保存' }}
        </view>
        <view class="submit" :class="{ disabled: submitting }" @tap="onSubmit">
          {{ submitting ? '提交中…' : '提交' }}
        </view>
      </view>
      <view v-else class="submit" :class="{ disabled: submitting }" @tap="onSubmit">
        {{ submitting ? '提交中…' : '提交' }}
      </view>
    </view>

    <FeatureRecordList v-else ref="recordList" :feature="localFeature" sticky-top="92rpx" />
  </view>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, type Ref } from 'vue'
import FeatureRecordList from '@/components/FeatureRecordList.vue'
import { submitFeatureRecord, saveDraftFeatureRecord } from '@/services/business-api'
import { submitFeatureRecord as submitDemo } from '@/services/demo-features'
import { loadFeatureContext, useFeatureContext, type FeatureContext } from '@/services/feature-context'
import { fieldRows, initialForm, optionsOf, rowLabel, type FeatureDef, type FormField } from '@/services/features'

const props = defineProps<{ feature: FeatureDef }>()

// 本地副本：动态字典加载后覆盖字段选项与过滤器，不修改注册表单例
const localFeature = reactive<FeatureDef>({ ...props.feature, fields: props.feature.fields.map((f) => ({ ...f })) })
const ctx: FeatureContext = useFeatureContext(props.feature)

const tabs = [
  { key: 'form', label: '发起申请' },
  { key: 'records', label: '我的记录' },
] as const
const tab = ref<'form' | 'records'>('form')
const form = ref<Record<string, string>>(initialForm(props.feature))
const rows = computed(() => fieldRows(localFeature.fields))
const recordList = ref<{ reload: () => void; loadMore: () => void } | null>(null)
const submitting = ref(false)
const saving = ref(false)

function optionLabels(field: FormField): string[] {
  return optionsOf(field).map((o) => o.label)
}
function optionLabelOf(field: FormField): string {
  const hit = optionsOf(field).find((o) => o.value === form.value[field.key])
  return hit ? hit.label : ''
}
function optionIndex(field: FormField): number {
  const value = form.value[field.key]
  const idx = optionsOf(field).findIndex((o) => o.value === value)
  return idx < 0 ? 0 : idx
}

function onSelect(field: FormField, e: unknown) {
  const raw = (e as { detail?: { value?: string | number } }).detail?.value
  const idx = Number(raw ?? 0)
  const option = optionsOf(field)[idx]
  if (option) form.value[field.key] = option.value
}
function onDate(field: FormField, e: unknown) {
  const value = (e as { detail?: { value?: string } }).detail?.value
  if (value) form.value[field.key] = value
}

async function onSaveDraft() {
  if (saving.value || submitting.value) return
  // 草稿允许部分填写，但至少填一项，避免生成空草稿
  const hasAny = props.feature.fields.some((f) => String(form.value[f.key] ?? '').trim())
  if (!hasAny) {
    uni.showToast({ title: '请至少填写一项内容', icon: 'none' })
    return
  }
  saving.value = true
  try {
    const ok = await saveDraftFeatureRecord(props.feature.code, { ...form.value }, {
      expenseProfile: ctx.expenseProfile || undefined,
      serviceCatalog: ctx.serviceCatalog || undefined,
    })
    if (!ok) {
      uni.showToast({ title: '当前功能不支持保存草稿', icon: 'none' })
      return
    }
    form.value = initialForm(props.feature)
    uni.showToast({ title: '草稿已保存', icon: 'success' })
    tab.value = 'records'
    nextTick(() => { recordList.value?.reload() })
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '保存草稿失败，请重试', icon: 'none' })
  } finally {
    saving.value = false
  }
}

async function onSubmit() {
  for (const field of props.feature.fields) {
    if (field.required && !String(form.value[field.key] ?? '').trim()) {
      uni.showToast({ title: `请填写${field.label}`, icon: 'none' })
      return
    }
  }
  if (submitting.value) return
  submitting.value = true
  try {
    let ok: boolean
    if (props.feature.api) {
      ok = await submitFeatureRecord(props.feature.code, { ...form.value }, {
        expenseProfile: ctx.expenseProfile || undefined,
        serviceCatalog: ctx.serviceCatalog || undefined,
      })
    } else {
      ok = !!submitDemo(props.feature.code, { ...form.value })
    }
    if (!ok) {
      uni.showToast({ title: '当前功能不支持提交', icon: 'none' })
      return
    }
    form.value = initialForm(props.feature)
    uni.showToast({ title: '提交成功 · 已进入审批', icon: 'success' })
    tab.value = 'records'
    nextTick(() => { recordList.value?.reload() })
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '提交失败，请重试', icon: 'none' })
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  if (!props.feature.api) return
  await loadFeatureContext(props.feature, ctx)
  for (const field of localFeature.fields) {
    const dynamic = ctx.options[field.key]
    if (dynamic && dynamic.length) field.options = dynamic
  }
  if (ctx.filters) localFeature.filters = ctx.filters
  // 动态选项加载后，若默认值不在新选项中，纠正为第一项
  for (const field of localFeature.fields) {
    const opts = optionsOf(field)
    if (field.type === 'select' && opts.length && !opts.some((o) => o.value === form.value[field.key])) {
      form.value[field.key] = opts[0].value
    }
  }
})

defineExpose({ loadMore: () => recordList.value?.loadMore() })
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background: #f5f6f8; padding-bottom: 28rpx; }
.page-form { padding-bottom: calc(156rpx + env(safe-area-inset-bottom)); }
.tabs {
  position: -webkit-sticky;
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex; height: 92rpx; box-sizing: border-box;
  background: #fff; border-bottom: 2rpx solid #eef0f4;
}
.tab {
  flex: 1; text-align: center; line-height: 90rpx;
  font-size: 30rpx; color: #6b7280; position: relative;
}
.tab.active { color: #2f54eb; font-weight: 600; }
.tab.active::after {
  content: ''; position: absolute; left: 28%; right: 28%; bottom: -2rpx;
  height: 4rpx; border-radius: 4rpx; background: #2f54eb;
}

.form-card {
  margin: 28rpx; background: #fff; border-radius: 20rpx; padding: 32rpx 28rpx;
  box-shadow: 0 6rpx 24rpx rgba(0,0,0,0.04);
}
.form-title { font-size: 30rpx; font-weight: 600; color: #111827; margin-bottom: 12rpx; }
.field { margin-top: 28rpx; }
.label { display: block; font-size: 26rpx; color: #4b5563; margin-bottom: 14rpx; }
.req { color: #cf1322; }
.field-row { display: flex; gap: 20rpx; }
.field-cell { flex: 1; min-width: 0; }
.control {
  width: 100%; min-height: 80rpx; box-sizing: border-box;
  background: #f8f9fb; border: 2rpx solid #eef0f4; border-radius: 12rpx;
  padding: 18rpx 20rpx; font-size: 28rpx; color: #111827;
}
.textarea { min-height: 180rpx; line-height: 1.6; }
.picker-control { display: flex; align-items: center; justify-content: space-between; }
.arrow { color: #9ca3af; font-size: 26rpx; }
.ph { color: #9ca3af; }
.form-warn {
  margin-top: 24rpx; font-size: 22rpx; color: #ad4e00;
  background: #fff7e6; padding: 16rpx 20rpx; border-radius: 10rpx;
}
.form-footer {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 30;
  padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
  background: #fff; box-shadow: 0 -4rpx 20rpx rgba(0,0,0,0.06);
}
.actions { display: flex; gap: 20rpx; }
.btn-draft {
  flex: 1; height: 88rpx; border-radius: 44rpx;
  background: #fff; color: #2f54eb; font-size: 30rpx; font-weight: 600;
  border: 2rpx solid #2f54eb; box-sizing: border-box;
  display: flex; align-items: center; justify-content: center;
}
.submit {
  flex: 1; margin-top: 0; height: 88rpx; border-radius: 44rpx;
  background: #2f54eb; color: #fff; font-size: 30rpx; font-weight: 600;
  display: flex; align-items: center; justify-content: center;
}
.btn-draft.disabled, .submit.disabled { opacity: 0.6; }
</style>
