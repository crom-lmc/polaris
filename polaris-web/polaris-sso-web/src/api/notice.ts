import request from './request'
import type { PageResult } from '@/types'

/**
 * 我的待办 / 消息：数据在 settings 服务，网关按 /api/settings/** 转发。
 * 账号身份由令牌决定，接口不接收账号ID。
 */
export interface NoticeMessage {
  id: string
  module?: string
  /** 1 待办 / 2 消息 */
  kind: number
  title: string
  content: string
  bizType?: string
  bizId?: string
  /** 业务编码：调用方自定义的标识，如审批单号 */
  bizNo?: string
  /** 审批实例 ID（审批流消息用） */
  instId?: string
  /** 发起人：待办为申请人，审批结果消息为实际通过/驳回的人 */
  applicantName?: string
  /** 点击后跳转的前端路由 */
  link?: string
  /** 左侧树：业务应用编码 */
  groupApp?: string
  /** 左侧树：业务类型名称 */
  groupName?: string
  readAt?: string
  createdAt?: string
  attachments?: NoticeAttachment[]
}

/** 站内消息附件（本体在统一文件服务，这里只拿展示信息与受控下载路径） */
export interface NoticeAttachment {
  id: string
  fileName: string
  size?: number
  mime?: string
  downloadUrl?: string
  createdAt?: string
}

/** 风格与 apps.ts 保持一致：TS 泛型声明 { data: X }，运行时拦截器解包后 .data 即数据本体 */
export function fetchMyNotices(params?: { kind?: number; unreadOnly?: boolean; limit?: number }) {
  return request.get<never, { data: NoticeMessage[] }>('/api/settings/notices/my', { params })
}

/** 消息中心统一 feed 行：站内待办/消息与审批合成项共用结构。 */
export interface NoticeFeedItem extends NoticeMessage {
  module?: string
  todoType?: string
  groupApp?: string
  groupName?: string
}

export interface NoticeFeedQuery {
  /** 1 待办 / 2 消息 */
  kind: number
  subject?: string
  app?: string
  bizNo?: string
  applicant?: string
  current: number
  size: number
}

/**
 * 消息中心真分页：待办=站内待办 + 审批待我审批合并去重；消息=站内消息。
 * 四列筛选下推服务端，total 由后端给出。
 */
export async function fetchNoticeFeed(params: NoticeFeedQuery): Promise<PageResult<NoticeFeedItem>> {
  const res = await request.get<never, { data: PageResult<NoticeFeedItem> }>('/api/settings/notices/my/feed', { params })
  return res.data
}

/** kind 不传=全部未读；1=待办未读 2=消息未读 */
export function fetchUnreadNoticeCount(kind?: number) {
  return request.get<never, { data: number }>('/api/settings/notices/my/unread-count', { params: kind != null ? { kind } : {} })
}

export function markNoticesRead(ids: string[]) {
  return request.post<never, { data: number }>('/api/settings/notices/my/read', { ids })
}

export function markAllNoticesRead() {
  return request.post<never, { data: number }>('/api/settings/notices/my/read-all')
}

/** 下载消息附件：服务端校验「该消息确实发给当前账号」，前端只负责把字节存成文件 */
export async function downloadNoticeAttachment(id: string, fileName?: string) {
  const res = await request.get<Blob>(`/api/settings/notices/attachments/${id}/download`, {
    responseType: 'blob'
  })
  const blob = res.data
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName || 'attachment'
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}
