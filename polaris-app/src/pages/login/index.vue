<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="北极星" :show-back="false" />
    <!-- 品牌区 -->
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
          />
        </view>
        <view class="field">
          <text class="label">密码</text>
          <input
            class="input"
            v-model="pwdForm.password"
            :password="true"
            placeholder="请输入密码"
            placeholder-class="ph"
            autocomplete="current-password"
            confirm-type="done"
            @confirm="onPasswordLogin"
          />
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

<script setup lang="ts">import { themeClass } from '@/services/theme'
import AppNavbar from '@/components/AppNavbar.vue'

import { ref, reactive, onMounted, onUnmounted } from 'vue'
import {
  isLoggedIn,
  loginWithPassword,
  loginWithEmail,
  sendEmailCode,
} from '@/auth/auth'

const tab = ref<'password' | 'email'>('password')
const checking = ref(true)
const submitting = ref(false)
const sending = ref(false)
const countdown = ref(0)
const error = ref('')
const primaryBtn: any = { type: 'primary' }

const pwdForm = reactive({ username: '', password: '' })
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
  // 首页是 tabBar 页面，必须用 switchTab（reLaunch 无法跳转 tabBar 页）
  uni.switchTab({ url: '/pages/index/index' })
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
</script>

<style scoped>
.page {
  min-height: 100vh;
  background:linear-gradient(160deg, var(--tint-brand) 0%, var(--bg-page) 40%);
  padding: 80rpx 40rpx 60rpx;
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
  border-top-color:#2f54eb;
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
  display: flex;
  border-bottom:2rpx solid var(--line);
  margin-bottom: 40rpx;
}

.tab {
  flex: 1;
  text-align: center;
  padding: 16rpx 0 24rpx;
  font-size: 28rpx;
  color:var(--text-4);
  position: relative;
}

.tab.active {
  color:#2f54eb;
  font-weight: 600;
}

.tab.active::after {
  content: '';
  position: absolute;
  left: 25%;
  right: 25%;
  bottom: -2rpx;
  height: 4rpx;
  border-radius:4rpx;
  background:#2f54eb;
}

.alert {
  background:var(--tint-danger);
  color:#cf1322;
  font-size: 24rpx;
  padding: 18rpx 20rpx;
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
  color:#2f54eb;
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
  font-size: 30rpx;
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
