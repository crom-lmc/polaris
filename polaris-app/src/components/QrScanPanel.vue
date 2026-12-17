<template>
  <view class="page">
    <view class="hero">
      <view class="scan-frame">
        <view class="corner tl"></view><view class="corner tr"></view>
        <view class="corner bl"></view><view class="corner br"></view>
        <text class="scan-mark">扫</text>
      </view>
      <text class="hero-title">扫一扫登录电脑</text>
      <text class="hero-sub">扫描 PC 登录页二维码，确认后电脑自动登录</text>
    </view>

    <view v-if="!logged" class="card">
      <text class="empty-title">尚未登录</text>
      <text class="empty-desc">请先登录北极星 App，再来扫码确认电脑端登录。</text>
      <button class="primary" @tap="goLogin">去登录</button>
    </view>

    <view v-else-if="finished" class="card">
      <view class="result-icon">{{ finished === 'CONFIRM' ? '✓' : '×' }}</view>
      <text class="result-title">{{ finished === 'CONFIRM' ? '电脑端已登录' : '已取消登录' }}</text>
      <text class="result-desc">
        {{ finished === 'CONFIRM' ? '可以返回电脑继续操作，本页稍后自动关闭。' : '电脑端二维码已失效，需要重新扫码。' }}
      </text>
      <button class="primary" @tap="goBack">返回</button>
    </view>

    <view v-else-if="pending" class="card">
      <text class="card-head">确认电脑登录</text>
      <view class="info-row"><text class="info-label">登录目标</text><text class="info-value">{{ pending.targetName }}</text></view>
      <view class="info-row"><text class="info-label">当前账号</text><text class="info-value">{{ pending.accountLabel }}</text></view>
      <view class="info-row"><text class="info-label">有效期</text><text class="info-value">{{ pending.expiresIn }} 秒</text></view>
      <text class="tip">请确认这是你本人发起的登录；不是你操作请点取消。</text>
      <button class="primary" :loading="submitting" @tap="submit('CONFIRM')">确认登录</button>
      <button class="ghost" :disabled="submitting" @tap="submit('CANCEL')">取消</button>
    </view>

    <view v-else class="card">
      <button class="primary" :loading="scanning" @tap="startScan">开始扫码</button>
      <text v-if="error" class="error">{{ error }}</text>
      <view class="manual">
        <input
          v-model="manualCode"
          class="manual-input"
          placeholder="扫码失败可粘贴二维码内容"
          placeholder-class="ph"
        />
        <button class="ghost small" :disabled="loading" @tap="useManual">解析</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { themeClass } from '@/services/theme'
import { isLoggedIn } from '@/auth/auth'
import {
  confirmQrLogin,
  parseQrToken,
  scanQrLogin,
  type QrScanResult,
} from '@/services/qr-login-api'

const logged = ref(isLoggedIn())
const scanning = ref(false)
const loading = ref(false)
const submitting = ref(false)
const error = ref('')
const manualCode = ref('')
const qrToken = ref('')
const pending = ref<QrScanResult | null>(null)
const finished = ref<'CONFIRM' | 'CANCEL' | ''>('')
let backTimer: ReturnType<typeof setTimeout> | null = null

onShow(() => {
  logged.value = isLoggedIn()
})

function goLogin() {
  uni.reLaunch({ url: '/pages/login/index' })
}

function goBack() {
  if (backTimer) clearTimeout(backTimer)
  uni.navigateBack({
    fail: () => uni.switchTab({ url: '/pages/index/index' }),
  })
}

function startScan() {
  error.value = ''
  scanning.value = true
  uni.scanCode({
    onlyFromCamera: false,
    scanType: ['qrCode'],
    success: (res) => { void loadQr(res.result) },
    fail: (err) => {
      error.value = (err as { errMsg?: string })?.errMsg || '扫码失败，可粘贴二维码内容'
    },
    complete: () => { scanning.value = false },
  })
}

function useManual() {
  error.value = ''
  loadQr(manualCode.value)
}

async function loadQr(raw: string) {
  const token = parseQrToken(raw)
  if (!token) {
    error.value = '二维码内容无法识别，请确认是北极星登录二维码'
    return
  }
  loading.value = true
  error.value = ''
  try {
    qrToken.value = token
    pending.value = await scanQrLogin(token)
  } catch (e: any) {
    error.value = e?.message || '二维码已失效，请刷新电脑端二维码'
  } finally {
    loading.value = false
  }
}

async function submit(action: 'CONFIRM' | 'CANCEL') {
  if (!qrToken.value || submitting.value) return
  submitting.value = true
  error.value = ''
  try {
    await confirmQrLogin(qrToken.value, action)
    finished.value = action
    backTimer = setTimeout(goBack, 1500)
  } catch (e: any) {
    error.value = e?.message || '操作失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.page { min-height: 100vh; background: var(--bg-page); padding-bottom: 40rpx; }
.hero {
  display: flex; flex-direction: column; align-items: center;
  background: linear-gradient(135deg, #2f54eb 0%, #1d39c4 100%);
  padding: 80rpx 40rpx 70rpx; color: #fff;
}
.scan-frame { position: relative; width: 180rpx; height: 180rpx; display: flex; align-items: center; justify-content: center; }
.corner { position: absolute; width: 40rpx; height: 40rpx; border: 6rpx solid rgba(255,255,255,0.9); }
.tl { top: 0; left: 0; border-right: none; border-bottom: none; border-top-left-radius: 12rpx; }
.tr { top: 0; right: 0; border-left: none; border-bottom: none; border-top-right-radius: 12rpx; }
.bl { bottom: 0; left: 0; border-right: none; border-top: none; border-bottom-left-radius: 12rpx; }
.br { bottom: 0; right: 0; border-left: none; border-top: none; border-bottom-right-radius: 12rpx; }
.scan-mark { font-size: 72rpx; font-weight: 700; opacity: 0.92; }
.hero-title { margin-top: 28rpx; font-size: 36rpx; font-weight: 600; }
.hero-sub { margin-top: 10rpx; font-size: 22rpx; opacity: 0.82; text-align: center; }

.card { margin: 28rpx; padding: 32rpx 28rpx; background: var(--bg-card); border-radius: 20rpx; }
.card-head { display: block; font-size: 30rpx; font-weight: 600; color: var(--text-1); margin-bottom: 20rpx; }
.info-row { display: flex; justify-content: space-between; padding: 18rpx 0; border-bottom: 2rpx solid var(--line); }
.info-label { font-size: 26rpx; color: var(--text-5); }
.info-value { font-size: 26rpx; color: var(--text-2); }
.tip { display: block; font-size: 22rpx; color: var(--text-5); line-height: 1.6; margin: 24rpx 0; }
.empty-title { display: block; font-size: 30rpx; font-weight: 600; color: var(--text-1); }
.empty-desc { display: block; font-size: 24rpx; color: var(--text-5); line-height: 1.6; margin: 16rpx 0 32rpx; }
.result-icon {
  width: 96rpx; height: 96rpx; margin: 8rpx auto 20rpx; border-radius: 50%;
  background: var(--tint-brand); color: #2f54eb; font-size: 52rpx; font-weight: 600;
  display: flex; align-items: center; justify-content: center;
}
.result-title { display: block; text-align: center; font-size: 30rpx; font-weight: 600; color: var(--text-1); }
.result-desc { display: block; text-align: center; font-size: 24rpx; color: var(--text-5); line-height: 1.6; margin: 12rpx 0 32rpx; }

.primary {
  width: 100%; height: 84rpx; line-height: 84rpx; border-radius: 16rpx;
  background: #2f54eb; color: #fff; font-size: 28rpx; border: none;
}
.ghost {
  width: 100%; height: 84rpx; line-height: 84rpx; margin-top: 20rpx; border-radius: 16rpx;
  background: var(--bg-soft); color: var(--text-3); font-size: 28rpx; border: 2rpx solid var(--line);
}
.ghost.small { width: auto; height: 64rpx; line-height: 64rpx; margin: 0 0 0 16rpx; padding: 0 28rpx; font-size: 24rpx; }
.error { display: block; font-size: 24rpx; color: #d4380d; line-height: 1.5; margin-top: 20rpx; }
.manual { display: flex; align-items: center; margin-top: 28rpx; padding-top: 24rpx; border-top: 2rpx solid var(--line); }
.manual-input { flex: 1; height: 64rpx; font-size: 24rpx; color: var(--text-2); }
.ph { color: var(--text-5); }
</style>
