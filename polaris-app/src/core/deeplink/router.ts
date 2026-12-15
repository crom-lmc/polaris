/**
 * 深链路由：polaris://open/<app>/<path>?k=v 与 HTTPS 受信 host。
 * 纯 TS 解析，不依赖平台 API 或 Web URL API（new URL / URLSearchParams），
 * 兼容 App 端 WebView —— 与 TextEncoder 一样，这些 Web API 在部分 App 引擎中缺失。
 * polaris://oauth/** 交给 OAuth 回调，不当作业务路由。
 */
import { config } from '@/config'

export interface AppRoute {
  app: string
  path: string
  params: Record<string, string>
  raw: string
}

export type RouteHandler = (route: AppRoute) => void

const handlers = new Map<string, RouteHandler>()
let lastRoute: AppRoute | null = null

/** decodeURIComponent 属 ECMAScript 核心，App 端可用；坏编码原样返回。 */
function decode(value: string): string {
  try { return decodeURIComponent(value) } catch { return value }
}

/** query 中的 '+' 等价于空格（与 URLSearchParams 行为一致）。 */
function decodeQuery(value: string): string {
  return decode(value.replace(/\+/g, ' '))
}

/** 轻量 URL 拆分：scheme://host/path?query#hash，不依赖 Web URL API。 */
function splitUrl(raw: string): { scheme: string; host: string; path: string; query: string } | null {
  if (!raw) return null
  const sep = raw.indexOf('://')
  if (sep <= 0) return null
  const scheme = raw.slice(0, sep).toLowerCase()
  let rest = raw.slice(sep + 3)
  const hash = rest.indexOf('#')
  if (hash >= 0) rest = rest.slice(0, hash)
  let pathPart = rest
  let query = ''
  const qm = rest.indexOf('?')
  if (qm >= 0) {
    pathPart = rest.slice(0, qm)
    query = rest.slice(qm + 1)
  }
  const slash = pathPart.indexOf('/')
  const host = (slash < 0 ? pathPart : pathPart.slice(0, slash)).toLowerCase()
  const path = slash < 0 ? '' : pathPart.slice(slash)
  return { scheme, host, path, query }
}

function parseParams(query: string): Record<string, string> {
  const params: Record<string, string> = {}
  if (!query) return params
  for (const pair of query.split('&')) {
    if (!pair) continue
    const eq = pair.indexOf('=')
    const key = eq < 0 ? pair : pair.slice(0, eq)
    const value = eq < 0 ? '' : pair.slice(eq + 1)
    params[decodeQuery(key)] = decodeQuery(value)
  }
  return params
}

/** 受信 HTTPS host（网关 host 自动加入） */
export function trustedHosts(): string[] {
  const url = splitUrl(config.apiBase)
  return url?.host ? [url.host] : []
}

/** 解析深链，返回路由或 null（非业务深链/非法格式）。 */
export function parseDeepLink(raw: string): AppRoute | null {
  const url = splitUrl(raw)
  if (!url) return null
  const { scheme, host, path, query } = url

  if (scheme === 'polaris') {
    // OAuth 回跳归认证流程，其余只接受 open 主机
    if (host === 'oauth' || host !== 'open') return null
    const seg = path.replace(/^\//, '').split('/').filter(Boolean)
    if (!seg.length) return null
    const app = decode(seg[0])
    if (!app) return null
    const rest = '/' + seg.slice(1).map(decode).join('/')
    return { app, path: rest, params: parseParams(query), raw }
  }

  if (scheme === 'https' || scheme === 'http') {
    if (!trustedHosts().includes(host)) return null
    const seg = path.replace(/^\//, '').split('/').filter(Boolean)
    if (seg[0] !== 'open' || seg.length < 2) return null
    const app = decode(seg[1])
    if (!app) return null
    const rest = '/' + seg.slice(2).map(decode).join('/')
    return { app, path: rest, params: parseParams(query), raw }
  }

  return null
}

/** 注册路由前缀处理器，如 register('approval/detail', handler) */
export function register(prefix: string, handler: RouteHandler): void {
  handlers.set(prefix, handler)
}

export function unregister(prefix: string): void {
  handlers.delete(prefix)
}

export function registeredPrefixes(): string[] {
  return Array.from(handlers.keys())
}

export function getLastDeepLink(): AppRoute | null {
  return lastRoute
}

/** 分发深链到最长匹配的已注册前缀；返回是否命中。 */
export function handleDeepLink(raw: string): boolean {
  const route = parseDeepLink(raw)
  if (!route) return false
  lastRoute = route
  const full = `${route.app}${route.path}`
  let best = ''
  for (const prefix of handlers.keys()) {
    if (full.startsWith(prefix) && prefix.length > best.length) best = prefix
  }
  if (!best) return false
  handlers.get(best)?.(route)
  return true
}
