import request from './request'

/** 统一账号中心 sso-web 的 /authorize 页（授权码签发入口） */
export const SSO_AUTHORIZE_URL =
  import.meta.env.VITE_SSO_ORIGIN ||
  (import.meta.env.DEV ? 'http://localhost:5173' : 'https://polaris-sso.laimengchao.site')

/** 当前 cms-web 的回调地址（必须与统一账号中心里 cms 应用的 baseUrl 同 origin） */
export function callbackUrl(): string {
  return window.location.origin + '/callback'
}

/** 跳转统一账号中心签授权码 */
export function gotoAuthorize(redirect: string) {
  const state = Math.random().toString(36).slice(2) + Date.now().toString(36)
  try {
    sessionStorage.setItem('cms_oauth_state', state)
    sessionStorage.setItem('cms_oauth_redirect', redirect)
  } catch { /* ignore */ }
  const url =
    `${SSO_AUTHORIZE_URL}/authorize?response_type=code` +
    `&client_id=cms&redirect_uri=${encodeURIComponent(callbackUrl())}` +
    `&state=${encodeURIComponent(state)}`
  window.location.replace(url)
}

export function consumeState(): string | null {
  try {
    const s = sessionStorage.getItem('cms_oauth_state')
    sessionStorage.removeItem('cms_oauth_state')
    return s
  } catch {
    return null
  }
}

export function takeRedirect(): string {
  try {
    const r = sessionStorage.getItem('cms_oauth_redirect') || '/'
    sessionStorage.removeItem('cms_oauth_redirect')
    return r
  } catch {
    return '/'
  }
}

/** OAuth2 授权码换 cms 令牌（appSecret 在 cms 后端） */
export function exchangeCode(code: string, redirectUri: string) {
  return request.post('/api/cms/sso/oauth/exchange', { code, redirectUri })
}

/**
 * 全局登出：作废中心会话，连带该会话下其它应用（settings/ehr/portal…）的令牌一起失效。
 * <p>只清本地 localStorage 不够——HttpOnly cookie 还在，下一次 gotoAuthorize 会静默重登回来。
 */
export function logoutSso(refreshToken?: string) {
  return request.post<never, void>('/api/auth/logout', { refreshToken })
}

export interface MeInfo {
  accountId: number | string
  username: string
  superAdmin: boolean
  appCode: string
  permissions: string[]
  /** 权限码→展示名称（来自 sso_permission.name） */
  permissionNames?: Record<string, string>
}

export function fetchMe() {


  return request.get<never, MeInfo>('/api/cms/me')
}
/** 后端下发的菜单元信息（名称/顺序/层级来自 sso_permission） */
export interface MenuMeta {
  code: string
  name: string
  sort: number
  parentCode?: string | null
}

/** 侧栏菜单：走 auth 实时查库，改授权/改名后立即生效 */
export function fetchMenus() {
  return request.get<never, { menus?: MenuMeta[]; permissionNames?: Record<string, string> }>('/api/auth/me', { params: { app: 'cms' } })
}


// ---------------- 内容管理 ----------------

export interface ArticleItem {
  /** 雪花ID，后端按字符串下发；用 number 会精度丢失导致打开编辑报「文章不存在」 */
  id: string
  title: string
  summary?: string
  content?: string
  categoryId?: number | null
  categoryName?: string
  cover?: string
  status: number
  pinned?: number
  recommended?: number
  seoTitle?: string
  seoKeywords?: string
  seoDescription?: string
  publishAt?: string | null
  publishedAt?: string | null
  /** 作者账号ID，字符串下发；用于创建人判定（精确匹配优先，Number 兼容旧数字） */
  authorId?: string | number
  authorName?: string
  submitNote?: string
  auditNote?: string
  auditorName?: string
  auditAt?: string
  /** 审批中心实例ID（内容发布审批，status=6 时有值） */
  approvalInstanceId?: string | null
  /** 主标签ID（cms_tag 自增ID） */
  tagId?: number | null
  /** 标签名快照，多个用逗号分隔（历史多标签；新保存只有一个） */
  tag?: string
  versionCount?: number
  createdAt?: string
  updatedAt?: string
}

export interface PageData<T> {
  list: T[]
  total: number
}

export function pageArticles(params: Record<string, unknown>) {
  return request.get<never, PageData<ArticleItem>>('/api/cms/articles', { params })
}

export function articleDetail(id: string | number) {
  return request.get<never, ArticleItem>(`/api/cms/articles/${id}`)
}

export function createArticle(data: Record<string, unknown>) {
  return request.post<never, ArticleItem>('/api/cms/articles', data)
}

export function updateArticle(id: string | number, data: Record<string, unknown>) {
  return request.put<never, ArticleItem>(`/api/cms/articles/${id}`, data)
}

export function submitArticle(id: string | number, note: string) {
  return request.post(`/api/cms/articles/${id}/submit`, { note })
}

/** 撤回审批中的稿件：退回草稿 */
export function withdrawArticle(id: string | number) {
  return request.post(`/api/cms/articles/${id}/withdraw`)
}

export function approveArticle(id: string | number, note: string) {
  return request.post(`/api/cms/articles/${id}/approve`, { note })
}

export function rejectArticle(id: string | number, note: string) {
  return request.post(`/api/cms/articles/${id}/reject`, { note })
}

export function publishArticle(id: string | number) {
  return request.post(`/api/cms/articles/${id}/publish`)
}

export function offlineArticle(id: string | number) {
  return request.post(`/api/cms/articles/${id}/offline`)
}

export function flagArticle(id: string | number, flag: 'pin' | 'recommend', on: boolean) {
  return request.patch(`/api/cms/articles/${id}/flag`, { flag, on })
}

export function recycleArticle(id: string | number) {
  return request.delete(`/api/cms/articles/${id}`)
}

export function restoreArticle(id: string | number) {
  return request.post(`/api/cms/articles/${id}/restore`)
}

export function deleteArticleForever(id: string | number) {
  return request.delete(`/api/cms/articles/${id}/forever`)
}

export interface VersionItem {
  /** 版本ID与文章ID均为雪花ID，后端按字符串下发 */
  id: string
  articleId: string
  title: string
  summary?: string
  content?: string
  remark: string
  operator?: string
  createdAt?: string
}

export function listVersions(id: string | number) {
  return request.get<never, VersionItem[]>(`/api/cms/articles/${id}/versions`)
}

export function rollbackVersion(id: string | number, versionId: string | number) {
  return request.post(`/api/cms/articles/${id}/rollback/${versionId}`)
}

// ---------------- 分类 / 标签 ----------------

export interface TaxonomyItem {
  id: number
  name: string
  sort?: number
  articleCount?: number
}

export function listCategories() {
  return request.get<never, TaxonomyItem[]>('/api/cms/categories')
}

/** 分类管理页：page/size/keyword 下推，后端返回 list/total。 */
export function pageCategories(params: { keyword?: string; page: number; size: number }) {
  return request.get<never, PageData<TaxonomyItem>>('/api/cms/categories/page', { params })
}

export function createCategory(data: { name: string; sort?: number }) {
  return request.post('/api/cms/categories', data)
}

export function updateCategory(id: number, data: { name: string; sort?: number }) {
  return request.put(`/api/cms/categories/${id}`, data)
}

export function deleteCategory(id: number) {
  return request.delete(`/api/cms/categories/${id}`)
}

export function listTags(keyword?: string) {
  return request.get<never, TaxonomyItem[]>('/api/cms/tags', { params: { keyword } })
}

/** 标签管理页：page/size/keyword 下推，后端返回 list/total。 */
export function pageTags(params: { keyword?: string; page: number; size: number }) {
  return request.get<never, PageData<TaxonomyItem>>('/api/cms/tags/page', { params })
}

export function createTag(name: string) {
  return request.post('/api/cms/tags', { name })
}

export function renameTag(id: number, name: string) {
  return request.put(`/api/cms/tags/${id}`, { name })
}

export function deleteTag(id: number) {
  return request.delete(`/api/cms/tags/${id}`)
}

// ---------------- 媒体库 ----------------

export interface MediaItem {
  id: number
  /** 统一文件服务文件 ID（旧存量媒体可能为空，此时不可分享） */
  fileId?: number | string
  originalName: string
  url: string
  contentType?: string
  size: number
  uploadedName?: string
  createdAt?: string
}

export function pageMedia(params: { keyword?: string; page: number; size: number }) {
  return request.get<never, PageData<MediaItem>>('/api/cms/media', { params })
}

export function uploadMedia(file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post<never, MediaItem>('/api/cms/media/upload', form, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function deleteMedia(id: number) {
  return request.delete(`/api/cms/media/${id}`)
}

/** 公共文件能力：分享（登录即可，无管理端权限码） */
export interface FileShare {
  id: string
  fileId: string
  shareCode: string
  url: string
  fileName?: string
  expiresAt?: string
  maxViews: number
  viewCount: number
  enabled: boolean
  createdAt: string
}

export function createFileShare(payload: {
  fileId: string
  password?: string
  expiresHours?: number
  maxViews?: number
}) {
  return request.post<never, FileShare>('/api/file/my/shares', payload)
}

// ---------------- Banner ----------------

export interface BannerItem {
  id?: number
  title: string
  imageUrl: string
  linkUrl?: string
  sort?: number
  status?: number
  remark?: string
}

export function listBanners() {
  return request.get<never, BannerItem[]>('/api/cms/banners')
}

/** Banner 管理页：page/size/keyword 下推，后端返回 list/total。 */
export function pageBanners(params: { keyword?: string; page: number; size: number }) {
  return request.get<never, PageData<BannerItem>>('/api/cms/banners/page', { params })
}

export function createBanner(data: BannerItem) {
  return request.post('/api/cms/banners', data)
}

export function updateBanner(id: number, data: BannerItem) {
  return request.put(`/api/cms/banners/${id}`, data)
}

export function deleteBanner(id: number) {
  return request.delete(`/api/cms/banners/${id}`)
}

// ---------------- 友情链接 ----------------

export interface FriendLinkItem {
  id?: number
  name: string
  url: string
  logo?: string
  description?: string
  sort?: number
  status?: number
}

export function listFriendLinks() {
  return request.get<never, FriendLinkItem[]>('/api/cms/friend-links')
}

/** 友链管理页：page/size/keyword 下推，后端返回 list/total。 */
export function pageFriendLinks(params: { keyword?: string; page: number; size: number }) {
  return request.get<never, PageData<FriendLinkItem>>('/api/cms/friend-links/page', { params })
}

export function createFriendLink(data: FriendLinkItem) {
  return request.post<never, FriendLinkItem>('/api/cms/friend-links', data)
}

export function updateFriendLink(id: number, data: FriendLinkItem) {
  return request.put<never, FriendLinkItem>(`/api/cms/friend-links/${id}`, data)
}

export function deleteFriendLink(id: number) {
  return request.delete(`/api/cms/friend-links/${id}`)
}

// ---------------- 演示预约 ----------------

export interface DemoBookingItem {
  id: number
  company: string
  contact: string
  topic?: string
  note?: string
  source?: string
  status: number
  createdAt?: string
  updatedAt?: string
}

export function pageDemoBookings(params: { keyword?: string; status?: number; page: number; size: number }) {
  return request.get<never, PageData<DemoBookingItem>>('/api/cms/demo-bookings/page', { params })
}

export function updateDemoBookingStatus(id: number, status: number) {
  return request.patch<never, void>(`/api/cms/demo-bookings/${id}/status`, null, { params: { status } })
}

// ---------------- 门户布局 ----------------

export interface PortalLayoutItem {
  id?: number
  moduleKey: string
  moduleName: string
  enabled: number
  sort: number
  config?: string
}

export function fetchPortalLayout() {
  return request.get<never, PortalLayoutItem[]>('/api/cms/portal-layout')
}

export function savePortalLayout(items: PortalLayoutItem[]) {
  return request.put<never, PortalLayoutItem[]>('/api/cms/portal-layout', items)
}

// ---------------- 仪表盘 ----------------

export interface DashboardStats {
  total: number
  published: number
  pendingAudit: number
  draft: number
  recycled: number
  media: number
  banners: number
}

export function fetchDashboard() {
  return request.get<never, DashboardStats>('/api/cms/dashboard')
}

/** 当前账号可访问应用里指定编码的应用名（供布局标题用；取不到返回空串由调用方回退） */
export async function fetchAppName(appCode: string): Promise<string> {
  try {
    const apps = await request.get<never, Array<{ code: string; name: string }>>('/api/accounts/me/apps')
    return apps.find((a) => a.code === appCode)?.name || ''
  } catch {
    return ''
  }
}
