<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="通知详情" />
    <view v-if="loading" class="wk-state">正在加载通知…</view>
    <view v-else-if="error" class="wk-state error">
      <text>{{ error }}</text>
      <text class="wk-retry" @tap="load">点击重试</text>
    </view>
    <template v-else-if="detail">
      <scroll-view class="scroll" scroll-y>
        <view class="card">
          <view class="meta">
            <text class="tag" :class="'tag-' + (detail.category || 'OTHER')">{{ detail.categoryName || '通知公告' }}</text>
            <text v-if="detail.pinned" class="pin">置顶</text>
            <text class="time">{{ timeText }}</text>
          </view>
          <text class="title">{{ detail.title }}</text>
          <view class="sub-meta">
            <text v-if="detail.publisherName">发布人：{{ detail.publisherName }}</text>
            <text v-if="detail.targetOrgNames">通知范围：{{ detail.targetOrgNames }}</text>
          </view>
        </view>

        <view v-if="html" class="card content-card">
          <rich-text :nodes="html" />
        </view>
        <view v-else-if="detail.summary" class="card content-card">
          <text class="plain">{{ detail.summary }}</text>
        </view>
        <view v-else class="card content-card"><text class="plain">（无正文）</text></view>

        <view v-if="attachments.length" class="card attach-card">
          <text class="attach-head">附件（{{ attachments.length }}）</text>
          <view v-for="a in attachments" :key="a.id" class="attach-item" @tap="onAttachment(a)">
            <text class="attach-name">📎 {{ a.fileName || '附件' }}</text>
            <text class="attach-size">{{ sizeText(a.size) }}</text>
          </view>
        </view>
        <view class="bottom-space" />
      </scroll-view>
    </template>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import { richTextDisplayHtml } from '@/services/rich-text'
import { ensureScopeToken } from '@/auth/auth'
import { emit, EV_MESSAGE_READ } from '@/shared/bus'
import {
  fetchAnnouncementDetail, announcementAttachmentUrl,
  type AnnouncementItem, type AnnouncementAttachmentItem,
} from '@/services/business-api'

const detail = ref<AnnouncementItem | null>(null)
const loading = ref(true)
const error = ref('')
const noticeId = ref('')

const html = computed(() => richTextDisplayHtml(detail.value?.content))
const timeText = computed(() => (detail.value?.publishAt || '').slice(0, 16).replace('T', ' '))
const attachments = computed(() => detail.value?.attachments || [])

onLoad((options) => {
  noticeId.value = String(options?.id || '')
  load()
})

async function load() {
  if (!noticeId.value) {
    loading.value = false
    error.value = '通知不存在或已下线'
    return
  }
  loading.value = true
  error.value = ''
  try {
    // 后端详情接口打开即记读；通知列表与角标同步刷新
    detail.value = await fetchAnnouncementDetail(noticeId.value)
    emit(EV_MESSAGE_READ, noticeId.value)
  } catch (e) {
    error.value = (e as Error)?.message || '加载失败'
  } finally {
    loading.value = false
  }
}

function sizeText(size?: number): string {
  if (!size) return ''
  if (size < 1024) return size + ' B'
  if (size < 1024 * 1024) return (size / 1024).toFixed(1) + ' KB'
  return (size / 1024 / 1024).toFixed(1) + ' MB'
}

/** 公告附件下载端点需 EHR 令牌，带 Authorization 头请求后交系统预览/另存 */
async function onAttachment(a: AnnouncementAttachmentItem) {
  if (!a.id) {
    uni.showToast({ title: '附件不可用', icon: 'none' })
    return
  }
  uni.showLoading({ title: '下载中' })
  try {
    const pair = await ensureScopeToken('ehr')
    const url = a.downloadUrl && /^https?:\/\//i.test(a.downloadUrl)
      ? a.downloadUrl
      : announcementAttachmentUrl(a.id)
    uni.downloadFile({
      url,
      header: { Authorization: `${pair.tokenType} ${pair.accessToken}` },
      success: (res) => {
        uni.hideLoading()
        if (res.statusCode !== 200) {
          uni.showToast({ title: `附件下载失败（${res.statusCode}）`, icon: 'none' })
          return
        }
        const ext = (a.fileName || '').split('.').pop()?.toLowerCase() || ''
        const openable = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx']
        if (openable.includes(ext)) {
          uni.openDocument({
            filePath: res.tempFilePath,
            fileType: ext as any,
            showMenu: true,
            fail: () => saveFile(res.tempFilePath),
          })
        } else {
          saveFile(res.tempFilePath)
        }
      },
      fail: () => {
        uni.hideLoading()
        uni.showToast({ title: '附件下载失败', icon: 'none' })
      },
    })
  } catch {
    uni.hideLoading()
    uni.showToast({ title: '鉴权失败，请重新登录', icon: 'none' })
  }
}

function saveFile(filePath: string) {
  uni.saveFile({
    tempFilePath: filePath,
    success: (res) => uni.showToast({ title: `已保存：${res.savedFilePath}`, icon: 'none' }),
    fail: () => uni.showToast({ title: '附件保存失败', icon: 'none' }),
  })
}
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); }
.scroll { height: calc(100vh - var(--nav-total-height, 88rpx)); }
.card { background:var(--bg-card); border-radius:var(--radius-lg); padding: 28rpx; margin: 24rpx 24rpx 0; box-shadow:var(--card-shadow); }
.meta { display: flex; align-items: center; gap: 12rpx; flex-wrap: wrap; }
.tag { font-size: 22rpx; padding: 6rpx 16rpx; border-radius:8rpx; color:var(--text-4); background:var(--bg-fill); }
.tag-HOLIDAY { color:var(--fg-danger); background:var(--tint-danger); }
.tag-APPOINTMENT { color:var(--fg-brand); background:var(--tint-brand); }
.tag-RECRUITMENT { color:var(--fg-purple); background:var(--tint-purple); }
.tag-PROMOTION { color:var(--fg-warn); background:var(--tint-warn); }
.tag-DEPARTMENT { color:var(--fg-cyan); background:var(--tint-cyan); }
.tag-COMMENDATION { color:var(--fg-lime); background:var(--tint-lime); }
.pin { font-size: 20rpx; padding: 4rpx 12rpx; border-radius:6rpx; background:var(--tint-danger); color:var(--fg-danger); font-weight: 600; }
.time { margin-left: auto; font-size: 22rpx; color:var(--text-5); }
.title { display: block; font-size: 34rpx; font-weight: 600; color:var(--text-1); margin-top: 20rpx; line-height: 1.5; }
.sub-meta { display: flex; flex-direction: column; gap: 8rpx; margin-top: 16rpx; }
.sub-meta text { font-size: 24rpx; color:var(--text-4); }
.content-card { padding-top: 24rpx; }
.plain { font-size: 28rpx; color:var(--text-2); line-height: 1.8; }
.attach-head { display: block; font-size: 26rpx; font-weight: 600; color:var(--text-1); margin-bottom: 12rpx; }
.attach-item { display: flex; align-items: center; justify-content: space-between; padding: 18rpx 0; border-top: 1rpx solid var(--line); }
.attach-name { font-size: 26rpx; color:var(--text-2); flex: 1; min-width: 0; }
.attach-size { font-size: 22rpx; color:var(--text-5); margin-left: 16rpx; }
.bottom-space { height: 40rpx; }
.wk-state { min-height: 70vh; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 20rpx; font-size: 26rpx; color:var(--text-5); }
.wk-state.error { color:var(--danger); }
.wk-retry { color:var(--primary); text-decoration: underline; }
</style>
