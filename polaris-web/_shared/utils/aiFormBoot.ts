import { defineComponent, h, onUnmounted, ref } from 'vue'
import AiGenericForm from '../components/AiGenericForm.vue'

/**
 * 一次性应用入口引导：URL 带 ?aiForm= 时渲染配置驱动的通用核对表单，
 * 否则渲染原应用。接入后新增单据只需在 AI 管理端配置，无需再改任何前端代码。
 *
 * 注意：SSO 登录回跳（/callback）常由 vue-router 在应用内 replace 到目标地址，
 * 不会重新执行 main.ts，因此这里监听 history 变更并响应式重新判定，避免漏挂载。
 */
export function withAiGenericForm<T>(Root: T): ReturnType<typeof defineComponent> {
  return defineComponent({
    name: 'AiGenericFormGate',
    setup() {
      const tick = ref(0)
      const origPush = window.history.pushState
      const origReplace = window.history.replaceState
      const bump = () => { tick.value++ }
      window.history.pushState = function (...args: Parameters<History['pushState']>) {
        const result = origPush.apply(this, args)
        bump()
        return result
      }
      window.history.replaceState = function (...args: Parameters<History['replaceState']>) {
        const result = origReplace.apply(this, args)
        bump()
        return result
      }
      window.addEventListener('popstate', bump)
      onUnmounted(() => {
        window.history.pushState = origPush
        window.history.replaceState = origReplace
        window.removeEventListener('popstate', bump)
      })
      return () => {
        void tick.value
        const isGeneric = typeof window !== 'undefined'
          && new URLSearchParams(window.location.search).has('aiForm')
        return isGeneric ? h(AiGenericForm) : h(Root as any)
      }
    }
  })
}
