<template>
  <view class="page" :class="themeClass">
    <!-- 品牌区：登录页不需要重复的导航栏标题，状态栏高度由页面顶部 padding 预留 -->
    <view class="brand">
      <image class="logo" src="/static/logo.png" mode="aspectFit" />
      <text class="brand-name">北极星</text>
      <text class="brand-sub">一个账号，通行所有应用</text>
    </view>

    <view v-if="checking" class="state">
      <view class="spinner"></view>
      <text class="state-text">正在检查登录状态…</text>
    </view>

    <view v-else class="card">
      <!-- Tab 切换 -->
      <view class="tabs">
        <view
          class="tab"
          :class="{ active: tab === 'password' }"
          @tap="switchTab('password')"
        >账号密码</view>
        <view
          class="tab"
          :class="{ active: tab === 'email' }"
          @tap="switchTab('email')"
        >邮箱验证码</view>
      </view>

      <view v-if="error" class="alert">{{ error }}</view>

      <!-- 账号密码 -->
      <view v-if="tab === 'password'" class="form">
        <view class="field">
          <text class="label">登录名</text>
          <input
            class="input"
            v-model="pwdForm.username"
            placeholder="请输入登录名"
            placeholder-class="ph"
            autocomplete="username"
            confirm-type="next"
            @input="error = ''"
          />
        </view>
        <view class="field">
          <text class="label">密码</text>
          <view class="password-row">
            <input
              class="input password-input"
              v-model="pwdForm.password"
              :password="!passwordVisible"
              placeholder="请输入密码"
              placeholder-class="ph"
              autocomplete="current-password"
              confirm-type="done"
              @input="error = ''"
            />
            <view
              class="password-toggle"
              role="button"
              :aria-label="passwordVisible ? '隐藏密码' : '显示密码'"
              @tap="passwordVisible = !passwordVisible"
            >
              <view class="eye-icon" :style="eyeMask(passwordVisible)" />
            </view>
          </view>
        </view>
        <button class="btn" v-bind="primaryBtn" :loading="submitting" @tap="onPasswordLogin">
          登录
        </button>
      </view>

      <!-- 邮箱验证码 -->
      <view v-else class="form">
        <view class="field">
          <text class="label">邮箱</text>
          <input
            class="input"
            v-model="emailForm.email"
            placeholder="you@example.com"
            placeholder-class="ph"
            confirm-type="next"
          />
        </view>
        <view class="field">
          <text class="label">验证码</text>
          <view class="code-row">
            <input
              class="input code-input"
              v-model="emailForm.code"
              placeholder="6 位验证码"
              placeholder-class="ph"
              :maxlength="6"
              confirm-type="done"
              @confirm="onEmailLogin"
            />
            <button
              class="code-btn"
              :disabled="countdown > 0 || sending"
              :loading="sending"
              @tap="onSendCode"
            >{{ countdown > 0 ? countdown + 's' : '发送验证码' }}</button>
          </view>
        </view>
        <button class="btn" v-bind="primaryBtn" :loading="submitting" @tap="onEmailLogin">
          登录
        </button>
      </view>

      <text class="tip">北极星 · 来源标记为 app</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { onBackPress } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'
import { themeClass } from '@/services/theme'

import { ref, reactive, onMounted, onUnmounted } from 'vue'
import { EYE_OPEN_URI, EYE_OFF_URI } from '@/services/icons'
import {
  isLoggedIn,
  loginWithPassword,
  loginWithEmail,
  sendEmailCode,
} from '@/auth/auth'
import { refreshPushBinding } from '@/services/push'

const tab = ref<'password' | 'email'>('password')
const checking = ref(true)
const submitting = ref(false)
const sending = ref(false)
const countdown = ref(0)
const error = ref('')
const primaryBtn: any = { type: 'primary' }

const pwdForm = reactive({ username: '', password: '' })
/** 密码明文查看开关：默认隐藏（闭眼），点击眼睛切换 */
const passwordVisible = ref(false)
/** 睁眼=明文、闭眼=密文；用 CSS mask + 主题色染色，和底导图标一致 */
const eyeMask = (visible: boolean) => ({
  '-webkit-mask-image': `url("${visible ? EYE_OPEN_URI : EYE_OFF_URI}")`,
  'mask-image': `url("${visible ? EYE_OPEN_URI : EYE_OFF_URI}")`,
})
const emailForm = reactive({ email: '', code: '' })

let timer: ReturnType<typeof setInterval> | null = null

function toast(title: string) {
  // #ifdef APP-PLUS || H5
  uni.showToast({ title, icon: 'none' })
  // #endif
}

function switchTab(next: 'password' | 'email') {
  tab.value = next
  error.value = ''
}

function goHome() {
  // 回开屏页再走一次版本检测：冷启动未登录时拿不到 scope 令牌，检测会静默放行
  uni.reLaunch({ url: '/pages/splash/index' })
}

onMounted(() => {
  // 已有有效根令牌：直接进首页，不重复登录
  if (isLoggedIn()) {
    goHome()
    return
  }
  checking.value = false
})

onUnmounted(() => {
  if (timer) clearInterval(timer)
})

function startCountdown() {
  countdown.value = 60
  timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0 && timer) {
      clearInterval(timer)
      timer = null
    }
  }, 1000)
}

function afterLogin() {
  toast('登录成功')
  // 冷启动时 initPush 取到 cid 但尚未登录、onShow 重试也早于登录完成，均错过绑定；
  // 登录成功后令牌已落地，这里补一次绑定，否则 cid 永远绑不上（设备表空、收不到推送）。
  refreshPushBinding()
  setTimeout(goHome, 400)
}

async function onPasswordLogin() {
  if (errorGuard(!pwdForm.username.trim(), '请输入登录名')) return
  if (errorGuard(!pwdForm.password, '请输入密码')) return
  submitting.value = true
  error.value = ''
  try {
    await loginWithPassword(pwdForm.username, pwdForm.password)
    afterLogin()
  } catch (e) {
    error.value = (e as Error).message || '登录失败'
  } finally {
    submitting.value = false
  }
}

async function onSendCode() {
  if (errorGuard(!emailForm.email.trim(), '请先填写邮箱')) return
  sending.value = true
  error.value = ''
  try {
    await sendEmailCode(emailForm.email)
    toast('验证码已发送')
    startCountdown()
  } catch (e) {
    error.value = (e as Error).message || '验证码发送失败'
  } finally {
    sending.value = false
  }
}

async function onEmailLogin() {
  if (errorGuard(!emailForm.email.trim(), '请先填写邮箱')) return
  if (errorGuard(!emailForm.code.trim(), '请输入验证码')) return
  submitting.value = true
  error.value = ''
  try {
    await loginWithEmail(emailForm.email, emailForm.code)
    afterLogin()
  } catch (e) {
    error.value = (e as Error).message || '登录失败'
  } finally {
    submitting.value = false
  }
}

function errorGuard(invalid: boolean, msg: string): boolean {
  if (!invalid) return false
  error.value = msg
  return true
}

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page {
  min-height: 100vh !important;
  background:linear-gradient(160deg, var(--tint-brand) 0%, var(--bg-page) 40%);
  padding: calc(var(--status-bar-height, 20px) + 40rpx) 40rpx 60rpx;
  box-sizing: border-box;
}

.brand {
  display: flex;
  flex-direction: column;
  align-items: center;
  margin-bottom: 56rpx;
}

.logo {
  width: 128rpx;
  height: 128rpx;
  box-shadow: 0 12rpx 32rpx rgba(47, 84, 235, 0.28);
}

.brand-name {
  margin-top: 24rpx;
  font-size: 44rpx;
  font-weight: 700;
  color:var(--text-1);
}

.brand-sub {
  margin-top: 8rpx;
  font-size: 24rpx;
  color:var(--text-4);
}

.state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 24rpx;
  padding: 120rpx 0;
}

.spinner {
  width: 56rpx;
  height: 56rpx;
  border:6rpx solid var(--line-brand);
  border-top-color:var(--primary);
  border-radius:50%;
  animation: spin 0.9s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

.state-text { font-size: 26rpx; color:var(--text-4); }

.card {
  background:var(--bg-card);
  border-radius:24rpx;
  padding: 40rpx 32rpx 32rpx;
  box-shadow: 0 8rpx 32rpx rgba(0, 0, 0, 0.06);
}

.tabs {
  display: flex; gap: 16rpx; padding: 16rpx 28rpx;
  background: var(--bg-card); border-radius: var(--radius-btn);
  margin-bottom: 40rpx;
}

.tab {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 10rpx 0; border-radius: 16rpx;
  font-size: 28rpx;
  color:var(--text-4);
  position: relative;
}

.tab.active {
  background: var(--tint-brand);
  color:var(--primary);
  font-weight: 600;
}

.tab.active::after { display: none;
  content: '';
  position: absolute;
  left: 25%;
  right: 25%;
  bottom: -2rpx;
  height: 4rpx;
  border-radius:4rpx;
  background:var(--primary);
}

.alert {
  background:var(--tint-danger);
  color:var(--danger);
  font-size: 24rpx;
  padding: 20rpx 24rpx;
  border-radius:12rpx;
  margin-bottom: 28rpx;
  line-height: 1.5;
}

.form .field { margin-bottom: 32rpx; }

.label {
  display: block;
  font-size: 26rpx;
  color:var(--text-2);
  margin-bottom: 12rpx;
  font-weight: 500;
}

.input {
  width: 100%;
  height: 88rpx;
  background:var(--bg-soft);
  border:2rpx solid var(--line);
  border-radius:12rpx;
  padding: 0 24rpx;
  font-size: 28rpx;
  color:var(--text-1);
  box-sizing: border-box;
}

.ph { color:var(--text-5); }

.password-row { position: relative; }
.password-input { padding-right: 120rpx; }
.password-toggle {
  position: absolute; right: 20rpx; top: 0; bottom: 0;
  display: flex; align-items: center; justify-content: center;
  width: 64rpx; z-index: 2;
}
.eye-icon {
  width: 40rpx; height: 40rpx;
  background-color: var(--primary);
  -webkit-mask-repeat: no-repeat; mask-repeat: no-repeat;
  -webkit-mask-position: center; mask-position: center;
  -webkit-mask-size: contain; mask-size: contain;
}

.code-row {
  display: flex;
  gap: 16rpx;
  align-items: center;
}

.code-input { flex: 1; }

.code-btn {
  width: 220rpx;
  height: 88rpx;
  line-height: 88rpx;
  margin: 0;
  padding: 0;
  font-size: 24rpx;
  color:var(--primary);
  background:var(--tint-brand);
  border:none;
  border-radius:12rpx;
}

.code-btn[disabled] {
  color:var(--text-5);
  background:var(--bg-fill);
}

.btn {
  width: 100%;
  height: 92rpx;
  line-height: 92rpx;
  margin-top: 8rpx;
  border-radius:12rpx;
  font-size: 28rpx;
  font-weight: 600;
}

.tip {
  display: block;
  text-align: center;
  font-size: 22rpx;
  color:var(--text-5);
  margin-top: 32rpx;
}
</style>
