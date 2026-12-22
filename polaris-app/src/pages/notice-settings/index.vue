<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="通知设置" />
    <scroll-view class="scroll" scroll-y>
      <view class="notice-banner" :class="{ warn: !permissionGranted }">
        <text class="banner-title">{{ permissionText }}</text>
        <text class="banner-desc">推送可正常送达通知栏。下方开关仅控制本机提醒展示偏好，服务端推送规则由管理员统一配置。</text>
      </view>

      <text class="section-head">分类推送</text>
      <view class="card">
        <view v-for="row in preferenceRows" :key="row.key" class="row">
          <view class="row-main">
            <text class="row-name">{{ row.name }}</text>
            <text class="row-sub">{{ row.sub }}</text>
          </view>
          <view class="switch" :class="{ on: prefs[row.key] }" @tap="toggle(row.key)">
            <view class="switch-knob" />
          </view>
        </view>
      </view>

      <text class="section-head">免打扰（仅本机）</text>
      <view class="card">
        <view class="row">
          <view class="row-main">
            <text class="row-name">夜间免打扰</text>
            <text class="row-sub">22:00 – 08:00 关闭提醒横幅，审批待办仍提醒</text>
          </view>
          <view class="switch" :class="{ on: prefs.dnd }" @tap="toggle('dnd')">
            <view class="switch-knob" />
          </view>
        </view>
      </view>

      <view class="foot-tip">提醒偏好保存在本机，不会同步到服务器。</view>
      <view class="bottom-space" />
    </scroll-view>
  </view>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'
import {
  readNoticePrefs, saveNoticePrefs, type NoticePrefs, type NoticeCategory,
} from '@/services/notice-prefs'

type PrefKey = keyof NoticePrefs

const preferenceRows: Array<{ key: NoticeCategory; name: string; sub: string }> = [
  { key: 'approve', name: '审批待办', sub: '有新单据需要我审批时提醒' },
  { key: 'result', name: '审批结果', sub: '我发起的单据被处理时提醒' },
  { key: 'system', name: '系统消息', sub: '公告、维护、账号等重要通知' },
  { key: 'remind', name: '提醒事项', sub: '转正、考勤、待办截止等提醒' },
]

const prefs = reactive<NoticePrefs>(readNoticePrefs())

function toggle(key: PrefKey) {
  prefs[key] = !prefs[key]
  saveNoticePrefs({ ...prefs })
}

/** 系统通知权限状态（Android 13+ 需 POST_NOTIFICATIONS）：仅展示，不擅自弹权限框 */
const permissionGranted = ref(true)
const permissionText = ref('✓ 系统通知权限已开启')

// #ifdef APP-PLUS
try {
  if (plus.os.name === 'Android') {
    const Build = plus.android.importClass('android.os.Build') as { VERSION?: { SDK_INT?: number } }
    if ((Build?.VERSION?.SDK_INT ?? 0) >= 33) {
      const ctx = plus.android.importClass('android.content.Context') as { NOTIFICATION_SERVICE?: string }
      const app = plus.android.runtimeMainActivity()
      const nm = plus.android.invoke(app, 'getSystemService', ctx.NOTIFICATION_SERVICE)
      const enabled = Boolean(plus.android.invoke(nm, 'areNotificationsEnabled'))
      permissionGranted.value = enabled
      permissionText.value = enabled ? '✓ 系统通知权限已开启' : '! 系统通知权限未开启'
    }
  }
} catch { /* 检测失败按已开启处理，避免误报 */ }
// #endif
</script>

<style scoped>
.page { min-height: 100vh; background:var(--bg-page); }
.scroll { height: calc(100vh - var(--nav-total-height, 88rpx)); }
.notice-banner { margin: 24rpx 24rpx 0; padding: 24rpx; background:var(--tint-success); border-radius:20rpx; }
.notice-banner.warn { background:var(--tint-warn); }
.banner-title { display: block; font-size: 28rpx; font-weight: 600; color:var(--fg-success); }
.notice-banner.warn .banner-title { color:var(--fg-warn); }
.banner-desc { display: block; font-size: 24rpx; color:var(--text-3); line-height: 1.7; margin-top: 10rpx; }
.section-head { display: block; font-size: 24rpx; color:var(--text-5); padding: 28rpx 28rpx 12rpx; font-weight: 600; }
.card { background:var(--bg-card); border-radius:var(--radius-card); margin: 0 24rpx; padding: 0 28rpx; box-shadow:var(--card-shadow); }
.row { display: flex; align-items: center; gap: 20rpx; padding: 24rpx 0; border-bottom: 1rpx solid var(--line); }
.row:last-child { border-bottom: none; }
.row-main { flex: 1; min-width: 0; }
.row-name { display: block; font-size: 28rpx; color:var(--text-1); }
.row-sub { display: block; font-size: 22rpx; color:var(--text-5); margin-top: 6rpx; line-height: 1.5; }
.switch { width: 84rpx; height: 48rpx; border-radius: 24rpx; background:var(--line); position: relative; flex: 0 0 84rpx; transition: background .2s; }
.switch.on { background:var(--primary); }
.switch-knob { position: absolute; top: 4rpx; left: 4rpx; width: 40rpx; height: 40rpx; border-radius: 50%; background:var(--on-accent); box-shadow: 0 2rpx 6rpx rgba(0,0,0,.2); transition: left .2s; }
.switch.on .switch-knob { left: 40rpx; }
.foot-tip { font-size: 22rpx; color:var(--text-5); text-align: center; padding: 30rpx 40rpx 0; line-height: 1.6; }
.bottom-space { height: 40rpx; }
</style>
