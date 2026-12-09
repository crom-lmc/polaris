import request from './request'

/** 响应口径 A：request 拦截器已解包 R.data，函数直接返回业务数据。 */
export interface PageShell<T> { list: T[]; total: number }
export interface DictOption { value: string; label: string; remark?: string | null }

export const fetchPublicDict = (typeCode: string) =>
  request.get<never, DictOption[]>(`/api/settings/public/dicts/${typeCode}`)

/* ==================== 认证与权限 ==================== */

export interface MyAppInfo { code: string; name: string }
export const fetchMyApps = () => request.get<never, MyAppInfo[]>('/api/accounts/me/apps')

export const SSO_AUTHORIZE_URL = import.meta.env.VITE_SSO_ORIGIN ||
  (import.meta.env.DEV ? 'http://localhost:5173' : 'https://polaris-sso.laimengchao.site')

export function callbackUrl(): string {
  return window.location.origin + '/callback'
}

export function gotoAuthorize(redirect: string) {
  const state = Math.random().toString(36).slice(2) + Date.now().toString(36)
  try {
    sessionStorage.setItem('wiki_oauth_state', state)
    sessionStorage.setItem('wiki_oauth_redirect', redirect)
  } catch { /* ignore */ }
  const url = `${SSO_AUTHORIZE_URL}/authorize?response_type=code` +
    `&client_id=wiki&redirect_uri=${encodeURIComponent(callbackUrl())}` +
    `&state=${encodeURIComponent(state)}`
  window.location.replace(url)
}

export function consumeState(): string | null {
  try {
    const state = sessionStorage.getItem('wiki_oauth_state')
    sessionStorage.removeItem('wiki_oauth_state')
    return state
  } catch { return null }
}

export function takeRedirect(): string {
  try {
    const redirect = sessionStorage.getItem('wiki_oauth_redirect') || '/overview'
    sessionStorage.removeItem('wiki_oauth_redirect')
    return redirect.startsWith('/callback') ? '/overview' : redirect
  } catch { return '/overview' }
}

export function exchangeCode(code: string, redirectUri: string) {
  return request.post<never, { accessToken: string; refreshToken: string }>(
    '/api/wiki/sso/oauth/exchange', { code, redirectUri })
}

/** 中心会话静默换票；业务应用必须传 appCode，否则签出的是 sso 域令牌，业务接口会 403。 */
export function sessionToken(appCode?: string) {
  const suffix = appCode ? `?appCode=${encodeURIComponent(appCode)}` : ''
  return request.post<never, { accessToken: string; refreshToken: string }>(
    `/api/auth/session/token${suffix}`, {}, { skipAuthRedirect: true })
}

export function logoutSso(refreshToken?: string) {
  return request.post<never, void>('/api/auth/logout', { refreshToken })
}

export interface MenuMeta { code: string; name: string; sort: number; parentCode?: string | null }
export interface MeInfo {
  accountId?: string | number
  username: string
  name?: string
  nickname?: string
  superAdmin: boolean
  appCode?: string
  permissions: string[]
  /** 权限码→展示名称（来自 sso_permission.name） */
  permissionNames?: Record<string, string>
  menus: MenuMeta[]
}
export const fetchMe = () => request.get<never, MeInfo>('/api/auth/me', { params: { app: 'wiki' } })

/* ==================== 知识条目 ==================== */

export interface AttachmentVO { fileId: string; name: string; url: string }
export interface ArticleVO {
  id: string
  no: string
  title: string
  authorId?: string
  summary: string
  content: string
  contentType: string
  category: string
  templateName: string
  tags: string[]
  visibility: string
  specifiedOrgs: string[]
  orgCode: string
  spaceName: string
  authorName: string
  status: string
  dirId: string | null
  viewCount: number
  likeCount: number
  favoriteCount: number
  version: number
  top: boolean
  updatedAt: string
  publishedAt: string
  attachments: AttachmentVO[]
}

/** 下载：URL 走文件服务 DOWNLOAD 签名直链；PDF 的 content 是 base64 字节。 */
export interface ArticleDownload {
  type: 'URL' | 'PDF'
  fileName: string
  url?: string
  content?: string
}
export const downloadArticle = (id: string) =>
  request.get<never, ArticleDownload>(`/api/wiki/articles/${id}/download`)

export interface ArticleQuery {
  view: 'public' | 'scoped'
  keyword?: string
  category?: string
  status?: string
  dirId?: string | number
  orgCode?: string
  current: number
  size: number
}

export interface ArticleSave {
  title: string
  summary?: string
  content?: string
  contentType: string
  fileIds?: string[]
  category?: string
  templateName?: string
  tags?: string[]
  visibility: string
  dirId?: string | number | null
  orgCode?: string
  spaceName?: string
  specifiedOrgs?: string[]
  topFlag?: number
}

export const listBrowseArticles = (params: ArticleQuery) =>
  request.get<never, PageShell<ArticleVO>>('/api/wiki/browse/articles', { params })
export const getBrowseArticle = (id: string) =>
  request.get<never, ArticleVO>(`/api/wiki/browse/articles/${id}`)
export const listArticles = (params: ArticleQuery) =>
  request.get<never, PageShell<ArticleVO>>('/api/wiki/articles', { params })
export const getArticle = (id: string) =>
  request.get<never, ArticleVO>(`/api/wiki/articles/${id}`)
export const createArticle = (payload: ArticleSave) =>
  request.post<never, string>('/api/wiki/articles', payload)
export const updateArticle = (id: string, payload: ArticleSave) =>
  request.put<never, void>(`/api/wiki/articles/${id}`, payload)
export const deleteArticle = (id: string) =>
  request.delete<never, void>(`/api/wiki/articles/${id}`)
export const submitArticle = (id: string, bizType = 'wiki.article.publish') =>
  request.post<never, void>(`/api/wiki/articles/${id}/submit`, { bizType })
/** 公开知识免审批，直接发布/下线。 */
export const changeArticleStatus = (id: string, status: 'PUBLISHED' | 'ARCHIVED') =>
  request.post<never, void>(`/api/wiki/articles/${id}/status`, { status })
export interface ApprovalInfoVO {
  instanceId: string | null
  bizType: string
  bizNo: string
  title: string
  status: number
  statusName: string
  applicantName: string
  createdAt: string
  finishedAt: string
}
export const fetchArticleApproval = (id: string) =>
  request.get<never, ApprovalInfoVO | null>(`/api/wiki/articles/${id}/approval`)

/* ==================== 目录 / 模板 ==================== */

export interface DirVO {
  id: string
  parentId: string | null
  name: string
  creatorName: string
  mine: boolean
  children?: DirVO[]
}
export const listDirTree = () => request.get<never, DirVO[]>('/api/wiki/dirs/tree')

/** 后端返回扁平 parentId 列表，前端统一组装树。 */
export function buildDirTree(rows: DirVO[]): DirVO[] {
  const map = new Map<string, DirVO>()
  for (const row of rows || []) map.set(row.id, { ...row, children: [] })
  const roots: DirVO[] = []
  for (const row of map.values()) {
    const parent = row.parentId ? map.get(row.parentId) : null
    if (parent) parent.children!.push(row)
    else roots.push(row)
  }
  return roots
}
export const createDir = (payload: { name: string; parentId?: string | null }) =>
  request.post<never, DirVO>('/api/wiki/dirs', payload)
export const renameDir = (id: string, payload: { name: string }) =>
  request.put<never, void>(`/api/wiki/dirs/${id}`, payload)
export const deleteDir = (id: string) => request.delete<never, void>(`/api/wiki/dirs/${id}`)

export interface TemplateVO {
  id: string
  name: string
  category: string
  bodyTemplate: string
  /** RICH_TEXT / MARKDOWN，默认 RICH_TEXT。 */
  bodyFormat: string
  usedCount: number
  enabled: boolean
  ownerName: string
  description: string
  updatedAt: string
}
export interface TemplateQuery { keyword?: string; enabled?: boolean }
export interface TemplateSave {
  name: string
  category: string
  bodyTemplate: string
  bodyFormat?: string
  enabled: boolean
  description: string
}
export const listTemplates = (params: TemplateQuery) =>
  request.get<never, TemplateVO[]>('/api/wiki/templates', { params })
export const listTemplateOptions = () => request.get<never, TemplateVO[]>('/api/wiki/templates/options')
export const createTemplate = (payload: TemplateSave) =>
  request.post<never, TemplateVO>('/api/wiki/templates', payload)
export const updateTemplate = (id: string, payload: TemplateSave) =>
  request.put<never, void>(`/api/wiki/templates/${id}`, payload)
export const toggleTemplate = (id: string, enabled: boolean) =>
  request.patch<never, void>(`/api/wiki/templates/${id}/enabled`, { enabled })
export const deleteTemplate = (id: string) => request.delete<never, void>(`/api/wiki/templates/${id}`)

/* ==================== 平台代理与统计 ==================== */

export interface OrgNode {
  id: string
  name: string
  code?: string
  parentId?: string | null
  type?: string
  typeName?: string
  employeeCount?: number
  /** 当前可见的已发布授权知识数（后端按 org_code 精确分组，前端按前缀汇总） */
  articleCount?: number
  sort?: number
  status?: number
  children?: OrgNode[]
}
export interface ProfileVO {
  accountId: string
  username: string
  displayName: string
  deptName: string
  orgCode: string
  scopeCode: string
}
export interface StatCardVO { label: string; value: number; foot: string }

export interface TrendRowVO { month: string; published: number; views: number }
export interface CategoryStatRowVO { category: string; count: number }
export interface SpaceStatRowVO {
  spaceName: string
  orgCode: string
  orgName?: string
  count: number
  views: number
}
export interface ContributorRowVO { name: string; dept: string; contributions: number }
/** 统计报表聚合：同批知识只查一次，组织名称由后端用缓存组织树解析。 */
export interface DashboardVO {
  stats: StatCardVO[]
  trend: TrendRowVO[]
  categories: CategoryStatRowVO[]
  spaces: SpaceStatRowVO[]
  contributors: ContributorRowVO[]
}
/** 概览聚合：统计卡 + 热门 + 最近更新。 */
export interface OverviewVO {
  stats: StatCardVO[]
  hot: ArticleVO[]
  recent: ArticleVO[]
}

export const fetchDashboardStats = () => request.get<never, DashboardVO>('/api/wiki/stats/dashboard')
export const fetchOverview = (limit = 6) =>
  request.get<never, OverviewVO>('/api/wiki/overview', { params: { limit } })

export const fetchOrgTree = () => request.get<never, OrgNode[]>('/api/wiki/orgs/tree')
/** 组织树角标：当前可见的已发布授权知识按 org_code 精确计数。 */
export const fetchOrgArticleCounts = () => request.get<never, Record<string, number>>('/api/wiki/orgs/article-counts')
export const fetchMyProfile = () => request.get<never, ProfileVO>('/api/wiki/my-profile')
export const uploadAttachment = (payload: { originalName: string; contentType: string; content: string }) =>
  request.post<never, string>('/api/wiki/files/upload', payload)
export const fetchOverviewStats = () => request.get<never, StatCardVO[]>('/api/wiki/stats/overview')
export const fetchHotArticles = (limit = 5) =>
  request.get<never, ArticleVO[]>('/api/wiki/hot-articles', { params: { limit } })
export const fetchRecentArticles = (limit = 5) =>
  request.get<never, ArticleVO[]>('/api/wiki/recent-articles', { params: { limit } })
export const fetchTrend = () => request.get<never, Array<{ month: string; published: number; views: number }>>('/api/wiki/stats/trend')
export const fetchCategoryStats = () => request.get<never, Array<{ category: string; count: number }>>('/api/wiki/stats/category')
export const fetchSpaceStats = () => request.get<never, Array<{ spaceName: string; orgCode: string; orgName?: string; count: number; views: number }>>('/api/wiki/stats/space')
export const fetchContributors = () => request.get<never, Array<{ name: string; dept: string; contributions: number }>>('/api/wiki/stats/contributors')

/* ==================== 专题 / 互动 / 审计（P1） ==================== */

export interface TopicArticleVO { id: string; no: string; title: string; category?: string; sort?: number }
export interface TopicVO {
  id: string
  no: string
  name: string
  description: string
  ownerName: string
  spaceName: string
  articleCount: number
  updatedAt: string
  articles?: TopicArticleVO[]
}
export interface TopicSave { name: string; description?: string; articleIds?: string[] }

export const listTopics = (params: { keyword?: string; maintainer?: string }) =>
  request.get<never, TopicVO[]>('/api/wiki/topics', { params })
export const getTopic = (id: string) => request.get<never, TopicVO>(`/api/wiki/topics/${id}`)
export const createTopic = (payload: TopicSave) => request.post<never, TopicVO>('/api/wiki/topics', payload)
export const updateTopic = (id: string, payload: TopicSave) => request.put<never, void>(`/api/wiki/topics/${id}`, payload)
export const deleteTopic = (id: string) => request.delete<never, void>(`/api/wiki/topics/${id}`)
export const saveTopicArticles = (id: string, articleIds: string[]) =>
  request.put<never, void>(`/api/wiki/topics/${id}/articles`, articleIds)
export const listTopicArticleOptions = () =>
  request.get<never, TopicArticleVO[]>('/api/wiki/topics/article-options')

export interface FavoriteVO {
  id: string
  no: string
  title: string
  category?: string
  spaceName: string
  authorName: string
  visibility: string
  updatedAt: string
  kind: 'favorite' | 'like' | 'published'
}
export interface CommentVO {
  id: string
  articleId: string
  authorName: string
  content: string
  likes: number
  status: string
  createdAt: string
}
export interface VersionVO {
  id: string
  articleId: string
  version: number
  content: string
  summary: string
  templateName?: string
  editorName: string
  changeNote: string
  source: string
  createdAt: string
}

export const toggleFavorite = (id: string) =>
  request.post<never, { active: boolean }>(`/api/wiki/articles/${id}/favorite`)
export const toggleLike = (id: string) =>
  request.post<never, { active: boolean }>(`/api/wiki/articles/${id}/like`)
export const getInteractionState = (id: string) =>
  request.get<never, { favorite: boolean; like: boolean }>(`/api/wiki/articles/${id}/favorite`)
export const listMyFavorites = (params: { kind: string; keyword?: string; spaceName?: string; author?: string }) =>
  request.get<never, FavoriteVO[]>('/api/wiki/favorites', { params })
export const listComments = (id: string) => request.get<never, CommentVO[]>(`/api/wiki/articles/${id}/comments`)
export const addComment = (id: string, content: string) =>
  request.post<never, CommentVO>(`/api/wiki/articles/${id}/comments`, { content })
export const deleteComment = (id: string) => request.delete<never, void>(`/api/wiki/comments/${id}`)
export const listVersions = (id: string) => request.get<never, VersionVO[]>(`/api/wiki/articles/${id}/versions`)
export const rollbackVersion = (articleId: string, versionId: string) =>
  request.post<never, void>(`/api/wiki/articles/${articleId}/versions/${versionId}/rollback`)

export interface AuditRow {
  id: string
  app: string
  eventCategory: string
  action: string
  requestPath: string
  operatorName: string
  targetType: string
  targetId: string
  detail: string
  result: string
  createdAt: string
}
export interface AuditResult { records: AuditRow[]; total: number; page: number; size: number }
export const listAuditLogs = (params: {
  page: number; size: number; action?: string; operator?: string
  result?: string; startDate?: string; endDate?: string
}) => request.get<never, AuditResult>('/api/wiki/audits', { params })
