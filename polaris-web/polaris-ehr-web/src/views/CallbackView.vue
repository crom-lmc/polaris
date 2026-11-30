<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { consumeState, exchangeCode, callbackUrl, takeRedirect, gotoAuthorize } from '@/api/ehr'
import { setTokens } from '@/utils/token'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const store = useUserStore()
const error = ref('')

/** 换票失败自动重试次数上限：授权码是一次性的，偶发 400 多为并发/重复回调，重新签码 usually 一次就好 */
const RETRY_KEY = 'ehr_oauth_retry'
const MAX_RETRY = 2

function retryCount(): number {
  try { return Number(sessionStorage.getItem(RETRY_KEY) || 0) || 0 } catch { return 0 }
}
function bumpRetry(): number {
  const n = retryCount() + 1
  try { sessionStorage.setItem(RETRY_KEY, String(n)) } catch { /* ignore */ }
  return n
}
function clearRetry() {
  try { sessionStorage.removeItem(RETRY_KEY) } catch { /* ignore */ }
}

/** 换票失败后不要只给「返回首页」——用户回首页还是会被踢回来，直接重走授权 */
function retry() {
  clearRetry()
  gotoAuthorize(takeRedirect())
}

onMounted(async () => {
  const url = new URL(window.location.href)
  const code = url.searchParams.get('code')
  const state = url.searchParams.get('state')
  const expected = consumeState()

  if (!code) {
    // expired=1 表示接口 401 被踢回来：中心会话多半已在别的应用里被登出，
    // 这里不该停在「授权失败」错误页，直接重走授权——没有会话就会落到统一登录页
    if (url.searchParams.get('expired') === '1') {
      retry()
      return
    }
    error.value = url.searchParams.get('error_description') || '授权失败：未返回授权码'
    return
  }
  if (expected && state && expected !== state) {
    console.warn('[callback] state mismatch, continue without blocking', { expected, state })
  }
  try {
    const res: any = await exchangeCode(code, callbackUrl())
    setTokens(res.data?.accessToken || res.accessToken, res.data?.refreshToken || res.refreshToken)
    clearRetry()
    await store.bootstrap()
    router.replace(takeRedirect())
  } catch (e: any) {
    // 授权码是一次性的：同一 code 被重复消费/抢跑时会 400 invalid_grant，
    // 自动重新签一个码重试，避免用户停在「登录失败」页反复手点。
    const n = bumpRetry()
    if (n <= MAX_RETRY) {
      console.warn(`[callback] 换票失败，第 ${n} 次自动重新授权`, e)
      gotoAuthorize(takeRedirect())
      return
    }
    error.value = e?.message || '换取令牌失败'
  }
})
</script>

<template>
  <div class="callback">
    <a-card v-if="error" style="max-width: 460px" title="登录失败">
      <a-alert type="error" show-icon :message="error" style="margin-bottom: 16px" />
      <a-space>
        <a-button type="primary" @click="retry">重新登录</a-button>
        <a-button @click="() => router.replace('/')">返回首页</a-button>
      </a-space>
    </a-card>
    <a-spin v-else size="large" tip="正在登录人力中心…" />
  </div>
</template>

<style scoped>
.callback {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg-page);
}
</style>
