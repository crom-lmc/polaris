<script setup lang="ts">
/**
 * 富文本正文编辑器：与论坛一致使用 wangEditor 5，输出 HTML 落库。
 * 知识库的正文预览端已有 XSS 清洗，这里只负责编辑体验，不内置图片上传
 * （附件统一走「知识附件」入口，避免正文与附件两套存储口径）。
 */
import '@wangeditor/editor/dist/css/style.css'
import { Editor, Toolbar } from '@wangeditor/editor-for-vue'
import type { IDomEditor, IEditorConfig, IToolbarConfig } from '@wangeditor/editor'
import { onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { ExpandOutlined, CompressOutlined } from '@ant-design/icons-vue'

const props = withDefaults(defineProps<{
  modelValue?: string
  placeholder?: string
  theme?: 'light' | 'dark'
}>(), { placeholder: '请输入富文本正文', theme: 'light' })
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const editorRef = shallowRef<IDomEditor>()
const editorHtml = ref(props.modelValue || '')
const expanded = ref(false)
function toggleExpand() { expanded.value = !expanded.value }

const toolbarConfig: Partial<IToolbarConfig> = {
  toolbarKeys: [
    'headerSelect', '|',
    'bold', 'italic', 'underline', 'through', 'code', 'sup', 'sub', '|',
    'color', 'bgColor', 'fontSize', 'fontFamily', '|',
    'bulletedList', 'numberedList', 'todo', '|',
    'justifyLeft', 'justifyCenter', 'justifyRight', 'justifyJustify', '|',
    'indent', 'delIndent', 'lineHeight', '|',
    'blockquote', 'insertLink', 'table', 'codeBlock', 'divider', 'emotion', '|',
    'undo', 'redo', 'clearStyle'
  ]
}
const editorConfig: Partial<IEditorConfig> = {
  placeholder: props.placeholder
}

watch(() => props.modelValue, (value) => {
  if (value !== editorHtml.value) editorHtml.value = value || ''
})

function handleCreated(editor: IDomEditor) {
  editorRef.value = editor
  // wangEditor 格式按钮在编辑器未聚焦时全部置灰且不可点击（点灰按钮无法反向聚焦，形成死锁）。
  // created 回调里实例已就绪，主动聚焦一次让用户打开抽屉即可用。
  try { editor.focus() } catch { /* 忽略极端时序下的聚焦失败 */ }
}
function handleChange(editor: IDomEditor) {
  emit('update:modelValue', editor.getHtml())
}
function clear() {
  editorHtml.value = ''
  editorRef.value?.setHtml('')
  emit('update:modelValue', '')
}
/** 供模板维护页在光标处插入 {{字段}} 占位符（wangEditor 5 IDomEditor.insertText）。 */
function insertText(text: string) {
  const editor = editorRef.value as any
  if (!editor) return
  editor.focus()
  if (typeof editor.insertText === 'function') editor.insertText(text)
  else editor.insertHTML(text)
  emit('update:modelValue', editor.getHtml())
}
/**
 * 模板正文是自定义 HTML（h1/h2/p + {{字段}}），setHtml 只保证回显编辑器自身输出，
 * 直接赋值会被拍平成一段文字。清空后用 dangerouslyInsertHtml 保留章节结构。
 */
function setTemplateHtml(html: string) {
  const editor = editorRef.value as any
  if (!editor) return
  if (typeof editor.setHtml === 'function') editor.setHtml('')
  if (typeof editor.dangerouslyInsertHtml === 'function') editor.dangerouslyInsertHtml(html)
  else if (typeof editor.insertHTML === 'function') editor.insertHTML(html)
  else editor.setHtml(html)
  const normalized = typeof editor.getHtml === 'function' ? editor.getHtml() : html
  editorHtml.value = normalized
  emit('update:modelValue', normalized)
}
defineExpose({ insertText, clear, setTemplateHtml })

onBeforeUnmount(() => {
  editorRef.value?.destroy()
  editorRef.value = undefined
})
</script>

<template>
  <div class="wiki-rich-editor" :class="{ 'wiki-editor-dark': theme === 'dark', 'wiki-editor-expanded': expanded }">
    <div class="wiki-editor-toolbar">
      <Toolbar
        class="wiki-rich-toolbar-buttons"
        :editor="editorRef"
        :default-config="toolbarConfig"
        mode="default"
      />
      <button type="button" class="wiki-editor-expand" :title="expanded ? '退出放大' : '放大编辑'" @click="toggleExpand">
        <CompressOutlined v-if="expanded" /><ExpandOutlined v-else />
      </button>
      <button type="button" class="wiki-editor-clear" @click="clear">清空</button>
    </div>
    <Editor
      v-model="editorHtml"
      class="wiki-rich-content"
      :default-config="editorConfig"
      mode="default"
      @onCreated="handleCreated"
      @onChange="handleChange"
    />
  </div>
</template>

<style scoped>
.wiki-rich-editor {
  border: 1px solid var(--border-subtle, #eef0f4);
  border-radius: 6px;
  overflow: hidden;
  background: var(--panel-bg, #fff);
}
.wiki-editor-toolbar {
  display: flex;
  align-items: center;
  gap: 6px;
  padding-right: 8px;
  background: var(--bg-page, #f5f6f8);
  border-bottom: 1px solid var(--border-subtle, #eef0f4);
}
.wiki-rich-toolbar-buttons { flex: 1 1 auto; min-width: 0; }
.wiki-editor-expand {
  flex: 0 0 auto; display: inline-flex; align-items: center; justify-content: center;
  width: 28px; height: 26px; padding: 0;
  border: 1px solid var(--border-subtle, #eef0f4); border-radius: 4px;
  background: var(--panel-bg, #fff); color: var(--text-base, #1f2329); font-size: 14px; cursor: pointer;
}
.wiki-editor-expand:hover { border-color: var(--primary, #2f54eb); color: var(--primary, #2f54eb); }
.wiki-editor-clear {
  flex: 0 0 auto;
  height: 26px;
  padding: 0 8px;
  border: 1px solid var(--border-subtle, #eef0f4);
  border-radius: 4px;
  background: var(--panel-bg, #fff);
  color: var(--text-base, #1f2329);
  font-size: 12px;
  cursor: pointer;
}
.wiki-editor-clear:hover { border-color: var(--primary, #2f54eb); color: var(--primary, #2f54eb); }
/* 编辑区必须有可见高度：内容过矮会让 wangEditor(slate) 无法建立选区，工具栏按钮一直 disabled */
.wiki-rich-content { display: block; min-height: 300px; }
.wiki-rich-content :deep(.w-e-text-container),
.wiki-rich-content :deep(.w-e-text) { min-height: 300px; border: 0; }
/* 放大编辑：覆盖视口，正文区撑满剩余高度 */
.wiki-rich-editor.wiki-editor-expanded {
  position: fixed; inset: 16px; z-index: 3000;
  display: flex; flex-direction: column;
  border-radius: 8px; box-shadow: 0 12px 48px rgba(0, 0, 0, 0.28);
}
.wiki-editor-expanded .wiki-rich-toolbar-buttons { flex-wrap: wrap; }
.wiki-editor-expanded .wiki-rich-content { flex: 1 1 auto; min-height: 0; overflow: auto; }
.wiki-editor-expanded .wiki-rich-content :deep(.w-e-text-container),
.wiki-editor-expanded .wiki-rich-content :deep(.w-e-text) { min-height: calc(100vh - 120px); }

/* 黑夜模式：wangEditor 自身没有主题变量，按 wiki 全局主题变量覆盖 */
.wiki-editor-dark :deep(.w-e-toolbar),
.wiki-editor-dark :deep(.w-e-text-container),
.wiki-editor-dark :deep(.w-e-text),
.wiki-editor-dark :deep(.w-e-text-placeholder) {
  background: var(--panel-bg, #161a22) !important;
  color: var(--text-base, rgba(255, 255, 255, 0.85)) !important;
  border-color: var(--border-subtle, rgba(255, 255, 255, 0.12)) !important;
}
.wiki-editor-dark :deep(.w-e-bar-item button),
.wiki-editor-dark :deep(.w-e-bar-item .w-e-bar-item-title) {
  color: var(--text-base, rgba(255, 255, 255, 0.85)) !important;
}
.wiki-editor-dark .wiki-editor-clear { background: var(--panel-bg, #161a22); }
</style>
