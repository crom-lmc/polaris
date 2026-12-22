<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="会议室简介" />
    <view v-if="loading" class="state">加载中…</view>
    <view v-else-if="!room" class="state">未找到会议室信息</view>
    <template v-else>
      <view class="card">
        <view class="intro-title">
          {{ room.name }}<text v-if="room.roomNo">（{{ room.roomNo }}）</text>
        </view>
        <view class="kv"><text class="k">位置</text><text class="v">{{ location }}</text></view>
        <view class="kv"><text class="k">类型</text><text class="v">{{ typeLabel }}</text></view>
        <view class="kv"><text class="k">容量</text><text class="v">最多 {{ room.maxCapacity }} 人（舒适 {{ room.comfortCapacity || '—' }} 人）</text></view>
        <view class="kv"><text class="k">设备</text><text class="v">{{ deviceText }}</text></view>
        <view v-if="room.needApproval" class="kv"><text class="k">预约</text><text class="v">需审批</text></view>
        <view v-if="room.remark" class="remark">{{ room.remark }}</view>
      </view>
    </template>
  </view>
</template>

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { computed, ref } from 'vue'
import { onBackPress, onLoad } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { fetchMeetingDicts, fetchRooms, type DictItem, type RoomMeta } from '@/services/meeting-api'

const roomId = ref('')
const city = ref('')
const room = ref<RoomMeta | null>(null)
const dicts = ref<Record<string, DictItem[]>>({})
const loading = ref(false)

function decode(s: string): string {
  try { return decodeURIComponent(s) } catch { return s }
}

onLoad((options) => {
  roomId.value = (options?.roomId as string) || ''
  city.value = decode((options?.city as string) || '')
  void load()
})

async function load() {
  loading.value = true
  try {
    const [rooms, dictMap] = await Promise.all([
      fetchRooms(city.value || undefined),
      fetchMeetingDicts(),
    ])
    room.value = rooms.find((r) => r.id === roomId.value) || null
    dicts.value = dictMap as Record<string, DictItem[]>
  } catch { room.value = null }
  finally { loading.value = false }
}

function label(type: string, value?: string): string {
  if (!value) return '—'
  return (dicts.value[type] || []).find((d) => d.value === value)?.label || value
}
const location = computed(() => {
  const r = room.value
  return r ? [r.buildingName, r.floorNo].filter(Boolean).join(' · ') || '—' : '—'
})
const typeLabel = computed(() => label('meeting.room_type', room.value?.roomType))
const deviceText = computed(() => {
  const list = room.value?.devices || []
  if (!list.length) return '暂无设备'
  return list.map((d) => `${label('meeting.device', d.deviceCode)} ×${d.qty}`).join('，')
})

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); padding: 24rpx; }
.state {
  display: flex; flex-direction: column; align-items: center; justify-content: center;
  min-height: 70vh; text-align: center; padding: 40rpx 24rpx;
  font-size: 26rpx; color:var(--text-5);
}
.card { background:var(--bg-card); border-radius:28rpx; padding: 28rpx; }
.intro-title { font-size: 34rpx; font-weight: 600; color:var(--text-1); margin-bottom: 20rpx; }
.intro-title text { font-size: 24rpx; font-weight: 400; color:var(--text-5); }
.kv { display: flex; gap: 20rpx; padding: 16rpx 0; border-bottom:2rpx solid var(--line); font-size: 26rpx; }
.k { flex: 0 0 120rpx; color:var(--text-5); }
.v { flex: 1; color:var(--text-2); }
.remark { margin-top: 20rpx; font-size: 26rpx; color:var(--text-3); line-height: 1.6; white-space: pre-wrap; }
</style>
