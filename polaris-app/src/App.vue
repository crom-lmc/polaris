<script setup lang="ts">
import { onLaunch, onShow, onHide } from '@dcloudio/uni-app'
import { config } from '@/config'
import { emit, EV_OAUTH_CALLBACK, EV_DEEPLINK } from '@/shared/bus'
import { handleDeepLink } from '@/core/deeplink/router'
import { authenticate } from '@/core/security/biometrics'

// 冷启动/热启动：App 端通过 plus.globalEvent 接收 polaris:// 回跳与业务深链
// #ifdef APP-PLUS
function handleScheme(url: string) {
  if (!url) return
  if (url.startsWith('polaris://oauth/')) {
    // OAuth 回调：交给登录页换令牌
    emit(EV_OAUTH_CALLBACK, url)
    return
  }
  // 业务深链
  emit(EV_DEEPLINK, url)
  handleDeepLink(url)
}

onLaunch(() => {
  const p = plus as unknown as {
    globalEvent?: { addEventListener?: (name: string, cb: (e: { url?: string }) => void) => void }
    runtime?: { arguments?: unknown }
  }
  // 冷启动：从启动参数取 scheme
  if (p?.globalEvent && p.runtime?.arguments) {
    const args = p.runtime.arguments
    const url = typeof args === 'string' ? args : (args as { url?: string })?.url
    if (url) setTimeout(() => handleScheme(url), 300)
  }
  // 热启动：监听 scheme 事件
  p?.globalEvent?.addEventListener?.('scheme', (e: { url?: string }) => {
    if (e?.url) handleScheme(e.url)
  })
})

let wasBackground = false

/** 生物锁失败时阻断交互：反复校验直到通过；无硬件/未开启按配置放行。 */
function requestUnlock() {
  authenticate('已从后台恢复，请验证身份以继续访问北极星').then((outcome) => {
    if (outcome === 'passed' || outcome === 'unavailable') return
    uni.showModal({
      title: '身份验证未通过',
      content: '请验证指纹或面容后继续使用北极星',
      confirmText: '重试验证',
      showCancel: false,
      success: () => requestUnlock(),
    })
  })
}

onShow(() => {
  // 从后台恢复且已登录时，触发生物锁二次校验
  if (wasBackground && config.biometricEnabled) requestUnlock()
  wasBackground = false
})
onHide(() => { wasBackground = true })
// #endif

// #ifndef APP-PLUS
onLaunch(() => {})
// #endif
</script>

<style>
page { background: #f5f6f8; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; }
</style>
