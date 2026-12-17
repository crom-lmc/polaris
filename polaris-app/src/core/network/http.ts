/** 底层 HTTP：uni.request 封装 + R<T> 解包。不含业务逻辑（令牌/重试由上层负责）。 */
import { config } from '@/config'

export interface ApiErrorShape {
  code: number
  message: string
  statusCode: number
}

export class ApiError extends Error {
  code: number
  statusCode: number
  constructor(message: string, code = -1, statusCode = 0) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.statusCode = statusCode
  }
}

export interface HttpResponse<T> {
  statusCode: number
  data: T
}

export interface RequestOptions {
  url: string
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE' | 'PATCH'
  data?: Record<string, unknown> | unknown[] | string
  header?: Record<string, string>
  /** 原始响应（不解 R 壳），OAuth /token 用 */
  raw?: boolean
  timeout?: number
}

/** 发起请求，返回 uni.request 的原始响应体（已按 raw 决定是否解 R 壳）。 */
export function request<T = unknown>(opts: RequestOptions): Promise<HttpResponse<T>> {
  const { url, method = 'GET', data, header = {}, raw = false, timeout = 15000 } = opts
  const fullUrl = /^https?:\/\//i.test(url) ? url : `${config.apiBase}${url}`
  return new Promise((resolve, reject) => {
    uni.request({
      url: fullUrl,
      // uni 类型定义未列 PATCH，但运行时（H5/App）均支持；后端通知已读等接口用 PATCH。
      method: method as 'GET',
      data,
      header: {
        'Content-Type': 'application/json',
        ...header,
      },
      timeout,
      success: (res) => {
        const status = res.statusCode
        if (status < 200 || status >= 300) {
          reject(new ApiError(`HTTP ${status}`, status === 401 ? 401 : -1, status))
          return
        }
        if (raw) {
          resolve({ statusCode: status, data: res.data as T })
          return
        }
        const body = res.data as { code?: number; message?: string; data?: T }
        if (body && typeof body === 'object' && 'code' in body) {
          if (body.code !== 0) {
            reject(new ApiError(body.message || `业务错误 ${body.code}`, body.code, status))
            return
          }
          resolve({ statusCode: status, data: body.data as T })
          return
        }
        // 少数接口返回裸数据
        resolve({ statusCode: status, data: res.data as T })
      },
      fail: (err) => {
        const msg = (err as { errMsg?: string })?.errMsg || '网络错误'
        reject(new ApiError(msg, -1, 0))
      },
    })
  })
}

/** 拼接 query 参数 */
export function withQuery(url: string, params: Record<string, string | undefined>): string {
  const q = Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== '')
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(String(v))}`)
    .join('&')
  return q ? `${url}${url.includes('?') ? '&' : '?'}${q}` : url
}

/** 拼接 form 参数（OAuth /token 用 application/x-www-form-urlencoded） */
export function formBody(params: Record<string, string | undefined>): string {
  return Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== '')
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(String(v!))}`)
    .join('&')
}
