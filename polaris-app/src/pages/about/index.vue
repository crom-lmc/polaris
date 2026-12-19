<template>
  <view class="page" :class="themeClass">
    <view class="hero" :style="{ paddingTop: statusBarHeight + 'px' }">
      <view class="nav">
        <text class="back" @tap="goBack">‹</text>
        <text class="nav-title">关于</text>
      </view>
      <view class="brand">
        <image class="logo" src="/static/logo-180.png" mode="aspectFit" />
        <text class="version">版本号 {{ version }}</text>
      </view>
    </view>

    <view class="card">
      <view v-for="row in rows" :key="row.key" class="row" @tap="onAction(row.key)">
        <text class="row-label">{{ row.label }}</text>
        <text v-if="row.badge" class="badge">{{ row.badge }}</text>
        <text v-if="row.value" class="row-value">{{ row.value }}</text>
        <text class="row-arrow">›</text>
      </view>
    </view>

    <view class="footer">北极星科技 · 保留所有权利</view>

    <AppUpdateModal
      :visible="showUpdate"
      :info="updateInfo"
      :downloading="downloading"
      :progress="progress"
      :error="updateError"
      force
      @install="doInstall"
      @quit="quitApp"
    />
  </view>
</template>

<script setup lang="ts">
import { onBackPress } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'
import AppUpdateModal from '@/components/AppUpdateModal.vue'

import { computed, onMounted, ref } from 'vue'
import { ABOUT_DOC_TYPES } from '@/services/about-docs'
import { checkAppUpdate, currentAppVersion, downloadAndInstall, type AppUpdateInfo } from '@/services/app-update'

const version = currentAppVersion()

const hasNewVersion = ref(false)
const showUpdate = ref(false)
const updateInfo = ref<AppUpdateInfo | null>(null)
const downloading = ref(false)
const progress = ref(0)
const updateError = ref('')

const statusBarHeight = ref(0)
const rows = computed(() => [
  { key: 'update', label: '检测更新', badge: hasNewVersion.value ? 'new' : '', value: '' },
  { key: 'release', label: '版本说明', badge: '', value: '' },
  { key: 'feedback', label: '帮助与反馈', badge: '', value: '' },
  { key: 'terms', label: '服务协议', badge: '', value: '' },
  { key: 'privacy', label: '隐私政策', badge: '', value: '' },
  { key: 'copyright', label: '版权信息', badge: '', value: '' },
])

onMounted(() => {
  try {
    statusBarHeight.value = uni.getSystemInfoSync().statusBarHeight || 0
  } catch {
    statusBarHeight.value = 0
  }
  void checkUpdate(true)
})

function goBack() {
  uni.navigateBack({
    delta: 1,
    fail: () => uni.reLaunch({ url: '/pages/mine/index' }),
  })
}

/** 强制更新弹窗「退出应用」：与返回键一致，直接退出。 */
function quitApp() {
  // #ifdef APP-PLUS
  plus.runtime.quit()
  // #endif
}

async function checkUpdate(silent = false) {
  const info = await checkAppUpdate()
  hasNewVersion.value = !!info
  if (!info) {
    if (!silent) uni.showToast({ title: '当前已是最新版本', icon: 'none', duration: 1500 })
    return
  }
  updateInfo.value = info
  updateError.value = ''
  progress.value = 0
  showUpdate.value = true
}

async function doInstall() {
  if (!updateInfo.value || downloading.value) return
  downloading.value = true
  progress.value = 0
  updateError.value = ''
  try {
    await downloadAndInstall(updateInfo.value, (p) => { progress.value = p })
  } catch (error) {
    updateError.value = error instanceof Error ? error.message : '更新失败'
  } finally {
    downloading.value = false
  }
}

function onAction(key: string) {
  if (key === 'update') {
    void checkUpdate()
    return
  }
  if (key === 'feedback') {
    const menuName = rows.value.find((row) => row.key === key)?.label || ''
    uni.navigateTo({
      url: `/pages/feature/index?code=faq&title=${encodeURIComponent(menuName)}`,
    })
    return
  }
  // 版本说明 / 服务协议 / 隐私政策 / 版权信息：跳转统一文档页，长文本分段呈现。
  if (ABOUT_DOC_TYPES.includes(key as (typeof ABOUT_DOC_TYPES)[number])) {
    uni.navigateTo({ url: `/pages/doc/index?type=${key}` })
  }
}

/** 强制更新弹窗期间按返回＝放弃更新并退出应用，与开屏一致，不允许绕过。 */
onBackPress((options) => {
  if (showUpdate.value) {
    // #ifdef APP-PLUS
    plus.runtime.quit()
    // #endif
    return true
  }
  return handlePageBackPress(options.from)
})
</script>

<style scoped>
.page {
  min-height: 100vh; box-sizing: border-box;
  display: flex; flex-direction: column;
  background:var(--bg-page);
}
.hero {
  background:linear-gradient(180deg, #7ea6f8 0%, #4a73e8 45%, #2f54eb 100%);
  color:#fff;
}
.nav {
  position: relative; height: 88rpx;
  display: flex; align-items: center; justify-content: center;
}
.back { position: absolute; left: 24rpx; font-size: 52rpx; line-height: 52rpx; }
.nav-title { font-size: 32rpx; font-weight: 500; }
.brand {
  display: flex; flex-direction: column; align-items: center;
  padding: 36rpx 0 92rpx;
}
.logo { width: 120rpx; height: 120rpx; border-radius:28rpx; }
.version { margin-top: 18rpx; font-size: 24rpx; color:rgba(255, 255, 255, 0.86); }

.card {
  position: relative; margin: -48rpx 28rpx 0;
  background:var(--bg-card); border-radius:20rpx; overflow: hidden;
  box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.05);
}
.row {
  display: flex; align-items: center; min-height: 100rpx;
  padding: 0 28rpx; border-bottom:2rpx solid var(--line);
}
.row:last-child { border-bottom:none; }
.row-label { font-size: 28rpx; color:var(--text-1b); }
.badge {
  margin-left: 12rpx; padding: 4rpx 10rpx; border-radius:16rpx;
  background:#fa541c; color:#fff; font-size: 18rpx; line-height: 24rpx;
}
.row-value { margin-left: auto; font-size: 24rpx; color:var(--text-5); }
.row-arrow { margin-left: 12rpx; font-size: 36rpx; color:var(--text-6); }

.footer {
  margin-top: auto; padding: 72rpx 0 56rpx;
  text-align: center; font-size: 22rpx; color:var(--text-6);
}
</style>
