<template>
  <view class="page" :class="themeClass">
    <AppNavbar title="修改密码" />

    <view class="card">
      <view class="card-title">账号安全</view>
      <text class="intro">修改密码后需要重新登录，请使用新密码登录后再返回应用。</text>

      <view class="field">
        <text class="label">原密码</text>
        <view class="input-wrap">
          <input
            class="input"
            v-model="form.oldPassword"
            :password="!visible.oldPassword"
            placeholder="请输入当前密码"
            placeholder-class="ph"
            autocomplete="current-password"
          />
          <view
            class="toggle"
            role="button"
            :aria-label="visible.oldPassword ? '隐藏密码' : '显示密码'"
            @tap="visible.oldPassword = !visible.oldPassword"
          >
            <view class="eye-icon" :style="eyeMask(visible.oldPassword)" />
          </view>
        </view>
      </view>

      <view class="field">
        <text class="label">新密码</text>
        <view class="input-wrap">
          <input
            class="input"
            v-model="form.newPassword"
            :password="!visible.newPassword"
            placeholder="请设置新密码"
            placeholder-class="ph"
            autocomplete="new-password"
          />
          <view
            class="toggle"
            role="button"
            :aria-label="visible.newPassword ? '隐藏密码' : '显示密码'"
            @tap="visible.newPassword = !visible.newPassword"
          >
            <view class="eye-icon" :style="eyeMask(visible.newPassword)" />
          </view>
        </view>
        <view v-if="form.newPassword" class="checks">
          <view v-for="c in checkResult.checks" :key="c.key" class="check" :class="{ ok: c.ok }">
            <text class="check-mark">{{ c.ok ? '✓' : '○' }}</text>
            <text>{{ c.label }}</text>
          </view>
        </view>
        <text v-if="form.newPassword && !checkResult.ok" class="error">{{ checkResult.error }}</text>
      </view>

      <view class="field">
        <text class="label">确认新密码</text>
        <view class="input-wrap">
          <input
            class="input"
            v-model="form.confirm"
            :password="!visible.confirm"
            placeholder="再次输入新密码"
            placeholder-class="ph"
            autocomplete="new-password"
          />
          <view
            class="toggle"
            role="button"
            :aria-label="visible.confirm ? '隐藏密码' : '显示密码'"
            @tap="visible.confirm = !visible.confirm"
          >
            <view class="eye-icon" :style="eyeMask(visible.confirm)" />
          </view>
        </view>
        <text v-if="form.confirm && form.confirm !== form.newPassword" class="error">两次输入不一致</text>
      </view>

      <button class="submit" :disabled="submitting" @tap="onSubmit">
        {{ submitting ? '提交中…' : '提交并重新登录' }}
      </button>
    </view>
  </view>
</template>

<script setup lang="ts">import { onBackPress } from '@dcloudio/uni-app'
import { handlePageBackPress } from '@/core/back-exit'

import { computed, reactive, ref } from 'vue'
import { EYE_OPEN_URI, EYE_OFF_URI } from '@/services/icons'
import AppNavbar from '@/components/AppNavbar.vue'
import { themeClass } from '@/services/theme'
import { logout } from '@/auth/auth'
import { unbindPush } from '@/services/push'
import { tokenStore } from '@/auth/token-store'
import { request } from '@/core/network/http'
import { changeMyPassword } from '@/services/business-api'

const form = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const visible = reactive({ oldPassword: false, newPassword: false, confirm: false })
const submitting = ref(false)

/** 睁眼=明文、闭眼=密文；用 CSS mask + 主题色染色，与登录页一致 */
const eyeMask = (visible: boolean) => ({
  '-webkit-mask-image': `url("${visible ? EYE_OPEN_URI : EYE_OFF_URI}")`,
  'mask-image': `url("${visible ? EYE_OPEN_URI : EYE_OFF_URI}")`,
})

/** 与账号中心 PasswordPolicy 一致：长度≥8、禁危险字符、四类字符至少三类。 */
const DANGEROUS = '<>"\'\\`|;&$(){}[]%~ \t'
const MIN_LEN = 8

function checkPassword(pwd: string) {
  const chars = [...pwd]
  const isUpper = (c: string) => c >= 'A' && c <= 'Z'
  const isLower = (c: string) => c >= 'a' && c <= 'z'
  const isDigit = (c: string) => c >= '0' && c <= '9'
  const isSpecial = (c: string) => !isUpper(c) && !isLower(c) && !isDigit(c) && !DANGEROUS.includes(c)
  const checks = [
    { key: 'len', label: `至少 ${MIN_LEN} 位`, ok: pwd.length >= MIN_LEN },
    { key: 'upper', label: '包含大写字母', ok: chars.some(isUpper) },
    { key: 'lower', label: '包含小写字母', ok: chars.some(isLower) },
    { key: 'digit', label: '包含数字', ok: chars.some(isDigit) },
    { key: 'special', label: '包含特殊字符', ok: chars.some(isSpecial) },
  ]
  const danger = chars.find((c) => DANGEROUS.includes(c))
  const types = checks.filter((c) => c.key !== 'len' && c.ok).length
  let error = ''
  if (!pwd) error = '请输入新密码'
  else if (pwd.length < MIN_LEN) error = `密码至少 ${MIN_LEN} 位`
  else if (danger) error = `密码包含不允许的字符：${danger === ' ' ? '空格' : danger}`
  else if (types < 3) error = '大写字母、小写字母、数字、特殊字符至少满足 3 类'
  return { ok: !error, error, checks }
}

const checkResult = computed(() => checkPassword(form.newPassword))

function toast(title: string) {
  uni.showToast({ title, icon: 'none' })
}

/** 先调用认证域登出吊销中心会话；网络失败也继续本地登出，不能卡在“已改密仍登录”状态。 */
async function revokeSession() {
  const root = tokenStore.getRoot()
  if (!root?.accessToken) return
  try {
    await request({
      url: '/api/auth/logout',
      method: 'POST',
      data: { refreshToken: root.refreshToken || '' },
      header: { Authorization: `${root.tokenType || 'Bearer'} ${root.accessToken}` },
    })
  } catch {
    // 忽略：本地令牌随后清除，旧令牌自然过期
  }
}

async function onSubmit() {
  if (!form.oldPassword) return toast('请输入原密码')
  if (!checkResult.value.ok) return toast(checkResult.value.error)
  if (form.confirm !== form.newPassword) return toast('两次输入不一致')

  submitting.value = true
  uni.showLoading({ title: '提交中' })
  try {
    await changeMyPassword(form.oldPassword, form.newPassword)
    await revokeSession()
    unbindPush()
    logout()
    uni.hideLoading()
    toast('密码已修改，请使用新密码重新登录')
    setTimeout(() => uni.reLaunch({ url: '/pages/login/index' }), 600)
  } catch (e) {
    uni.hideLoading()
    toast((e as Error)?.message || '修改失败')
  } finally {
    submitting.value = false
  }
}

onBackPress((options) => handlePageBackPress(options.from))
</script>

<style scoped>
.page { box-sizing: border-box; min-height: 100vh; background: var(--bg-page); }
.card {
  background: var(--bg-card); margin: 24rpx 28rpx; border-radius: 20rpx;
  padding: 12rpx 28rpx 32rpx; box-shadow: 0 6rpx 24rpx rgba(0, 0, 0, 0.04);
}
.card-title { font-size: 28rpx; font-weight: 600; color: var(--text-1); padding: 20rpx 0 8rpx; }
.intro { display: block; font-size: 24rpx; color: var(--text-5); line-height: 1.6; margin-bottom: 24rpx; }
.field { margin-top: 28rpx; }
.label { display: block; font-size: 26rpx; color: var(--text-2); margin-bottom: 12rpx; font-weight: 500; }
.input-wrap { position: relative; }
.input {
  width: 100%; height: 88rpx; box-sizing: border-box;
  background: var(--bg-soft); border: 2rpx solid var(--line); border-radius: 12rpx;
  padding: 0 120rpx 0 24rpx; font-size: 28rpx; color: var(--text-1);
}
.ph { color: var(--text-5); }
.toggle {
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
.checks { display: flex; flex-wrap: wrap; gap: 12rpx 20rpx; margin-top: 16rpx; }
.check { display: flex; align-items: center; gap: 6rpx; font-size: 24rpx; color: var(--text-5); }
.check.ok { color: var(--primary); }
.check-mark { font-size: 24rpx; }
.error { display: block; font-size: 24rpx; color: var(--danger); margin-top: 12rpx; line-height: 1.5; }
.submit {
  width: 100%; height: 92rpx; line-height: 92rpx; margin-top: 40rpx;
  border-radius: 12rpx; font-size: 28rpx; font-weight: 600;
  color: var(--on-accent); background: var(--primary); border: none;
}
.submit[disabled] { opacity: 0.6; }
</style>
