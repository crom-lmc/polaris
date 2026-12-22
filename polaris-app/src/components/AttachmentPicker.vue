<template>
  <view class="attachment-picker">
    <view class="tools">
      <text class="pick" @tap="onPickImages">+ 图片</text>
      <text class="pick" @tap="onPickFiles">+ 文件</text>
      <text v-if="busy" class="busy">上传中…</text>
    </view>
    <view v-if="items.length" class="list">
      <view v-for="(f, i) in items" :key="f.fileId || f.url || i" class="item">
        <text class="name" @tap="open(f)">{{ f.name }}</text>
        <text class="remove" @tap="remove(i)">移除</text>
      </view>
    </view>
    <view v-else class="hint">支持图片与文档；图片会插入到正文，文档随处理记录保存</view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { pickDocuments, pickImages, type PickedFile } from '@/services/file-picker'
import {
  uploadTicketAttachment,
  uploadTicketFile,
  type TicketAttachmentVO,
} from '@/services/business-api'

const props = withDefaults(defineProps<{ modelValue?: TicketAttachmentVO[] }>(), { modelValue: () => [] })
const emit = defineEmits<{ (e: 'update:modelValue', value: TicketAttachmentVO[]): void }>()

const busy = ref(false)
const items = computed(() => props.modelValue || [])

function update(next: TicketAttachmentVO[]) { emit('update:modelValue', next) }

async function onPickImages() {
  const files = await pickImages(3)
  await upload(files, true)
}

async function onPickFiles() {
  const files = await pickDocuments(3)
  await upload(files, false)
}

async function upload(files: PickedFile[], inline: boolean) {
  if (!files.length || busy.value) return
  busy.value = true
  const added: TicketAttachmentVO[] = []
  try {
    for (const file of files) {
      try {
        const uploaded = inline
          ? await uploadTicketAttachment(file)
          : await uploadTicketFile(file)
        if (uploaded.url || uploaded.fileId) added.push(uploaded)
      } catch (e) {
        uni.showToast({ title: (e as Error)?.message || '上传失败', icon: 'none' })
      }
    }
    if (added.length) update([...items.value, ...added])
  } finally {
    busy.value = false
  }
}

function remove(index: number) {
  update(items.value.filter((_f, i) => i !== index))
}

function open(file: TicketAttachmentVO) {
  const url = String(file.url || '')
  if (!url) return
  if (/\.(png|jpe?g|gif|webp)$/i.test(file.name) || !file.fileId) {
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
</script>

<style scoped>
.attachment-picker { width: 100%; }
.tools { display: flex; align-items: center; gap: 16rpx; flex-wrap: wrap; }
.pick {
  padding: 10rpx 20rpx; border-radius: 10rpx; font-size: 24rpx;
  color: var(--primary); background: var(--tint-brand); border: 2rpx solid var(--line);
}
.busy, .hint { font-size: 22rpx; color: var(--text-5); }
.list { margin-top: 12rpx; }
.item {
  display: flex; align-items: center; justify-content: space-between;
  padding: 10rpx 0; border-bottom: 2rpx solid var(--line);
}
.name { flex: 1; font-size: 26rpx; color: var(--text-2); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.remove { margin-left: 16rpx; font-size: 24rpx; color: var(--fg-danger); }
</style>
