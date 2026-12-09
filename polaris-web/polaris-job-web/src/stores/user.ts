import { defineStore } from 'pinia'
import request from '@/api/request'
import {
  clearTokens,
  getAccessToken,
  getNickname,
  getRefreshToken,
  setAccessToken,
  setRefreshToken,
  getAccountId,
  setAccountId,
  getAccountName,
  setAccountName,
  getAccountSuper,
  setAccountSuper,
  getAccountPerms,
  setAccountPerms
} from '@/utils/token'

/** 统一账号中心 sso-web 的 /authorize 页（授权码签发入口） */
export const SSO_ORIGIN = import.meta.env.VITE_SSO_ORIGIN ||
  (import.meta.env.DEV ? 'http://localhost:5173' : 'https://polaris-sso.laimengchao.site')

/** 当前 job-web 的回调地址，必须与统一账号中心里 job 应用的 baseUrl 同 origin */
export function callbackUrl(): string {
  return window.location.origin + '/callback'
}

/**
 * 登录后要回跳的地址。回调页自身不能作为目标——否则换到令牌后又落回
 * /callback（无 code、带 expired=1），再次触发授权，形成无限跳转。
 */
function safeRedirect(target?: string): string {
  const t = (target || window.location.pathname + window.location.search).trim()
  if (!t || t === '/' || t.startsWith('/callback')) return '/dashboard'
  return t
}

const OAUTH_STATES_KEY = 'job_oauth_states'
const OAUTH_REDIRECT_KEY = 'job_oauth_redirect'
const OAUTH_AT_KEY = 'job_oauth_at'

interface MenuMeta {
  code: string
  name: string
  sort: number
  parentCode?: string | null
}

interface MeInfo {
  accountId: number | string
  username: string
  superAdmin: boolean
  appCode: string
  permissions: string[]
  permissionNames?: Record<string, string>
}

export const useUserStore = defineStore('user', {
  state: () => ({
    accountId: getAccountId(),
    accountName: getAccountName(),
    superAdmin: getAccountSuper(),
    perms: getAccountPerms(),
    menus: [] as MenuMeta[],
    permissionNames: {} as Record<string, string>
  }),
  getters: {
    loggedIn: () => !!getAccessToken(),
    /** 顶栏展示名：优先 JWT 中文昵称，回退登录名（accountName 来自 /me） */
    displayName: (s) => getNickname() || s.accountName,
    hasPerm: (s) => (code: string) => s.superAdmin || s.perms.includes(code),
    hasAny: (s) => (codes: string[]) => s.superAdmin || codes.some((c) => s.perms.includes(c)),
    /** 权限点展示名（后台改 sso_permission.name 即生效）；未配置回退默认名 */
    permName: (s) => (code: string, fallback: string) => s.permissionNames[code] || fallback
  },
  actions: {
    /** 跳统一账号中心签授权码（浏览器整页跳转，不是接口调用） */
    gotoAuthorize(redirect?: string) {
      const target = safeRedirect(redirect)
      const state = Math.random().toString(36).slice(2) + Date.now().toString(36)
      try {
        // 首屏并发几个接口同时 401 时会连续触发本方法：
        // 只让第一次真正跳转，否则浏览器按先发起的 state 跳走，回调时必然校验失败
        const now = Date.now()
        if (now - Number(sessionStorage.getItem(OAUTH_AT_KEY) || 0) < 1500) return
        sessionStorage.setItem(OAUTH_AT_KEY, String(now))
        // 保留最近几个 state：并发或手快重复授权时，回调带回来的可能是较早那个
        const prev: string[] = JSON.parse(sessionStorage.getItem(OAUTH_STATES_KEY) || '[]')
        sessionStorage.setItem(OAUTH_STATES_KEY, JSON.stringify([...prev, state].slice(-5)))
        sessionStorage.setItem(OAUTH_REDIRECT_KEY, target)
      } catch {
        /* 隐私模式下 sessionStorage 可能不可用 */
      }
      const url =
        `${SSO_ORIGIN}/authorize?response_type=code` +
        `&client_id=job&redirect_uri=${encodeURIComponent(callbackUrl())}` +
        `&state=${encodeURIComponent(state)}`
      window.location.replace(url)
    },
    async ensureLogin() {
      if (this.loggedIn) return
      this.gotoAuthorize()
    },
    async exchangeToken(code: string, redirectUri: string = callbackUrl()) {
      // 只传 code 与 redirectUri，appSecret 由后端 AdminAuthController 代持
      const data = await request.post<never, { accessToken: string; refreshToken?: string }>(
        '/api/jobs/auth/exchange',
        { code, redirectUri }
      )
      setAccessToken(data.accessToken)
      if (data.refreshToken) setRefreshToken(data.refreshToken)
      await this.fetchMe()
    },
    /** 令牌对应的身份与全量权限（网关验签后注入可信头，本服务直接取） */
    async fetchMe() {
      const me = await request.get<never, MeInfo>('/api/jobs/auth/me')
      const id = String(me.accountId)
      const perms = me.permissions || []
      setAccountId(id)
      setAccountName(me.username)
      setAccountSuper(me.superAdmin)
      setAccountPerms(perms)
      this.accountId = id
      this.accountName = me.username
      this.superAdmin = me.superAdmin
      this.perms = perms
      await this.loadMenus()
    },
    /** 侧栏菜单 + 权限点名称：名称/顺序/显隐全部由 SSO 下发的身份快照决定 */
    async loadMenus() {
      try {
        const res = await request.get<never, { menus?: MenuMeta[]; permissionNames?: Record<string, string> }>(
          '/api/auth/me',
          { params: { app: 'job' } }
        )
        this.menus = [...(res?.menus || [])].sort((a, b) => a.sort - b.sort)
        this.permissionNames = res?.permissionNames || {}
      } catch {
        this.menus = []
        this.permissionNames = {}
      }
    },
    async logout() {
      try {
        await request.post('/api/auth/logout', { refreshToken: getRefreshToken() })
      } catch {
        // 网络异常也要继续本地退出
      }
      clearTokens()
      this.accountId = ''
      this.accountName = ''
      this.superAdmin = false
      this.perms = []
      this.menus = []
      // 回到登录页而不是重新授权，避免中心会话静默签码、立刻登回来
      window.location.replace(`${SSO_ORIGIN}/login?gl=1`)
    }
  }
})
