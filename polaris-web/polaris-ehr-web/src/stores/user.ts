import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { fetchMe, fetchMenus, type MeInfo, type MenuMeta } from '@/api/ehr'
import { clearTokens, getAccessToken, getNickname } from '@/utils/token'

/** 登录态：令牌在 localStorage，身份/权限由 /api/ehr/me 实时刷新 */
export const useUserStore = defineStore('user', () => {
  const me = ref<MeInfo | null>(null)
  /** 侧栏菜单：名称/顺序/层级由后端 menus 决定 */
  const menus = ref<MenuMeta[]>([])
  const ready = ref(false)

  const permissions = computed(() => me.value?.permissions || [])
  /** 权限码→展示名：来自 /api/auth/me?app=xxx，与菜单同一次请求下发；自建 /me 不返回此字段 */
  const permissionNames = ref<Record<string, string>>({})
  const isSuperAdmin = computed(() => !!me.value?.superAdmin)
  const username = computed(() => me.value?.username || '')
  /** 顶栏展示名：优先 JWT 中文昵称，回退登录名（/me 的 username 是登录名） */
  const displayName = computed(() => getNickname() || username.value)

  /** 按钮级权限判断：超管直接放行，与后端 @Permit 口径一致 */
  function can(code: string): boolean {
    if (!me.value) return false
    return me.value.superAdmin || permissions.value.includes(code)
  }
  /** 取权限点展示名称：优先 SSO 配置名，取不到用兜底中文 */
  function permName(code: string, fallback: string): string {
    return permissionNames.value[code] || fallback
  }

  function canAny(...codes: string[]): boolean {
    return codes.some((code) => can(code))
  }

  function applyMe(info: MeInfo) {
    me.value = info
    ready.value = true
  }

  /** 有本地令牌则拉取身份，返回是否已登录 */
  async function bootstrap(): Promise<boolean> {
    if (ready.value && me.value) return true
    if (!getAccessToken()) return false
    try {
      const info = await fetchMe()
      applyMe(info)
      await loadMenus()
      return true
    } catch {
      clearTokens()
      return false
    }
  }


  /** 拉取侧栏菜单；失败不影响登录态（只是侧栏为空） */
  async function loadMenus() {
    try {
      const res = await fetchMenus()
      menus.value = [...(res?.menus || [])].sort((a, b) => a.sort - b.sort)
      permissionNames.value = { ...(res?.permissionNames || {}) }
    } catch {
      menus.value = []
      permissionNames.value = {}
    }
  }

  function logout() {
    clearTokens()
    me.value = null
    menus.value = []
    permissionNames.value = {}
    ready.value = false
  }

  return { menus, me, ready, permissions, isSuperAdmin, username, displayName, can, permName, canAny, applyMe, bootstrap, logout }
})
