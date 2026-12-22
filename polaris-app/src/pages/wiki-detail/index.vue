<template>
  <view class="page" :class="themeClass">
    <AppNavbar :title="article?.title || '知识详情'" />
    <view v-if="loading" class="wk-state">正在加载正文…</view>
    <view v-else-if="error" class="wk-state error">
      <text>{{ error }}</text>
      <text class="wk-retry" @tap="load">点击重试</text>
    </view>
    <template v-else-if="article">
      <view class="wk-hero">
        <text class="wk-article-title">{{ article.title }}</text>
        <view class="wk-tag-row">
          <text class="wk-tag">{{ categoryText }}</text>
          <text v-if="article.spaceName" class="wk-tag muted">{{ article.spaceName }}</text>
        </view>
      </view>

      <view class="wk-meta">
        <text>作者：{{ article.authorName || '-' }}</text>
        <text>更新：{{ shortTime(article.updatedAt) }}</text>
        <text>浏览：{{ article.viewCount || 0 }}</text>
      </view>

      <view v-if="plainSummary" class="wk-summary">{{ plainSummary }}</view>

      <!-- 富文本 / Markdown 正文 -->
      <view v-if="html" class="wk-content">
        <rich-text :nodes="html" />
      </view>
      <!-- 文件类正文：展示附件信息，App 不内嵌 iframe -->
      <view v-else-if="isFile" class="wk-file">
        <text class="wk-file-title">{{ article.title }}.{{ fileExt }}</text>
        <text class="wk-file-tip">该知识为 {{ contentTypeText }} 文档，可在下方附件中打开查看。</text>
      </view>
      <view v-else class="wk-state small">暂无可展示的正文</view>

      <view v-if="attachments.length" class="wk-attach">
        <text class="wk-attach-head">附件（{{ attachments.length }}）</text>
        <view v-for="a in attachments" :key="a.fileId" class="wk-attach-item" @tap="openAttachment(a)">
          <text class="wk-attach-name">📎 {{ a.name }}</text>
          <text class="wk-attach-arrow">↗</text>
        </view>
      </view>
    </template>

    <!-- 底部操作栏：收藏 / 点赞 -->
    <view v-if="article" class="wk-footer">
      <text class="wk-act" :class="{ on: favored }" @tap="doFavorite">
        {{ favored ? '★ 已收藏' : '☆ 收藏' }}
      </text>
      <text class="wk-act" :class="{ on: liked }" @tap="doLike">
        {{ liked ? '👍 已点赞' : '👍 点赞' }}
      </text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import {
  fetchWikiArticle, fetchWikiInteraction, loadWikiCategories,
  toggleWikiFavorite, toggleWikiLike, wikiCategoryText,
  type WikiArticle, type DictOption,
} from '@/services/business-api'
import { isWikiFileType, wikiContentHtml, wikiPlainText } from '@/services/wiki-content'
import { emit, EV_WIKI_CHANGED } from '@/shared/bus'

const loading = ref(false)
const error = ref('')
const article = ref<WikiArticle | null>(null)
const favored = ref(false)
const liked = ref(false)
const busy = ref<'favorite' | 'like' | ''>('')
const categories = ref<DictOption[]>([])

const id = ref('')

const html = computed(() => article.value ? wikiContentHtml(article.value.content, article.value.contentType) : '')
const plainSummary = computed(() => wikiPlainText(article.value?.summary))
const isFile = computed(() => isWikiFileType(article.value?.contentType))
const attachments = computed(() => article.value?.attachments || [])
const categoryText = computed(() => wikiCategoryText(article.value?.category, categories.value))
const fileExt = computed(() => (article.value?.contentType || 'file').toLowerCase())
const contentTypeText = computed(() => ({
  RICH_TEXT: '富文本', MARKDOWN: 'Markdown', PDF: 'PDF', EXCEL: 'Excel', PPT: 'PPT', WORD: 'Word',
}[article.value?.contentType || ''] || article.value?.contentType || '文件'))

function shortTime(v?: string): string {
  return (v || '').replace('T', ' ').slice(0, 16)
}

async function load() {
  if (!id.value) return
  loading.value = true
  error.value = ''
  article.value = null
  try {
    const [a, state] = await Promise.all([
      fetchWikiArticle(id.value),
      fetchWikiInteraction(id.value).catch(() => ({ favorite: false, like: false })),
    ])
    article.value = a
    favored.value = !!state.favorite
    liked.value = !!state.like
    if (a?.title) uni.setNavigationBarTitle({ title: a.title })
  } catch (e) {
    error.value = (e as Error)?.message || '读取知识详情失败'
  } finally {
    loading.value = false
  }
}

onLoad((options) => {
  id.value = String((options?.id as string) || '')
  void loadWikiCategories().then((list) => { categories.value = list })
  void load()
})

async function doFavorite() {
  if (busy.value || !article.value) return
  busy.value = 'favorite'
  try {
    const active = await toggleWikiFavorite(article.value.id)
    favored.value = active
    article.value.favoriteCount = Math.max(0, Number(article.value.favoriteCount || 0) + (active ? 1 : -1))
    uni.showToast({ title: active ? '已收藏' : '已取消收藏', icon: 'success' })
    emit(EV_WIKI_CHANGED, article.value.id)
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '操作失败', icon: 'none' })
  } finally {
    busy.value = ''
  }
}

async function doLike() {
  if (busy.value || !article.value) return
  busy.value = 'like'
  try {
    const active = await toggleWikiLike(article.value.id)
    liked.value = active
    article.value.likeCount = Math.max(0, Number(article.value.likeCount || 0) + (active ? 1 : -1))
    uni.showToast({ title: active ? '已点赞' : '已取消点赞', icon: 'success' })
    emit(EV_WIKI_CHANGED, article.value.id)
  } catch (e) {
    uni.showToast({ title: (e as Error)?.message || '操作失败', icon: 'none' })
  } finally {
    busy.value = ''
  }
}

function openAttachment(a: { name: string; url: string }) {
  if (!a?.url) return
  // #ifdef APP-PLUS
  if (plus?.runtime?.openURL) {
    plus.runtime.openURL(a.url)
    return
  }
  // #endif
  // #ifndef APP-PLUS
  globalThis.open?.(a.url, '_blank')
  // #endif
}

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background:var(--bg-page); padding: 0 32rpx calc(120rpx + env(safe-area-inset-bottom)); }
.wk-hero { padding: 32rpx 0 16rpx; }
.wk-article-title { font-size: 44rpx; font-weight: 700; color:var(--text-1); line-height: 1.5; }
.wk-tag-row { display: flex; flex-wrap: wrap; gap: 14rpx; margin-top: 16rpx; }
.wk-tag { font-size: 22rpx; color:var(--primary); background:var(--tint-brand); padding: 6rpx 18rpx; border-radius:20rpx; }
.wk-tag.muted { color:var(--text-4); background:var(--bg-soft); }
.wk-meta { display: flex; flex-wrap: wrap; gap: 24rpx; padding: 16rpx 0; border-bottom:2rpx solid var(--line); font-size: 22rpx; color:var(--text-5); }
.wk-summary { margin-top: 20rpx; padding: 20rpx 24rpx; background:var(--bg-soft); border-radius:20rpx; font-size: 26rpx; color:var(--text-3); line-height: 1.7; }
.wk-content { margin-top: 24rpx; font-size: 28rpx; color:var(--text-2); line-height: 1.85; word-break: break-all; }
.wk-file { margin-top: 24rpx; padding: 28rpx; background:var(--bg-soft); border-radius:20rpx; }
.wk-file-title { display: block; font-size: 28rpx; font-weight: 600; color:var(--text-1); }
.wk-file-tip { display: block; margin-top: 12rpx; font-size: 24rpx; color:var(--text-4); line-height: 1.6; }
.wk-attach { margin-top: 32rpx; }
.wk-attach-head { display: block; font-size: 26rpx; color:var(--text-3); margin-bottom: 12rpx; }
.wk-attach-item { display: flex; align-items: center; gap: 14rpx; padding: 20rpx 24rpx; background:var(--bg-card); border-radius:12rpx; margin-bottom: 12rpx; }
.wk-attach-name { flex: 1; font-size: 26rpx; color:var(--primary); }
.wk-attach-arrow { font-size: 26rpx; color:var(--text-5); }
.wk-state { display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 60vh; color:var(--text-5); font-size: 26rpx; }
.wk-state.small { min-height: 120rpx; }
.wk-state.error { color:var(--danger); }
.wk-retry { margin-top: 16rpx; color:var(--primary); }
.wk-footer {
  position: fixed; left: 0; right: 0; bottom: 0; display: flex; gap: 18rpx;
  padding: 16rpx 32rpx calc(16rpx + env(safe-area-inset-bottom));
  background:var(--bg-card); border-top:2rpx solid var(--line); z-index: 10;
}
.wk-act { flex: 1; text-align: center; padding: 18rpx 0; font-size: 26rpx; color:var(--text-3); background:var(--bg-soft); border-radius:20rpx; }
.wk-act.on { color:var(--primary); background:var(--tint-brand); font-weight: 600; }
</style>
