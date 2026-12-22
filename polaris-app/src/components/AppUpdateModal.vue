<template>
  <view v-if="visible && info" class="update-mask" @touchmove.stop.prevent>
    <view class="update-card" @tap.stop>
      <text class="update-title">发现新版本（{{ info.versionName || '' }}）</text>
      <text v-if="info.apkSize" class="update-size">安装包 {{ formatApkSize(info.apkSize) }}</text>
      <scroll-view class="update-log" scroll-y>
        <text class="update-log-text">{{ info.changeLog || '修复若干问题，优化使用体验' }}</text>
      </scroll-view>
      <text class="update-tip">点击后将打开浏览器下载安装包，下载完成后请点击安装</text>
      <view class="update-actions">
        <button v-if="!force" class="update-btn update-btn-later" @tap="emit('close')">稍后</button>
        <button v-else class="update-btn update-btn-later" @tap="emit('quit')">退出应用</button>
        <button class="update-btn update-btn-primary" @tap="emit('install')">立即更新</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
/**
 * 版本更新弹窗（开屏强制 + 关于页检测共用）。
 * - 标题内展示版本号，不展示构建号；
 * - 更新说明最多 6 行，超出在卡片内滚动；
 * - force=true 时无「稍后」入口（强制更新）；
 * - 安装统一走系统浏览器下载，绕开国产 ROM 对应用内静默安装的拦截。
 */
import { formatApkSize, type AppUpdateInfo } from '@/services/app-update'

withDefaults(defineProps<{
  visible: boolean
  info: AppUpdateInfo | null
  force?: boolean
}>(), { force: false })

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
  background: var(--bg-card); border-radius: 24rpx;
  box-shadow: 0 24rpx 80rpx rgba(0, 0, 0, 0.24);
}
.update-title { color: var(--text-1); font-size: 34rpx; font-weight: 600; }
.update-size { margin-top: 12rpx; color: var(--text-5); font-size: 22rpx; }
.update-log {
  /* 更新内容可能很长：固定上限 + 内部滚动，约 6 行可见，绝不无限撑高 */
  margin-top: 28rpx; max-height: 270rpx; min-height: 0; padding: 20rpx;
  box-sizing: border-box; background: var(--bg-fill); border-radius: 12rpx;
}
.update-log-text { color: var(--text-2); font-size: 24rpx; line-height: 1.6; white-space: pre-wrap; }
.update-tip { margin-top: 20rpx; color: var(--text-5); font-size: 22rpx; line-height: 1.5; }
.update-actions { display: flex; flex-direction: row; gap: 20rpx; margin-top: 32rpx; }
.update-btn {
  flex: 1; height: 80rpx; line-height: 80rpx; margin: 0;
  color: var(--on-accent); font-size: 28rpx; border-radius: 12rpx;
}
.update-btn-primary { background: var(--primary); }
.update-btn-later { color: var(--text-2); background: var(--bg-fill); }
.update-btn[disabled] { opacity: 0.6; }
</style>
