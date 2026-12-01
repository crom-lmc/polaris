import { ref } from 'vue'
import request from '@/api/request'

/**
 * 知识库审批开关（埋点 wiki.approval.enabled）。
 * 值形如 {"enabled":true|false}；读取失败 / 未配置一律按「关闭」处理（fail-close），
 * 避免埋点抖动导致审批入口意外出现。以后要打开，在埋点配置页把 enabled 改为 true 即可。
 */
const enabled = ref(false)
let loaded = false

export function useApprovalSwitch() {
  async function load() {
    try {
      const raw = await request.get<never, string | null>('/api/settings/public/embed/wiki.approval.enabled')
      if (raw) {
        const parsed = typeof raw === 'string' ? JSON.parse(raw) : raw
        enabled.value = !!(parsed && parsed.enabled === true)
      } else {
        enabled.value = false
      }
    } catch {
      enabled.value = false
    } finally {
      loaded = true
    }
  }

  function ensureLoaded() {
    if (!loaded) void load()
  }

  return { enabled, load, ensureLoaded }
}
