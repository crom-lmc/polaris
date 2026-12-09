import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { fetchMe, sessionToken, type MeInfo } from '@/api/wiki'
import { clearTokens, getAccessToken, getAccountId, getAppCode, getNickname, setTokens } from '@/utils/token'

/** 登录态：令牌在 localStorage，身份/权限由网关 /api/auth/me 实时刷新。 */
export const useUserStore = defineStore('user', () => {
  const me = ref<MeInfo | null>(null)
  const ready = ref(false)

  const permissions = computed(() => me.value?.permissions || [])
  const permissionNames = computed<Record<string, string>>(() => me.value?.permissionNames || {})
  /** SSO 权限树下发的菜单：侧栏名称与顺序以此为准 */
  const menus = computed(() => me.value?.menus || [])
  const isSuperAdmin = computed(() => !!me.value?.superAdmin)
  const username = computed(() => me.value?.username || me.value?.name || '')
  /** 顶栏展示中文昵称（JWT nick claim），失败回退登录名。 */
  const displayName = computed(() => getNickname() || me.value?.nickname || me.value?.name || username.value)
  /**
   * 精确账号 ID：优先 JWT sub 字符串（雪花 ID 不丢精度），回退 /api/auth/me。
   * 供知识作者身份比对使用，勿用 me.accountId 的数字值比作者（会精度丢失）。
   */
  const accountId = computed(() => getAccountId() || (me.value?.accountId != null ? String(me.value.accountId) : ''))

  /** 按钮级权限判断：超管直接放行，与后端 @Permit 同口径。 */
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
    // 业务接口只认 wiki 域令牌；sso 域令牌能通过 /api/auth/me，但会被 wiki 的 @Permit 全部拒绝。
    const wikiScoped = () => getAppCode() === 'wiki'
    if (ready.value && me.value) {
      if (wikiScoped()) return true
      clearTokens()
      me.value = null
      ready.value = false
    }
    if (!getAccessToken()) {
      // 中心会话静默换票：从应用中心单点过来的用户走这里；探测接口不触发 401 跳转
      try {
        const res = await sessionToken('wiki')
        setTokens(res.accessToken, res.refreshToken)
      } catch {
        return false
      }
    }
    if (!wikiScoped()) {
      // 旧令牌或后端尚未支持 appCode：清掉后交给路由跳 OAuth 授权，重新签 wiki 域令牌
      clearTokens()
      me.value = null
      ready.value = false
      return false
    }
    try {
      applyMe(await fetchMe())
      return true
    } catch {
      clearTokens()
      me.value = null
      ready.value = false
      return false
    }
  }

  function logout() {
    clearTokens()
    me.value = null
    ready.value = false
  }

  return { me, ready, permissions, menus, isSuperAdmin, username, displayName, accountId, can, permName, applyMe, bootstrap, logout }
})
