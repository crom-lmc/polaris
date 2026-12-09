import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { fetchMe, sessionToken, type MeInfo } from '@/api/app'
import { clearTokens, getAccessToken, getAccountId, getAppCode, getNickname, setTokens } from '@/utils/token'

const APP_CODE = 'service'

export const useUserStore = defineStore('user', () => {
  const me = ref<MeInfo | null>(null)
  const ready = ref(false)
  const permissions = computed(() => me.value?.permissions || [])
  const permissionNames = computed<Record<string, string>>(() => me.value?.permissionNames || {})
  const menus = computed(() => me.value?.menus || [])
  const isSuperAdmin = computed(() => !!me.value?.superAdmin)
  const username = computed(() => me.value?.username || me.value?.name || '')
  const displayName = computed(() => getNickname() || me.value?.nickname || me.value?.name || username.value)
  const accountId = computed(() => getAccountId() || (me.value?.accountId != null ? String(me.value.accountId) : ''))

  function can(code: string): boolean {
    if (!me.value) return false
    return me.value.superAdmin || permissions.value.includes(code)
  }
  /** 取权限点展示名称：优先 SSO 配置名，取不到用兜底中文 */
  function permName(code: string, fallback: string): string {
    return permissionNames.value[code] || fallback
  }

  function applyMe(info: MeInfo) {
    me.value = info
    ready.value = true
  }

  async function bootstrap(): Promise<boolean> {
    const scoped = () => getAppCode() === APP_CODE
    if (ready.value && me.value) {
      if (scoped()) return true
      clearTokens(); me.value = null; ready.value = false
    }
    if (!getAccessToken()) {
      try {
        const res = await sessionToken(APP_CODE)
        setTokens(res.accessToken, res.refreshToken)
      } catch { return false }
    }
    if (!scoped()) {
      clearTokens(); me.value = null; ready.value = false
      return false
    }
    try {
      applyMe(await fetchMe())
      return true
    } catch {
      clearTokens(); me.value = null; ready.value = false
      return false
    }
  }

  function logout() {
    clearTokens(); me.value = null; ready.value = false
  }

  return { me, ready, permissions, menus, isSuperAdmin, username, displayName, accountId, can, permName, applyMe, bootstrap, logout }
})
