<template>
  <view v-if="visible" class="mask" @tap="onClose">
    <view class="modal" @tap.stop>
      <view class="modal-head">
        <text class="modal-title">{{ title }}</text>
        <text class="modal-close" @tap="onClose">×</text>
      </view>
      <scroll-view class="modal-body" scroll-y>
        <view v-for="row in rows" :key="row.label" class="kv">
          <text class="k">{{ row.label }}</text>
          <text class="v">{{ row.value || '—' }}</text>
        </view>
      </scroll-view>
      <view class="modal-foot">
        <text class="btn" @tap="onClose">关闭</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
export interface DetailRow {
  label: string
  value: string
}

defineProps<{
  visible: boolean
  title: string
  rows: DetailRow[]
}>()

const emit = defineEmits<{ close: [] }>()

function onClose() {
  emit('close')
}
</script>

<style scoped>
.mask {
  position: fixed; left: 0; top: 0; right: 0; bottom: 0;
  background: rgba(17, 24, 39, 0.45);
  display: flex; align-items: center; justify-content: center;
  z-index: 1000;
}
.modal {
  width: 86%; max-height: 76vh; background: #fff; border-radius: 20rpx;
  display: flex; flex-direction: column; overflow: hidden;
}
.modal-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 28rpx 32rpx; border-bottom: 2rpx solid #eef0f4;
}
.modal-title { font-size: 30rpx; font-weight: 600; color: #111827; }
.modal-close { font-size: 44rpx; color: #9ca3af; line-height: 1; }
.modal-body { padding: 8rpx 32rpx; max-height: 50vh; }
.kv { display: flex; padding: 20rpx 0; border-bottom: 2rpx solid #f5f6f8; }
.kv:last-child { border-bottom: none; }
.k { width: 210rpx; flex-shrink: 0; font-size: 26rpx; color: #9ca3af; }
.v { flex: 1; font-size: 26rpx; color: #374151; line-height: 1.5; }
.modal-foot {
  display: flex; align-items: center; justify-content: flex-end;
  padding: 20rpx 32rpx 28rpx; border-top: 2rpx solid #eef0f4;
}
.btn {
  padding: 14rpx 44rpx; font-size: 26rpx; color: #fff;
  background: #2f54eb; border-radius: 32rpx;
}
</style>
