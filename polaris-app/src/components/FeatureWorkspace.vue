<template>
  <view
    class="page"
    :class="{
      'page-form': tab === 'form' && !applyBlocked && !applyChecking,
      'page-blocked': tab === 'form' && (applyBlocked || applyChecking),
    }"
  >
    <view class="tabs">
      <view
        v-for="t in tabs"
        :key="t.key"
        class="tab"
        :class="{ active: tab === t.key }"
        @tap="tab = t.key"
      >{{ t.label }}</view>
    </view>

    <view v-if="tab === 'form' && applyChecking" class="state-wrap">
      <view class="state-card">
        <view class="state-hint">正在校验员工状态…</view>
      </view>
    </view>

    <view v-else-if="tab === 'form' && applyBlocked" class="state-wrap">
      <view class="state-card blocked-card">
        <view class="block-badge">
          <text class="block-dot" />
          <text>暂不可发起</text>
        </view>
        <view class="block-icon" :style="{ background: feature.color }">
          <image class="block-img" :src="iconUri(feature.code)" mode="aspectFit" />
        </view>
        <view class="block-text">{{ applyBlockReason }}</view>
        <view v-if="feature.probationOnly" class="block-tip">
          <text class="tip-icon">i</text>
          <text class="tip-text">如重新入职进入新试用期，可再次发起转正申请</text>
        </view>
        <view class="block-action" @tap="tab = 'records'">查看我的{{ feature.name }} ›</view>
      </view>
    </view>

    <view v-else-if="tab === 'form'" class="form-card">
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

            <!-- 日期时间（精确到分钟）：日期 + 时刻两个 picker 共用同一值 -->
            <view v-else-if="field.type === 'datetime'" class="datetime-control">
              <picker mode="date" :value="datePart(field)" @change="onDateTimePart(field, 'date', $event)">
                <view class="control picker-control">
                  <text :class="form[field.key] ? '' : 'ph'">{{ datePart(field) || '选择日期' }}</text>
                  <text class="arrow">▾</text>
                </view>
              </picker>
              <picker mode="time" :value="timePart(field)" @change="onDateTimePart(field, 'time', $event)">
                <view class="control picker-control">
                  <text :class="form[field.key] ? '' : 'ph'">{{ timePart(field) || '选择时间' }}</text>
                  <text class="arrow">▾</text>
                </view>
              </picker>
            </view>

            <RichTextEditor
              v-else-if="field.type === 'richtext'"
              :model-value="form[field.key]"
              :placeholder="field.placeholder || `请输入${field.label}`"
              @update:model-value="form[field.key] = $event"
            />

            <AttachmentPicker
              v-else-if="field.type === 'attachment'"
              :model-value="parseAttachments(form[field.key])"
              @update:model-value="form[field.key] = serializeAttachments($event)"
            />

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
              :class="{ readonly: field.readonly }"
              :type="field.type === 'number' ? 'number' : 'text'"
              :value="form[field.key]"
              :readonly="!!field.readonly"
              :placeholder="field.placeholder || `请输入${field.label}`"
              placeholder-class="ph"
              @input="onInput(field, $event)"
            />
          </view>
        </view>
      </view>

      <view v-if="ctx.error.value && feature.api" class="form-warn">{{ ctx.error.value }}</view>
    </view>

    <view v-if="tab === 'form' && !applyBlocked && !applyChecking" class="form-footer">
      <view v-if="feature.api" class="actions">
        <view v-if="supportsDraft" class="btn-draft" :class="{ disabled: submitting }" @tap="onSaveDraft">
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

    <FeatureRecordList v-if="tab === 'records'" ref="recordList" :feature="localFeature" sticky-top="var(--sticky-search-top)" />
  </view>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch, type Ref } from 'vue'
import { emit, EV_PULL_REFRESH_CHANGED } from '@/shared/bus'
import FeatureRecordList from '@/components/FeatureRecordList.vue'
import RichTextEditor from '@/components/RichTextEditor.vue'
import AttachmentPicker from '@/components/AttachmentPicker.vue'
import { submitFeatureRecord, saveDraftFeatureRecord, fetchCurrentAccount, type TicketAttachmentVO } from '@/services/business-api'
import { richTextHasContent } from '@/services/rich-text'
import { submitFeatureRecord as submitDemo } from '@/services/demo-features'
import { loadFeatureContext, useFeatureContext, type FeatureContext } from '@/services/feature-context'
import { fieldRows, initialForm, optionsOf, rowLabel, type FeatureDef, type FormField, type SelectOption } from '@/services/features'
import { calcExpectDate } from '@/services/service-sla'
import { iconUri } from '@/services/icons'

const props = defineProps<{ feature: FeatureDef }>()

/** 补卡提交即进入审批、后端无草稿端点，不显示「保存」按钮（对齐后端能力）。 */
const supportsDraft = computed(() => props.feature.code !== 'correction')

/**
 * 转正申请等「仅试用期可发起」的功能：按当前员工状态控制入口。
 * 判据与后端一致——当前 status===30（试用期）才允许发起；复职后档案重置为试用期可再次提交。
 * 这里只做前端拦截改善体验，真正的校验在后端（已转正员工提交会被拒）。
 */
const EMP_STATUS_PROBATION = 30
/** 档案加载中（仅对需要状态校验的功能），避免瞬时闪出可提交表单 */
const applyChecking = computed(() => !!props.feature.probationOnly && ctx.loading.value)
/** 已转正等非试用期员工：阻断发起入口 */
const applyBlocked = computed(() => {
  if (!props.feature.probationOnly || ctx.loading.value) return false
  const profile = ctx.myProfile
  // 档案缺失/状态未知时放行，交后端按 AccountContext 校验，避免误拦
  if (!profile || profile.status === undefined || profile.status === null) return false
  return profile.status !== EMP_STATUS_PROBATION
})
const applyBlockReason = computed(() => {
  const name = ctx.myProfile?.statusName || '当前状态'
  return `您当前为「${name}」，不能提交转正申请`
})

// 本地副本：动态字典加载后覆盖字段选项与过滤器，不修改注册表单例
const localFeature = reactive<FeatureDef>({ ...props.feature, fields: props.feature.fields.map((f) => ({ ...f })) })
const ctx: FeatureContext = useFeatureContext(props.feature)

/** 记录页签按业务具体化（我的加班/我的请假/我的报销/我的补卡）；服务台叫"我的工单"更贴切。 */
const RECORD_TAB_LABEL: Record<string, string> = { ticket: '我的工单' }
const tabs = computed(() => [
  { key: 'form' as const, label: '发起申请' },
  { key: 'records' as const, label: RECORD_TAB_LABEL[props.feature.code] || `我的${props.feature.name}` },
])
const tab = ref<'form' | 'records'>('form')
// 发起申请页签禁用下拉刷新，仅「我的记录」页签可下拉
watch(tab, (v) => { emit(EV_PULL_REFRESH_CHANGED, v === 'records' ? '1' : '0') }, { immediate: true })
const form = ref<Record<string, string>>(initialForm(props.feature))
const rows = computed(() => fieldRows(localFeature.fields))
const recordList = ref<{ reload: () => Promise<void>; loadMore: () => void } | null>(null)
const submitting = ref(false)
const saving = ref(false)

/** 服务分类：中文标签 → 编码（IT/AD/HR），与 PC CATEGORY_CODE 及后端字典一致 */
const CATEGORY_CODE: Record<string, string> = {
  'IT 服务': 'IT', '行政服务': 'AD', 'HR 服务': 'HR',
  IT: 'IT', AD: 'AD', HR: 'HR',
}
function categoryCodeOf(value: string): string {
  return CATEGORY_CODE[value] || value || ''
}

/** 附件控件在表单里以 JSON 字符串保存，提交时由 business-api 转成 fileIds。 */
function parseAttachments(raw?: string): TicketAttachmentVO[] {
  if (!raw) return []
  try {
    const rows = JSON.parse(raw) as TicketAttachmentVO[]
    return Array.isArray(rows) ? rows : []
  } catch {
    return []
  }
}
function serializeAttachments(rows: TicketAttachmentVO[]): string {
  return JSON.stringify(rows || [])
}

/** 字段的实际选项：带 cascadeFrom 的按父字段编码前缀过滤（如 IT → IT-xx） */
function effectiveOptions(field: FormField): SelectOption[] {
  const all = optionsOf(field)
  if (!field.cascadeFrom) return all
  const parentCode = categoryCodeOf(form.value[field.cascadeFrom] || '')
  if (!parentCode) return []
  return all.filter((o) => String(o.value).toLowerCase().startsWith(`${parentCode.toLowerCase()}-`))
}

function optionLabels(field: FormField): string[] {
  return effectiveOptions(field).map((o) => o.label)
}
function optionLabelOf(field: FormField): string {
  const hit = effectiveOptions(field).find((o) => o.value === form.value[field.key])
  return hit ? hit.label : ''
}
function optionIndex(field: FormField): number {
  const value = form.value[field.key]
  const opts = effectiveOptions(field)
  const idx = opts.findIndex((o) => o.value === value)
  return idx < 0 ? 0 : idx
}

/** 期望完成时间：按紧急程度自动带出（用户未手改时） */
let expectManuallyTouched = false
function autoFillExpect(): void {
  if (expectManuallyTouched) return
  const expectField = localFeature.fields.find((f) => f.autoFromField === 'urgency')
  if (!expectField) return
  form.value[expectField.key] = calcExpectDate(form.value.urgency || 'NORMAL')
}

function onSelect(field: FormField, e: unknown) {
  const raw = (e as { detail?: { value?: string | number } }).detail?.value
  const idx = Number(raw ?? 0)
  const option = effectiveOptions(field)[idx]
  if (!option) return
  form.value[field.key] = option.value

  // 父字段（服务分类）变化：清空有级联的子字段并选中第一项，避免残留上一分类的事项
  for (const child of localFeature.fields) {
    if (child.cascadeFrom !== field.key) continue
    const children = effectiveOptions(child)
    form.value[child.key] = children[0]?.value || ''
  }
  // 紧急程度变化：重算期望完成时间
  if (field.key === 'urgency') autoFillExpect()
}
function onDate(field: FormField, e: unknown) {
  const value = (e as { detail?: { value?: string } }).detail?.value
  if (!value) return
  form.value[field.key] = value
  if (field.autoFromField) expectManuallyTouched = true
}

/** datetime 控件：值为 'YYYY-MM-DD HH:mm'，拆出日期/时刻给两个 picker */
function datePart(field: FormField): string {
  return String(form.value[field.key] || '').slice(0, 10)
}
function timePart(field: FormField): string {
  const v = String(form.value[field.key] || '')
  return v.length >= 16 ? v.slice(11, 16) : ''
}
function onDateTimePart(field: FormField, part: 'date' | 'time', e: unknown) {
  const value = (e as { detail?: { value?: string } }).detail?.value
  if (!value) return
  const date = part === 'date' ? value : datePart(field)
  const time = part === 'time' ? value : (timePart(field) || '09:00')
  if (!date) return
  form.value[field.key] = `${date} ${time}`
  if (field.autoFromField) expectManuallyTouched = true
}
function onInput(field: FormField, e: unknown) {
  if (field.readonly) return
  const value = (e as { detail?: { value?: string } }).detail?.value
  form.value[field.key] = String(value ?? '')
}

/** 表单复位：恢复默认值后重新按默认紧急程度带出期望完成时间 */
function resetForm(): void {
  form.value = initialForm(props.feature)
  expectManuallyTouched = false
  autoFillExpect()
}

async function onSaveDraft() {
  if (applyBlocked.value) {
    uni.showToast({ title: applyBlockReason.value, icon: 'none' })
    return
  }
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
    resetForm()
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
  if (applyBlocked.value) {
    uni.showToast({ title: applyBlockReason.value, icon: 'none' })
    return
  }
  for (const field of props.feature.fields) {
    const value = String(form.value[field.key] ?? '')
    const empty = field.type === 'richtext' ? !richTextHasContent(value) : !value.trim()
    if (field.required && empty) {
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
    resetForm()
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
  // 动态选项加载后，若默认值不在新选项中，纠正为第一项；
  // 级联字段（服务事项）必须在父字段（服务分类）确定后再纠正，避免选到别的分类的事项。
  for (const field of localFeature.fields) {
    if (field.cascadeFrom) continue
    const opts = effectiveOptions(field)
    if (field.type === 'select' && opts.length && !opts.some((o) => o.value === form.value[field.key])) {
      form.value[field.key] = opts[0].value
    }
  }
  for (const field of localFeature.fields) {
    if (!field.cascadeFrom) continue
    const opts = effectiveOptions(field)
    if (field.type === 'select' && opts.length && !opts.some((o) => o.value === form.value[field.key])) {
      form.value[field.key] = opts[0].value
    }
  }
  // 紧急程度决定期望完成时间：首次进入自动带出
  autoFillExpect()

  // 申请人/申请部门按登录人信息自动带出（只读）：优先员工档案，缺失时用账号名兜底
  const autoFields = localFeature.fields.filter((f) => f.autoFrom)
  if (autoFields.length) {
    let name = ctx.myProfile?.name || ''
    if (!name) {
      try {
        const me = await fetchCurrentAccount()
        name = me.nickname || me.username || ''
      } catch { /* 拿不到账号名时留空，后端按身份兜底 */ }
    }
    const dept = ctx.myProfile?.orgName || ctx.myProfile?.orgPathName || ''
    for (const field of autoFields) {
      form.value[field.key] = field.autoFrom === 'myName' ? name : dept
    }
  }
})

defineExpose({
  loadMore: () => recordList.value?.loadMore(),
  reload: async () => { await recordList.value?.reload() },
})
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: 28rpx; }
.page-form { padding-bottom: calc(156rpx + env(safe-area-inset-bottom)); }
/* 拦截/校验态：扣掉外层 AppNavbar 占位高度，使整页正好一屏、不滚动，卡片在剩余空间内居中 */
.page-blocked {
  height: calc(100vh - var(--nav-total-height, 64px));
  min-height: calc(100vh - var(--nav-total-height, 64px));
  overflow: hidden;
  display: flex; flex-direction: column; padding-bottom: 0;
}
.tabs {
  position: -webkit-sticky;
  position: sticky;
  top: var(--nav-total-height);
  z-index: 20;
  display: flex; height: var(--tabs-h); padding: 16rpx 28rpx; gap: 16rpx; align-items: center; box-sizing: border-box;
  background:var(--bg-card); border-bottom:2rpx solid var(--line);
}
/* 拦截态整页不滚动（.page-blocked 设了 overflow:hidden），sticky 的 top 会把页签
   相对容器再推下一个导航栏高度，造成导航栏与页签之间出现空白；此时取消吸顶即可。 */
.page-blocked .tabs {
  position: relative;
  top: 0;
}
.tab {
  flex: 1; display: flex; align-items: center; justify-content: center;
  text-align: center; height: 60rpx; border-radius: 16rpx; font-weight: 500;
  font-size: 28rpx; color:var(--text-4); position: relative;
}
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
/* 拦截/校验卡片：占据 tabs 以下整屏，垂直水平居中 */
.state-wrap {
  flex: 1; min-height: 0; box-sizing: border-box;
  display: flex; align-items: center; justify-content: center;
  padding: 28rpx;
}
.state-card {
  width: 100%; box-sizing: border-box;
  background:var(--bg-card); border-radius:28rpx;
  padding: 56rpx 40rpx 48rpx;
  box-shadow: 0 10rpx 36rpx rgba(0,0,0,0.05);
}
.state-hint { font-size: 28rpx; color:var(--text-5); text-align: center; padding: 60rpx 0; }
.blocked-card { text-align: center; }
.block-badge {
  display: flex; align-items: center; justify-content: center; gap: 10rpx;
  width: 196rpx; height: 48rpx; margin: 0 auto;
  border-radius: 999rpx; background:var(--tint-warn); color:var(--fg-warn);
  font-size: 22rpx; font-weight: 600;
}
.block-dot { width: 10rpx; height: 10rpx; border-radius: 50%; background:var(--warning); }
.block-icon {
  width: 152rpx; height: 152rpx; border-radius:40rpx;
  display: flex; align-items: center; justify-content: center;
  margin: 36rpx auto 0;
}
.block-img { width: 84rpx; height: 84rpx; }
.block-text { font-size: 34rpx; font-weight: 600; color:var(--text-1); text-align: center; margin-top: 32rpx; line-height: 1.5; }
.block-tip {
  display: flex; align-items: flex-start; gap: 12rpx; text-align: left;
  margin-top: 28rpx; padding: 20rpx 22rpx;
  background:var(--bg-soft); border-radius:20rpx;
}
.tip-icon {
  flex: 0 0 28rpx; width: 28rpx; height: 28rpx; border-radius: 50%;
  background:var(--line); color:var(--text-4);
  font-size: 20rpx; line-height: 28rpx; text-align: center; margin-top: 4rpx;
}
.tip-text { flex: 1; font-size: 24rpx; color:var(--text-4); line-height: 1.6; }
.block-action {
  height: 84rpx; line-height: 80rpx; margin-top: 40rpx;
  border: 2rpx solid var(--primary); border-radius:20rpx;
  color:var(--primary); font-size: 28rpx; font-weight: 600;
}
.field { margin-top: 28rpx; }
.label { display: block; font-size: 26rpx; color:var(--text-3); margin-bottom: 14rpx; }
.req { color:var(--danger); }
.field-row { display: flex; gap: 20rpx; }
.field-cell { flex: 1; min-width: 0; }
.control {
  width: 100%; min-height: 80rpx; box-sizing: border-box;
  background:var(--bg-soft); border:2rpx solid var(--line); border-radius:12rpx;
  padding: 20rpx 24rpx; font-size: 28rpx; color:var(--text-1);
}
.control.readonly { color:var(--text-3); background:var(--bg-soft); border-color:var(--line); }
.textarea { min-height: 180rpx; line-height: 1.6; }
.picker-control { display: flex; align-items: center; justify-content: space-between; }
.datetime-control { display: flex; gap: 12rpx; }
.datetime-control picker { flex: 1; min-width: 0; }
.datetime-control .control { padding: 18rpx 16rpx; }
.arrow { color:var(--text-5); font-size: 26rpx; }
.ph { color:var(--text-5); }
.form-warn {
  margin-top: 24rpx; font-size: 22rpx; color:var(--fg-warn);
  background:var(--tint-warn); padding: 16rpx 20rpx; border-radius:10rpx;
}
.form-footer {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 30;
  padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));
  background:var(--bg-card); box-shadow: 0 -4rpx 20rpx rgba(0,0,0,0.06);
}
.actions { display: flex; gap: 20rpx; }
.btn-draft {
  flex: 1; height: 88rpx; border-radius:20rpx;
  background:var(--bg-card); color:var(--primary); font-size: 28rpx; font-weight: 600;
  border:2rpx solid var(--primary); box-sizing: border-box;
  display: flex; align-items: center; justify-content: center;
}
.submit {
  flex: 1; margin-top: 0; height: 88rpx; border-radius:20rpx;
  background:var(--primary); color:var(--on-accent); font-size: 28rpx; font-weight: 600;
  display: flex; align-items: center; justify-content: center;
}
.btn-draft.disabled, .submit.disabled { opacity: 0.6; }
</style>
