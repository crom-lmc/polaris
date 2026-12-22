<template>
  <view class="page" :class="themeClass">
    <AppNavbar :title="thread?.title ? '帖子详情' : '帖子详情'" />
    <view class="fd-body">
      <view v-if="loading" class="fd-state">正在加载内容…</view>
      <view v-else-if="error" class="fd-state error">
        <text>{{ error }}</text>
        <text class="fd-retry" @tap="load">点击重试</text>
      </view>
      <template v-else-if="thread">
        <view class="fd-card">
          <view class="fd-labels">
            <text v-if="thread.solved" class="fd-flag solved">已解决</text>
            <text v-if="thread.reward" class="fd-flag reward">悬赏 {{ thread.reward }}</text>
          </view>
          <view class="fd-title">{{ thread.title }}</view>
          <view class="fd-author" @tap="openMember(thread.authorAccountId)">
            <AppAvatar class="fd-avatar" :avatar-url="forumAvatar(thread)" :seed="thread.authorAccountId || thread.author?.accountId || thread.author?.name || ''" :size="68" />
            <view class="fd-author-meta">
              <text class="fd-author-name">{{ thread.author?.name || '匿名' }}</text>
              <text class="fd-author-sub">{{ thread.author?.title || '社区成员' }} · {{ forumTime(thread.createdAt) }}</text>
            </view>
          </view>
          <view class="fd-stats">👁 {{ thread.views || 0 }} 阅读 · 💬 {{ thread.replies || 0 }} 评论</view>

          <view v-if="html" class="fd-content"><rich-text :nodes="html" /></view>
          <view v-else class="fd-state small">（该帖子暂无正文）</view>

          <view v-if="thread.attachments?.length" class="fd-section">
            <text class="fd-section-head">附件（{{ thread.attachments.length }}）</text>
            <view v-for="a in thread.attachments" :key="a.id" class="fd-attach" @tap="openAttach(a)">
              <text>📎 {{ a.originalName }}</text>
              <text class="fd-attach-size">{{ forumFileSize(a.size) }}</text>
            </view>
          </view>

          <!-- 投票 -->
          <view v-if="thread.poll" class="fd-section">
            <text class="fd-section-head">投票 · {{ thread.poll.mode === 'SINGLE' ? '单选' : `多选（最多 ${thread.poll.maxChoices} 项）` }} · {{ thread.poll.totalVotes }} 票</text>
            <view v-for="opt in thread.poll.options" :key="opt.id" class="fd-poll-opt" @tap="pickOption(opt.id)">
              <text class="fd-poll-check">{{ selectedOptionIds.includes(opt.id) ? '☑' : '☐' }} {{ opt.text }}</text>
              <text class="fd-poll-votes">{{ opt.votes }} 票</text>
              <view class="fd-poll-bar"><view class="fd-poll-bar-in" :style="{ width: votePercent(opt.votes, thread.poll.totalVotes) + '%' }" /></view>
            </view>
            <view class="fd-poll-foot">
              <text v-if="thread.poll.voted" class="fd-muted">你已参与投票</text>
              <text v-else class="fd-btn primary" @tap="submitVote">{{ voting ? '提交中…' : '提交投票' }}</text>
            </view>
          </view>

          <view v-if="thread.tags?.length" class="fd-tags">
            <text v-for="t in thread.tags" :key="t" class="fd-tag"># {{ t }}</text>
          </view>

          <view class="fd-actions">
            <text :class="['fd-act', { on: thread.liked }]" @tap="likeThread">👍 {{ thread.liked ? '已赞' : '点赞' }} {{ thread.likes || 0 }}</text>
            <text :class="['fd-act', { on: thread.favorited }]" @tap="toggleFav">⭐ {{ thread.favorited ? '已收藏' : '收藏' }}</text>
            <text class="fd-act" @tap="share">🔗 分享</text>
            <text class="fd-act" @tap="openReport('thread', thread.id)">🚩 举报</text>
          </view>
        </view>

        <!-- 评论 -->
        <view class="fd-card comments">
          <text class="fd-comments-head">全部评论（{{ thread.replies || 0 }}）</text>
          <view class="fd-composer">
            <view class="fd-composer-editor">
              <RichTextEditor
                v-model="commentContent"
                placeholder="分享你的观点，可插入图片…"
                :upload-image="uploadForumImage"
              />
            </view>
            <text class="fd-btn primary block" @tap="submitComment">{{ commenting ? '发布中…' : '发布评论' }}</text>
          </view>

          <view v-if="!comments.length" class="fd-state small">还没有评论，来发第一条吧</view>
          <view v-for="c in comments" :key="c.id" class="fd-comment">
            <view class="fd-comment-row" @tap="openMember(c.authorAccountId)">
              <AppAvatar class="fd-avatar" :avatar-url="forumAvatar(c)" :seed="c.authorAccountId || c.author?.accountId || c.author?.name || ''" :size="56" />
              <view class="fd-comment-meta">
                <text class="fd-author-name">{{ c.author?.name || '匿名' }}</text>
                <text class="fd-author-sub">{{ forumTime(c.createdAt || c.time) }}</text>
              </view>
            </view>
            <view class="fd-comment-body"><rich-text :nodes="commentHtml(c.content)" /></view>
            <view class="fd-comment-acts">
              <text :class="['fd-act sm', { on: c.liked }]" @tap="likeComment(c)">👍 {{ c.likes || 0 }}</text>
              <text class="fd-act sm" @tap="openReply(c)">回复</text>
              <text class="fd-act sm" @tap="openReport('comment', c.id)">举报</text>
            </view>
            <!-- 回复输入 -->
            <view v-if="replyingTo?.id === c.id" class="fd-reply-box">
              <input v-model="replyContent" class="fd-reply-input" placeholder="写下你的回复…" />
              <text class="fd-btn primary" @tap="submitReply">{{ replying ? '发送中…' : '发送' }}</text>
              <text class="fd-btn ghost" @tap="replyingTo = null">取消</text>
            </view>
            <view v-if="c.replies?.length" class="fd-replies">
              <view v-for="r in c.replies" :key="r.id" class="fd-reply">
                <text class="fd-reply-author">{{ r.author?.name || '匿名' }}：</text>
                <rich-text class="fd-reply-text" :nodes="commentHtml(r.content)" />
              </view>
            </view>
          </view>
        </view>
      </template>
    </view>

    <!-- 举报弹层 -->
    <view v-if="reportTarget" class="fd-mask" @tap.self="closeReport">
      <view class="fd-dialog">
        <view class="fd-dialog-head">举报{{ reportTarget.targetType === 'thread' ? '帖子' : '评论' }}</view>
        <view v-if="reportSuccess" class="fd-dialog-body">
          <text>举报已提交，社区管理人员会尽快核实。内容不会自动隐藏。</text>
          <text class="fd-btn primary block" @tap="closeReport">完成</text>
        </view>
        <view v-else class="fd-dialog-body">
          <view class="fd-field-label">举报原因</view>
          <picker :range="reportReasons" @change="onReasonChange">
            <view class="fd-picker">{{ reportReason || '请选择举报原因' }}</view>
          </picker>
          <view class="fd-field-label">补充说明（选填）</view>
          <textarea v-model="reportDetail" class="fd-textarea" maxlength="1000" placeholder="请描述需要核实的情况…" />
          <text class="fd-btn primary block" @tap="submitReport">{{ reporting ? '提交中…' : '提交举报' }}</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onLoad, onPullDownRefresh } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import AppAvatar from '@/components/AppAvatar.vue'
import RichTextEditor from '@/components/RichTextEditor.vue'
import {
  fetchForumThread, fetchForumComments, toggleForumLike, favoriteForumThread, unfavoriteForumThread,
  createForumComment, voteForumPoll, reportForumTarget, uploadForumAttachment,
  forumContentHtml, forumAssetUrl, forumAvatar, forumFileSize, forumTime,
  type ThreadVO, type ForumCommentVO, type ForumAttachmentVO,
} from '@/services/forum-api'

const loading = ref(true)
const error = ref('')
const thread = ref<ThreadVO | null>(null)
const comments = ref<ForumCommentVO[]>([])
const commentContent = ref('')
const commenting = ref(false)
const replyingTo = ref<ForumCommentVO | null>(null)
const replyContent = ref('')
const replying = ref(false)
const liking = ref(false)
const favoriting = ref(false)
const voting = ref(false)
const reportSuccess = ref(false)
const selectedOptionIds = ref<string[]>([])
const id = ref('')

const reportTarget = ref<{ targetType: 'thread' | 'comment'; targetId: string } | null>(null)
const reportReason = ref('')
const reportDetail = ref('')
const reportReasons = ['垃圾广告', '违法违规', '人身攻击', '不实信息', '其他']
const reporting = ref(false)

const html = computed(() => forumContentHtml(thread.value?.content || thread.value?.excerpt))
const commentHtml = (content?: string) => forumContentHtml(content)

function uploadForumImage(file: { name: string; type: string; base64: string }) {
  return uploadForumAttachment(file, 'INLINE').then((a) => ({ url: forumAssetUrl(a.url), name: a.originalName || file.name }))
}

async function load() {
  const tid = id.value
  loading.value = true
  error.value = ''
  try {
    const [detail, cs] = await Promise.all([
      fetchForumThread(tid),
      fetchForumComments(tid),
    ])
    thread.value = detail
    comments.value = cs || []
    selectedOptionIds.value = [...(detail.poll?.selectedOptionIds || [])]
  } catch (e) {
    error.value = (e as Error)?.message || '内容加载失败'
  } finally {
    loading.value = false
  }
}

function votePercent(votes: number, total: number): string {
  if (!total) return '0'
  return String(Math.round((votes / total) * 100))
}
function pickOption(id: string) {
  if (thread.value?.poll?.voted || voting.value) return
  const poll = thread.value!.poll!
  if (poll.mode === 'SINGLE') {
    selectedOptionIds.value = [id]
  } else {
    const set = new Set(selectedOptionIds.value)
    if (set.has(id)) set.delete(id)
    else if (set.size < poll.maxChoices) set.add(id)
    else { uni.showToast({ title: `最多选 ${poll.maxChoices} 项`, icon: 'none' }); return }
    selectedOptionIds.value = [...set]
  }
}
async function submitVote() {
  if (!thread.value || !selectedOptionIds.value.length || voting.value) return
  voting.value = true
  try {
    const updated = await voteForumPoll(thread.value.id, selectedOptionIds.value)
    thread.value = updated
    uni.showToast({ title: '投票成功', icon: 'success' })
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '投票失败', icon: 'none' })
  } finally {
    voting.value = false
  }
}

async function likeThread() {
  if (!thread.value || liking.value) return
  liking.value = true
  try {
    const r = await toggleForumLike('thread', thread.value.id)
    thread.value.liked = r.liked
    thread.value.likes = r.likes
  } finally { liking.value = false }
}
async function toggleFav() {
  if (!thread.value || favoriting.value) return
  favoriting.value = true
  try {
    if (thread.value.favorited) await unfavoriteForumThread(thread.value.id)
    else await favoriteForumThread(thread.value.id)
    thread.value.favorited = !thread.value.favorited
    uni.showToast({ title: thread.value.favorited ? '已收藏' : '已取消', icon: 'none' })
  } finally { favoriting.value = false }
}
function share() {
  const title = thread.value?.title || '社区帖子'
  uni.setClipboardData({ data: title, success: () => uni.showToast({ title: '标题已复制，可分享给同事', icon: 'none' }) })
}

async function submitComment() {
  if (!thread.value || commenting.value) return
  const content = commentContent.value.trim()
  if (!content) { uni.showToast({ title: '请输入评论内容', icon: 'none' }); return }
  commenting.value = true
  try {
    await createForumComment(thread.value.id, content)
    commentContent.value = ''
    uni.showToast({ title: '已发布', icon: 'success' })
    await load()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '发布失败', icon: 'none' })
  } finally { commenting.value = false }
}
function openReply(c: ForumCommentVO) {
  replyingTo.value = c
  replyContent.value = ''
}
async function submitReply() {
  if (!thread.value || !replyingTo.value || replying.value) return
  const content = replyContent.value.trim()
  if (!content) { uni.showToast({ title: '请输入回复内容', icon: 'none' }); return }
  replying.value = true
  try {
    await createForumComment(thread.value.id, content, replyingTo.value.id)
    replyingTo.value = null
    replyContent.value = ''
    uni.showToast({ title: '已回复', icon: 'success' })
    await load()
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '回复失败', icon: 'none' })
  } finally { replying.value = false }
}
async function likeComment(c: ForumCommentVO) {
  try {
    const r = await toggleForumLike('comment', c.id)
    c.liked = r.liked
    c.likes = r.likes
  } catch { /* 忽略 */ }
}

function openAttach(a: ForumAttachmentVO) {
  const url = forumAssetUrl(a.url)
  // 图片直接用预览；文档复制直链（App 内 webview 不支持任意格式在线预览）
  if (/\.(png|jpe?g|gif|webp|bmp)$/i.test(a.originalName || a.mimeType || '')) {
    uni.previewImage({ urls: [url] })
    return
  }
  uni.setClipboardData({ data: url, success: () => uni.showToast({ title: '附件链接已复制，可在浏览器打开', icon: 'none' }) })
}
function openMember(accountId?: string) {
  if (!accountId) return
  uni.navigateTo({ url: `/pages/forum-member/index?accountId=${encodeURIComponent(accountId)}` })
}
function openReport(targetType: 'thread' | 'comment', targetId: string) {
  reportTarget.value = { targetType, targetId }
  reportReason.value = ''
  reportDetail.value = ''
  reportSuccess.value = false
}
function closeReport() { reportTarget.value = null }
function onReasonChange(e: { detail: { value: number } }) {
  reportReason.value = reportReasons[Number(e.detail.value)] || ''
}
async function submitReport() {
  if (!reportTarget.value || !reportReason.value || reporting.value) return
  reporting.value = true
  try {
    await reportForumTarget({
      ...reportTarget.value,
      reason: reportReason.value,
      detail: reportDetail.value.trim(),
    })
    reportSuccess.value = true
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '提交失败', icon: 'none' })
  } finally { reporting.value = false }
}

onLoad((options) => {
  id.value = String(options?.id || '')
  if (!id.value) { error.value = '内容编号不正确'; loading.value = false; return }
  void load()
})

onPullDownRefresh(async () => {
  try { await load() } finally { uni.stopPullDownRefresh() }
})

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { min-height:100vh; background:var(--bg-page); }
.fd-body { padding:16rpx 24rpx 60rpx; }
.fd-state { text-align:center; padding:80rpx 0; color:var(--text-3); font-size:26rpx; }
.fd-state.small { padding:36rpx 0; font-size:24rpx; }
.fd-state.error { color:var(--danger); }
.fd-retry { display:block; color:var(--primary); margin-top:16rpx; }
.fd-card { background:var(--bg-card); border:1rpx solid var(--line); border-radius:var(--radius-card); padding:28rpx; margin-bottom:20rpx; box-shadow:var(--card-shadow); }
.fd-labels { display:flex; gap:12rpx; }
.fd-flag { font-size:20rpx; padding:5rpx 14rpx; border-radius:8rpx; font-weight:500; }
.fd-flag.solved { background:var(--tint-success); color:var(--success); }
.fd-flag.reward { background:var(--tint-warn); color:var(--warning); }
.fd-title { font-size:34rpx; font-weight:700; color:var(--text-1); line-height:1.45; margin-top:16rpx; }
.fd-author { display:flex; align-items:center; gap:16rpx; margin-top:24rpx; padding-bottom:20rpx; border-bottom:1rpx solid var(--line); }
.fd-avatar { border-radius:50%; overflow:hidden; }
.fd-author-meta { display:flex; flex-direction:column; }
.fd-author-name { font-size:28rpx; color:var(--text-1); font-weight:600; }
.fd-author-sub { font-size:22rpx; color:var(--text-5); margin-top:4rpx; }
.fd-stats { font-size:22rpx; color:var(--text-3); margin-top:16rpx; }
.fd-content { margin-top:22rpx; font-size:28rpx; color:var(--text-1); line-height:1.85; }
.fd-section { margin-top:28rpx; border-top:1rpx solid var(--line); padding-top:24rpx; }
.fd-section-head { font-size:26rpx; font-weight:600; color:var(--text-1); padding-left:16rpx; position:relative; }
.fd-section-head::before { content:''; position:absolute; left:0; top:5rpx; bottom:5rpx; width:6rpx; border-radius:3rpx; background:var(--primary); }
.fd-attach { display:flex; align-items:center; padding:18rpx; border-radius:12rpx; background:var(--bg-soft); margin-top:12rpx; font-size:26rpx; color:var(--primary); }
.fd-attach-size { margin-left:auto; color:var(--text-5); font-size:22rpx; }
.fd-poll-opt { position:relative; padding:18rpx 20rpx; margin-top:12rpx; background:var(--bg-soft); border:1rpx solid var(--line); border-radius:12rpx; overflow:hidden; }
.fd-poll-check { font-size:26rpx; color:var(--text-1); }
.fd-poll-votes { font-size:22rpx; color:var(--text-3); float:right; }
.fd-poll-bar { height:8rpx; background:var(--line); border-radius:4rpx; margin-top:12rpx; }
.fd-poll-bar-in { height:100%; background:linear-gradient(90deg,var(--primary),#7a8cff); border-radius:4rpx; }
.fd-poll-foot { margin-top:16rpx; }
.fd-muted { font-size:22rpx; color:var(--text-5); }
.fd-tags { display:flex; flex-wrap:wrap; gap:12rpx; margin-top:22rpx; }
.fd-tag { font-size:22rpx; color:var(--primary); background:var(--tint-brand); padding:6rpx 18rpx; border-radius:20rpx; }
.fd-actions { display:flex; gap:16rpx; margin-top:24rpx; padding-top:22rpx; border-top:1rpx solid var(--line); }
.fd-act { font-size:24rpx; color:var(--text-2); padding:12rpx 26rpx; border-radius:24rpx; background:var(--bg-soft); border:1rpx solid var(--line); }
.fd-act.on { color:var(--primary); background:var(--tint-brand); border-color:var(--line-brand); font-weight:600; }
.fd-act.sm { font-size:22rpx; }
.fd-comments-head { font-size:28rpx; font-weight:700; color:var(--text-1); margin:28rpx 0 16rpx; padding-left:16rpx; position:relative; }
.fd-comments-head::before { content:''; position:absolute; left:0; top:6rpx; bottom:6rpx; width:6rpx; border-radius:3rpx; background:var(--primary); }
.fd-composer { margin-top:16rpx; }
.fd-composer-editor { border:1rpx solid var(--line); border-radius:20rpx; overflow:hidden; }
.fd-btn { font-size:24rpx; padding:14rpx 28rpx; border-radius:20rpx; display:inline-block; font-weight:500; }
.fd-btn.primary { background:var(--primary); color:#fff; }
.fd-btn.ghost { background:var(--bg-soft); color:var(--text-2); border:1rpx solid var(--line); }
.fd-btn.block { display:block; text-align:center; margin-top:16rpx; }
.fd-comment { padding:24rpx 0; border-bottom:1rpx solid var(--line); }
.fd-comment:last-child { border-bottom:none; }
.fd-comment-row { display:flex; align-items:center; gap:12rpx; }
.fd-comment-meta { display:flex; flex-direction:column; }
.fd-comment-body { font-size:26rpx; color:var(--text-1); line-height:1.7; margin-top:14rpx; }
.fd-comment-acts { display:flex; gap:24rpx; margin-top:14rpx; }
.fd-reply-box { display:flex; gap:12rpx; align-items:center; margin-top:16rpx; }
.fd-reply-input { flex:1; height:68rpx; background:var(--bg-soft); border-radius:20rpx; padding:0 20rpx; font-size:24rpx; color:var(--text-1); border:1rpx solid var(--line); }
.fd-replies { background:var(--bg-soft); border-radius:12rpx; padding:16rpx 20rpx; margin-top:14rpx; }
.fd-reply { font-size:24rpx; line-height:1.6; color:var(--text-2); padding:6rpx 0; }
.fd-reply-author { color:var(--primary); }
.fd-mask { position:fixed; inset:0; background:rgba(0,0,0,.5); z-index:200; display:flex; align-items:center; justify-content:center; }
.fd-dialog { width:600rpx; background:var(--bg-card); border-radius:24rpx; overflow:hidden; }
.fd-dialog-head { font-size:28rpx; font-weight:600; padding:30rpx; border-bottom:1rpx solid var(--line); text-align:center; }
.fd-dialog-body { padding:28rpx; font-size:26rpx; color:var(--text-2); }
.fd-field-label { font-size:24rpx; color:var(--text-3); margin:16rpx 0 8rpx; }
.fd-picker { padding:20rpx; background:var(--bg-soft); border-radius:12rpx; color:var(--text-1); }
.fd-textarea { width:100%; height:160rpx; padding:18rpx; box-sizing:border-box; background:var(--bg-soft); border-radius:12rpx; font-size:24rpx; color:var(--text-1); border:1rpx solid var(--line); }
</style>
