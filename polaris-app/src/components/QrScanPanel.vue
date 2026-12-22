<template>
  <view class="scan-page">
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
      <view class="info-row">
        <text class="info-label">有效期</text>
        <text class="info-value" :class="{ expired: countdown <= 0 }">
          {{ countdown > 0 ? countdown + ' 秒' : '已过期' }}
        </text>
      </view>
      <text v-if="countdown <= 0" class="expired-tip">二维码已过期，请返回电脑端刷新后重新扫码</text>
      <text v-else class="tip">请确认这是你本人发起的登录；不是你操作请点取消。</text>
      <button
        class="primary"
        :class="{ disabled: countdown <= 0 }"
        :disabled="countdown <= 0 || submitting"
        :loading="submitting"
        @tap="submit('CONFIRM')"
      >确认登录</button>
      <button class="ghost" :disabled="submitting" @tap="submit('CANCEL')">取消</button>
    </view>

    <view v-else class="card">
      <button class="primary" :loading="scanning" @tap="startScan">开始扫码</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref, onUnmounted } from 'vue'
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
const submitting = ref(false)
const qrToken = ref('')
const pending = ref<QrScanResult | null>(null)
const countdown = ref(0)
const finished = ref<'CONFIRM' | 'CANCEL' | ''>('')
let backTimer: ReturnType<typeof setTimeout> | null = null
let countdownTimer: ReturnType<typeof setInterval> | null = null

onShow(() => {
  logged.value = isLoggedIn()
})

onUnmounted(() => {
  stopCountdown()
  if (backTimer) clearTimeout(backTimer)
})

/** 有效期倒计时：从后端返回的剩余秒数开始递减，归零后停止并置灰确认按钮。 */
function startCountdown(seconds: number) {
  stopCountdown()
  countdown.value = Math.max(0, Math.floor(seconds || 0))
  countdownTimer = setInterval(() => {
    if (countdown.value > 0) countdown.value -= 1
    if (countdown.value <= 0) stopCountdown()
  }, 1000)
}

function stopCountdown() {
  if (countdownTimer) {
    clearInterval(countdownTimer)
    countdownTimer = null
  }
}

function goLogin() {
  uni.reLaunch({ url: '/pages/login/index' })
}

function goBack() {
  if (backTimer) clearTimeout(backTimer)
  uni.navigateBack({
    fail: () => uni.switchTab({ url: '/pages/index/index' }),
  })
}

/** 失败原因弹窗：确定按钮即“复制”，点按把原因写入剪贴板便于反馈排查。 */
function showError(message: string) {
  const content = message || '操作失败，请稍后重试'
  uni.showModal({
    title: '扫码失败',
    content,
    confirmText: '复制',
    cancelText: '关闭',
    success: (res) => {
      if (res.confirm) {
        uni.setClipboardData({
          data: content,
          success: () => uni.showToast({ title: '已复制', icon: 'none' }),
        })
      }
    },
  })
}

function startScan() {
  scanning.value = true
  uni.scanCode({
    onlyFromCamera: false,
    scanType: ['qrCode'],
    success: (res) => { void loadQr(res.result) },
    fail: (err) => {
      const detail = (err as { errMsg?: string })?.errMsg || ''
      // 用户主动取消/返回属于正常操作，不弹错误提示
      if (/cancel/i.test(detail)) return
      showError(`扫码失败：${detail || '相机未获取到二维码内容'}`)
    },
    complete: () => { scanning.value = false },
  })
}

async function loadQr(raw: string) {
  stopCountdown()
  try {
    const token = parseQrToken(raw)
    if (!token) {
      showError('二维码内容无法识别，请确认扫描的是北极星电脑端登录二维码')
      return
    }
    qrToken.value = token
    const result = await scanQrLogin(token)
    pending.value = result
    startCountdown(result.expiresIn)
  } catch (e: any) {
    showError(e?.message || '二维码已失效，请刷新电脑端二维码后重试')
  }
}

async function submit(action: 'CONFIRM' | 'CANCEL') {
  if (!qrToken.value || submitting.value) return
  if (action === 'CONFIRM' && countdown.value <= 0) return
  submitting.value = true
  try {
    await confirmQrLogin(qrToken.value, action)
    stopCountdown()
    finished.value = action
    backTimer = setTimeout(goBack, 1500)
  } catch (e: any) {
    showError(e?.message || '操作失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
/* 本面板嵌在 feature 页面（外层 .page 已铺满一屏）。这里若再用 min-height:100vh
   会与导航栏占位叠加超过一屏、撑出滚动条，故高度由内容撑开即可。 */
.scan-page { background: var(--bg-page); padding-bottom: 40rpx; }
.hero {
  display: flex; flex-direction: column; align-items: center;
  background: var(--primary);
  padding: 80rpx 40rpx 70rpx; color: var(--on-accent);
}
.scan-frame { position: relative; width: 180rpx; height: 180rpx; display: flex; align-items: center; justify-content: center; }
.corner { position: absolute; width: 40rpx; height: 40rpx; border: 6rpx solid rgba(255,255,255,0.9); }
.tl { top: 0; left: 0; border-right: none; border-bottom: none; border-top-left-radius: 12rpx; }
.tr { top: 0; right: 0; border-left: none; border-bottom: none; border-top-right-radius: 12rpx; }
.bl { bottom: 0; left: 0; border-right: none; border-top: none; border-bottom-left-radius: 12rpx; }
.br { bottom: 0; right: 0; border-left: none; border-top: none; border-bottom-right-radius: 12rpx; }
.scan-mark { font-size: 44rpx; font-weight: 700; opacity: 0.92; }
.hero-title { margin-top: 28rpx; font-size: 34rpx; font-weight: 600; }
.hero-sub { margin-top: 10rpx; font-size: 22rpx; opacity: 0.82; text-align: center; }

.card { margin: 24rpx 28rpx; padding: 28rpx; background: var(--bg-card); border-radius: 20rpx; }
.card-head { display: block; font-size: 28rpx; font-weight: 600; color: var(--text-1); margin-bottom: 20rpx; }
.info-row { display: flex; justify-content: space-between; padding: 18rpx 0; border-bottom: 2rpx solid var(--line); }
.info-label { font-size: 26rpx; color: var(--text-5); }
.info-value { font-size: 26rpx; color: var(--text-2); }
.info-value.expired { color: var(--fg-warn); }
.tip { display: block; font-size: 22rpx; color: var(--text-5); line-height: 1.6; margin: 24rpx 0; }
.expired-tip { display: block; font-size: 22rpx; color: var(--fg-warn); line-height: 1.6; margin: 16rpx 0 24rpx; }
.empty-title { display: block; font-size: 28rpx; font-weight: 600; color: var(--text-1); }
.empty-desc { display: block; font-size: 24rpx; color: var(--text-5); line-height: 1.6; margin: 16rpx 0 32rpx; }
.result-icon {
  width: 96rpx; height: 96rpx; margin: 8rpx auto 20rpx; border-radius: 50%;
  background: var(--tint-brand); color: var(--primary); font-size: 44rpx; font-weight: 600;
  display: flex; align-items: center; justify-content: center;
}
.result-title { display: block; text-align: center; font-size: 28rpx; font-weight: 600; color: var(--text-1); }
.result-desc { display: block; text-align: center; font-size: 24rpx; color: var(--text-5); line-height: 1.6; margin: 12rpx 0 32rpx; }

.primary {
  width: 100%; height: 84rpx; line-height: 84rpx; border-radius: 20rpx;
  background: var(--primary); color: var(--on-accent); font-size: 28rpx; border: none;
}
.primary.disabled { background: var(--text-6); color: var(--bg-fill); }
.ghost {
  width: 100%; height: 84rpx; line-height: 84rpx; margin-top: 20rpx; border-radius: 20rpx;
  background: var(--bg-soft); color: var(--text-3); font-size: 28rpx; border: 2rpx solid var(--line);
}
</style>
