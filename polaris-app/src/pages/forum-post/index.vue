<template>
  <view class="page" :class="themeClass">
    <AppNavbar :title="draftId ? '编辑草稿' : '发布内容'" />
    <view class="fp-body">
      <view v-if="loadingDraft" class="fp-state">正在恢复草稿…</view>
      <template v-else>
        <view class="fp-card">
          <view class="fp-label">所属版块</view>
          <picker v-if="boards.length" :range="boardNames" @change="onBoardChange">
            <view class="fp-picker">{{ selectedBoardName }} <text class="fp-arrow">▾</text></view>
          </picker>
          <view v-else class="fp-hint">版块加载中…</view>

          <template v-if="currentChildren.length">
            <view class="fp-label">二级栏目 <text class="fp-count">单选，可选</text></view>
            <view class="fp-column-chips">
              <text
                v-for="c in currentChildren"
                :key="c.key"
                class="fp-column-chip"
                :class="{ on: columnTag === c.name }"
                @tap="toggleColumn(c.name)"
              >{{ c.name }}</text>
            </view>
          </template>

          <view class="fp-label">标题 <text class="fp-count">{{ title.length }}/80</text></view>
          <input v-model="title" class="fp-input" maxlength="80" placeholder="用一句话概括你想分享的内容" />

          <view class="fp-label">正文内容</view>
          <view class="fp-editor">
            <RichTextEditor v-model="content" placeholder="从这里开始撰写内容…" :upload-image="uploadForumImage" />
          </view>

          <view class="fp-label">内容标签 <text class="fp-count">最多 5 个，逗号分隔</text></view>
          <input v-model="tagsInput" class="fp-input" placeholder="如：经验分享, 新人必读" />

          <view class="fp-label">附件</view>
          <view class="fp-attach-tools">
            <text class="fp-pick" @tap="pickAttachments">＋ 添加附件</text>
            <text v-if="uploading" class="fp-hint">上传中…</text>
          </view>
          <view v-for="(a, i) in attachments" :key="a.id" class="fp-attach">
            <text>📎 {{ a.originalName }}</text>
            <text class="fp-remove" @tap="removeAttach(i)">移除</text>
          </view>

          <view class="fp-label">投票（可选）</view>
          <view class="fp-poll-toggle" @tap="pollEnabled = !pollEnabled">
            <text>{{ pollEnabled ? '☑ 启用投票' : '☐ 启用投票' }}</text>
          </view>
          <view v-if="pollEnabled" class="fp-poll">
            <view class="fp-poll-mode">
              <text :class="{ on: pollMode === 'SINGLE' }" @tap="pollMode = 'SINGLE'">单选</text>
              <text :class="{ on: pollMode === 'MULTIPLE' }" @tap="pollMode = 'MULTIPLE'">多选</text>
            </view>
            <input v-for="(op, i) in pollOptions" :key="i" v-model="pollOptions[i]" class="fp-input" placeholder="选项内容" />
            <text class="fp-pick" @tap="addPollOption">＋ 添加选项</text>
          </view>
        </view>

        <view v-if="error" class="fp-error">{{ error }}</view>
        <view class="fp-actions">
          <text class="fp-btn ghost" @tap="saveDraft">{{ saving ? '保存中…' : '保存草稿' }}</text>
          <text class="fp-btn primary" @tap="submit">{{ submitting ? '发布中…' : '发布' }}</text>
        </view>
      </template>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import RichTextEditor from '@/components/RichTextEditor.vue'
import {
  fetchForumBoards, fetchForumDraft, saveForumDraft, createForumThread, publishForumDraft,
  uploadForumAttachment, forumAssetUrl, forumChildNames, forumMergeColumnTag, forumMatchColumnTag,
  type BoardVO, type ForumAttachmentVO, type ThreadSaveInput, type ForumDraftVO,
} from '@/services/forum-api'
import { pickDocuments, type PickedFile } from '@/services/file-picker'
import { richTextHasContent } from '@/services/rich-text'
import { emit, EV_FORUM_CHANGED } from '@/shared/bus'

const loadingDraft = ref(false)
const submitting = ref(false)
const saving = ref(false)
const uploading = ref(false)
const error = ref('')

const boards = ref<BoardVO[]>([])
const board = ref('')
const title = ref('')
const content = ref('')
const tagsInput = ref('')
const attachments = ref<ForumAttachmentVO[]>([])
const pollEnabled = ref(false)
const pollMode = ref<'SINGLE' | 'MULTIPLE'>('SINGLE')
const pollOptions = ref<string[]>(['', ''])
const draftId = ref('')

const boardNames = computed(() => boards.value.map((b) => b.name))
const selectedBoardName = computed(() => boards.value.find((b) => b.key === board.value)?.name || '请选择版块')
const columnTag = ref('')
/** 当前一级版块下的二级栏目（对齐 PC NewThreadView：一级=board，二级=children，单选） */
const currentChildren = computed(() => boards.value.find((b) => b.key === board.value)?.children || [])

function onBoardChange(e: { detail: { value: number } }) {
  const b = boards.value[Number(e.detail.value)]
  if (b && b.key !== board.value) {
    board.value = b.key
    columnTag.value = '' // 切换一级版块时清空二级栏目
  }
}
function toggleColumn(name: string) { columnTag.value = columnTag.value === name ? '' : name }

function tagList(): string[] {
  // 二级栏目名作为标签随帖子提交，与 PC NewThreadView 的 columnTag 口径一致
  const manual = tagsInput.value.split(/[,，]/).map((s) => s.trim().replace(/^#/, '')).filter(Boolean)
  return forumMergeColumnTag(manual, columnTag.value)
}

function buildPayload(): ThreadSaveInput {
  return {
    kind: 'topic',
    board: board.value,
    title: title.value.trim(),
    content: content.value.trim(),
    tags: tagList(),
    reward: 0,
    attachmentIds: attachments.value.map((a) => a.id),
    poll: pollEnabled.value
      ? { mode: pollMode.value, maxChoices: pollMode.value === 'SINGLE' ? 1 : Math.max(2, pollOptions.value.filter((s) => s.trim()).length), options: pollOptions.value.map((s) => s.trim()).filter(Boolean) }
      : undefined,
  }
}

function validate(): boolean {
  if (!board.value) { error.value = '请选择所属版块'; return false }
  if (!title.value.trim()) { error.value = '请输入标题'; return false }
  if (!richTextHasContent(content.value)) { error.value = '请输入正文内容'; return false }
  if (pollEnabled.value && pollOptions.value.filter((s) => s.trim()).length < 2) {
    error.value = '投票至少需要 2 个选项'; return false
  }
  error.value = ''
  return true
}

async function uploadForumImage(file: { name: string; type: string; base64: string }) {
  const a = await uploadForumAttachment(file, 'INLINE')
  return { url: forumAssetUrl(a.url), name: a.originalName }
}

async function pickAttachments() {
  if (uploading.value) return
  const files = await pickDocuments(5)
  if (!files.length) return
  uploading.value = true
  try {
    for (const file of files) {
      const a = await uploadForumAttachment(file, 'ATTACHMENT')
      attachments.value.push(a)
    }
  } catch (e) {
    error.value = (e as Error)?.message || '附件上传失败'
  } finally {
    uploading.value = false
  }
}
function removeAttach(i: number) { attachments.value.splice(i, 1) }
function addPollOption() { pollOptions.value.push('') }

function applyDraft(d: ForumDraftVO) {
  title.value = d.title || ''
  content.value = d.content || ''
  board.value = d.board || ''
  const allTags = d.tags || []
  // 草稿的二级栏目以标签形式保存，从当前版块的 children 里反查并回填
  const matched = forumMatchColumnTag(allTags, forumChildNames(boards.value, board.value))
  columnTag.value = matched.columnTag
  tagsInput.value = matched.tags.join(', ')
  attachments.value = d.attachments || []
  if (d.pollConfig) {
    pollEnabled.value = true
    pollMode.value = d.pollConfig.mode
    pollOptions.value = d.pollConfig.options?.length ? [...d.pollConfig.options] : ['', '']
  }
}

async function saveDraft() {
  if (saving.value) return
  if (!title.value.trim() && !richTextHasContent(content.value)) {
    error.value = '请至少填写标题或正文再保存草稿'; return
  }
  saving.value = true
  try {
    const saved = await saveForumDraft(buildPayload(), draftId.value || undefined)
    draftId.value = saved.id
    uni.showToast({ title: '草稿已保存', icon: 'success' })
    emit(EV_FORUM_CHANGED, draftId.value)
  } catch (e) {
    error.value = (e as Error)?.message || '草稿保存失败'
  } finally {
    saving.value = false
  }
}

async function submit() {
  if (submitting.value || !validate()) return
  submitting.value = true
  try {
    if (draftId.value) {
      await saveForumDraft(buildPayload(), draftId.value)
      await publishForumDraft(draftId.value)
    } else {
      await createForumThread(buildPayload())
    }
    uni.showToast({ title: '发布成功', icon: 'success' })
    emit(EV_FORUM_CHANGED, '')
    setTimeout(() => uni.navigateBack(), 600)
  } catch (e) {
    error.value = (e as Error)?.message || '发布失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

onLoad(async (options) => {
  const id = String(options?.draftId || '')
  try {
    boards.value = await fetchForumBoards()
    if (boards.value.length) board.value = boards.value[0].key
  } catch { boards.value = [] }
  if (id) {
    draftId.value = id
    loadingDraft.value = true
    try {
      applyDraft(await fetchForumDraft(id))
    } catch (e) {
      error.value = (e as Error)?.message || '草稿加载失败'
    } finally {
      loadingDraft.value = false
    }
  }
})

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { min-height:100vh; background:var(--bg-page); }
.fp-body { padding:16rpx 24rpx 60rpx; }
.fp-card { background:var(--bg-card); border:1rpx solid var(--line); border-radius:var(--radius-card); padding:28rpx; box-shadow:var(--card-shadow); }
.fp-state { text-align:center; padding:80rpx 0; color:var(--text-3); font-size:26rpx; }
.fp-label { font-size:26rpx; font-weight:600; color:var(--text-1); margin:28rpx 0 14rpx; padding-left:16rpx; position:relative; }
.fp-label::before { content:''; position:absolute; left:0; top:6rpx; bottom:6rpx; width:6rpx; border-radius:3rpx; background:var(--primary); }
.fp-label:first-child { margin-top:0; }
.fp-count { font-size:22rpx; font-weight:400; color:var(--text-5); float:right; }
.fp-picker, .fp-input { width:100%; box-sizing:border-box; height:78rpx; line-height:78rpx; padding:0 22rpx; background:var(--bg-soft); border-radius:20rpx; font-size:26rpx; color:var(--text-1); border:1rpx solid var(--line); }
.fp-arrow { float:right; color:var(--text-5); }
.fp-column-chips { display:flex; flex-wrap:wrap; gap:14rpx; }
.fp-column-chip { padding:10rpx 26rpx; border-radius:28rpx; font-size:24rpx; color:var(--text-2); background:var(--bg-soft); border:1rpx solid var(--line); }
.fp-column-chip.on { color:var(--on-accent); border-color:var(--primary); background:var(--primary); font-weight:600; box-shadow:0 4rpx 12rpx rgba(47,84,235,.22); }
.fp-editor { border:1rpx solid var(--line); border-radius:20rpx; overflow:hidden; }
.fp-hint { font-size:22rpx; color:var(--text-5); padding:12rpx 0; }
.fp-attach-tools { display:flex; align-items:center; gap:16rpx; }
.fp-pick { font-size:26rpx; color:var(--primary); background:var(--tint-brand); padding:12rpx 26rpx; border-radius:20rpx; font-weight:500; }
.fp-attach { display:flex; align-items:center; padding:16rpx 18rpx; font-size:24rpx; color:var(--text-2); background:var(--bg-soft); border-radius:12rpx; margin-top:10rpx; }
.fp-remove { margin-left:auto; color:var(--danger); }
.fp-poll-toggle { font-size:26rpx; color:var(--text-1); padding:18rpx 22rpx; background:var(--bg-soft); border-radius:20rpx; border:1rpx solid var(--line); }
.fp-poll { margin-top:16rpx; }
.fp-poll-mode { display:flex; gap:12rpx; margin-bottom:14rpx; }
.fp-poll-mode text { font-size:24rpx; color:var(--text-3); padding:10rpx 24rpx; border-radius:24rpx; background:var(--bg-soft); border:1rpx solid var(--line); }
.fp-poll-mode text.on { color:var(--on-accent); background:var(--primary); border-color:var(--primary); font-weight:600; }
.fp-poll .fp-input { margin-bottom:12rpx; }
.fp-error { color:var(--danger); font-size:24rpx; margin-top:20rpx; }
.fp-actions { display:flex; gap:20rpx; margin-top:32rpx; }
.fp-btn { flex:1; text-align:center; padding:24rpx 0; border-radius:20rpx; font-size:28rpx; font-weight:600; }
.fp-btn.primary { background:var(--primary); color:var(--on-accent); box-shadow:0 8rpx 20rpx rgba(47,84,235,.28); }
.fp-btn.ghost { background:var(--bg-card); color:var(--text-2); border:1rpx solid var(--line); }
</style>
