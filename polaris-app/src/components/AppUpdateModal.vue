<template>
  <view v-if="visible && info" class="update-mask" @touchmove.stop.prevent>
    <view class="update-card" @tap.stop>
      <text class="update-title">发现新版本（{{ info.versionName || '' }}）</text>
      <text v-if="info.apkSize" class="update-size">安装包 {{ formatApkSize(info.apkSize) }}</text>
      <scroll-view class="update-log" scroll-y>
        <text class="update-log-text">{{ info.changeLog || '修复若干问题，优化使用体验' }}</text>
      </scroll-view>
      <text v-if="downloading" class="update-progress">下载中 {{ progress }}%</text>
      <text v-else-if="error" class="update-error">{{ error }}</text>
      <view class="update-actions">
        <button v-if="!force" class="update-btn update-btn-later" @tap="emit('close')">稍后</button>
        <button v-else class="update-btn update-btn-later" @tap="emit('quit')">退出应用</button>
        <button class="update-btn update-btn-primary" :disabled="downloading" @tap="emit('install')">
          {{ downloading ? '正在下载…' : error ? '重试更新' : '立即更新' }}
        </button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
/**
 * 版本更新弹窗（开屏强制 + 关于页检测共用）。
 * - 标题内展示版本号，不展示构建号；
 * - 更新说明最多 6 行，超出在卡片内滚动；
 * - force=true 时无「稍后」入口（强制更新）。
 */
import { formatApkSize, type AppUpdateInfo } from '@/services/app-update'

withDefaults(defineProps<{
  visible: boolean
  info: AppUpdateInfo | null
  downloading?: boolean
  progress?: number
  error?: string
  force?: boolean
}>(), { downloading: false, progress: 0, error: '', force: false })

const emit = defineEmits<{
  (e: 'install'): void
  (e: 'close'): void
  (e: 'quit'): void
}>()
</script>

<style scoped>
.update-mask {
  position: fixed; left: 0; top: 0; right: 0; bottom: 0;
  display: flex; align-items: center; justify-content: center;
  background: rgba(10, 18, 45, 0.72); z-index: 9999;
}
.update-card {
  width: 600rpx; box-sizing: border-box; padding: 44rpx 40rpx 36rpx;
  display: flex; flex-direction: column;
  /* 整体限高：内容再多也不撑爆屏幕，多余高度由 .update-log 内部滚动消化 */
  max-height: 72vh;
  background: #fff; border-radius: 24rpx;
  box-shadow: 0 24rpx 80rpx rgba(0, 0, 0, 0.24);
}
.update-title { color: #1d2129; font-size: 36rpx; font-weight: 600; }
.update-size { margin-top: 12rpx; color: #86909c; font-size: 22rpx; }
.update-log {
  /* 更新内容可能很长：固定上限 + 内部滚动，约 6 行可见，绝不无限撑高 */
  margin-top: 28rpx; max-height: 270rpx; min-height: 0; padding: 20rpx;
  box-sizing: border-box; background: #f7f8fa; border-radius: 12rpx;
}
.update-log-text { color: #4e5969; font-size: 24rpx; line-height: 1.6; white-space: pre-wrap; }
.update-progress { margin-top: 20rpx; color: #2f54eb; font-size: 24rpx; }
.update-error { margin-top: 20rpx; color: #f53f3f; font-size: 24rpx; }
.update-actions { display: flex; flex-direction: row; gap: 20rpx; margin-top: 32rpx; }
.update-btn {
  flex: 1; height: 80rpx; line-height: 80rpx; margin: 0;
  color: #fff; font-size: 28rpx; border-radius: 12rpx;
}
.update-btn-primary { background: #2f54eb; }
.update-btn-later { color: #4e5969; background: #f2f3f5; }
.update-btn[disabled] { opacity: 0.6; }
</style>
