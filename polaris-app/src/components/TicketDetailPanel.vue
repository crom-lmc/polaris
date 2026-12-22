<template>
  <view class="page">
    <view v-if="loading" class="state">加载中…</view>
    <view v-else-if="!detail" class="state">工单不存在或无权查看</view>
    <template v-else>
      <view class="hero">
        <view class="hero-top">
          <text class="hero-title">{{ detail.title }}</text>
          <text class="status">{{ statusText }}</text>
        </view>
        <view class="hero-meta">
          <text v-if="detail.no">{{ detail.no }}</text>
          <text v-if="detailTime">{{ detailTime }} 提交</text>
        </view>
      </view>

      <!-- 工单信息：字段口径对齐 PC「工单信息」卡片 -->
      <view class="card">
        <view class="card-title">工单信息</view>
        <view v-for="row in infoRows" :key="row.label" class="field">
          <text class="k">{{ row.label }}</text>
          <text class="v">{{ row.value || '—' }}</text>
        </view>
      </view>

      <view v-if="descriptionHtml" class="card">
        <view class="card-title">问题描述</view>
        <rich-text class="desc-text" :nodes="descriptionHtml" />
      </view>

      <!-- 处理记录（对话）：与 PC 同口径，NOTE 为用户消息，其余为系统留痕 -->
      <view class="card">
        <view class="card-title">
          <text>处理记录（对话）</text>
          <text class="card-extra">公开记录申请人可见</text>
        </view>
        <view class="chat">
          <view v-if="!chatRows.length && !ticketAttachments.length" class="chat-empty">暂无处理记录，可在下方与对方对话</view>
          <!-- 提单附件与问题描述一样并入对话顶部，与 PC 端口径一致 -->
          <view v-if="ticketAttachments.length" class="chat-row other">
            <text class="chat-meta">发起人 · 提单附件</text>
            <view class="chat-bubble">
              <text
                v-for="f in ticketAttachments"
                :key="f.fileId || f.url || f.name"
                class="chat-attach"
                @tap="openAttachment(f)"
              >📎 {{ f.name }}</text>
            </view>
          </view>
          <block v-for="row in chatRows" :key="row.id">
            <view v-if="row.system" class="chat-system">{{ row.who }} · {{ row.time }} · {{ row.text }}</view>
            <view v-else class="chat-row" :class="row.self ? 'self' : 'other'">
              <text class="chat-meta">{{ row.who }} · {{ row.time }}</text>
              <view class="chat-bubble">
                <rich-text v-if="row.html" class="chat-text" :nodes="row.html" />
                <view v-if="row.attachments.length" class="chat-attachments">
                  <text
                    v-for="f in row.attachments"
                    :key="f.fileId || f.url || f.name"
                    class="chat-attach"
                    @tap="openAttachment(f)"
                  >📎 {{ f.name }}</text>
                </view>
              </view>
            </view>
          </block>
          <view v-if="rating" class="rating">
            <text class="rating-title">发起人评价</text>
            <text class="rating-stars">{{ ratingStars }}</text>
            <text v-if="rating.comment" class="rating-comment">{{ rating.comment }}</text>
            <text class="rating-meta">{{ rating.raterName || '发起人' }} · {{ ratingTime }}</text>
          </view>
        </view>

        <!-- 处理中：发消息 + 附件；已结束：仅展示，发起人可评价 -->
        <view v-if="canChat" class="editor">
          <RichTextEditor v-model="message" placeholder="输入处理记录或消息，可插入图片" />
          <AttachmentPicker v-model="attachments" />
          <view class="editor-actions">
            <text class="btn primary" :class="{ disabled: sending }" @tap="onSend">{{ sending ? '发送中…' : '发送记录' }}</text>
          </view>
        </view>
        <view v-else-if="canRate" class="rate-box">
          <text class="rate-label">为本次服务打分</text>
          <view class="stars">
            <text
              v-for="n in 5"
              :key="n"
              class="star"
              :class="{ onn: n <= score }"
              @tap="score = n"
            >{{ n <= score ? '★' : '☆' }}</text>
          </view>
          <textarea v-model="rateComment" class="editor-input" placeholder="评价内容（选填）" :maxlength="200" />
          <text class="btn primary rate-submit" :class="{ disabled: sending }" @tap="onRate">{{ sending ? '提交中…' : '提交评价' }}</text>
        </view>
        <view v-else class="chat-finished">工单已结束，不能再发送消息</view>
      </view>
    </template>

    <!-- 发起人处理中：确认完成（关单） -->
    <view v-if="canClose" class="footer">
      <text class="btn primary" :class="{ disabled: acting }" @tap="onClose">{{ acting ? '处理中…' : '确认完成' }}</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import RichTextEditor from '@/components/RichTextEditor.vue'
import AttachmentPicker from '@/components/AttachmentPicker.vue'
import {
  addTicketNote,
  closeTicket,
  fetchTicketDetail,
  fetchTicketLogs,
  fetchTicketAttachments,
  chatHtmlOf,
  plainTextOf,
  ticketChatSide,
  fetchCurrentAccount,
  submitTicketRating,
  displayStatus,
  type TicketAttachmentVO,
  type TicketDetailVO,
  type TicketLogVO,
  type TicketRatingVO,
} from '@/services/business-api'
import { richTextDisplayHtml, richTextHasContent, sanitizeRichText } from '@/services/rich-text'

const props = defineProps<{ id: string }>()

const loading = ref(true)
const acting = ref(false)
const sending = ref(false)
const detail = ref<TicketDetailVO | null>(null)
const logs = ref<TicketLogVO[]>([])
const myNames = ref<string[]>([])
const message = ref('')
const attachments = ref<TicketAttachmentVO[]>([])
const ticketAttachments = ref<TicketAttachmentVO[]>([])
const score = ref(5)
const rateComment = ref('')

const URGENCY: Record<string, string> = { LOW: '低', NORMAL: '普通', HIGH: '紧急' }

const statusText = computed(() => displayStatus('ticket', detail.value?.status))
const descriptionHtml = computed(() => richTextDisplayHtml(detail.value?.description))
const detailTime = computed(() => (detail.value?.createdAt || '').slice(0, 16).replace('T', ' '))
const rating = computed<TicketRatingVO | null>(() => detail.value?.rating || null)
const ratingStars = computed(() => {
  const n = Math.max(0, Math.min(5, Number(rating.value?.score || 0)))
  return '★'.repeat(n) + '☆'.repeat(5 - n)
})
const ratingTime = computed(() => (rating.value?.createdAt || '').slice(0, 16).replace('T', ' '))

/** 工单信息：与 PC 工单信息卡片同口径 */
const infoRows = computed(() => {
  const d = detail.value
  if (!d) return [] as Array<{ label: string; value: string }>
  return [
    { label: '服务事项', value: d.itemName || d.itemCode || '' },
    { label: '问题标题', value: d.title || '' },
    { label: '紧急程度', value: URGENCY[d.urgency || ''] || d.urgency || '' },
    { label: '申请人', value: d.applicantName || '' },
    { label: '所属部门', value: d.deptName || '' },
    { label: '处理人', value: d.handlerName || '' },
    { label: '提交时间', value: detailTime.value },
    { label: '最近更新', value: (d.updatedAt || '').slice(0, 16).replace('T', ' ') },
  ]
})

/** 是否仍可对话：处理中/待接单/已解决但未关闭 */
const canChat = computed(() => {
  const s = String(detail.value?.status || '')
  return s === 'WAITING' || s === 'PROCESSING' || s === 'RESOLVED'
})
/** 发起人关单：处理中/已解决（发起人确认完成） */
const canClose = computed(() => canChat.value)
/** 发起人评价：已关闭且尚未评价（后端仅允许已完成工单评价） */
const canRate = computed(() => {
  const s = String(detail.value?.status || '')
  return s === 'CLOSED' && !rating.value
})

const chatRows = computed(() => (logs.value || []).map((log) => {
  // 与 PC 一致：只有 role=SYSTEM 居中，其余按当前用户名匹配分左右（自己的靠右）
  const { system, self } = ticketChatSide(log, myNames.value)
  const who = log.operatorName || (system ? '系统' : '—')
  return {
    id: log.id,
    system,
    self,
    who,
    html: chatHtmlOf(log.note),
    text: plainTextOf(log.note),
    attachments: log.attachments || [],
    time: (log.createdAt || '').slice(5, 16).replace('T', ' '),
  }
}))

/**
 * 当前用户用于对话分边的名字集合：账号昵称 + 登录名，两者任一命中 operatorName 即视为「自己」。
 * 与 PC currentUserNames 口径对齐；拉取失败时退化为 role=APPLICANT 之外的都靠左，不阻塞详情。
 */
async function loadMyNames() {
  try {
    const me = await fetchCurrentAccount()
    myNames.value = [me.nickname, me.username].filter((n): n is string => !!n)
  } catch {
    myNames.value = []
  }
}

async function load() {
  loading.value = true
  try {
    const [d, l, files] = await Promise.all([
      fetchTicketDetail(props.id), fetchTicketLogs(props.id), fetchTicketAttachments(props.id), loadMyNames(),
    ])
    detail.value = d
    logs.value = l
    ticketAttachments.value = files
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '工单详情加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function reload() {
  try {
    const [d, l, files] = await Promise.all([
      fetchTicketDetail(props.id), fetchTicketLogs(props.id), fetchTicketAttachments(props.id),
    ])
    detail.value = d
    logs.value = l
    ticketAttachments.value = files
  } catch { /* 刷新失败不覆盖现有内容 */ }
}

// 首次进入必须主动拉取详情，否则 loading 会一直停在 true（页面卡在「加载中」）。
// 工单 id 变化时也重新加载，避免复用组件实例时展示上一个工单。
onMounted(() => { void load() })
watch(() => props.id, () => { void load() })

function openAttachment(file: TicketAttachmentVO) {
  const url = String(file.url || '')
  if (!url) return
  if (!file.fileId) {
    uni.previewImage({ urls: [url] })
    return
  }
  // #ifdef H5
  window.open(url, '_blank', 'noopener,noreferrer')
  // #endif
  // #ifndef H5
  uni.downloadFile({
    url,
    success: (res: any) => {
      if (res.statusCode !== 200) return
      uni.openDocument({ filePath: res.tempFilePath, showMenu: true })
    },
  })
  // #endif
}

async function onSend() {
  if (sending.value) return
  const html = sanitizeRichText(message.value)
  const files = attachments.value.slice()
  if (!richTextHasContent(html) && !files.length) {
    uni.showToast({ title: '请输入消息或添加附件', icon: 'none' })
    return
  }
  sending.value = true
  try {
    // 图片已在富文本正文；文档只传 file_id，读取时由后端签名，避免临时 URL 写进记录后过期。
    const fileIds = files.map((f) => f.fileId).filter(Boolean).join(',')
    await addTicketNote(props.id, html, fileIds)
    message.value = ''
    attachments.value = []
    uni.showToast({ title: '已发送', icon: 'success' })
    await reload()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '发送失败', icon: 'none' })
  } finally {
    sending.value = false
  }
}

async function onClose() {
  if (acting.value) return
  acting.value = true
  try {
    await closeTicket(props.id)
    uni.showToast({ title: '工单已确认完成', icon: 'success' })
    await reload()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '关单失败', icon: 'none' })
  } finally {
    acting.value = false
  }
}

async function onRate() {
  if (sending.value) return
  sending.value = true
  try {
    await submitTicketRating({ ticketId: props.id, score: score.value, comment: rateComment.value })
    rateComment.value = ''
    uni.showToast({ title: '评价已提交', icon: 'success' })
    await reload()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '评价失败', icon: 'none' })
  } finally {
    sending.value = false
  }
}

defineExpose({ reload })
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding-bottom: calc(140rpx + env(safe-area-inset-bottom)); }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 70vh; text-align: center; padding: 40rpx;
  font-size: 26rpx; color:var(--text-5);
}
.hero { background:var(--bg-card); padding: 28rpx; }
.hero-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 20rpx; }
.hero-title { flex: 1; font-size: 34rpx; font-weight: 600; color:var(--text-1); line-height: 1.4; }
.status { flex: 0 0 auto; font-size: 22rpx; color:var(--fg-success); background:rgba(19,168,168,0.1); padding: 6rpx 16rpx; border-radius:20rpx; }
.hero-meta { margin-top: 16rpx; display: flex; flex-direction: column; gap: 8rpx; }
.hero-meta text { font-size: 22rpx; color:var(--text-5); }
.card { background:var(--bg-card); margin-top: 20rpx; padding: 8rpx 28rpx 24rpx; }
.card-title { display: flex; align-items: center; justify-content: space-between; font-size: 28rpx; font-weight: 600; color:var(--text-1); padding: 20rpx 0; }
.card-extra { font-size: 20rpx; font-weight: 400; color:var(--text-5); }
.field { display: flex; align-items: center; gap: 20rpx; padding: 16rpx 0; border-bottom:2rpx solid var(--line); }
.field:last-child { border-bottom:none; }
.k { flex: 0 0 180rpx; font-size: 26rpx; color:var(--text-5); }
.v { flex: 1; min-width: 0; font-size: 26rpx; color:var(--text-2); text-align: right; word-break: break-all; }
.desc-text { display: block; padding: 4rpx 0 12rpx; font-size: 26rpx; color:var(--text-2); line-height: 1.6; }

.chat { display: flex; flex-direction: column; gap: 18rpx; padding: 8rpx 0 4rpx; }
.chat-empty { text-align: center; font-size: 24rpx; color:var(--text-5); padding: 40rpx 0; }
.chat-system { align-self: center; max-width: 92%; font-size: 22rpx; color:var(--text-5); text-align: center; }
.chat-row { display: flex; flex-direction: column; gap: 8rpx; max-width: 84%; }
.chat-row.self { align-self: flex-end; align-items: flex-end; }
.chat-row.other { align-self: flex-start; align-items: flex-start; }
.chat-meta { font-size: 20rpx; color:var(--text-5); }
.chat-bubble { padding: 16rpx 20rpx; border-radius:20rpx; background:var(--bg-page); }
.chat-row.self .chat-bubble { background:rgba(47,84,235,0.1); }
.chat-attachments { display: flex; flex-direction: column; gap: 8rpx; margin-top: 8rpx; }
.chat-attach { font-size: 24rpx; color: var(--primary); line-height: 1.5; }
.chat-text { font-size: 26rpx; color:var(--text-2); line-height: 1.6; word-break: break-all; }
.rating { align-self: center; width: 100%; padding: 20rpx; border:2rpx solid var(--line); border-radius:20rpx; text-align: center; }
.rating-title { display: block; font-size: 26rpx; font-weight: 600; color:var(--text-2); }
.rating-stars { display: block; margin-top: 10rpx; font-size: 34rpx; color:var(--fg-warn); }
.rating-comment { display: block; margin-top: 10rpx; font-size: 24rpx; color:var(--text-3); line-height: 1.6; }
.rating-meta { display: block; margin-top: 10rpx; font-size: 20rpx; color:var(--text-5); }

.editor { margin-top: 20rpx; padding-top: 20rpx; border-top:2rpx solid var(--line); }
.editor-input { width: 100%; box-sizing: border-box; min-height: 140rpx; padding: 16rpx; background:var(--bg-page); border-radius:12rpx; font-size: 26rpx; color:var(--text-2); }
.attach-list { margin-top: 16rpx; }
.attach-item { display: flex; align-items: center; justify-content: space-between; padding: 10rpx 16rpx; background:var(--bg-page); border-radius:10rpx; margin-bottom: 10rpx; }
.attach-name { font-size: 24rpx; color:var(--text-2); }
.attach-remove { font-size: 22rpx; color:var(--danger); }
.editor-actions { display: flex; justify-content: flex-end; gap: 16rpx; margin-top: 20rpx; }
.btn { padding: 0 32rpx; height: 88rpx; font-size: 28rpx; font-weight: 600; border-radius:var(--radius-btn); text-align: center;  display: flex; align-items: center; justify-content: center; }
.btn.primary { color:var(--on-accent); background:var(--primary); }
.btn.ghost { color:var(--primary); background:var(--bg-card); border:2rpx solid var(--primary); }
.btn.disabled { opacity: 0.6; }
.rate-box { margin-top: 20rpx; padding-top: 20rpx; border-top:2rpx solid var(--line); }
.rate-label { display: block; font-size: 26rpx; color:var(--text-2); }
.stars { display: flex; gap: 16rpx; margin: 16rpx 0; }
.star { font-size: 44rpx; color:var(--text-6); }
.star.onn { color:var(--fg-warn); }
.rate-submit { display: block; margin: 20rpx 0 0 auto; }
.chat-finished { margin-top: 20rpx; padding: 20rpx; text-align: center; font-size: 24rpx; color:var(--text-5); border:2rpx dashed var(--line); border-radius:12rpx; }
.footer { position: fixed; left: 0; right: 0; bottom: 0; z-index: 20; background:var(--bg-card); box-shadow: 0 -4rpx 16rpx rgba(0,0,0,0.06); padding: 16rpx 28rpx calc(16rpx + env(safe-area-inset-bottom)); display: flex; justify-content: flex-end; }
</style>
