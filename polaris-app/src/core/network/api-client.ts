/**
 * 业务 API 客户端：按 app 编码自动选令牌 + 401 静默重换 + GET 弱网重试 + 离线缓存。
 * 所有业务请求都走 /api/{app}/**，与 Web 共用后端接口，不建平行 API。
 */
import { config } from '@/config'
import { ensureScopeToken, refreshRoot } from '@/auth/auth'
import { tokenStore, type TokenPair } from '@/auth/token-store'
import { ApiError, request, type HttpResponse, type RequestOptions } from './http'

interface CacheEntry {
  body: unknown
  storedAt: number
  ttl: number
}

const cache = new Map<string, CacheEntry>()

/** GET 幂等请求的可重试错误：408/429/5xx 与网络层失败（statusCode=0）。 */
export function shouldRetry(status: number): boolean {
  return status === 0 || status === 408 || status === 429 || status >= 500
}

function backoff(attempt: number): number {
  // 指数退避 + 抖动：300ms, 600ms, 1200ms...
  const base = 300 * Math.pow(2, attempt)
  return base + Math.floor(Math.random() * 150)
}

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

export interface ApiRequestOptions extends Omit<RequestOptions, 'header'> {
  /** 业务应用编码，决定用哪个令牌，如 ehr / settings / service */
  appCode: string
  /** 是否允许离线兜底读取缓存，默认 GET 开启 */
  offline?: boolean
  header?: Record<string, string>
}

/** 发起业务请求：按 app 选令牌，401 静默重换一次并重试。 */
async function doRequest<T>(
  opts: ApiRequestOptions,
  pair: TokenPair,
): Promise<HttpResponse<T>> {
  const header = {
    Authorization: `${pair.tokenType} ${pair.accessToken}`,
    ...(opts.header || {}),
  }
  return request<T>({ ...opts, header })
}

export async function apiRequest<T = unknown>(opts: ApiRequestOptions): Promise<T> {
  const { appCode, method = 'GET', offline = method === 'GET', url } = opts
  const cacheKey = `${method}|${appCode}|${url}|${JSON.stringify(opts.data || '')}`
  const now = Date.now()

  // 离线缓存：命中新鲜条目直接返回
  if (method === 'GET' && offline) {
    const hit = cache.get(cacheKey)
    if (hit && now - hit.storedAt < hit.ttl) return hit.body as T
  }

  let pair = await ensureScopeToken(appCode)
  let authRetried = false
  let attempt = 0

  while (true) {
    try {
      const res = await doRequest<T>({ ...opts, method }, pair)
      // 写缓存（解包后的业务 JSON）
      if (method === 'GET' && offline) {
        cache.set(cacheKey, { body: res.data, storedAt: Date.now(), ttl: config.offlineCacheTtl })
      }
      return res.data
    } catch (error) {
      const e = error as ApiError
      // 401/403：令牌失效 → 清缓存 → 静默换票重试一次（不进弱网退避）
      if ((e.statusCode === 401 || e.code === 401) && !authRetried) {
        authRetried = true
        tokenStore.clearScope(appCode)
        // 先尝试刷新根令牌（可能是根令牌过期导致换票签出无效令牌）
        try {
          await refreshRoot()
        } catch {
          // 根令牌刷新失败也继续尝试换票，换票内部会再试
        }
        pair = await ensureScopeToken(appCode)
        continue
      }
      // GET 幂等请求：5xx/408/429/网络错误做指数退避重试
      if (method === 'GET' && shouldRetry(e.statusCode) && attempt < config.maxRetries) {
        attempt++
        await sleep(backoff(attempt - 1))
        continue
      }
      // 网络不可用且有陈旧缓存：兜底
      if (method === 'GET' && offline && e.statusCode === 0) {
        const stale = cache.get(cacheKey)
        if (stale) return stale.body as T
      }
      throw error
    }
  }
}

/** 按 app 清空缓存（如数据变更后） */
export function invalidateCache(appCode?: string): void {
  if (!appCode) {
    cache.clear()
    return
  }
  for (const key of cache.keys()) {
    // key 形如 `GET|appCode|url|data`，按第二段精确匹配，避免 ehr 误删 ehr2
    if (key.split('|')[1] === appCode) cache.delete(key)
  }
}
