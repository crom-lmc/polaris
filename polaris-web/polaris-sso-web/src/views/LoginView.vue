<template>
  <div class="login-shell">
    <a-button
      type="text"
      class="theme-toggle"
      :title="theme.mode === 'dark' ? '切换到白天模式' : '切换到黑夜模式'"
      @click="theme.toggle()"
    >
      <ThemeToggleIcon :mode="theme.mode" />
    </a-button>
    <div class="login-card">
      <div class="brand">
        <div class="logo">SSO</div>
        <div>
          <h1>北极星钥·认证中心</h1>
          <p v-if="appName">正在登录「{{ appName }}」</p>
          <p v-else>一个账号，通行所有应用</p>
        </div>
      </div>

      <!-- 先判断登录态再渲染表单：否则从其他应用单点过来时会闪一下登录框 -->
      <div v-if="checking" class="checking">
        <a-spin />
        <span>正在检查登录状态…</span>
      </div>

      <template v-else>
        <a-alert
          v-if="message"
          :message="message"
          type="error"
          show-icon
          style="margin-bottom: 16px"
        />

        <a-tabs v-model:active-key="tab">
          <a-tab-pane key="password" tab="账号密码">
            <a-form :model="pwdForm" layout="vertical" @finish="handlePasswordLogin">
              <a-form-item
                label="登录名"
                name="username"
                :rules="[{ required: true, message: '请输入登录名' }]"
              >
                <a-input
                  v-model:value="pwdForm.username"
                  size="large"
                  placeholder="登录名"
                  autocomplete="username"
                />
              </a-form-item>

              <a-form-item
                label="密码"
                name="password"
                :rules="[{ required: true, message: '请输入密码' }]"
              >
                <a-input-password
                  v-model:value="pwdForm.password"
                  size="large"
                  placeholder="密码"
                  autocomplete="current-password"
                />
              </a-form-item>

              <a-button type="primary" size="large" block html-type="submit" :loading="submitting">
                登录
              </a-button>
            </a-form>
          </a-tab-pane>

          <a-tab-pane key="qrcode" tab="扫码登录">
            <div class="qr-panel">
              <div class="qr-frame">
                <a-qrcode
                  :value="qrSession?.qrValue || QR_PLACEHOLDER"
                  :size="180"
                  type="svg"
                  error-level="M"
                  color="#1f2329"
                  bg-color="#ffffff"
                />
                <!-- 生成中 / 已过期盖蒙层；二维码 DOM 始终保留，容器高度固定，刷新不闪烁 -->
                <div v-if="qrLoading || qrExpired" class="qr-mask">
                  <div v-if="qrLoading" class="qr-mask-loading">
                    <a-spin />
                    <span>正在生成二维码…</span>
                  </div>
                  <div v-else class="qr-mask-expired">
                    <ReloadOutlined class="qr-refresh-icon" />
                    <span class="qr-expired-text">二维码已过期</span>
                    <a-button type="primary" size="small" @click="refreshQrSession">点击刷新</a-button>
                  </div>
                </div>
              </div>
              <div class="qr-status" :class="{ done: qrStatus === 'CONFIRMED' }">{{ qrStatusText }}</div>
              <div v-if="qrCountdown > 0 && (qrStatus === 'WAITING' || qrStatus === 'SCANNED')" class="qr-countdown">
                有效期剩余 {{ qrCountdown }} 秒
              </div>
            </div>
          </a-tab-pane>

          <a-tab-pane key="email" tab="邮箱验证码">
            <a-form :model="emailForm" layout="vertical" @finish="handleEmailLogin">
              <a-form-item
                label="邮箱"
                name="email"
                :rules="[
                  { required: true, message: '请输入邮箱' },
                  { type: 'email', message: '邮箱格式不正确' }
                ]"
              >
                <a-input v-model:value="emailForm.email" size="large" placeholder="you@example.com" />
              </a-form-item>

              <a-form-item
                label="验证码"
                name="code"
                :rules="[{ required: true, message: '请输入验证码' }]"
              >
                <div class="code-row">
                  <a-input
                    v-model:value="emailForm.code"
                    size="large"
                    placeholder="6 位验证码"
                    :maxlength="6"
                  />
                  <a-button size="large" :disabled="countdown > 0" :loading="sending" @click="handleSendCode">
                    {{ countdown > 0 ? `${countdown}s` : '发送验证码' }}
                  </a-button>
                </div>
              </a-form-item>

              <a-button type="primary" size="large" block html-type="submit" :loading="submitting">
                登录
              </a-button>
            </a-form>
          </a-tab-pane>
        </a-tabs>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ReloadOutlined } from '@ant-design/icons-vue'
import { applyTicket, createQrSession, login, loginByEmail, pollQrSession, sendEmailCode } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { useThemeStore } from '@/stores/theme'
import ThemeToggleIcon from '@/components/ThemeToggleIcon.vue'
import type { QrSessionVO, TokenResponse } from '@/types'

const route = useRoute()
const router = useRouter()
const store = useUserStore()
const theme = useThemeStore()

/** 单点参数：?app=<应用编码>&redirect=<应用侧接收地址> */
const appCode = computed(() => (route.query.app as string) || '')
const redirectRaw = computed(() => (route.query.redirect as string) || '')

/**
 * 只接受站内相对路径做回跳。
 * 不做这层校验的话，?redirect=//evil.com 会把刚登录的用户直接送去钓鱼站。
 */
const safeInternalPath = computed(() => {
  const raw = redirectRaw.value
  if (raw && raw.startsWith('/') && !raw.startsWith('//')) {
    return raw
  }
  return ''
})

const tab = ref<'qrcode' | 'password' | 'email'>('password')
const checking = ref(true)
const submitting = ref(false)
const sending = ref(false)
const countdown = ref(0)
const message = ref('')
const appName = ref('')
let timer: number | undefined

/** 扫码登录状态 */
// 二维码占位值：会话未就绪时让 a-qrcode 始终渲染出图形，刷新期间容器尺寸不塌陷
const QR_PLACEHOLDER = 'https://polaris-sso.laimengchao.site/'
const qrSession = ref<QrSessionVO | null>(null)
const qrLoading = ref(false)
const qrExpired = ref(false)
const qrCountdown = ref(0)
const qrStatus = ref<'WAITING' | 'SCANNED' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED' | 'IDLE'>('IDLE')
const qrAccountLabel = ref('')
const qrStatusText = computed(() => {
  switch (qrStatus.value) {
    case 'WAITING': return '请使用北极星 App 扫一扫'
    case 'SCANNED': return `已扫描${qrAccountLabel.value ? `（${qrAccountLabel.value}）` : ''}，请在手机确认`
    case 'CONFIRMED': return '登录成功，正在跳转…'
    case 'CANCELLED': return '已在手机取消登录，请刷新二维码'
    case 'EXPIRED': return '二维码已过期，请点击刷新'
    default: return '正在准备二维码…'
  }
})
let qrPollTimer: number | undefined
let qrCountdownTimer: number | undefined

/** 启动 60 秒有效期倒计时：归零时置过期态、盖蒙层并停掉轮询 */
function startQrCountdown(seconds: number) {
  stopQrCountdown()
  qrCountdown.value = seconds
  qrCountdownTimer = window.setInterval(() => {
    if (qrCountdown.value > 0) qrCountdown.value -= 1
    if (qrCountdown.value <= 0) {
      stopQrCountdown()
      qrExpired.value = true
      qrStatus.value = 'EXPIRED'
      stopQrPolling()
    }
  }, 1000)
}
function stopQrCountdown() {
  if (qrCountdownTimer) {
    window.clearInterval(qrCountdownTimer)
    qrCountdownTimer = undefined
  }
}

const pwdForm = reactive({ username: '', password: '' })
const emailForm = reactive({ email: '', code: '' })

onMounted(async () => {
  // 全局退出：带 gl=1 跳过来，必须连本地令牌一起清掉并跳过静默登录检测
  if (route.query.gl === '1') {
    store.clear()
    checking.value = false
    if (tab.value === 'qrcode') void refreshQrSession()
    return
  }

  // 已有登录态（本地 token 或中心会话 cookie）→ 直接放行，不再让用户输密码
  const loggedIn = await store.bootstrap()
  if (!loggedIn) {
    checking.value = false
    if (tab.value === 'qrcode') void refreshQrSession()
    return
  }
  if (appCode.value) {
    await goToApp()
  } else {
    router.replace(safeInternalPath.value || '/dashboard')
  }
})

onUnmounted(() => {
  if (timer) window.clearInterval(timer)
  stopQrPolling()
  stopQrCountdown()
})

/** 扫码登录：创建会话并开始轮询；切换标签或卸载时立即停止 */
async function refreshQrSession() {
  stopQrPolling()
  stopQrCountdown()
  // 不清空 qrSession：刷新期间二维码 DOM 保持原样，仅盖 loading 蒙层，容器高度不变
  qrLoading.value = true
  qrExpired.value = false
  qrStatus.value = 'IDLE'
  qrAccountLabel.value = ''
  try {
    const res = await createQrSession()
    qrSession.value = res.data
    qrStatus.value = 'WAITING'
    startQrCountdown(res.data.expiresIn || 60)
    qrPollTimer = window.setInterval(() => { void pollQr() }, 1500)
  } catch (e: any) {
    qrSession.value = null
    qrCountdown.value = 0
    qrExpired.value = true
    message.value = e?.message || '二维码生成失败，请稍后重试'
  } finally {
    qrLoading.value = false
  }
}

function stopQrPolling() {
  if (qrPollTimer) {
    window.clearInterval(qrPollTimer)
    qrPollTimer = undefined
  }
}

async function pollQr() {
  const token = qrSession.value?.token
  if (!token || qrStatus.value === 'CONFIRMED') return
  try {
    const res = await pollQrSession(token)
    const data = res.data
    qrStatus.value = data.status
    if (data.status === 'SCANNED') {
      qrAccountLabel.value = data.accountLabel || ''
      return
    }
    if (data.status === 'CONFIRMED' && data.tokens) {
      stopQrPolling()
      stopQrCountdown()
      await afterLogin(data.tokens)
      return
    }
    if (data.status === 'CANCELLED' || data.status === 'EXPIRED') {
      stopQrPolling()
      stopQrCountdown()
      qrCountdown.value = 0
      qrExpired.value = true
    }
  } catch {
    // 轮询是后台探测：偶发网络失败不打断页面，下一次继续
  }
}

watch(tab, (next) => {
  if (checking.value) return
  if (next === 'qrcode') {
    if (!qrSession.value || qrStatus.value !== 'WAITING') {
      void refreshQrSession()
    } else {
      if (!qrPollTimer) qrPollTimer = window.setInterval(() => { void pollQr() }, 1500)
      // 回来时用剩余秒数续上倒计时，后端会话若已过期轮询会置为过期态
      if (qrCountdown.value > 0 && !qrCountdownTimer) startQrCountdown(qrCountdown.value)
    }
  } else {
    stopQrPolling()
    stopQrCountdown()
  }
})

/** 申请票据并跳回应用（单点的最后一步） */
async function goToApp() {
  try {
    const res = await applyTicket({
      appCode: appCode.value,
      redirect: redirectRaw.value || undefined
    })
    appName.value = res.data.appName
    message.value = ''
    // 用 replace 而不是 href：票据是一次性的，不允许用户按返回键回来重放
    window.location.replace(res.data.redirectTo)
  } catch (e: any) {
    checking.value = false
    message.value = e?.message || '无法跳转到该应用，请联系管理员确认授权'
  }
}

async function afterLogin(tokens: TokenResponse) {
  store.applyTokens(tokens)
  if (appCode.value) {
    await goToApp()
  } else {
    router.replace(safeInternalPath.value || '/dashboard')
  }
}

async function handlePasswordLogin() {
  message.value = ''
  submitting.value = true
  try {
    const res = await login({ username: pwdForm.username, password: pwdForm.password })
    await afterLogin(res.data)
  } catch (e: any) {
    message.value = e?.message || '登录失败'
  } finally {
    submitting.value = false
  }
}

async function handleEmailLogin() {
  message.value = ''
  submitting.value = true
  try {
    const res = await loginByEmail({ email: emailForm.email, code: emailForm.code })
    await afterLogin(res.data)
  } catch (e: any) {
    message.value = e?.message || '登录失败'
  } finally {
    submitting.value = false
  }
}

async function handleSendCode() {
  if (!emailForm.email) {
    message.value = '请先填写邮箱'
    return
  }
  sending.value = true
  try {
    await sendEmailCode({ email: emailForm.email })
    message.value = ''
    countdown.value = 60
    timer = window.setInterval(() => {
      countdown.value -= 1
      if (countdown.value <= 0 && timer) {
        window.clearInterval(timer)
        timer = undefined
      }
    }, 1000)
  } catch (e: any) {
    message.value = e?.message || '验证码发送失败'
  } finally {
    sending.value = false
  }
}
</script>

<style scoped>
.login-shell {
  min-height: 100vh;
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--login-shell-bg);
}

.theme-toggle {
  position: absolute;
  top: 20px;
  right: 20px;
}

.login-card {
  width: 420px;
  padding: 32px;
  background: var(--login-card-bg);
  border-radius: 12px;
  box-shadow: var(--login-card-shadow);
}

.brand {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 24px;
}

.logo {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  background: #2f54eb;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 15px;
}

.brand h1 {
  margin: 0;
  font-size: 18px;
}

.brand p {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.checking {
  height: 180px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: var(--muted);
  font-size: 13px;
}

.code-row {
  display: flex;
  gap: 8px;
}

.qr-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding-top: 4px;
}
/* 固定尺寸 + 相对定位：二维码/蒙层都落在同一盒子里，刷新或过期时容器高度不跳动 */
.qr-frame {
  position: relative;
  width: 202px;
  height: 202px;
  box-sizing: border-box;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 10px;
  background: #fff;
  border: 1px solid var(--border, #e5e7eb);
  border-radius: 12px;
  overflow: hidden;
}
.qr-mask {
  position: absolute;
  inset: 0;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.92);
  border-radius: 12px;
  line-height: 1.5;
}
.qr-mask-loading,
.qr-mask-expired {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--muted);
  font-size: 13px;
}
.qr-refresh-icon { font-size: 34px; color: var(--primary, #2f54eb); }
.qr-expired-text { color: var(--text, #1f2329); font-size: 14px; font-weight: 500; }
.qr-status {
  margin-top: 14px;
  font-size: 13px;
  color: var(--muted);
  text-align: center;
}
.qr-status.done { color: #2f54eb; }
.qr-countdown { margin-top: 4px; font-size: 12px; color: var(--muted); text-align: center; }
</style>
