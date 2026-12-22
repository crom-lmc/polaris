<template>
  <!-- 双击物理返回键的「再按一次退出」提示：固定在屏幕下方、tabBar 之上，
       显示 2 秒后自动消失，二次按键则立即退出。pointer-events:none 不挡点击。 -->
  <view v-if="visible" class="exit-hint">
    <text class="exit-hint-text">再按一次退出应用</text>
  </view>
</template>

<script setup lang="ts">
import { exitHintVisible as visible } from '@/core/back-exit'
</script>

<style scoped>
.exit-hint {
  position: fixed;
  left: 0;
  right: 0;
  /* 落在 tabBar 上方：原生 tabBar 约 100rpx + 安全区，再留 24rpx 间距 */
  bottom: calc(136rpx + env(safe-area-inset-bottom));
  z-index: 9999;
  display: flex;
  justify-content: center;
  pointer-events: none;
}
.exit-hint-text {
  font-size: 26rpx;
  color: var(--on-accent);
  line-height: 1;
  padding: 20rpx 36rpx;
  border-radius: 44rpx;
  background: rgba(0, 0, 0, 0.78);
  box-shadow: 0 8rpx 24rpx rgba(0, 0, 0, 0.18);
}
</style>
