<script setup lang="ts">
/** 工单处理记录：申请人与接单人双向对话，正文为富文本 HTML。 */
import { nextTick, ref, watch, onMounted } from 'vue'
import ServiceRichEditor from './ServiceRichEditor.vue'
import { richTextDisplayHtml } from '@/utils/html'

const props = withDefaults(defineProps<{
  logs: any[]
  modelValue: string
  title?: string
  extra?: string
  currentUserNames?: string[]
  readonly?: boolean
}>(), { title: '处理记录（对话）', extra: '公开记录申请人可见', currentUserNames: () => [], readonly: false })

const emit = defineEmits<{
  'update:modelValue': [value: string]
  send: []
  draft: []
}>()

function timeOf(value?: string): string {
  return String(value || '').replace('T', ' ').slice(0, 16)
}
// 按「自己/别人」分边：自己发的消息靠右，别人的消息靠左（固定一侧，不随申请人/坐席角色变化）。
function isSelf(log: any): boolean {
  const who = String(log?.operatorName || '').trim().toLowerCase()
  return !!who && props.currentUserNames.some((n) => String(n || '').trim().toLowerCase() === who)
}

// 新消息到达后滚到底部，保证对话始终停在最新一条。
const chatRef = ref<HTMLElement | null>(null)
function scrollToBottom() {
  const el = chatRef.value
  if (el) el.scrollTop = el.scrollHeight
}
watch(() => props.logs.length, () => nextTick(scrollToBottom))
onMounted(() => nextTick(scrollToBottom))

// 正文里的图片点击后新窗口查看大图（仅放行 http/https/同源路径，与富文本白名单一致）。
function onChatClick(e: MouseEvent) {
  const target = e.target as HTMLElement | null
  if (!target || target.tagName !== 'IMG') return
  const src = (target as HTMLImageElement).getAttribute('src') || ''
  if (!/^(https?:\/\/|\/)/i.test(src)) return
  window.open(src, '_blank', 'noopener,noreferrer')
}
</script>

<template>
  <a-card :title="props.title" size="small" class="svc-conversation-card">
    <template #extra><span class="sd-desc">{{ props.extra }}</span></template>
    <div ref="chatRef" class="svc-chat" @click="onChatClick">
      <template v-for="log in props.logs" :key="log.id || log.createdAt">
        <div v-if="log.role === 'SYSTEM'" class="svc-chat-system">
          {{ log.operatorName || '系统' }} · {{ timeOf(log.createdAt) }} · {{ log.note }}
        </div>
        <div v-else class="svc-chat-row" :class="isSelf(log) ? 'self' : 'other'">
          <div class="svc-chat-meta">{{ log.operatorName || '—' }} · {{ timeOf(log.createdAt) }}</div>
          <div class="svc-chat-bubble" v-html="richTextDisplayHtml(String(log.note || ''))" />
        </div>
      </template>
      <div v-if="!props.logs.length" class="sd-cell-sub">暂无处理记录，可在下方与对方对话</div>
    </div>
    <div v-if="props.readonly" class="svc-chat-finished">工单已完成，不能再发送消息</div>
    <div v-else class="svc-chat-editor">
      <ServiceRichEditor
        :model-value="props.modelValue"
        placeholder=""
        @update:modelValue="emit('update:modelValue', $event)"
      />
      <div class="svc-chat-actions">
        <a-button size="small" @click="emit('draft')">存草稿</a-button>
        <a-button size="small" type="primary" @click="emit('send')">发送记录</a-button>
      </div>
    </div>
  </a-card>
</template>

<style scoped>
.svc-chat {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 320px;
  overflow-y: auto;
  padding: 4px 2px 8px;
}
.svc-chat-system {
  align-self: center;
  max-width: 90%;
  color: var(--muted, #8c8c8c);
  font-size: 12px;
  text-align: center;
}
.svc-chat-row { display: flex; flex-direction: column; gap: 4px; max-width: 78%; }
.svc-chat-row.other { align-self: flex-start; align-items: flex-start; }
.svc-chat-row.self { align-self: flex-end; align-items: flex-end; }
.svc-chat-meta { color: var(--muted, #8c8c8c); font-size: 12px; text-align: right; }
.svc-chat-bubble {
  padding: 8px 12px;
  border: 1px solid var(--border-subtle, #eef0f4);
  border-radius: 8px;
  background: var(--bg-page, #f5f6f8);
  color: var(--text-base, #1f2329);
  line-height: 1.6;
  word-break: break-word;
}
.svc-chat-row.self .svc-chat-bubble { background: rgba(47, 84, 235, .10); border-color: rgba(47, 84, 235, .24); }
/* 图片消息：限制最大宽度，避免撑破气泡；点击查看大图 */
.svc-chat-bubble :deep(img) { max-width: 100%; height: auto; border-radius: 4px; cursor: zoom-in; }
.svc-chat-bubble :deep(p) { margin: 0 0 6px; }
.svc-chat-bubble :deep(p:last-child) { margin-bottom: 0; }
.svc-chat-bubble :deep(ul),
.svc-chat-bubble :deep(ol) { margin: 4px 0; padding-left: 20px; }
.svc-chat-editor { margin-top: 12px; }
.svc-chat-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }
.svc-chat-finished { margin-top: 12px; padding: 10px 12px; border: 1px dashed var(--border-subtle, #eef0f4); border-radius: 6px; color: var(--muted, #8c8c8c); font-size: 13px; text-align: center; }
</style>
