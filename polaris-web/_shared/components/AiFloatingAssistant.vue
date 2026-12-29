<script setup lang="ts">
/**
 * 各业务应用通用的 AI 悬浮助手。
 * 直接走同源 /api/ai/assistant/**（网关鉴权，不要求 ai 应用权限码），
 * 不依赖 pinia / aiToken / aiAuth 等 AI 独立应用专用状态。
 * AI 只生成单据草稿，不写业务库、不自动提交。
 */
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import AiDraftFields from './AiDraftFields.vue'
import AiDocumentView from './AiDocumentView.vue'
import AiRichText from './AiRichText.vue'
import { buildDraftPayload, genericFormRoute, goToBusinessForm, openInNewTab, type DraftFieldLike } from '../utils/aiDraft'
import { currentAccessToken } from '../utils/aiAuth'

interface Citation {
  sourceKey?: string
  sourceId?: string
  title: string
  location?: string
  aclTags?: string
  sourceUrl?: string
}
interface DocumentVO {
  sourceKey: string
  sourceId: string
  title: string
  location: string
  aclTags: string
  contentType: string
  content: string
  sourceUrl: string
  meta: string[]
  fileIds: string[]
}
interface DraftField {
  label: string
  type?: string
  fieldKey?: string
  options?: string[]
  value?: string
  required?: boolean
  note?: string
}
interface DraftCard {
  key: string
  label: string
  formTitle?: string
  formSystem?: string
  formRoute?: string
  fields?: DraftField[]
  checks?: string[]
  recordId?: string
}
interface Template {
  tplKey: string
  label: string
  keywords?: string[]
  formSystem?: string
}
interface ModelOption {
  modelKey: string
  name: string
  isDefault?: boolean
}
interface ConversationSummary {
  id: string
  title: string
  messageCount: number
  updatedAt: string
}
interface ConversationDetail {
  id: string
  title: string
  messages: ChatMessage[]
}
interface BusinessRecordVO {
  id: string
  tplKey: string
  sourceName: string
  title: string
  no: string
  fields: Array<{ label: string, value: string }>
  detailUrl: string
}
interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  time: string
  citations?: Citation[]
  document?: DocumentVO | null
  draft?: DraftCard
  records?: BusinessRecordVO[]
  error?: boolean
}

const props = defineProps<{ closeSignal?: number }>()
const open = ref(false)
const question = ref('')
const sending = ref(false)
const conversations = ref<ConversationSummary[]>([])
const activeConvId = ref('')
const historyOpen = ref(false)

watch(() => props.closeSignal, () => { open.value = false; historyOpen.value = false })

// 不依赖 vue-router：监听浏览器前进后退，并在展开期间检测 SPA 路由 URL 变化，切菜单时收起浮层
let lastUrl = window.location.href
let routeTimer: number | undefined
function closeOnRouteChange() {
  if (window.location.href !== lastUrl) {
    lastUrl = window.location.href
    open.value = false
    historyOpen.value = false
  }
}
function onPopState() {
  lastUrl = window.location.href
  open.value = false
  historyOpen.value = false
}
watch(open, (v) => {
  if (v) {
    lastUrl = window.location.href
    if (routeTimer === undefined) {
      routeTimer = window.setInterval(closeOnRouteChange, 400)
    }
  } else if (routeTimer !== undefined) {
    window.clearInterval(routeTimer)
    routeTimer = undefined
  }
})
function refreshHistory() {
  if (open.value) void loadConversations()
}
function onVisibility() {
  if (document.visibilityState === 'visible') refreshHistory()
}
watch(historyOpen, (v) => { if (v) void loadConversations() })
onMounted(() => {
  window.addEventListener('popstate', onPopState)
  window.addEventListener('hashchange', onPopState)
  window.addEventListener('focus', refreshHistory)
  document.addEventListener('visibilitychange', onVisibility)
})
onUnmounted(() => {
  window.removeEventListener('popstate', onPopState)
  window.removeEventListener('hashchange', onPopState)
  window.removeEventListener('focus', refreshHistory)
  document.removeEventListener('visibilitychange', onVisibility)
  if (routeTimer !== undefined) window.clearInterval(routeTimer)
})
const bodyRef = ref<HTMLElement | null>(null)
const thinkingStep = ref(0)
const thinkingSec = ref(0)
let thinkTimer: number | undefined

function startThinking() {
  stopThinking()
  thinkingStep.value = 0
  thinkingSec.value = 0
  thinkTimer = window.setInterval(() => {
    thinkingSec.value += 1
    if (thinkingSec.value >= 2) thinkingStep.value = 1
  }, 1000)
}
function stopThinking() {
  if (thinkTimer !== undefined) {
    window.clearInterval(thinkTimer)
    thinkTimer = undefined
  }
}
onUnmounted(stopThinking)
const selectedModel = ref('')
const models = ref<ModelOption[]>([])
const templates = ref<Template[]>([])
const citeModal = ref<Citation | null>(null)
const docModal = ref<DocumentVO | null>(null)
const messages = ref<ChatMessage[]>([])
const formValues = reactive<Record<string, Record<string, string>>>({})

watch([messages, sending], () => {
  void nextTick(() => {
    const el = bodyRef.value
    if (el) el.scrollTop = el.scrollHeight
  })
})

const modelOptions = computed(() => models.value.map(m => ({ label: m.name, value: m.modelKey })))
const selectedModelName = computed(() =>
  modelOptions.value.find(m => m.value === selectedModel.value)?.label || '默认模型'
)
/** 模型列表加载后自动选中默认模型；当前选中项失效时回退到默认模型 */
function syncSelectedModel() {
  const opts = modelOptions.value
  if (!opts.length) return
  if (selectedModel.value && opts.some(m => m.value === selectedModel.value)) return
  const def = models.value.find(m => m.isDefault)?.modelKey
  selectedModel.value = (def && opts.some(m => m.value === def) ? def : opts[0].value)
}
watch(modelOptions, syncSelectedModel, { immediate: true })
const quickPrompts = computed(() => templates.value.slice(0, 3).map(t => promptOf(t)))

function promptOf(t: Template): string {
  const first = (t.keywords || [])[0] || ''
  return `帮我填一张${t.label}${first ? `（${first}）` : ''}`
}

function nowTime() {
  const d = new Date()
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

async function api<T>(url: string, init?: RequestInit): Promise<T> {
  const token = currentAccessToken()
  const res = await fetch(url, {
    credentials: 'same-origin',
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(init?.headers || {})
    }
  })
  if (res.status === 401) {
    throw new Error('登录状态已失效，请重新登录后使用 AI 助手')
  }
  const json = await res.json().catch(() => ({}))
  if (json.code !== 0) {
    throw new Error(json.message || '请求失败，请稍后重试')
  }
  return json.data as T
}

/** 解析 SSE 事件流：delta 逐字回调，done 返回完整 ChatVO，error 返回错误文本。 */
async function streamChat(
  payload: Record<string, unknown>,
  onDelta: (text: string) => void
): Promise<{ done?: Record<string, any>, error?: string }> {
  const token = currentAccessToken()
  const res = await fetch('/api/ai/assistant/chat/stream', {
    method: 'POST',
    credentials: 'same-origin',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    body: JSON.stringify(payload)
  })
  if (res.status === 401) {
    throw new Error('登录状态已失效，请重新登录后使用 AI 助手')
  }
  if (!res.ok || !res.body) {
    throw new Error('流式请求失败，请稍后重试')
  }
  const reader = res.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  let result: { done?: Record<string, any>, error?: string } = {}
  function handleBlock(block: string) {
    let event = 'message'
    const dataLines: string[] = []
    for (const line of block.split('\n')) {
      if (line.startsWith('event:')) event = line.slice(6).trim()
      else if (line.startsWith('data:')) dataLines.push(line.slice(5).replace(/^ /, ''))
    }
    if (!dataLines.length) return
    const data = dataLines.join('\n')
    if (event === 'delta') onDelta(data)
    else if (event === 'done') {
      try { result.done = JSON.parse(data) } catch { /* 忽略损坏的结束帧 */ }
    } else if (event === 'error') result.error = data
  }
  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer = (buffer + decoder.decode(value, { stream: true })).replace(/\r\n/g, '\n')
    let sep = buffer.indexOf('\n\n')
    while (sep >= 0) {
      handleBlock(buffer.slice(0, sep))
      buffer = buffer.slice(sep + 2)
      sep = buffer.indexOf('\n\n')
    }
  }
  if (buffer.trim()) handleBlock(buffer)
  return result
}

async function loadMeta() {
  try {
    const [m, t] = await Promise.all([
      api<ModelOption[]>('/api/ai/assistant/models'),
      api<Template[]>('/api/ai/assistant/templates')
    ])
    models.value = m || []
    templates.value = t || []
    syncSelectedModel()
  } catch {
    // 错误在提问时展示，不阻塞悬浮球展开
  }
}

onMounted(loadMeta)

async function loadConversations() {
  try {
    conversations.value = await api<ConversationSummary[]>('/api/ai/assistant/conversations') || []
  } catch {
    // 历史记录加载失败不阻塞助手使用
  }
}

async function openConversation(id: string) {
  try {
    const detail = await api<ConversationDetail>(`/api/ai/assistant/conversations/${id}`)
    activeConvId.value = detail.id
    messages.value = detail.messages || []
    historyOpen.value = false
  } catch (e: unknown) {
    messages.value = [{ id: `e${Date.now()}`, role: 'assistant', content: e instanceof Error ? e.message : '历史会话加载失败', error: true, time: nowTime() }]
  }
}

function newConv() {
  activeConvId.value = ''
  messages.value = []
  question.value = ''
  historyOpen.value = false
}

async function deleteConv(id: string) {
  try {
    await api<void>(`/api/ai/assistant/conversations/${id}`, { method: 'DELETE' })
    conversations.value = conversations.value.filter(c => c.id !== id)
    if (activeConvId.value === id) {
      activeConvId.value = ''
      messages.value = []
    }
  } catch {
    // 删除失败静默忽略，刷新后可重试
  }
}

async function saveConversation() {
  if (!messages.value.length) return
  try {
    const payload = JSON.stringify({ messages: messages.value })
    if (activeConvId.value) {
      await api(`/api/ai/assistant/conversations/${activeConvId.value}`, { method: 'PUT', body: payload })
    } else {
      const created = await api<ConversationDetail>('/api/ai/assistant/conversations', { method: 'POST', body: payload })
      activeConvId.value = created.id
    }
    await loadConversations()
  } catch {
    // 会话保存失败不覆盖当前对话
  }
}

function openPanel() {
  open.value = true
  void loadMeta()
  void loadConversations().then(() => {
    if (!activeConvId.value && !messages.value.length && conversations.value.length) {
      void openConversation(conversations.value[0].id)
    }
  })
}

function formValuesFor(draft: DraftCard): Record<string, string> {
  if (!formValues[draft.key]) {
    formValues[draft.key] = Object.fromEntries((draft.fields || []).map(f => [f.label, f.value || '']))
  }
  return formValues[draft.key]
}

async function ask(q?: string) {
  const text = (q ?? question.value).trim()
  if (!text || sending.value) return
  question.value = ''
  const now = nowTime()
  const msgId = `a${Date.now()}`
  messages.value = [
    ...messages.value,
    { id: `u${Date.now()}`, role: 'user', content: text, time: now },
    { id: msgId, role: 'assistant', content: '', time: now }
  ]
  sending.value = true
  startThinking()
  const assistantMsg = messages.value[messages.value.length - 1]
  const payload = {
    question: text,
    modelKey: selectedModel.value || undefined,
    conversationId: activeConvId.value || undefined
  }
  let streamed = false
  try {
    const out = await streamChat(payload, (piece) => {
      if (!streamed) {
        streamed = true
        stopThinking()
      }
      assistantMsg.content += piece
    })
    if (out.error) throw new Error(out.error)
    if (out.done) {
      const res = out.done
      if (res.draft) {
        formValues[res.draft.key] = Object.fromEntries(
          ((res.draft.fields || []) as DraftField[]).map(f => [f.label, f.value || ''])
        )
      }
      assistantMsg.content = res.answer || (res.draft ? '已生成单据草稿，请核对。' : '暂无回答')
      assistantMsg.citations = (res.citations || []) as Citation[]
      assistantMsg.document = (res.document || undefined) as DocumentVO | undefined
      assistantMsg.draft = (res.draft || undefined) as DraftCard | undefined
      assistantMsg.records = (res.records || []) as BusinessRecordVO[]
    } else if (!streamed) {
      // 流未返回任何内容：回退非流式接口，兼容旧版本服务端
      const res = await api<{
        answer?: string
        citations?: Citation[]
        document?: DocumentVO | null
        draft?: DraftCard
        records?: BusinessRecordVO[]
      }>('/api/ai/assistant/chat', { method: 'POST', body: JSON.stringify(payload) })
      if (res.draft) {
        formValues[res.draft.key] = Object.fromEntries(
          (res.draft.fields || []).map(f => [f.label, f.value || ''])
        )
      }
      assistantMsg.content = res.answer || (res.draft ? '已生成单据草稿，请核对。' : '暂无回答')
      assistantMsg.citations = res.citations || []
      assistantMsg.document = res.document || undefined
      assistantMsg.draft = res.draft || undefined
      assistantMsg.records = res.records || []
    }
  } catch (e: unknown) {
    const errText = e instanceof Error ? e.message : '请求失败，请稍后重试'
    if (streamed && assistantMsg.content.trim()) {
      assistantMsg.content += `\n\n（输出中断：${errText}）`
    } else {
      // 尚未流式输出时回退一次非流式接口，保证老链路可用
      try {
        const res = await api<{ answer?: string, draft?: DraftCard, citations?: Citation[] }>(
          '/api/ai/assistant/chat', { method: 'POST', body: JSON.stringify(payload) }
        )
        assistantMsg.content = res.answer || (res.draft ? '已生成单据草稿，请核对。' : '暂无回答')
        assistantMsg.citations = res.citations || []
        assistantMsg.draft = res.draft || undefined
      } catch {
        assistantMsg.content = errText
        assistantMsg.error = true
      }
    }
  } finally {
    stopThinking()
    sending.value = false
    void saveConversation()
  }
}

async function copyDraft(draft: DraftCard) {
  const values = formValuesFor(draft)
  const text = (draft.fields || []).map(f => `${f.label}：${values[f.label] || ''}`).join('\n')
  try {
    await navigator.clipboard.writeText(text)
  } catch {
    // 浏览器禁用剪贴板时静默忽略
  }
}

async function openCite(c: Citation) {
  if (c.sourceKey && c.sourceId) {
    try {
      const doc = await api<DocumentVO | null>(
        `/api/ai/assistant/document?sourceKey=${encodeURIComponent(c.sourceKey)}&sourceId=${encodeURIComponent(c.sourceId)}`
      )
      if (doc) {
        docModal.value = doc
        return
      }
    } catch {
      // 无原文时退回引用信息弹窗
    }
  }
  citeModal.value = c
}

/** 直接跳转到原业务应用表单，并把用户核对后的草稿值带过去预填 */
function goToForm(draft: DraftCard) {
  const values = formValuesFor(draft)
  const payload = buildDraftPayload(draft.key, (draft.fields || []) as DraftFieldLike[], values, draft.recordId)
  // 先同步开新标签，避免异步请求后触发浏览器弹窗拦截；原助手窗口保留，方便回到对话继续调整
  if (draft.formRoute && /^https?:\/\//.test(draft.formRoute)) {
    goToBusinessForm(draft.formRoute, payload)
  } else {
    const app = (draft.formSystem || '').split(' · ')[0] || ''
    openInNewTab(genericFormRoute(draft.key, app, payload))
  }
  if (draft.recordId) {
    void api(`/api/ai/assistant/drafts/${encodeURIComponent(draft.recordId)}/goto`, { method: 'POST' }).catch(() => {})
  }
}
</script>

<template>
  <div class="ai-fab-root">
    <div v-if="open" class="ai-fab-panel">
      <div class="ai-fab-head">
        <svg class="ai-fab-logo" viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <rect x="4" y="7" width="16" height="13" rx="3" />
          <path d="M12 3v4M8.5 13h.01M15.5 13h.01M9 17h6" />
        </svg>
        <span class="ai-fab-title">AI 助手</span>
        <span class="ai-fab-scope">问答 · 填单 · 引用，都在同一对话 · 仅检索你有权限的内容</span>
        <span class="ai-fab-grow" />
        <a class="ai-fab-new" :class="{ 'is-active': historyOpen }" @click="historyOpen = !historyOpen">历史对话{{ conversations.length ? ` (${conversations.length})` : '' }}</a>
        <a class="ai-fab-new" @click="newConv">+ 新对话</a>
        <a-button type="text" size="small" @click="open = false">×</a-button>
      </div>

      <div v-if="historyOpen" class="ai-fab-history">
        <div class="ai-fab-history-head">
          <span>历史对话</span>
          <a @click="historyOpen = false">收起</a>
        </div>
        <div class="ai-fab-history-list">
          <div v-if="!conversations.length" class="ai-fab-history-empty">暂无历史对话，提问后自动保存</div>
          <div v-for="c in conversations" :key="c.id" class="ai-fab-history-item"
               :class="{ 'is-active': c.id === activeConvId }" @click="openConversation(c.id)">
            <div class="ai-fab-history-title">{{ c.title }}</div>
            <div class="ai-fab-history-meta">{{ c.updatedAt }} · {{ c.messageCount }} 条消息</div>
            <button type="button" class="ai-fab-history-del" title="删除会话" @click.stop="deleteConv(c.id)">×</button>
          </div>
        </div>
      </div>

      <div ref="bodyRef" class="ai-fab-body">
        <div v-if="!messages.length" class="ai-fab-empty">
          你好，我是北极星 AI 助手。可直接提问，或说「帮我请 12 月 28 日到 30 日 3 天年假」生成单据草稿；只检索你有权限的内容。
        </div>
        <template v-for="m in messages" :key="m.id">
          <div v-if="m.role === 'user'" class="ai-fab-bubble">{{ m.content }}</div>
          <div v-else class="ai-fab-answer">
            <div class="ai-fab-text" :class="{ 'is-error': m.error }">
              <AiRichText v-if="!m.error" :content="m.content" />
              <template v-else>{{ m.content }}</template>
            </div>
            <div v-if="m.citations?.length" class="ai-fab-cites">
              <div v-for="(c, i) in m.citations" :key="i" class="ai-fab-cite" @click="openCite(c)">
                <span class="ai-fab-cite-type">{{ c.sourceKey || '知识源' }} · {{ c.location }}</span>
                <span class="ai-fab-cite-title">{{ c.title }} ↗</span>
              </div>
            </div>
            <AiDocumentView v-if="m.document" :doc="m.document" />
            <div v-if="m.records?.length" class="ai-fab-records">
              <div v-for="(rec, ri) in m.records" :key="rec.id || ri" class="ai-fab-record">
                <div class="ai-fab-record-head">
                  <span class="ai-fab-record-title"><a-tag color="blue">{{ rec.sourceName }}</a-tag>{{ rec.title }}</span>
                  <button v-if="rec.detailUrl" type="button" class="ai-fab-record-link"
                          @click="openInNewTab(rec.detailUrl)">去原系统查看详情 →</button>
                </div>
                <div class="ai-fab-record-fields">
                  <span v-for="(f, fi) in (rec.fields || [])" :key="fi" class="ai-fab-record-field">
                    <em>{{ f.label }}</em>{{ f.value }}
                  </span>
                </div>
              </div>
            </div>
            <div v-if="m.draft" class="ai-fab-draft">
              <div class="ai-fab-draft-head">
                <span class="ai-fab-draft-title">{{ m.draft.label }} · 结构化草稿</span>
                <a-tag color="blue">{{ m.draft.formSystem }}</a-tag>
              </div>
              <AiDraftFields :fields="(m.draft.fields || []) as DraftFieldLike[]" :values="formValuesFor(m.draft)"
                             @update:values="v => formValues[m.draft!.key] = v" />
              <ul v-if="m.draft.checks?.length" class="ai-fab-guards">
                <li v-for="g in m.draft.checks" :key="g">{{ g }}</li>
              </ul>
              <div class="ai-fab-draft-foot">
                <span class="ai-fab-hint">字段与原单据一致，带入后由你核对提交</span>
                <a-space>
                  <a-button size="small" @click="copyDraft(m.draft)">复制字段</a-button>
                  <a-button type="primary" size="small" title="将在浏览器新标签页打开表单并带入草稿" @click="goToForm(m.draft)">去表单提交 →</a-button>
                </a-space>
              </div>
            </div>
            <div class="ai-fab-meta">{{ selectedModelName }} · {{ m.draft ? 'AI 只生成草稿，请核对后自行提交' : ('引用 ' + (m.citations?.length || 0) + ' 条 · 回答仅供参考') }}</div>
          </div>
        </template>
        <div v-if="sending" class="ai-fab-thinking" role="status" aria-live="polite">
          <span class="ai-fab-spinner" />
          <span>{{ thinkingStep === 0 ? '正在检索知识、理解问题' : '正在生成回答' }}<template v-if="thinkingSec >= 1"> · {{ thinkingSec }} 秒</template>…</span>
        </div>
      </div>

      <div class="ai-fab-foot">
        <div class="ai-fab-quick">
          <a-tag v-for="q in quickPrompts" :key="q" class="ai-fab-tag" @click="ask(q)">{{ q }}</a-tag>
        </div>
        <div class="ai-fab-hint-row">
          <span class="ai-fab-grow" />
          <span class="ai-fab-hint">回答仅供参考 · 请核对后再提交单据</span>
        </div>
        <div class="ai-fab-input">
          <div class="ai-fab-model-row">
            <span class="ai-fab-model-label">模型</span>
            <a-select v-model:value="selectedModel" :disabled="sending" :options="modelOptions" class="ai-fab-model" />
          </div>
          <a-input v-model:value="question" placeholder="提问，或直接描述要填的单据（Enter 发送）" @press-enter="ask()" />
          <a-button type="primary" :loading="sending" @click="ask()">发送</a-button>
        </div>
      </div>
    </div>

    <button v-if="!open" type="button" class="ai-fab-btn" @click="openPanel">
      <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <rect x="4" y="7" width="16" height="13" rx="3" />
        <path d="M12 3v4M8.5 13h.01M15.5 13h.01M9 17h6" />
      </svg>
      <span>AI 助手</span>
    </button>

    <a-modal v-model:open="citeModal" :title="citeModal ? `${citeModal.sourceKey || '知识源'} · ${citeModal.title}` : '引用来源'" :footer="null" width="520px" centered :bodyStyle="{ height: '36vh', overflowY: 'auto' }">
      <template v-if="citeModal">
        <div class="ai-fab-cite-meta">
          <a-tag color="blue">{{ citeModal.sourceKey }}</a-tag>
          <a-tag>{{ citeModal.location }}</a-tag>
          <a-tag :color="citeModal.aclTags === '全员可见' ? 'green' : 'orange'">
            {{ citeModal.aclTags || '按权限过滤' }}
          </a-tag>
        </div>
        <div class="ai-fab-excerpt">来源 ID：{{ citeModal.sourceId || '—' }}；引用按当前账号权限从知识切片中检索。</div>
      </template>
    </a-modal>

    <a-modal v-model:open="docModal" :title="docModal ? `${docModal.title} · 原文` : '原文'" :footer="null" width="820px" centered :bodyStyle="{ height: '62vh', padding: '0', overflow: 'hidden' }">
      <AiDocumentView v-if="docModal" :doc="docModal" fixed-height="62vh" />
    </a-modal>
  </div>
</template>

<style scoped>
/* 上移避开贴底分页条（分页固定在右下角，高度约 56px） */
.ai-fab-root { position: fixed; right: 24px; bottom: 88px; z-index: 1000; }
.ai-fab-btn {
  display: flex; align-items: center; gap: 6px; height: 40px; padding: 0 16px;
  border: 0; border-radius: 20px; cursor: pointer; font-size: 13px;
  background: var(--brand, #2f54eb); color: #fff; box-shadow: 0 4px 16px rgba(0, 0, 0, 0.18);
  margin-left: auto;
}
.ai-fab-btn:hover { opacity: 0.92; }
.ai-fab-panel {
  position: fixed; top: 64px; right: 0; bottom: 0; left: 208px;
  display: flex; flex-direction: column; overflow: hidden;
  background: var(--panel-bg, var(--card-bg, #fff)); border-top: 1px solid var(--border-subtle, #eef0f4);
  border-left: 1px solid var(--border-subtle, #eef0f4); z-index: 999;
}
.ai-fab-head {
  display: flex; align-items: center; gap: 8px; padding: 0 24px; height: 48px; flex: 0 0 auto;
  background: var(--header-bg, #f7f8fa); border-bottom: 1px solid var(--border-subtle, #eef0f4);
  color: var(--header-text, var(--text-base, #1f2329));
}
.ai-fab-logo { font-size: 16px; color: var(--brand, #2f54eb); }
.ai-fab-title { font-size: 14px; font-weight: 500; }
.ai-fab-scope { font-size: 12px; color: var(--muted, #8a9099); }
.ai-fab-grow { flex: 1 1 auto; }
.ai-fab-new { font-size: 12px; color: var(--brand, #2f54eb); cursor: pointer; white-space: nowrap; }
.ai-fab-new.is-active { font-weight: 600; text-decoration: underline; }
.ai-fab-history {
  position: absolute; top: 48px; right: 0; width: 320px; max-width: 100%; max-height: 62%;
  display: flex; flex-direction: column; overflow: hidden; z-index: 20;
  background: var(--panel-bg, var(--card-bg, #fff)); border-left: 1px solid var(--border-subtle, #eef0f4);
  border-bottom: 1px solid var(--border-subtle, #eef0f4); box-shadow: -4px 8px 24px rgba(0, 0, 0, 0.12);
}
.ai-fab-history-head {
  display: flex; align-items: center; justify-content: space-between; padding: 10px 14px;
  font-size: 12px; font-weight: 600; color: var(--header-text, #1f2329);
  border-bottom: 1px solid var(--border-subtle, #eef0f4);
}
.ai-fab-history-head a { color: var(--brand, #2f54eb); font-weight: 400; cursor: pointer; }
.ai-fab-history-list { flex: 1 1 auto; min-height: 0; overflow-y: auto; }
.ai-fab-history-empty { padding: 20px 14px; font-size: 12px; color: var(--muted, #8a9099); text-align: center; }
.ai-fab-history-item {
  position: relative; padding: 10px 34px 10px 14px; cursor: pointer;
  border-bottom: 1px solid var(--border-subtle, #eef0f4);
}
.ai-fab-history-item:hover { background: var(--header-bg, #f7f8fa); }
.ai-fab-history-item.is-active { background: var(--border-subtle, #eef0f4); }
.ai-fab-history-title { font-size: 12px; color: var(--header-text, #1f2329); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ai-fab-history-meta { font-size: 11px; color: var(--muted, #8a9099); margin-top: 3px; }
.ai-fab-history-del {
  position: absolute; right: 8px; top: 10px; border: 0; background: transparent; cursor: pointer;
  color: var(--muted, #8a9099); font-size: 15px; line-height: 1; padding: 2px 4px;
}
.ai-fab-history-del:hover { color: #ff4d4f; }
.ai-fab-head :deep(.ant-btn) { color: var(--header-text, var(--text-base, #1f2329)); }
.ai-fab-body { flex: 1 1 auto; min-height: 0; overflow-y: auto; padding: 16px 24px; display: flex; flex-direction: column; gap: 12px; }
.ai-fab-body :deep(.ai-doc-body) { max-height: 320px; }
.ai-fab-empty { font-size: 13px; color: var(--muted, #8a9099); line-height: 1.8; padding: 24px 8px; text-align: center; }
.ai-fab-bubble {
  align-self: flex-end; max-width: 72%; padding: 9px 12px; border-radius: 8px;
  background: var(--brand, #2f54eb); color: #fff; font-size: 13px; line-height: 1.6;
}
.ai-fab-answer { max-width: 100%; align-self: stretch; text-align: left; }
.ai-fab-text { font-size: 13px; color: var(--text-base, #1f2329); line-height: 1.8; white-space: pre-wrap; }
.ai-fab-text .ai-rich-text > .ai-rich-paragraph:first-child { margin-top: 0; }
.ai-fab-text.is-error { color: #cf1322; }
.ai-fab-cites { display: flex; flex-direction: column; gap: 6px; margin-top: 8px; }
.ai-fab-cite {
  border: 1px solid var(--border-subtle, #eef0f4); border-radius: 6px; padding: 6px 8px;
  cursor: pointer; display: flex; flex-direction: column; gap: 2px;
}
.ai-fab-cite:hover { border-color: var(--brand, #2f54eb); }
.ai-fab-cite-type { font-size: 11px; color: var(--muted, #8a9099); }
.ai-fab-cite-title { font-size: 12px; color: var(--brand, #2f54eb); }
.ai-fab-records { display: grid; gap: 8px; margin-top: 10px; }
.ai-fab-record {
  border: 1px solid var(--border-subtle, #eef0f4); border-radius: 8px;
  background: var(--card-bg, var(--panel-bg, #fff)); padding: 10px;
}
.ai-fab-record-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; }
.ai-fab-record-title {
  display: inline-flex; align-items: center; gap: 6px; font-size: 12px; font-weight: 600;
  color: var(--text-base, #1f2329); word-break: break-all;
}
.ai-fab-record-head :deep(.ant-tag) { margin: 0; font-size: 10px; }
.ai-fab-record-link {
  border: 0; background: transparent; padding: 2px 0; cursor: pointer;
  font-size: 11px; color: var(--brand, #2f54eb); white-space: nowrap;
}
.ai-fab-record-link:hover { text-decoration: underline; }
.ai-fab-record-fields {
  display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 4px 12px; margin-top: 8px;
}
.ai-fab-record-field { font-size: 11px; color: var(--text-base, #1f2329); word-break: break-all; }
.ai-fab-record-field em { font-style: normal; color: var(--muted, #8a9099); margin-right: 6px; }
.ai-fab-draft {
  margin-top: 10px; border: 1px solid var(--border-subtle, #eef0f4); border-radius: 8px;
  background: var(--card-bg, var(--panel-bg, #fff)); padding: 10px;
}
.ai-fab-draft-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 8px; }
.ai-fab-draft-title { font-size: 12px; font-weight: 500; color: var(--text-base, #1f2329); }
.ai-fab-draft-head :deep(.ant-tag) { margin: 0; font-size: 10px; }
.ai-fab-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
.ai-fab-field-label { font-size: 11px; color: var(--muted, #8a9099); margin-bottom: 3px; }
.ai-fab-field-note { font-size: 10px; color: var(--muted, #8a9099); margin-top: 2px; }
.ai-fab-guards { margin: 8px 0 0; padding-left: 16px; font-size: 11px; color: var(--muted, #8a9099); line-height: 1.7; }
.ai-fab-draft-foot {
  display: flex; align-items: center; justify-content: space-between; gap: 8px;
  margin-top: 8px; padding-top: 8px; border-top: 1px solid var(--border-subtle, #eef0f4);
}
.ai-fab-hint { font-size: 11px; color: var(--muted, #8a9099); }
.ai-fab-meta { font-size: 11px; color: var(--muted, #8a9099); margin-top: 6px; }
.ai-fab-thinking {
  display: flex; align-items: center; gap: 8px; padding: 4px 0;
  font-size: 12px; color: var(--muted, #8a9099);
}
.ai-fab-spinner {
  flex: 0 0 auto; width: 14px; height: 14px; border-radius: 50%;
  border: 2px solid var(--border-subtle, #e5e7eb); border-top-color: var(--brand, #2f54eb);
  animation: ai-fab-spin 0.8s linear infinite;
}
@keyframes ai-fab-spin { to { transform: rotate(360deg); } }
.ai-fab-foot { flex: 0 0 auto; border-top: 1px solid var(--border-subtle, #eef0f4); padding: 10px 24px 14px; background: var(--panel-bg, var(--card-bg, #fff)); }
.ai-fab-quick { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 8px; }
.ai-fab-tag { cursor: pointer; margin: 0; font-size: 11px; }
.ai-fab-hint-row { display: flex; align-items: center; margin-bottom: 8px; }
.ai-fab-model-row { display: flex; align-items: center; gap: 6px; flex: 0 0 auto; height: 32px; }
.ai-fab-model-label { font-size: 12px; color: var(--muted, #8a9099); white-space: nowrap; }
.ai-fab-model { width: 150px; }
.ai-fab-input { display: flex; align-items: center; gap: 8px; }
.ai-fab-input :deep(.ant-select-selector) { height: 32px !important; display: flex; align-items: center; }
.ai-fab-input :deep(.ant-select-selection-item) { line-height: 30px !important; }
.ai-fab-input :deep(.ant-input) { flex: 1 1 auto; min-width: 0; height: 32px; }
.ai-fab-input :deep(.ant-btn) { min-width: 88px; flex: 0 0 auto; height: 32px; }
.ai-fab-cite-meta { display: flex; gap: 6px; flex-wrap: wrap; margin-bottom: 10px; }
.ai-fab-excerpt {
  border: 1px solid var(--border-subtle, #eef0f4); border-radius: 6px; padding: 10px;
  font-size: 12px; line-height: 1.8; color: var(--text-base, #1f2329); background: var(--panel-bg, var(--card-bg, #fff));
}
@media (max-width: 767px) {
  .ai-fab-root { right: 12px; bottom: 88px; }
  .ai-fab-panel { left: 0; top: 56px; }
  .ai-fab-head, .ai-fab-body, .ai-fab-foot { padding-left: 12px; padding-right: 12px; }
  .ai-fab-scope { display: none; }
  .ai-fab-fields { grid-template-columns: 1fr; }
  .ai-fab-model-label { display: none; }
  .ai-fab-model { width: 118px; }
}
</style>
