<script setup lang="ts">
/** 工单处理记录：申请人与接单人双向对话，正文为富文本 HTML。 */
import { computed, nextTick, ref, watch, onMounted } from 'vue'
import { useUserStore } from '@/stores/user'
const store = useUserStore()
import ServiceRichEditor from './ServiceRichEditor.vue'
import { hasRichTextContent, richTextDisplayHtml } from '@/utils/html'

const props = withDefaults(defineProps<{
  logs: any[]
  modelValue: string
  /** 提单时的问题描述富文本（含插图），并入对话展示，不再单独占用下方卡片。 */
  description?: string
  /** 提单附件：由后端按 file_id 实时签名，与 App 端一致展示在对话顶部。 */
  attachments?: Array<{ fileId?: string; name?: string; url?: string }>
  title?: string
  extra?: string
  currentUserNames?: string[]
  readonly?: boolean
  canConfirm?: boolean
  canRate?: boolean
  rateSaving?: boolean
  tagOptions?: Array<{ value: string; label: string }>
  /** 发起人评价摘要：提交后固定展示在处理记录末尾，申请人/坐席都能看到。 */
  rating?: { by?: string; stars?: number; tags?: string[]; comment?: string; time?: string } | null
}>(), { description: '', attachments: () => [], title: '处理记录（对话）', extra: '公开记录申请人可见', currentUserNames: () => [], readonly: false, canConfirm: false, canRate: false, rateSaving: false, tagOptions: () => [], rating: null })

const emit = defineEmits<{
  'update:modelValue': [value: string]
  send: []
  draft: []
  confirm: []
  reopen: []
  rate: [score: number, comment: string, tags: string[]]
}>()

// 工单完成后申请人在对话区直接打分，不必跳到满意度页。
const inlineScore = ref(5)
const inlineComment = ref('')
const inlineTags = ref<string[]>([])
function toggleTag(value: string) {
  if (!value) return
  const index = inlineTags.value.indexOf(value)
  if (index >= 0) {
    inlineTags.value.splice(index, 1)
    return
  }
  // 与后端 normalizeTags 一致，最多保留 6 个标签。
  if (inlineTags.value.length >= 6) return
  inlineTags.value.push(value)
}
function submitInlineRate() {
  emit('rate', inlineScore.value, inlineComment.value, inlineTags.value)
}

function timeOf(value?: string): string {
  return String(value || '').replace('T', ' ').slice(0, 16)
}
// 问题描述插在自动/手工派单日志之后，读起来是「创建→提交→派单→描述→对话」；
// 没有派单日志时仍放在对话最前面，保证图片不会被挤到看不见的位置。
type ChatItem = { kind: 'desc'; key: string; log?: undefined } | { kind: 'log'; key: string; log: any }
const chatItems = computed<ChatItem[]>(() => {
  const rows = props.logs || []
  const items: ChatItem[] = rows.map((log, i) => ({
    kind: 'log', key: String(log?.id || log?.createdAt || i), log
  }))
  // 未填问题描述存的是空富文本（<p></p>/<p><br></p>），不生成空白气泡。
  if (!hasRichTextContent(props.description || '')) return items
  const assignActions = new Set(['AUTO_ASSIGN', 'ASSIGN', 'REASSIGN', 'CLAIM'])
  let after = -1
  for (let i = 0; i < items.length; i++) {
    if (assignActions.has(String(items[i].log?.action || '').toUpperCase())) after = i
  }
  items.splice(after >= 0 ? after + 1 : 0, 0, { kind: 'desc', key: 'ticket-description' })
  return items
})
const ratingStars = computed(() => {
  const n = Math.max(0, Math.min(5, Number(props.rating?.stars || 0)))
  return '★'.repeat(n) + '☆'.repeat(5 - n)
})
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
// 评价是在日志之外单独拉取的数据，提交后也要把对话滚到末尾的评价摘要。
watch(() => props.rating, () => nextTick(scrollToBottom), { deep: true })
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
      <template v-for="item in chatItems" :key="item.key">
        <!-- 提单时的问题描述（含富文本插图）并入对话，排在派单日志之后 -->
        <template v-if="item.kind === 'desc'">
          <div class="svc-chat-row other svc-chat-desc">
            <div class="svc-chat-meta">发起人 · 问题描述</div>
            <div class="svc-chat-bubble" v-html="richTextDisplayHtml(String(props.description))" />
          </div>
          <div v-if="props.attachments?.length" class="svc-chat-row other">
            <div class="svc-chat-meta">发起人 · 提单附件</div>
            <div class="svc-chat-bubble">
              <div class="svc-chat-attach">
                <a v-for="f in props.attachments" :key="f.fileId || f.url" :href="f.url" target="_blank" rel="noopener noreferrer">📎 {{ f.name }}</a>
              </div>
            </div>
          </div>
        </template>
        <template v-else>
          <div v-if="item.log.role === 'SYSTEM'" class="svc-chat-system">
            {{ item.log.operatorName || '系统' }} · {{ timeOf(item.log.createdAt) }} · {{ item.log.note }}
          </div>
          <div v-else class="svc-chat-row" :class="isSelf(item.log) ? 'self' : 'other'">
            <div class="svc-chat-meta">{{ item.log.operatorName || '—' }} · {{ timeOf(item.log.createdAt) }}</div>
            <div class="svc-chat-bubble">
              <div v-html="richTextDisplayHtml(String(item.log.note || ''))" />
              <div v-if="item.log.attachments?.length" class="svc-chat-attach">
                <a v-for="f in item.log.attachments" :key="f.fileId || f.url" :href="f.url" target="_blank" rel="noopener noreferrer">📎 {{ f.name }}</a>
              </div>
            </div>
          </div>
        </template>
      </template>
      <div v-if="props.rating" class="svc-chat-rating">
        <div class="svc-chat-rating-head">
          <span class="svc-chat-rating-title">发起人评价</span>
          <span class="svc-chat-rating-stars">{{ ratingStars }}</span>
          <span class="svc-chat-rating-score">{{ props.rating.stars || 0 }} / 5</span>
        </div>
        <div v-if="props.rating.tags?.length" class="svc-chat-rating-tags">
          <span v-for="tag in props.rating.tags" :key="tag" class="svc-chat-rating-tag">{{ tag }}</span>
        </div>
        <div v-if="props.rating.comment" class="svc-chat-rating-comment">{{ props.rating.comment }}</div>
        <div class="svc-chat-rating-meta">{{ props.rating.by || '发起人' }} · {{ props.rating.time || '' }}</div>
      </div>
      <div v-if="!hasRichTextContent(props.description || '') && !props.attachments?.length && !props.logs.length && !props.rating" class="sd-cell-sub">暂无处理记录，可在下方与对方对话</div>
    </div>
    <div v-if="props.readonly" class="svc-chat-finished">
      <div v-if="props.canRate" class="svc-inline-rate">
        <span>为本次服务打分</span>
        <a-rate v-model:value="inlineScore" allow-clear />
        <div v-if="props.tagOptions.length" class="svc-rate-tags" role="group" aria-label="服务标签（可多选）">
          <button
            v-for="opt in props.tagOptions"
            :key="opt.value"
            type="button"
            class="svc-rate-tag"
            :class="{ active: inlineTags.includes(opt.value) }"
            :aria-pressed="inlineTags.includes(opt.value)"
            @click="toggleTag(opt.value)"
          >{{ opt.label }}</button>
        </div>
        <a-input v-model:value="inlineComment" size="small" class="svc-rate-comment" placeholder="评价内容（选填）" :maxlength="200" />
        <a-button size="small" type="primary" :loading="props.rateSaving" @click="submitInlineRate">提交评价</a-button>
      </div>
      <span v-else>工单已完成，不能再发送消息</span>
    </div>
    <div v-else class="svc-chat-editor">
      <ServiceRichEditor
        :model-value="props.modelValue"
        placeholder=""
        @update:modelValue="emit('update:modelValue', $event)"
      />
      <div class="svc-chat-actions">
        <a-button size="small" @click="emit('draft')">存草稿</a-button>
        <a-button size="small" type="primary" @click="emit('send')">发送记录</a-button>
        <a-button v-if="props.canConfirm" size="small" @click="emit('reopen')">{{ store.permName('service:ticket:list:reject','打回') }}</a-button>
        <a-button v-if="props.canConfirm" size="small" type="primary" @click="emit('confirm')">确认完成</a-button>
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
/* 提单问题描述：占满对话宽度（比普通消息宽），插图不撑破气泡 */
.svc-chat-desc { max-width: 92%; }
.svc-chat-desc .svc-chat-bubble { background: var(--bg-page, #f5f6f8); }
/* 发起人评价：贴在对话末尾，和消息一样随对话滚动 */
.svc-chat-rating {
  align-self: center;
  width: min(100%, 560px);
  padding: 10px 12px;
  border: 1px solid var(--border-subtle, #eef0f4);
  border-radius: 8px;
  background: var(--panel-bg, #fff);
  color: var(--text-base, #1f2329);
  text-align: center;
}
.svc-chat-rating-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: center; gap: 8px; }
.svc-chat-rating-title { font-weight: 600; }
.svc-chat-rating-stars { color: #e8a33d; font-size: 16px; letter-spacing: 1px; }
.svc-chat-rating-score { color: var(--muted, #8c8c8c); font-size: 12px; }
.svc-chat-rating-tags { display: flex; flex-wrap: wrap; justify-content: center; gap: 6px; margin-top: 8px; }
.svc-chat-rating-tag { padding: 2px 8px; border-radius: 10px; background: rgba(47, 84, 235, .08); color: var(--primary, #2f54eb); font-size: 12px; }
.svc-chat-rating-comment { margin-top: 8px; line-height: 1.6; word-break: break-word; }
.svc-chat-rating-meta { margin-top: 6px; color: var(--muted, #8c8c8c); font-size: 12px; }
/* 图片消息：限制最大宽度，避免撑破气泡；点击查看大图 */
.svc-chat-bubble :deep(img) { max-width: 100%; height: auto; border-radius: 4px; cursor: zoom-in; }
.svc-chat-bubble :deep(p) { margin: 0 0 6px; }
.svc-chat-bubble :deep(p:last-child) { margin-bottom: 0; }
.svc-chat-bubble :deep(ul),
.svc-chat-bubble :deep(ol) { margin: 4px 0; padding-left: 20px; }
/* 处理记录附件：由后端按 file_id 实时签名，PC 与 App 都展示同一组链接 */
.svc-chat-attach { display: flex; flex-direction: column; gap: 4px; margin-top: 6px; }
.svc-chat-attach a { color: var(--primary, #2f54eb); font-size: 12px; text-decoration: none; }
.svc-chat-attach a:hover { text-decoration: underline; }
.svc-chat-editor { margin-top: 12px; }
.svc-chat-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }
.svc-chat-finished { margin-top: 12px; padding: 10px 12px; border: 1px dashed var(--border-subtle, #eef0f4); border-radius: 6px; color: var(--muted, #8c8c8c); font-size: 13px; text-align: center; }
.svc-inline-rate { width: min(100%, 420px); margin: 0 auto; display: flex; flex-direction: column; align-items: center; gap: 8px; color: var(--text-base, #1f2329); }
.svc-inline-rate :deep(.ant-rate) { font-size: 20px; }
.svc-rate-tags { display: flex; flex-wrap: wrap; justify-content: center; gap: 6px; width: 100%; }
.svc-rate-tag {
  padding: 4px 10px;
  font-size: 12px;
  line-height: 18px;
  border: 1px solid var(--border-subtle, #eef0f4);
  border-radius: 12px;
  background: var(--panel-bg, #fff);
  color: var(--text-base, #1f2329);
  cursor: pointer;
  transition: border-color .15s, color .15s, background .15s;
}
.svc-rate-tag:hover { border-color: var(--primary, #2f54eb); color: var(--primary, #2f54eb); }
.svc-rate-tag.active { border-color: var(--primary, #2f54eb); background: rgba(47, 84, 235, .10); color: var(--primary, #2f54eb); font-weight: 500; }
.svc-rate-comment { width: 100%; }
</style>
