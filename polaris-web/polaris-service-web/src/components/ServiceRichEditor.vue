<script setup lang="ts">
/**
 * 服务台富文本编辑器：与知识库正文编辑器同款（wangEditor 5），
 * 保留对话需要的常用格式，并支持正文插图。
 * 插图走服务台 inline-upload 代理：上传后注册稳定别名直链，写进 HTML 长期可读，
 * 不复用会过期的签名 URL；普通附件仍走工单附件入口。
 */
import '@wangeditor/editor/dist/css/style.css'
import { Editor, Toolbar } from '@wangeditor/editor-for-vue'
import type { IDomEditor, IEditorConfig, IToolbarConfig } from '@wangeditor/editor'
import { computed, onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { post } from '@/api/app'

const props = withDefaults(defineProps<{
  modelValue?: string
  placeholder?: string
  /** 是否允许正文插图。提交页问题描述走专门附件字段，关闭该项避免图片重复出现在描述与附件。 */
  allowImage?: boolean
}>(), { placeholder: '请输入处理记录', allowImage: true })
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const editorRef = shallowRef<IDomEditor>()
const editorHtml = ref(props.modelValue || '')
const uploadError = ref('')

/** 图片文件 → base64（去掉 data URL 前缀），与服务台上传代理入参一致。 */
function fileToBase64(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || '').split(',')[1] || '')
    reader.onerror = () => reject(new Error('读取图片失败'))
    reader.readAsDataURL(file)
  })
}

const toolbarConfig = computed<Partial<IToolbarConfig>>(() => ({
  toolbarKeys: [
    'bold', 'italic', 'underline', 'through', 'code', '|',
    'bulletedList', 'numberedList', '|',
    'blockquote', 'insertLink', ...(props.allowImage ? ['uploadImage'] : []), 'divider', '|',
    'undo', 'redo', 'clearStyle'
  ]
}))
const editorConfig: Partial<IEditorConfig> = {
  placeholder: props.placeholder,
  MENU_CONF: {
    uploadImage: {
      async customUpload(file: File, insertFn: (url: string, alt?: string, href?: string) => void) {
        uploadError.value = ''
        try {
          const content = await fileToBase64(file)
          const uploaded = await post<{ url?: string; name?: string }>('/api/service/files/inline-upload', {
            originalName: file.name,
            contentType: file.type || 'application/octet-stream',
            content
          })
          if (!uploaded?.url) throw new Error('上传返回为空')
          insertFn(uploaded.url, uploaded.name || file.name, '')
        } catch (e) {
          uploadError.value = e instanceof Error ? e.message : '图片上传失败'
        }
      }
    }
  }
}

watch(() => props.modelValue, (value) => {
  if (value !== editorHtml.value) editorHtml.value = value || ''
})

function handleCreated(editor: IDomEditor) {
  editorRef.value = editor
  try { editor.focus() } catch { /* 极端时序下聚焦失败可忽略 */ }
}
/** 点击编辑区任意位置（含文字下方空白）都聚焦到编辑器，避免出现「点了没反应、不能输入」的错觉。 */
function focusEditor() {
  const editor = editorRef.value
  if (!editor) return
  try {
    if (!editor.isFocused()) editor.focus()
  } catch { /* 忽略极端时序下的聚焦失败 */ }
}
function handleChange(editor: IDomEditor) {
  emit('update:modelValue', editor.getHtml())
}
function clear() {
  editorHtml.value = ''
  editorRef.value?.setHtml('')
  emit('update:modelValue', '')
}
defineExpose({ clear })

onBeforeUnmount(() => {
  editorRef.value?.destroy()
  editorRef.value = undefined
})
</script>

<template>
  <div class="svc-rich-editor">
    <div class="svc-rich-toolbar">
      <Toolbar
        class="svc-rich-toolbar-buttons"
        :editor="editorRef"
        :default-config="toolbarConfig"
        mode="default"
      />
      <button type="button" class="svc-rich-clear" @click="clear">清空</button>
    </div>
    <div class="svc-rich-content-wrap" @click="focusEditor">
      <Editor
        v-model="editorHtml"
        class="svc-rich-content"
        :default-config="editorConfig"
        mode="default"
        @onCreated="handleCreated"
        @onChange="handleChange"
      />
    </div>
    <div v-if="uploadError" class="svc-rich-upload-error">{{ uploadError }}</div>
  </div>
</template>

<style scoped>
.svc-rich-editor {
  border: 1px solid var(--border-subtle, #eef0f4);
  border-radius: 6px;
  overflow: hidden;
  background: var(--panel-bg, #fff);
}
.svc-rich-toolbar {
  display: flex;
  align-items: center;
  gap: 6px;
  padding-right: 8px;
  background: var(--bg-page, #f5f6f8);
  border-bottom: 1px solid var(--border-subtle, #eef0f4);
}
.svc-rich-toolbar-buttons { flex: 1 1 auto; min-width: 0; }
.svc-rich-clear {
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
.svc-rich-clear:hover { border-color: var(--primary, #2f54eb); color: var(--primary, #2f54eb); }
.svc-rich-upload-error { padding: 4px 10px 8px; color: #ff4d4f; font-size: 12px; }
/* 正文插图：限制最大宽度，避免撑破布局 */
.svc-rich-content :deep(img) { max-width: 100%; height: auto; }
/* 编辑区必须有可见高度，否则 wangEditor(slate) 无法建立选区；
   收紧到贴合内容，避免大片空白让人以为不能输入 */
.svc-rich-content { display: block; min-height: 72px; }
.svc-rich-content :deep(.w-e-text-container),
.svc-rich-content :deep(.w-e-text) { min-height: 72px; border: 0; }
/* 点击/聚焦时整框高亮，明确告诉用户这里是输入框、可以输入 */
.svc-rich-content-wrap { cursor: text; }
.svc-rich-editor:focus-within { border-color: var(--primary, #2f54eb); box-shadow: 0 0 0 2px rgba(47,84,235,.12); }
.svc-rich-editor :deep(.w-e-toolbar),
.svc-rich-editor :deep(.w-e-text-container),
.svc-rich-editor :deep(.w-e-text),
.svc-rich-editor :deep(.w-e-text-placeholder) {
  background: var(--panel-bg, #fff) !important;
  color: var(--text-base, #1f2329) !important;
  border-color: var(--border-subtle, #eef0f4) !important;
}
.svc-rich-editor :deep(.w-e-bar-item button),
.svc-rich-editor :deep(.w-e-bar-item .w-e-bar-item-title) {
  color: var(--text-base, #1f2329) !important;
}
</style>
