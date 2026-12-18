/**
 * 社区论坛（北极星空·员工社区）用户端接口层。
 *
 * - 与 PC 端 polaris-forum-web 共用 /api/forum/**，appCode=forum 静默换票。
 * - 只覆盖用户端能力，不含任何管理端（forum-admin）接口。
 * - 字段名与后端 VO/DTO 严格一致（Board / Thread / ForumComment / Member…）。
 * - 图片 URL 后端返回相对路径（/api/forum/media/file/...），统一拼网关域名供 <image>/<rich-text> 渲染。
 */
import { apiRequest } from '@/core/network/api-client'
import { config } from '@/config'
import { richTextDisplayHtml } from './rich-text'

/** 论坛 appCode：与 sso_application.code / PermissionCodes.APP_FORUM 一致。 */
export const FORUM_APP_CODE = 'forum'

// ---------------------------------------------------------------------------
// 类型（对齐 polaris-forum-web/src/types.ts）
// ---------------------------------------------------------------------------

export interface ForumTagVO {
  id: string
  boardKey: string
  name: string
  count: number
  sortNo?: number
}

export interface BoardVO {
  key: string
  parentKey?: string
  name: string
  description: string
  count: number
  color: string
  tags?: ForumTagVO[]
  children?: BoardVO[]
}

export interface ForumAuthor {
  accountId?: string
  name: string
  initials: string
  title: string
  color: string
  avatarUrl?: string
}

export type ContentKind = 'feed' | 'topic' | 'question' | 'article'

export interface ThreadVO {
  id: string
  board: string
  kind: ContentKind
  title: string
  excerpt: string
  content?: string
  author: ForumAuthor
  authorAccountId?: string
  createdAt: string
  replies: number
  views: number
  likes: number
  tags: string[]
  pinned?: boolean
  solved?: boolean
  reward?: number
  liked?: boolean
  favorited?: boolean
  deleted?: boolean
  coverUrl?: string
  attachments?: ForumAttachmentVO[]
  poll?: ForumPollVO
}

export interface ForumAttachmentVO {
  id: string
  originalName: string
  mimeType: string
  size: number
  usageType: 'ATTACHMENT' | 'COVER' | 'AVATAR' | 'PROFILE_COVER' | 'INLINE'
  url: string
}

export interface PollOptionVO {
  id: string
  text: string
  votes: number
}

export interface ForumPollVO {
  id: string
  mode: 'SINGLE' | 'MULTIPLE'
  maxChoices: number
  totalVotes: number
  voted: boolean
  selectedOptionIds: string[]
  options: PollOptionVO[]
}

export interface ForumCommentVO {
  id: string
  threadId: string
  authorAccountId: string
  author: ForumAuthor
  content: string
  time: string
  likes: number
  liked?: boolean
  deleted?: boolean
  createdAt?: string
  parentCommentId?: string
  replies?: ForumCommentVO[]
}

export interface MemberVO {
  accountId: string
  username: string
  displayName?: string
  nickname?: string
  name?: string
  bio?: string
  location?: string
  website?: string
  points: number
  totalPoints?: number
  experience?: number
  level?: number
  levelName?: string
  levelColor?: string
  nextLevel?: number
  experienceToNext?: number
  levelProgress?: number
  threadsCount: number
  commentsCount?: number
  likesReceived: number
  likedCount?: number
  avatarUrl?: string
  coverUrl?: string
  favoriteCount?: number
  badgeCount?: number
  badges?: ForumBadgeVO[]
  following?: boolean
  followingCount?: number
  followersCount?: number
}

export interface ForumBadgeVO {
  id: string
  name: string
  description: string
  icon: string
  color: string
  ruleType: string
  threshold: number
  awarded?: boolean
  awardedAt?: string
  currentValue?: number
  targetValue?: number
}

export type ForumNotificationType = 'THREAD_COMMENT' | 'COMMENT_REPLY' | 'THREAD_LIKE' | 'BADGE_AWARDED' | 'REPORT_RESULT'

export interface ForumNotificationVO {
  id: string
  type: ForumNotificationType
  bizId: string
  threadId?: string
  title: string
  summary: string
  readAt?: string
  createdAt: string
  actorAccountId?: string
  actorName?: string
  actorAvatarUrl?: string
}

export interface PointLogVO {
  id: string
  changePoints: number
  balance: number
  bizType: string
  bizId: string
  remark: string
  createdAt: string
}

export interface PointsSummaryVO {
  member: MemberVO
  logs: PointLogVO[]
  checkedIn: boolean
  checkinDays: number
  lotteryRemaining: number
}

export interface ForumDraftVO {
  id: string
  kind: ContentKind
  board: string
  title: string
  content: string
  tags: string[]
  reward: number
  attachments: ForumAttachmentVO[]
  pollConfig?: { mode: 'SINGLE' | 'MULTIPLE'; maxChoices: number; options: string[] }
  publishedThreadId?: string
  createdAt: string
  updatedAt: string
}

export interface ThreadSaveInput {
  kind?: string
  board: string
  title: string
  content: string
  tags: string[]
  reward?: number
  attachmentIds: string[]
  coverAttachmentId?: string
  poll?: { mode: 'SINGLE' | 'MULTIPLE'; maxChoices: number; options: string[] }
}

export interface ThreadPageVO {
  records: ThreadVO[]
  total: number
  page: number
  size: number
}

export interface ForumMeVO {
  accountId: string
  username: string
  superAdmin: boolean
  appCode: string
  permissions: string[]
  member: MemberVO
}

export interface ForumFeatureFlags {
  lotteryEnabled: boolean
  exchangeEnabled: boolean
}

export interface GiftVO {
  id: string
  name: string
  category: string
  description: string
  points: number
  stock: number
  icon: string
  imageUrl?: string
  minLevel?: number
}

export interface PrizeVO {
  key: string
  name: string
  points: number
  color: string
  prizeType?: 'POINTS' | 'GIFT'
  giftId?: string
  giftName?: string
}

export interface LevelRouteVO {
  levels: Array<{ levelNo: number; name: string; minExperience: number; color: string; icon: string; description: string; privileges: string }>
  currentLevel: number
  currentLevelName: string
  currentLevelColor: string
  nextLevel: number | null
  nextLevelName: string
  experienceToNext: number
  progress: number
  totalExperience: number
}

// ---------------------------------------------------------------------------
// URL 处理
// ---------------------------------------------------------------------------

/** 后端返回的图片/附件相对路径拼成可渲染的绝对地址。 */
export function forumAssetUrl(url?: string | null): string {
  const raw = String(url || '').trim()
  if (!raw) return ''
  if (/^https?:\/\//i.test(raw)) return raw
  return `${config.apiBase}${raw.startsWith('/') ? '' : '/'}${raw}`
}

/** 正文富文本：清洗后把站内相对图片路径替换为绝对地址，供 <rich-text> 渲染。 */
export function forumContentHtml(content?: string | null): string {
  const safe = richTextDisplayHtml(content)
  return safe.replace(/src="(\/api\/forum\/[^"]+)"/g, (_m, p: string) => `src="${forumAssetUrl(p)}"`)
}

/** 富文本纯文本（列表摘要/搜索用）。 */
export function forumPlainText(content?: string | null): string {
  return String(content || '')
    .replace(/<[^>]+>/g, ' ')
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/\s+/g, ' ')
    .trim()
}

function withQuery(path: string, params: Record<string, string | number | boolean | undefined>): string {
  const parts: string[] = []
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') parts.push(`${encodeURIComponent(k)}=${encodeURIComponent(String(v))}`)
  })
  return parts.length ? `${path}?${parts.join('&')}` : path
}

// ---------------------------------------------------------------------------
// 公开只读接口（未登录可看）
// ---------------------------------------------------------------------------

export function fetchForumBoards(): Promise<BoardVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/public/boards' })
}

export function fetchForumTags(board: string): Promise<ForumTagVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: withQuery('/api/forum/public/tags', { board }) })
}

export function fetchForumBanners(): Promise<Array<{ id: string; title: string; imageUrl: string | null; linkUrl: string }>> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/public/banners' })
}

export function fetchForumFeatureFlags(): Promise<ForumFeatureFlags> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/public/features' })
}

export function fetchForumThreadsPage(params: { board?: string; q?: string; sort?: string; page?: number; size?: number } = {}): Promise<ThreadPageVO> {
  return apiRequest({
    appCode: FORUM_APP_CODE,
    url: withQuery('/api/forum/public/threads/page', {
      board: params.board, q: params.q, sort: params.sort, page: params.page, size: params.size,
    }),
  })
}

export function fetchForumThread(id: string): Promise<ThreadVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/public/threads/${encodeURIComponent(id)}` })
}

export function fetchForumComments(id: string): Promise<ForumCommentVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/public/threads/${encodeURIComponent(id)}/comments` })
}

export function fetchForumMember(accountId: string): Promise<MemberVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/public/members/${encodeURIComponent(accountId)}` })
}

export function fetchForumMemberThreads(accountId: string, kind = ''): Promise<ThreadVO[]> {
  return apiRequest({
    appCode: FORUM_APP_CODE,
    url: withQuery(`/api/forum/public/members/${encodeURIComponent(accountId)}/threads`, { kind }),
  })
}

export function fetchForumLevelRoute(): Promise<LevelRouteVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/public/levels' })
}

export function fetchForumBadges(): Promise<ForumBadgeVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/public/badges' })
}

export function fetchForumPointsRanking(limit = 10): Promise<MemberVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: withQuery('/api/forum/public/ranking/points', { limit }) })
}

// ---------------------------------------------------------------------------
// 登录态接口
// ---------------------------------------------------------------------------

export function fetchForumMe(): Promise<ForumMeVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/me' })
}

export function createForumThread(data: ThreadSaveInput): Promise<ThreadVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/threads', method: 'POST', data: data as unknown as Record<string, unknown> })
}

export function createForumComment(threadId: string, content: string, parentCommentId?: string): Promise<ForumCommentVO> {
  return apiRequest({
    appCode: FORUM_APP_CODE,
    url: `/api/forum/threads/${encodeURIComponent(threadId)}/comments`,
    method: 'POST',
    data: { content, parentCommentId: parentCommentId || undefined },
  })
}

/** 点赞/取消点赞：返回最新状态。 */
export function toggleForumLike(targetType: 'thread' | 'comment', targetId: string): Promise<{ liked: boolean; likes: number }> {
  return apiRequest({
    appCode: FORUM_APP_CODE, url: '/api/forum/likes/toggle', method: 'POST',
    data: { targetType, targetId },
  })
}

export function favoriteForumThread(id: string): Promise<void> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/threads/${encodeURIComponent(id)}/favorite`, method: 'POST' })
}

export function unfavoriteForumThread(id: string): Promise<void> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/threads/${encodeURIComponent(id)}/favorite`, method: 'DELETE' })
}

export function fetchForumFavorites(): Promise<ThreadVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/favorites', offline: false })
}

export function voteForumPoll(threadId: string, optionIds: string[]): Promise<ThreadVO> {
  return apiRequest({
    appCode: FORUM_APP_CODE, url: `/api/forum/threads/${encodeURIComponent(threadId)}/votes`,
    method: 'POST', data: { optionIds },
  })
}

export function reportForumTarget(data: { targetType: 'thread' | 'comment'; targetId: string; reason: string; detail: string }): Promise<void> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/reports', method: 'POST', data: data as unknown as Record<string, unknown> })
}

export function followForumMember(accountId: string): Promise<{ following: boolean }> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/members/${encodeURIComponent(accountId)}/follow`, method: 'POST' })
}

export function unfollowForumMember(accountId: string): Promise<{ following: boolean }> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/members/${encodeURIComponent(accountId)}/follow`, method: 'DELETE' })
}

// 草稿
export function fetchForumDrafts(): Promise<ForumDraftVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/drafts', offline: false })
}

export function fetchForumDraft(id: string): Promise<ForumDraftVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/drafts/${encodeURIComponent(id)}`, offline: false })
}

export function saveForumDraft(data: ThreadSaveInput, id?: string): Promise<ForumDraftVO> {
  return apiRequest({
    appCode: FORUM_APP_CODE,
    url: id ? `/api/forum/drafts/${encodeURIComponent(id)}` : '/api/forum/drafts',
    method: id ? 'PUT' : 'POST',
    data: data as unknown as Record<string, unknown>,
  })
}

export function deleteForumDraft(id: string): Promise<void> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/drafts/${encodeURIComponent(id)}`, method: 'DELETE' })
}

export function publishForumDraft(id: string): Promise<ThreadVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/drafts/${encodeURIComponent(id)}/publish`, method: 'POST' })
}

// 积分 / 签到
export function fetchForumPointsSummary(): Promise<PointsSummaryVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/points/summary', offline: false })
}

export function forumCheckin(): Promise<PointsSummaryVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/points/checkin', method: 'POST' })
}

export function fetchForumMyBadges(): Promise<ForumBadgeVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/badges', offline: false })
}

// 通知
export function fetchForumNotifications(params: { type?: string; unread?: boolean } = {}): Promise<ForumNotificationVO[]> {
  return apiRequest({
    appCode: FORUM_APP_CODE,
    url: withQuery('/api/forum/notifications', { type: params.type, unread: params.unread ? 'true' : undefined }),
    offline: false,
  })
}

export function fetchForumUnreadCounts(): Promise<Record<string, number>> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/notifications/unread-counts', offline: false })
}

export function markForumNotificationRead(id: string): Promise<void> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/notifications/${encodeURIComponent(id)}/read`, method: 'PATCH' })
}

export function markAllForumNotificationsRead(): Promise<void> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/notifications/read-all', method: 'POST' })
}

// 个人资料
export function fetchForumProfile(): Promise<MemberVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/profile', offline: false })
}

export function updateForumProfile(data: { nickname: string; bio: string; location: string; website: string; avatarAttachmentId?: string | null; coverAttachmentId?: string | null }): Promise<MemberVO> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/profile', method: 'PUT', data })
}

/** 附件/图片上传：走后端 base64 代理（与 PC multipart 共用存储与校验）。 */
export function uploadForumAttachment(file: { name: string; type: string; base64: string }, usageType: 'ATTACHMENT' | 'INLINE' | 'AVATAR' | 'PROFILE_COVER' | 'COVER' = 'ATTACHMENT'): Promise<ForumAttachmentVO> {
  return apiRequest({
    appCode: FORUM_APP_CODE,
    url: '/api/forum/attachments/base64',
    method: 'POST',
    data: {
      content: file.base64,
      originalName: file.name,
      contentType: file.type || 'application/octet-stream',
      usageType,
    },
  })
}

// 抽奖 / 兑换（功能开关控制）
/** 社区明细通用行：经验/点赞/获赞/签到共用 */
export interface ActivityItemVO {
  kind: 'experience' | 'likedByMe' | 'likedMe' | 'checkin'
  title: string
  sub?: string
  value?: string
  time?: string
  targetId?: string
  targetType?: 'thread' | 'comment'
}

export function fetchExperienceLogs(): Promise<ActivityItemVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/experience-logs' })
}
/** 我点赞的记录（含帖子+评论） */
export function fetchLikedByMe(): Promise<ActivityItemVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/likes/by-me' })
}
/** 谁给我点赞了（含帖子+评论） */
export function fetchLikedMe(): Promise<ActivityItemVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/likes/to-me' })
}
/** 我的签到记录（倒序） */
export function fetchCheckinLogs(): Promise<ActivityItemVO[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/checkin-logs' })
}

export interface ForumRewardConfig {
  mode: 'SQUARE' | 'WHEEL'
  prizes: PrizeVO[]
  gifts: GiftVO[]
  lotteryCost: number
  dailyLotteryLimit: number
}

export function fetchForumRewardConfig(): Promise<ForumRewardConfig> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/public/rewards' })
}

export function forumDrawLottery(): Promise<{ index: number; prize: PrizeVO; balance: number; remaining: number }> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/lottery/draw', method: 'POST' })
}

export function forumExchangeGift(id: string): Promise<{ exchangeId: string; balance: number; giftName: string }> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: `/api/forum/gifts/${encodeURIComponent(id)}/exchange`, method: 'POST' })
}

export interface ForumExchangeRecord {
  id: string
  accountId: string
  giftName: string
  points: number
  source?: 'EXCHANGE' | 'LOTTERY'
  status: 'PENDING_ISSUE' | 'SHIPPING' | 'ISSUED'
  createdAt: string
  issuedAt?: string
}

export function fetchForumMyExchanges(): Promise<ForumExchangeRecord[]> {
  return apiRequest({ appCode: FORUM_APP_CODE, url: '/api/forum/exchanges', offline: false })
}

// ---------------------------------------------------------------------------
// 展示纯函数
// ---------------------------------------------------------------------------

export function forumBoardName(boards: BoardVO[], key: string): string {
  const find = (list: BoardVO[]): string | undefined => {
    for (const b of list) {
      if (b.key === key) return b.name
      const child = b.children ? find(b.children) : undefined
      if (child) return child
    }
    return undefined
  }
  return find(boards) || key || '全部'
}

/** 取某一级版块下的二级栏目名（对齐 PC：二级作为一级的 children 标签） */
export function forumChildNames(boards: BoardVO[], boardKey: string): string[] {
  return (boards.find((b) => b.key === boardKey)?.children || []).map((c) => c.name)
}

/**
 * 二级栏目选项：传 boardKey 时取该一级版块下的栏目，
 * 不传时汇总所有一级版块的栏目（App「全部」状态也要展示二级）。
 * 同时补齐 parentKey，便于点击后按「一级版块 + 二级栏目」筛选。
 */
export function forumChildOptions(boards: BoardVO[], boardKey?: string): BoardVO[] {
  const parents = boardKey ? boards.filter((b) => b.key === boardKey) : boards
  const result: BoardVO[] = []
  const seen = new Set<string>()
  for (const parent of parents) {
    for (const child of parent.children || []) {
      const parentKey = child.parentKey || parent.key
      const identity = `${parentKey}:${child.key || child.name}`
      if (seen.has(identity)) continue
      seen.add(identity)
      result.push({ ...child, parentKey })
    }
  }
  return result
}

/** 二级栏目名合入标签，去重并限制最多 5 个（与 PC NewThreadView finalTags 口径一致） */
export function forumMergeColumnTag(tags: string[], columnTag: string): string[] {
  const merged = columnTag ? [columnTag, ...tags] : tags
  return [...new Set(merged)].slice(0, 5)
}

/** 从标签中反查属于当前版块二级栏目的名字（草稿恢复用），返回 { columnTag, tags } */
export function forumMatchColumnTag(tags: string[], childNames: string[]): { columnTag: string; tags: string[] } {
  const columnTag = tags.find((t) => childNames.includes(t)) || ''
  return { columnTag, tags: columnTag ? tags.filter((t) => t !== columnTag) : tags }
}

export function forumTime(value?: string): string {
  const raw = String(value || '')
  if (!raw) return ''
  // 数据库零日期（造数漏填等），不截断成 00-00 00:00
  if (/^0000-00-00/.test(raw)) return ''
  return raw.slice(5, 16).replace('T', ' ')
}

/** 兑换记录等需要跨年追溯的时间：YYYY-MM-DD HH:mm，零日期返回空。 */
export function forumFullTime(value?: string): string {
  const raw = String(value || '')
  if (!raw || /^0000-00-00/.test(raw)) return ''
  return raw.slice(0, 16).replace('T', ' ')
}

export function forumFileSize(size?: number): string {
  const n = Number(size || 0)
  if (n < 1024) return `${n} B`
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`
  return `${(n / 1024 / 1024).toFixed(1)} MB`
}

export function forumAvatar(row?: { author?: ForumAuthor; avatarUrl?: string; name?: string } | null): string {
  if (!row) return ''
  const url = String((row as MemberVO).avatarUrl || row.author?.avatarUrl || '').trim()
  // builtin:N 是账号中心统一头像格式，须原样透传，不能当站内路径拼网关域名
  if (/^builtin:\d+$/i.test(url)) return url
  return forumAssetUrl(url)
}
