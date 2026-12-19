/**
 * 认证服务：App 内直连登录 → 根令牌 → 静默换票。
 * - 主路径：App 自有登录页直接调 /api/auth/login 或 /api/auth/email/login，
 *   带 clientType=app + appCode=polaris-app，拿到 ct=app 的根令牌。全端同一套，不跳浏览器。
 * - 兼容路径：startLogin/handleOAuthCallback 保留标准 OAuth2 授权码 + PKCE（浏览器回跳），
 *   供后续开放平台/第三方接入复用；标准 App 登录不依赖它。
 * 后端契约：/login 与 /email/* 返回 R<TokenResponse>；/token 与 /scope-exchange 为裸 OAuth2 JSON。
 */
import { config } from '@/config'
import { clearCachedProfile } from '@/services/account-profile'
import { formBody, request, withQuery, ApiError } from '@/core/network/http'
import { challengeS256, generateState, generateVerifier } from './pkce'
import {
  decodeJwtClaims,
  makePair,
  tokenStore,
  type JwtClaims,
  type TokenPair,
} from './token-store'

export interface PendingOAuth {
  verifier: string
  state: string
}

export interface LoginResult {
  accountId?: string
  displayName?: string
}

/** 直连登录成功后的统一收尾：存根令牌、清掉遗留的 OAuth 暂存。 */
function applyRootLogin(res: { data: Record<string, unknown> }): LoginResult {
  const pair = makePair(res.data)
  if (!pair.accessToken) throw new ApiError('登录响应缺少 access_token')
  tokenStore.setRoot(pair)
  tokenStore.clearPending()
  const user = (res.data as { user?: { id?: string; displayName?: string } }).user
  return { accountId: user?.id ? String(user.id) : undefined, displayName: user?.displayName }
}

/**
 * 构造账号密码登录请求体（纯函数，便于验证 clientType/appCode 透传）。
 * clientType=app 写入令牌 ct 声明供审计区分；appCode 用认证域编码，根令牌不含业务权限，
 * 调业务接口走 scope-exchange 静默换对应 app 的令牌。
 */
export function buildPasswordLoginPayload(username: string, password: string): Record<string, string> {
  return {
    username: username.trim(),
    password,
    appCode: config.authAppCode,
    clientType: config.clientType,
  }
}

/** 账号密码直连登录（App 自有登录页主路径）。 */
export async function loginWithPassword(username: string, password: string): Promise<LoginResult> {
  const res = await request<Record<string, unknown>>({
    url: '/api/auth/login',
    method: 'POST',
    data: buildPasswordLoginPayload(username, password),
  })
  return applyRootLogin(res)
}

/** 发送邮箱验证码（App 自有登录页）。 */
export async function sendEmailCode(email: string): Promise<void> {
  await request<void>({
    url: '/api/auth/email/code',
    method: 'POST',
    data: { email: email.trim() },
  })
}

/** 构造邮箱登录请求体（纯函数，便于验证 clientType 透传与入参 trim）。 */
export function buildEmailLoginPayload(email: string, code: string): Record<string, string> {
  return {
    email: email.trim(),
    code: code.trim(),
    clientType: config.clientType,
  }
}

/** 邮箱验证码直连登录（App 自有登录页主路径）。 */
export async function loginWithEmail(email: string, code: string): Promise<LoginResult> {
  const res = await request<Record<string, unknown>>({
    url: '/api/auth/email/login',
    method: 'POST',
    data: buildEmailLoginPayload(email, code),
  })
  return applyRootLogin(res)
}

/** 构造 SSO 授权页 URL（Web 静态页，用身份 cookie 静默签码） */
function buildAuthorizeUrl(pending: PendingOAuth): string {
  const qs = withQuery('/', {
    client_id: config.clientId,
    client_type: config.clientType,
    response_type: 'code',
    redirect_uri: config.redirectUri,
    scope: 'openid profile',
    state: pending.state,
    code_challenge: challengeS256(pending.verifier),
    code_challenge_method: 'S256',
  })
  // SSO Web 授权页：/authorize（见 polaris-sso-web 路由 /authorize）
  return `${config.ssoWebBase}/authorize${qs.slice(1)}`
}

/** 发起登录：生成 PKCE/state，打开授权页 */
export async function startLogin(): Promise<void> {
  const pending: PendingOAuth = { verifier: generateVerifier(), state: generateState() }
  tokenStore.setPending(pending)
  const url = buildAuthorizeUrl(pending)

  // App 端用系统浏览器（polaris:// 回跳）；H5 用 location 跳转。
  // 条件编译在打包时只保留目标端代码，类型检查下两端 API 均可用。
  // #ifdef APP-PLUS
  if (plus?.runtime?.openURL) {
    plus.runtime.openURL(url)
  } else {
    uni.setClipboardData({ data: url })
    uni.showToast({ title: '浏览器不可用，链接已复制', icon: 'none' })
  }
  // #endif
  // #ifndef APP-PLUS
  globalThis.location.href = url
  // #endif
}

/**
 * 处理 OAuth 回跳：从回调 URL 解析 code/state，校验后换根令牌。
 * @param callbackUrl 完整回调 URL（polaris://oauth/callback?code=...&state=... 或 H5 当前地址）
 */
export async function handleOAuthCallback(callbackUrl: string): Promise<LoginResult> {
  let code = ''
  let state = ''
  try {
    const u = new URL(callbackUrl)
    code = u.searchParams.get('code') || ''
    state = u.searchParams.get('state') || ''
  } catch {
    // 兼容 plus 传入的 query 片段
    const q = callbackUrl.includes('?') ? callbackUrl.slice(callbackUrl.indexOf('?') + 1) : ''
    const m = new URLSearchParams(q)
    code = m.get('code') || ''
    state = m.get('state') || ''
  }
  if (!code) throw new ApiError('授权回调缺少 code')
  const pending = tokenStore.getPending<PendingOAuth>()
  if (!pending || pending.state !== state) {
    throw new ApiError('state 校验失败，疑似 CSRF 或会话过期')
  }

  const body = formBody({
    grant_type: 'authorization_code',
    code,
    client_id: config.clientId,
    redirect_uri: config.redirectUri,
    code_verifier: pending.verifier,
  })
  const res = await request<Record<string, unknown>>({
    url: '/api/auth/oauth/token',
    method: 'POST',
    data: body,
    header: { 'Content-Type': 'application/x-www-form-urlencoded' },
    raw: true,
  })
  const pair = makePair(res.data)
  if (!pair.accessToken) throw new ApiError('令牌响应缺少 access_token')
  tokenStore.setRoot(pair)
  tokenStore.clearPending()

  const user = (res.data as { user?: { id?: string; displayName?: string } }).user
  return { accountId: user?.id ? String(user.id) : undefined, displayName: user?.displayName }
}

/** 刷新根令牌；并发刷新合并为一次，避免多个请求同时消费同一 refresh_token。 */
let refreshTask: Promise<TokenPair> | null = null

export function refreshRoot(): Promise<TokenPair> {
  if (refreshTask) return refreshTask
  refreshTask = doRefreshRoot().finally(() => { refreshTask = null })
  return refreshTask
}

async function doRefreshRoot(): Promise<TokenPair> {
  const root = tokenStore.getRoot()
  if (!root?.refreshToken) throw new ApiError('无 refresh_token，请重新登录')
  const body = formBody({
    grant_type: 'refresh_token',
    refresh_token: root.refreshToken,
    client_id: config.clientId,
  })
  const res = await request<Record<string, unknown>>({
    url: '/api/auth/oauth/token',
    method: 'POST',
    data: body,
    header: { 'Content-Type': 'application/x-www-form-urlencoded' },
    raw: true,
  })
  const pair = makePair(res.data)
  if (!pair.accessToken) throw new ApiError('刷新响应缺少 access_token')
  tokenStore.setRoot(pair)
  return pair
}

/** 同一目标应用的并发换票合并，避免重复握手。 */
const scopeTasks = new Map<string, Promise<TokenPair>>()

/**
 * 静默换票：凭根令牌换取目标业务应用令牌。
 * 服务端按账号真实授权签发，继承 ct=app 与 sid；UI 无感。
 */
export function scopeExchange(targetApp: string): Promise<TokenPair> {
  const running = scopeTasks.get(targetApp)
  if (running) return running
  const task = doScopeExchange(targetApp).finally(() => { scopeTasks.delete(targetApp) })
  scopeTasks.set(targetApp, task)
  return task
}

async function doScopeExchange(targetApp: string): Promise<TokenPair> {
  let root = tokenStore.getRoot()
  if (!root) throw new ApiError('未登录')
  if (tokenStore.isExpired(root)) root = await refreshRoot()

  const res = await request<Record<string, unknown>>({
    url: '/api/auth/oauth/scope-exchange',
    method: 'POST',
    data: { targetApp },
    header: { Authorization: `${root.tokenType} ${root.accessToken}` },
    raw: true, // 裸 OAuth2 JSON，与 /token 一致
  })
  const pair = makePair({
    accessToken: res.data?.access_token as string,
    refreshToken: (res.data?.refresh_token as string) || root.refreshToken,
    tokenType: res.data?.token_type as string,
    expiresIn: res.data?.expires_in as number,
  })
  if (!pair.accessToken) throw new ApiError('换票响应缺少 accessToken')
  tokenStore.setScope(targetApp, pair)
  return pair
}

/** 取某 app 的有效令牌，过期则自动重新换票 */
export async function ensureScopeToken(appCode: string): Promise<TokenPair> {
  let pair = tokenStore.getScope(appCode)
  if (!tokenStore.isExpired(pair)) return pair!
  return scopeExchange(appCode)
}

export function isLoggedIn(): boolean {
  return !!tokenStore.getRoot()?.accessToken
}

/** 读取令牌声明供自检展示（未经本地验签，仅展示服务端签发的字段）。 */
export function getTokenClaims(appCode?: string): JwtClaims | null {
  const pair = appCode ? tokenStore.getScope(appCode) : tokenStore.getRoot()
  return pair ? decodeJwtClaims(pair.accessToken) : null
}

/** 账号中心统一头像：优先根令牌 avatar claim（builtin:N 或直链）。 */
export function getAccountAvatar(): string {
  const root = getTokenClaims()
  const avatar = root?.avatar || ''
  return typeof avatar === 'string' ? avatar : ''
}

/** 退出：清本地全部令牌（服务端会话作废由认证域统一处理，本期 App 侧 best effort） */
export function logout(): void {
  tokenStore.clearAll()
  clearCachedProfile()
}
