<template>
  <span
    class="shared-avatar"
    :class="{ 'is-image': showImage }"
    :style="rootStyle"
    :title="title || name"
  >
    <img v-if="showImage" :src="resolvedImageUrl" :alt="`${name}的头像`" @error="onImgError" />
    <span v-else class="shared-avatar-art" v-html="builtinSvg"></span>
  </span>
</template>

<script setup lang="ts">
/**
 * 全端统一头像组件（Web）。
 * avatarUrl 约定：
 *   - builtin:N  → 渲染内置第 N 个卡通头像（N=1..8）
 *   - http(s):// 或 /api/... → 渲染图片
 *   - 空 → 按 name 稳定哈希分配一个内置卡通头像
 * 与账号中心 sso_account.avatar_url 同一口径，App 端有等价实现。
 */
import { computed, ref, watch } from 'vue'

const props = withDefaults(defineProps<{
  name?: string
  avatarUrl?: string | null
  size?: number
  title?: string
}>(), { name: '', avatarUrl: '', size: 36 })

/** 8 个内置卡通头像：精致扁平插画，纯 SVG 离线可用；与 App PNG / 账号中心同口径 */
const BUILTIN: string[] = [
  // 1 暖阳少年
  `<svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg"><defs><linearGradient id="g1" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#FFD97D"/><stop offset="1" stop-color="#FF9B54"/></linearGradient></defs><rect width="64" height="64" rx="32" fill="url(#g1)"/> <path d="M13 62c1.5-10 9-14 19-14s17.5 4 19 14z" fill="#3F7FB5"/><path d="M27 49l5 6 5-6" stroke="#fff" stroke-width="2.2" fill="none" stroke-linejoin="round" opacity=".9"/> <ellipse cx="32" cy="36" rx="16" ry="17" fill="#E9B892" opacity=".55"/> <ellipse cx="32" cy="34" rx="16" ry="17" fill="#FFE0C4"/> <ellipse cx="22.08" cy="37.06" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <ellipse cx="41.92" cy="37.06" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <path d="M15 31c-1-12 7-19 17-19s18 7 17 19c-2-4-5-6-8-7-2 3-6 4-10 3-4-1-7-3-9-6-3 2-5 5-7 10z" fill="#4A2F1E"/> <path d="M24 17c3-3 8-4 12-2" stroke="#6B4630" stroke-width="2" fill="none" stroke-linecap="round" opacity=".7"/> <ellipse cx="26" cy="33" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="25.2" cy="32" r="0.9" fill="#fff"/> <ellipse cx="38" cy="33" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="37.2" cy="32" r="0.9" fill="#fff"/> <path d="M27 42 q5 3.75 10 0" stroke="#B4573F" stroke-width="2.4" fill="none" stroke-linecap="round"/></svg>`,
  // 2 樱花少女
  `<svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg"><defs><linearGradient id="g2" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#FFC9DC"/><stop offset="1" stop-color="#FF8FB8"/></linearGradient></defs><rect width="64" height="64" rx="32" fill="url(#g2)"/> <path d="M13 60c0-12 8-16 19-16s19 4 19 16z" fill="#C65C86"/> <path d="M14 36c-1-14 6-22 18-22s19 8 18 22c1 9-1 16-4 20-1-9-3-15-6-18-3 3-7 4-11 4s-8-1-11-4c-3 3-5 9-6 18-3-4-5-11-4-20z" fill="#6E4636"/> <ellipse cx="32" cy="37" rx="15.5" ry="16.5" fill="#E9B892" opacity=".55"/> <ellipse cx="32" cy="35" rx="15.5" ry="16.5" fill="#FFE0C4"/> <ellipse cx="22.39" cy="37.97" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <ellipse cx="41.61" cy="37.97" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <path d="M16 30c2-9 8-14 16-14s14 5 16 14c-3-4-7-6-10-6-2 3-6 4-10 4-3 0-5-1-7-3-2 1-3 3-5 5z" fill="#6E4636"/> <circle cx="19" cy="20" r="3" fill="#FF7EA8"/><path d="M17 22l-2 4 5-1z" fill="#FF9EC0"/> <ellipse cx="26" cy="34" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="25.2" cy="33" r="0.9" fill="#fff"/> <ellipse cx="38" cy="34" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="37.2" cy="33" r="0.9" fill="#fff"/> <path d="M28 43 q4 3 8 0" stroke="#B4573F" stroke-width="2.4" fill="none" stroke-linecap="round"/></svg>`,
  // 3 猫系少年
  `<svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg"><defs><linearGradient id="g3" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#A9E7D6"/><stop offset="1" stop-color="#5CC5A6"/></linearGradient></defs><rect width="64" height="64" rx="32" fill="url(#g3)"/> <path d="M13 62c1.5-10 9-14 19-14s17.5 4 19 14z" fill="#2E7D6B"/><path d="M27 49l5 6 5-6" stroke="#fff" stroke-width="2.2" fill="none" stroke-linejoin="round" opacity=".9"/> <path d="M18 20l-1-9 9 5M46 20l1-9-9 5" fill="#2E7D6B"/> <path d="M19 17l-1-6 6 4M45 17l1-6-6 4" fill="#7FBFB0"/> <ellipse cx="32" cy="37" rx="16" ry="16.5" fill="#E9B892" opacity=".55"/> <ellipse cx="32" cy="35" rx="16" ry="16.5" fill="#FFE0C4"/> <ellipse cx="22.08" cy="37.97" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <ellipse cx="41.92" cy="37.97" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <path d="M16 30c0-10 7-16 16-16s16 6 16 16c-3-3-6-5-9-5-3 3-7 4-11 3-4-1-6-3-8-6-2 2-3 5-4 8z" fill="#2B2B33"/> <ellipse cx="26" cy="34" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="25.2" cy="33" r="0.9" fill="#fff"/> <ellipse cx="38" cy="34" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="37.2" cy="33" r="0.9" fill="#fff"/> <path d="M28 43 q4 3 8 0" stroke="#5A3B36" stroke-width="2.4" fill="none" stroke-linecap="round"/></svg>`,
  // 4 焦糖小熊
  `<svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg"><defs><linearGradient id="g4" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#F1D3AC"/><stop offset="1" stop-color="#D79A5B"/></linearGradient></defs><rect width="64" height="64" rx="32" fill="url(#g4)"/> <path d="M13 62c1.5-10 9-14 19-14s17.5 4 19 14z" fill="#9C6B3F"/><path d="M27 49l5 6 5-6" stroke="#fff" stroke-width="2.2" fill="none" stroke-linejoin="round" opacity=".9"/> <circle cx="19" cy="20" r="7" fill="#A9743F"/><circle cx="45" cy="20" r="7" fill="#A9743F"/> <circle cx="19" cy="20" r="3.2" fill="#E8B98A"/><circle cx="45" cy="20" r="3.2" fill="#E8B98A"/> <ellipse cx="32" cy="37" rx="16.5" ry="16.5" fill="#E9B892" opacity=".55"/> <ellipse cx="32" cy="35" rx="16.5" ry="16.5" fill="#F6DCC0"/> <ellipse cx="21.77" cy="37.97" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <ellipse cx="42.230000000000004" cy="37.97" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <ellipse cx="32" cy="40" rx="5" ry="4" fill="#F0CFAA"/> <ellipse cx="32" cy="38.5" rx="2.1" ry="1.6" fill="#7A4A2B"/> <path d="M32 40v2M29 43q3 2 6 0" stroke="#7A4A2B" stroke-width="1.6" fill="none" stroke-linecap="round"/> <ellipse cx="25.5" cy="33" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="24.7" cy="32" r="0.9" fill="#fff"/> <ellipse cx="38.5" cy="33" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="37.7" cy="32" r="0.9" fill="#fff"/> </svg>`,
  // 5 眼镜青年
  `<svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg"><defs><linearGradient id="g5" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#A9D9F2"/><stop offset="1" stop-color="#5FA6E0"/></linearGradient></defs><rect width="64" height="64" rx="32" fill="url(#g5)"/> <path d="M13 62c1.5-10 9-14 19-14s17.5 4 19 14z" fill="#2F5E8C"/><path d="M27 49l5 6 5-6" stroke="#fff" stroke-width="2.2" fill="none" stroke-linejoin="round" opacity=".9"/> <ellipse cx="32" cy="36" rx="16" ry="17" fill="#E9B892" opacity=".55"/> <ellipse cx="32" cy="34" rx="16" ry="17" fill="#FFE0C4"/> <ellipse cx="22.08" cy="37.06" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <ellipse cx="41.92" cy="37.06" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <path d="M16 31c-1-12 7-19 16-19s17 7 16 19c-2-4-4-6-7-7-3 3-7 4-11 3-4-1-6-3-8-6-2 2-4 5-6 10z" fill="#3A2A22"/> <ellipse cx="26" cy="33" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="25.2" cy="32" r="0.9" fill="#fff"/> <ellipse cx="38" cy="33" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="37.2" cy="32" r="0.9" fill="#fff"/> <g fill="none" stroke="#4A4A55" stroke-width="1.8"><circle cx="26" cy="33" r="5.4"/><circle cx="38" cy="33" r="5.4"/><path d="M31.4 33h1.2"/></g> <path d="M20.6 32l-4-1M43.4 32l4-1" stroke="#4A4A55" stroke-width="1.8" stroke-linecap="round"/> <path d="M28 43 q4 3 8 0" stroke="#B4573F" stroke-width="2.4" fill="none" stroke-linecap="round"/></svg>`,
  // 6 酷盖
  `<svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg"><defs><linearGradient id="g6" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#C9B8F6"/><stop offset="1" stop-color="#9272DE"/></linearGradient></defs><rect width="64" height="64" rx="32" fill="url(#g6)"/> <path d="M13 62c1.5-10 9-14 19-14s17.5 4 19 14z" fill="#5B3FA8"/><path d="M27 49l5 6 5-6" stroke="#C9B8F6" stroke-width="2.2" fill="none" stroke-linejoin="round" opacity=".9"/> <ellipse cx="32" cy="37" rx="15.5" ry="16.5" fill="#E9B892" opacity=".55"/> <ellipse cx="32" cy="35" rx="15.5" ry="16.5" fill="#FFE0C4"/> <ellipse cx="22.39" cy="37.97" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <ellipse cx="41.61" cy="37.97" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <path d="M16 31c-1-11 7-18 16-18s17 7 16 18c-3-2-6-3-9-3h-14c-3 0-6 1-9 3z" fill="#2E2A38"/> <path d="M14 22c2-7 9-11 18-11s16 4 18 11c-4-3-10-5-18-5s-14 2-18 5z" fill="#7A5FC4"/> <path d="M20.5 33.5h9M34.5 33.5h9" stroke="#2E2A38" stroke-width="3.2" stroke-linecap="round"/> <path d="M29.5 33.5h5" stroke="#2E2A38" stroke-width="2" stroke-linecap="round"/> <path d="M28 43 q4 3 8 0" stroke="#7A4A6A" stroke-width="2.4" fill="none" stroke-linecap="round"/></svg>`,
  // 7 兔系少女
  `<svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg"><defs><linearGradient id="g7" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#FFD9CE"/><stop offset="1" stop-color="#FF9E8C"/></linearGradient></defs><rect width="64" height="64" rx="32" fill="url(#g7)"/> <path d="M13 62c1.5-10 9-14 19-14s17.5 4 19 14z" fill="#D96C72"/><path d="M27 49l5 6 5-6" stroke="#fff" stroke-width="2.2" fill="none" stroke-linejoin="round" opacity=".9"/> <ellipse cx="23" cy="14" rx="4.2" ry="11" fill="#F4E3DE" transform="rotate(-12 23 14)"/> <ellipse cx="41" cy="14" rx="4.2" ry="11" fill="#F4E3DE" transform="rotate(12 41 14)"/> <ellipse cx="23" cy="14" rx="2" ry="8" fill="#FFB4B0" transform="rotate(-12 23 14)"/> <ellipse cx="41" cy="14" rx="2" ry="8" fill="#FFB4B0" transform="rotate(12 41 14)"/> <ellipse cx="32" cy="38" rx="15.5" ry="16" fill="#E9B892" opacity=".55"/> <ellipse cx="32" cy="36" rx="15.5" ry="16" fill="#FFE0C4"/> <ellipse cx="22.39" cy="38.88" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <ellipse cx="41.61" cy="38.88" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <path d="M16 31c1-9 7-14 16-14s15 5 16 14c-3-3-6-4-9-4-3 2-6 3-10 3s-7-1-9-3c-1 0-2 1-4 4z" fill="#8A5B4A"/> <ellipse cx="26" cy="35" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="25.2" cy="34" r="0.9" fill="#fff"/> <ellipse cx="38" cy="35" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="37.2" cy="34" r="0.9" fill="#fff"/> <ellipse cx="32" cy="41" rx="1.8" ry="1.3" fill="#C96A6A"/> <path d="M28.4 44 q3.6 2.7 7.2 0" stroke="#B45A5A" stroke-width="2.4" fill="none" stroke-linecap="round"/></svg>`,
  // 8 元气少年
  `<svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg"><defs><linearGradient id="g8" x1="0" y1="0" x2="0.35" y2="1"><stop offset="0" stop-color="#FFE88C"/><stop offset="1" stop-color="#FFC13E"/></linearGradient></defs><rect width="64" height="64" rx="32" fill="url(#g8)"/> <path d="M13 62c1.5-10 9-14 19-14s17.5 4 19 14z" fill="#C9712F"/><path d="M27 49l5 6 5-6" stroke="#fff" stroke-width="2.2" fill="none" stroke-linejoin="round" opacity=".9"/> <ellipse cx="32" cy="36" rx="16" ry="17" fill="#E9B892" opacity=".55"/> <ellipse cx="32" cy="34" rx="16" ry="17" fill="#FFE0C4"/> <ellipse cx="22.08" cy="37.06" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <ellipse cx="41.92" cy="37.06" rx="3.4" ry="2" fill="#FF9E9E" opacity=".55"/> <path d="M16 31c-1-12 7-19 16-19s17 7 16 19c-2-4-5-6-8-7-3 3-7 4-11 3-4-1-6-3-8-6-2 2-4 5-5 10z" fill="#22201F"/> <path d="M31 13c0-4 4-5 4-2 0 2-2 3-2 5" stroke="#22201F" stroke-width="2.6" fill="none" stroke-linecap="round"/> <ellipse cx="26" cy="33" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="25.2" cy="32" r="0.9" fill="#fff"/> <ellipse cx="38" cy="33" rx="2.6" ry="3.1" fill="#3B2B25"/> <circle cx="37.2" cy="32" r="0.9" fill="#fff"/> <path d="M28 42q4 5 8 0" stroke="#A8502F" stroke-width="2.4" fill="none" stroke-linecap="round"/> <path d="M29.5 43.5q2.5 2 5 0z" fill="#F07A6A"/></svg>`,
]
function stableIndex(seed: string): number {
  let h = 0
  const s = String(seed || '0')
  for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) >>> 0
  return (h % BUILTIN.length) + 1
}

const builtinIndex = computed(() => {
  const raw = String(props.avatarUrl || '').trim()
  const m = raw.match(/^builtin:([1-8])$/)
  if (m) return Number(m[1])
  return stableIndex(props.name)
})

const builtinSvg = computed(() => BUILTIN[builtinIndex.value - 1])

const isBuiltin = computed(() => {
  const raw = String(props.avatarUrl || '').trim()
  return !raw || /^builtin:[1-8]$/.test(raw)
})

const failed = ref(false)
watch(() => props.avatarUrl, () => { failed.value = false })

const showImage = computed(() => !isBuiltin.value && Boolean(props.avatarUrl) && !failed.value)

const resolvedImageUrl = computed(() => {
  const raw = String(props.avatarUrl || '').trim()
  if (/^https?:\/\//i.test(raw)) return raw
  return raw
})

const rootStyle = computed(() => ({
  width: `${props.size}px`,
  height: `${props.size}px`,
  flex: `0 0 ${props.size}px`,
  fontSize: `${Math.round(props.size * 0.5)}px`,
}))

function onImgError() { failed.value = true }
</script>

<style scoped>
.shared-avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  overflow: hidden;
  vertical-align: middle;
  background: transparent;
}
.shared-avatar:not(.is-image) { background: transparent; }
.shared-avatar.is-image { background: #eef1f6; }
.shared-avatar img { width: 100%; height: 100%; object-fit: cover; display: block; }
.shared-avatar-art { width: 100%; height: 100%; display: flex; align-items: center; justify-content: center; }
.shared-avatar-art :deep(svg) { width: 100%; height: 100%; display: block; }
</style>
