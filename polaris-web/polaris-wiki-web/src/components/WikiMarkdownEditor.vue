<script setup lang="ts">
/**
 * Markdown 正文编辑器：与 CMS 一致使用 md-editor-v3，输出 Markdown 原文落库。
 * 不启用图片按钮：图片等附件统一走「知识附件」，避免正文与附件两套存储口径。
 */
import 'md-editor-v3/lib/style.css'
import { MdEditor } from 'md-editor-v3'
import type { ToolbarNames, ExposeParam } from 'md-editor-v3'
import { computed, ref } from 'vue'
import { ExpandOutlined, CompressOutlined } from '@ant-design/icons-vue'

const props = withDefaults(defineProps<{
  modelValue?: string
  theme?: 'light' | 'dark'
  height?: number
}>(), { theme: 'light', height: 360 })

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()
const value = computed({
  get: () => props.modelValue || '',
  set: (v: string) => emit('update:modelValue', v)
})
/** 供模板维护页在光标处插入 {{字段}} 占位符。 */
const editorRef = ref<ExposeParam>()
const expanded = ref(false)
function insertText(text: string) {
  editorRef.value?.insert(() => ({ targetValue: text, select: false }))
}
function toggleExpand() {
  expanded.value = !expanded.value
  editorRef.value?.togglePageFullscreen(expanded.value)
}
defineExpose({ insertText })

const toolbars: ToolbarNames[] = [
  'bold', 'underline', 'italic', 'strikeThrough', 'sub', 'sup', '-',
  'title', 'quote', 'unorderedList', 'orderedList', 'task', '-',
  'codeRow', 'code', 'link', 'table', '-',
  'revoke', 'next', '-',
  'pageFullscreen', 'fullscreen', 'preview', 'htmlPreview', 'catalog'
]
</script>

<template>
  <div class="wiki-md-editor">
    <div class="wiki-md-expand-bar">
      <button type="button" class="wiki-md-expand" :title="expanded ? '退出放大' : '放大编辑'" @click="toggleExpand">
        <CompressOutlined v-if="expanded" /><ExpandOutlined v-else />
        <span>{{ expanded ? '退出放大' : '放大编辑' }}</span>
      </button>
    </div>
    <MdEditor
      ref="editorRef"
      v-model="value"
      :theme="theme"
      :toolbars="toolbars"
      :style="{ height: `${height}px` }"
    />
  </div>
</template>

<style scoped>
.wiki-md-editor { width: 100%; border-radius: 6px; overflow: hidden; }
.wiki-md-editor :deep(.md-editor) { --color-bg: var(--panel-bg, #fff); }
.wiki-md-expand-bar { display: flex; justify-content: flex-end; padding: 4px 8px; background: var(--bg-page, #f5f6f8); border-bottom: 1px solid var(--border-subtle, #eef0f4); }
.wiki-md-expand {
  display: inline-flex; align-items: center; gap: 5px; height: 26px; padding: 0 8px;
  border: 1px solid var(--border-subtle, #eef0f4); border-radius: 4px;
  background: var(--panel-bg, #fff); color: var(--text-base, #1f2329); font-size: 12px; cursor: pointer;
}
.wiki-md-expand:hover { border-color: var(--primary, #2f54eb); color: var(--primary, #2f54eb); }
</style>
