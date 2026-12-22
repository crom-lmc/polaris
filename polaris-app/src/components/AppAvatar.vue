<template>
  <view class="app-avatar" :style="boxStyle">
    <image v-if="src" :src="src" mode="aspectFill" class="app-avatar-img" />
  </view>
</template>

<script setup lang="ts">
/**
 * 全端统一头像组件（App）。口径与 Web/账号中心一致：
 *   builtin:N → 本地内置卡通 PNG；URL → 直接显示；空 → 按 seed 稳定分配。
 */
import { computed } from 'vue'
import { resolveAssetUrl } from '@/config'

const props = withDefaults(defineProps<{
  avatarUrl?: string | null
  /** 稳定分配种子（账号ID/昵称） */
  seed?: string | number
  size?: number
}>(), { avatarUrl: '', size: 80 })

const COUNT = 8

function stableIndex(seed: string): number {
  let h = 0
  for (let i = 0; i < seed.length; i++) h = (h * 31 + seed.charCodeAt(i)) | 0
  return (Math.abs(h) % COUNT) + 1
}

const src = computed(() => {
  const raw = String(props.avatarUrl || '').trim()
  const m = raw.match(/^builtin:(\d+)$/i)
  if (m) {
    const n = Number(m[1])
    return `/static/avatars/avatar-${n >= 1 && n <= COUNT ? n : 1}.png`
  }
  if (raw) return resolveAssetUrl(raw)
  return `/static/avatars/avatar-${stableIndex(String(props.seed ?? '0'))}.png`
})

const boxStyle = computed(() => ({
  width: `${props.size}rpx`,
  height: `${props.size}rpx`,
  flex: `0 0 ${props.size}rpx`,
}))
</script>

<style scoped>
.app-avatar { border-radius: 50%; overflow: hidden; background: var(--bg-fill); }
.app-avatar-img { width: 100%; height: 100%; display: block; }
</style>
