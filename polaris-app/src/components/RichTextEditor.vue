<template>
  <view class="rich-editor">
    <view class="toolbar">
      <view
        v-for="btn in tools"
        :key="btn.cmd"
        class="tool"
        :class="{ active: activeFormats.has(btn.cmd) }"
        @tap="apply(btn)"
      >{{ btn.icon }}</view>
    </view>
    <editor
      id="rich-editor"
      class="editor"
      :placeholder="placeholder"
      show-img-size
      show-img-toolbar
      @ready="onReady"
      @input="onInput"
      @statuschange="onStatusChange"
    />
  </view>
</template>

<script setup lang="ts">
import { getCurrentInstance, onBeforeUnmount, ref } from 'vue'
import { sanitizeRichText } from '@/services/rich-text'
import { pickImages } from '@/services/file-picker'
import { uploadTicketAttachment } from '@/services/business-api'

const props = withDefaults(defineProps<{
  modelValue?: string
  placeholder?: string
  /** 自定义插图上传：返回可渲染的图片地址；不传时走服务台 inline-upload（兼容既有工单场景） */
  uploadImage?: (file: { name: string; type: string; base64: string }) => Promise<{ url: string; name: string }>
}>(), {})
const emit = defineEmits<{ (e: 'update:modelValue', value: string): void }>()

type EditorCtx = {
  format: (name: string, value?: string) => void
  undo: () => void
  redo: () => void
  insertImage: (o: { src: string; alt?: string; width?: string | number }) => void
  setContents: (o: { html: string }) => void
  getContents: (o: { success: (r: { html: string }) => void }) => void
}
interface Tool { cmd: string; icon: string; label: string; kind?: 'history' | 'image' }

// uni-app 原生 <editor> 提供正文排版与插图，工具栏只是命令入口，不是自绘富文本。
// 图片走服务台 inline-upload，返回长期稳定直链，与 PC 端 ServiceRichEditor 口径一致。
const tools: Tool[] = [
  { cmd: 'bold', icon: 'B', label: '加粗' },
  { cmd: 'italic', icon: 'I', label: '斜体' },
  { cmd: 'underline', icon: 'U', label: '下划线' },
  { cmd: 'strike-through', icon: 'S', label: '删除线' },
  { cmd: 'insertOrderedList', icon: '1.', label: '有序列表' },
  { cmd: 'insertUnorderedList', icon: '•', label: '无序列表' },
  { cmd: 'h2', icon: 'H', label: '标题' },
  { cmd: 'blockquote', icon: '❝', label: '引用' },
  { cmd: 'image', icon: '图', label: '插入图片', kind: 'image' },
  { cmd: 'undo', icon: '↶', label: '撤销', kind: 'history' },
  { cmd: 'redo', icon: '↷', label: '重做', kind: 'history' },
]

const instance = getCurrentInstance()
const activeFormats = ref<Set<string>>(new Set())
let ctx: EditorCtx | null = null

function onReady() {
  uni.createSelectorQuery()
    .in(instance)
    .select('#rich-editor')
    .context((res) => {
      ctx = (res as unknown as { context: EditorCtx }).context || null
      if (ctx && props.modelValue) {
        try { ctx.setContents({ html: props.modelValue }) } catch { /* 忽略历史脏 HTML */ }
      }
    })
    .exec()
}

function apply(tool: Tool) {
  if (tool.kind === 'image') {
    void insertImages()
    return
  }
  if (!ctx) return
  if (tool.kind === 'history') {
    if (tool.cmd === 'undo') ctx.undo()
    else ctx.redo()
    return
  }
  // 标题类：再次点击切回正文
  if (tool.cmd === 'h2') {
    ctx.format('header', activeFormats.value.has('h2') ? 'p' : 'h2')
    return
  }
  ctx.format(tool.cmd)
}

async function insertImages() {
  if (!ctx) {
    uni.showToast({ title: '编辑器加载中，请稍后再试', icon: 'none' })
    return
  }
  const files = await pickImages(3)
  for (const file of files) {
    try {
      const uploaded = props.uploadImage
        ? await props.uploadImage(file)
        : await uploadTicketAttachment(file)
      if (!uploaded.url) throw new Error('图片上传失败')
      ctx.insertImage({ src: uploaded.url, alt: uploaded.name, width: '100%' })
    } catch (e) {
      uni.showToast({ title: (e as Error)?.message || '图片上传失败', icon: 'none' })
    }
  }
  emitContents()
}

function emitContents() {
  ctx?.getContents({
    success: (r) => emit('update:modelValue', sanitizeRichText(r?.html || '')),
  })
}

function onStatusChange(e: unknown) {
  const detail = (e as { detail?: Record<string, unknown> }).detail || {}
  const next = new Set<string>()
  if (detail.bold) next.add('bold')
  if (detail.italic) next.add('italic')
  if (detail.underline) next.add('underline')
  if (detail.strikeThrough) next.add('strike-through')
  if (String(detail.header || '').toLowerCase() === 'h2') next.add('h2')
  activeFormats.value = next
}

function onInput(e: unknown) {
  const html = (e as { detail?: { html?: string } }).detail?.html || ''
  // 落库前先按后端白名单清洗一次，避免脏 HTML 在其它端渲染出问题
  emit('update:modelValue', sanitizeRichText(html))
}

onBeforeUnmount(() => {
  ctx = null
})
</script>

<style scoped>
.rich-editor { width: 100%; }
.toolbar {
  display: flex; flex-wrap: wrap; gap: 8rpx;
  padding: 10rpx 12rpx; background:var(--bg-soft);
  border:2rpx solid var(--line); border-bottom:none;
  border-radius:12rpx 12rpx 0 0;
}
.tool {
  min-width: 56rpx; height: 56rpx; padding: 0 12rpx;
  display: flex; align-items: center; justify-content: center;
  font-size: 26rpx; color:var(--text-3); background:var(--bg-card);
  border-radius: 8rpx; border:2rpx solid var(--line);
}
.tool.active { background:var(--primary); color:var(--on-accent); border-color:var(--primary); }
.editor {
  min-height: 220rpx; box-sizing: border-box;
  background:var(--bg-soft); border:2rpx solid var(--line); border-radius:0 0 12rpx 12rpx;
  padding: 16rpx 20rpx; font-size: 28rpx; color:var(--text-1); line-height: 1.6;
}
</style>
