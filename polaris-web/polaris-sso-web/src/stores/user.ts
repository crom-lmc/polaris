import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import type { ApplicationVO, AuthUser, MenuMeta, SessionInfo, TokenResponse } from '@/types'
import { me, sessionToken } from '@/api/auth'
import { fetchMyApps } from '@/api/accounts'
import { clearTokens, getAccessToken, getRefreshToken, setTokens } from '@/utils/token'

/**
 * 登录态。
 *
 * 三条来源，按优先级：
 * 1. 本地 access token（正常使用中）；
 * 2. 中心会话 cookie（从其他应用单点跳过来，静默换 token，免再登录）；
 * 3. 都没有 → 需要走登录页。
 */
export const useUserStore = defineStore('user', () => {
  const user = ref<AuthUser | null>(null)
  /** 可访问应用的详情（含名称/地址），用于渲染「我的应用」 */
  const appList = ref<ApplicationVO[]>([])
  /** bootstrap 是否已执行过，避免路由守卫重复初始化 */
  const ready = ref(false)

  const permissions = computed(() => user.value?.permissions || [])
  const permissionNames = computed<Record<string, string>>(() => user.value?.permissionNames || {})
  /** 侧栏菜单：名称/顺序/层级由 SSO 下发的 menus 决定，前端不维护 */
  const menus = computed<MenuMeta[]>(() => [...(user.value?.menus || [])].sort((a, b) => a.sort - b.sort))
  const apps = computed(() => user.value?.apps || [])
  const isSuperAdmin = computed(() => !!user.value?.superAdmin)

  /** 按钮级权限判断：超管直接放行，与后端 @Permit 的口径一致 */
  function can(code: string): boolean {
    if (!user.value) return false
    return user.value.superAdmin || permissions.value.includes(code)
  }
  /** 取权限点展示名称：优先 SSO 配置名，取不到用兜底中文 */
  function permName(code: string, fallback: string): string {
    return permissionNames.value[code] || fallback
  }

  /** 应用级授权判断 */
  function hasApp(code: string): boolean {
    return apps.value.includes(code)
  }

  function applyTokens(tokens: TokenResponse) {
    setTokens(tokens.accessToken, tokens.refreshToken)
    if (tokens.user) {
      user.value = tokens.user
    }
  }

  function applySession(s: SessionInfo) {
    user.value = {
      accountId: s.accountId,
      username: s.username,
      nickname: s.nickname,
      avatarUrl: s.avatarUrl,
      superAdmin: s.superAdmin,
      permissions: s.permissions || [],
      permissionNames: s.permissionNames || {},
      menus: s.menus || [],
      apps: s.apps || []
    }
    appList.value = s.appList || []
  }

  /**
   * 强制刷新身份快照。权限名/菜单名在管理台改完后调用，让 permName()/menus
   * 立即反映最新配置，无需重新登录或刷新浏览器。
   * 失败时保留旧快照，不打断当前操作。
   */
  async function refreshMe() {
    if (!getAccessToken()) return
    try {
      const res = await me()
      user.value = res.data
      ready.value = true
    } catch {
      // 静默失败：令牌可能刚好过期，下次路由守卫 bootstrap 会再试
    }
  }

  /**
   * 初始化登录态。返回是否已登录。
   * 不抛异常——守卫拿到 false 就跳登录页，避免未登录时控制台一片红。
   */
  async function bootstrap(): Promise<boolean> {
    if (ready.value && user.value) return true

    // 1) 本地有 token：校验并刷新身份（权限/应用可能在别处被改过）
    if (getAccessToken()) {
      try {
        const res = await me()
        user.value = res.data
        await loadAppList()
        ready.value = true
        return true
      } catch {
        clearTokens()
      }
    }

    // 2) 没有可用 token：试中心会话（单点过来的用户走这里）
    try {
      // 没有会话 cookie 时必 401，属正常探测，不能触发「登录失效」的登出跳转
      const res = await sessionToken(true)
      applyTokens(res.data)
      await loadAppList()
      ready.value = true
      return true
    } catch {
      user.value = null
      appList.value = []
      ready.value = false
      return false
    }
  }

  /** 拉取「我的应用」详情；失败不影响主流程（只是少个磁贴） */
  async function loadAppList() {
    try {
      // 当前 access token 有效时即可查询，不依赖可能已失效的中心会话 cookie。
      const res = await fetchMyApps()
      appList.value = res.data || []
    } catch {
      appList.value = []
    }
  }

  function clear() {
    clearTokens()
    user.value = null
    appList.value = []
    ready.value = false
  }

  return {
    user,
    appList,
    ready,
    permissions,
    menus,
    apps,
    isSuperAdmin,
    can,
    permName,
    hasApp,
    applyTokens,
    applySession,
    bootstrap,
    refreshMe,
    loadAppList,
    clear,
    getRefreshToken
  }
})
