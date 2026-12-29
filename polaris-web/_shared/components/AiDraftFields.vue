<script setup lang="ts">
/** 按原业务表单的控件类型渲染 AI 草稿字段，用户可在助手内直接修改后带入原表单。 */
import type { DraftFieldLike } from '../utils/aiDraft'

const props = defineProps<{
  fields: DraftFieldLike[]
  values: Record<string, string>
}>()
const emit = defineEmits<{ (e: 'update:values', v: Record<string, string>): void }>()

function setVal(label: string, v: unknown) {
  emit('update:values', { ...props.values, [label]: v == null ? '' : String(v) })
}

/** 下拉选项：优先后端解析出的真实业务选项（字典/人员/部门/会议室），兼容静态 options。 */
function selectOptions(f: DraftFieldLike): { label: string; value: string }[] {
  const labels = (f.optionItems?.length ? f.optionItems.map(i => i.label) : (f.options || []))
    .filter(Boolean)
  const cur = props.values[f.label] || ''
  const out = labels.map(o => ({ label: o, value: o }))
  if (cur && !labels.includes(cur)) out.unshift({ label: `${cur}（请重选）`, value: cur })
  return out
}

function searchable(f: DraftFieldLike): boolean {
  return (f.optionItems?.length || f.options?.length || 0) > 8
    || !!f.optionsSource && f.optionsSource !== 'static'
}
</script>

<template>
  <div class="ai-draft-fields">
    <div v-for="f in fields" :key="f.label" class="ai-draft-field">
      <div class="ai-draft-label">{{ f.label }}<span v-if="f.required"> *</span></div>
      <a-select
        v-if="f.type === 'select'"
        :value="values[f.label] || undefined"
        :options="selectOptions(f)"
        :show-search="searchable(f)"
        :option-filter-prop="'label'"
        :allow-clear="searchable(f)"
        :placeholder="`请选择${f.label}`"
        size="small"
        style="width: 100%"
        @change="(v: any) => setVal(f.label, v)"
      />
      <a-date-picker
        v-else-if="f.type === 'date'"
        :value="values[f.label] || undefined"
        value-format="YYYY-MM-DD"
        :placeholder="`请选择${f.label}`"
        size="small"
        style="width: 100%"
        @change="(v: any) => setVal(f.label, v)"
      />
      <a-range-picker
        v-else-if="f.type === 'daterange'"
        :value="Array.isArray(values[f.label]) ? values[f.label] : (values[f.label] ? values[f.label].split(' ~ ') : undefined)"
        value-format="YYYY-MM-DD"
        :placeholder="['开始日期', '结束日期']"
        size="small"
        style="width: 100%"
        @change="(v: any) => setVal(f.label, Array.isArray(v) ? v.join(' ~ ') : '')"
      />
      <a-date-picker
        v-else-if="f.type === 'datetime'"
        :value="values[f.label] || undefined"
        show-time
        value-format="YYYY-MM-DDTHH:mm:ss"
        format="YYYY-MM-DD HH:mm"
        :placeholder="`选择${f.label}`"
        size="small"
        style="width: 100%"
        @change="(v: any) => setVal(f.label, v)"
      />
      <a-time-picker
        v-else-if="f.type === 'time'"
        :value="values[f.label] || undefined"
        format="HH:mm"
        value-format="HH:mm"
        :placeholder="`选择${f.label}`"
        size="small"
        style="width: 100%"
        @change="(v: any) => setVal(f.label, v)"
      />
      <a-input-number
        v-else-if="f.type === 'number'"
        :value="values[f.label] !== '' && values[f.label] != null ? Number(values[f.label]) : undefined"
        :min="0"
        :precision="f.fieldKey === 'attendeeCount' ? 0 : 2"
        size="small"
        style="width: 100%"
        @change="(v: any) => setVal(f.label, v)"
      />
      <a-textarea
        v-else-if="f.type === 'textarea'"
        :value="values[f.label] || ''"
        :rows="2"
        :placeholder="`请输入${f.label}`"
        size="small"
        @change="(e: Event) => setVal(f.label, (e.target as HTMLInputElement).value)"
      />
      <a-input
        v-else
        :value="values[f.label] || ''"
        :placeholder="`请输入${f.label}`"
        size="small"
        @change="(e: Event) => setVal(f.label, (e.target as HTMLInputElement).value)"
      />
      <div v-if="f.note" class="ai-draft-note">{{ f.note }}</div>
    </div>
  </div>
</template>

<style scoped>
.ai-draft-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
.ai-draft-field { min-width: 0; }
.ai-draft-label { font-size: 11px; color: var(--muted, #8a9099); margin-bottom: 3px; }
.ai-draft-note { font-size: 10px; color: var(--muted, #8a9099); margin-top: 2px; }
@media (max-width: 767px) { .ai-draft-fields { grid-template-columns: 1fr; } }
</style>
