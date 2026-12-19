import request from './request'

/** 统一账号中心 sso-web 的 /authorize 页（授权码签发入口） */
export const SSO_AUTHORIZE_URL = import.meta.env.VITE_SSO_ORIGIN ||
  (import.meta.env.DEV ? 'http://localhost:5173' : 'https://polaris-sso.laimengchao.site')

/** 当前 settings-web 的回调地址（必须与统一账号中心里 settings 应用的 baseUrl 同 origin） */
export function callbackUrl(): string {
  return window.location.origin + '/callback'
}

/** 跳转统一账号中心签授权码 */
export function gotoAuthorize(redirect: string) {
  const state = Math.random().toString(36).slice(2) + Date.now().toString(36)
  try {
    sessionStorage.setItem('settings_oauth_state', state)
    sessionStorage.setItem('settings_oauth_redirect', redirect)
  } catch {
    /* ignore */
  }
  const url =
    `${SSO_AUTHORIZE_URL}/authorize?response_type=code` +
    `&client_id=settings&redirect_uri=${encodeURIComponent(callbackUrl())}` +
    `&state=${encodeURIComponent(state)}`
  window.location.replace(url)
}

export function consumeState(): string | null {
  try {
    const s = sessionStorage.getItem('settings_oauth_state')
    sessionStorage.removeItem('settings_oauth_state')
    return s
  } catch {
    return null
  }
}

export function takeRedirect(): string {
  try {
    const r = sessionStorage.getItem('settings_oauth_redirect') || '/'
    sessionStorage.removeItem('settings_oauth_redirect')
    return r
  } catch {
    return '/'
  }
}

/** OAuth2 授权码换 settings 令牌（appSecret 在 settings 后端） */
export function exchangeCode(code: string, redirectUri: string) {
  return request.post('/api/settings/sso/oauth/exchange', { code, redirectUri })
}

/**
 * 全局登出：作废中心会话，连带该会话下其它应用（ehr/cms/portal…）的令牌一起失效。
 * <p>
 * 只清本地 localStorage 是不够的——HttpOnly cookie 还在，下一次 gotoAuthorize 会静默
 * 重登回来，用户会觉得「点了退出却没退」。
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


  return request.get<never, MeInfo>('/api/settings/me')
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
  return request.get<never, { menus?: MenuMeta[]; permissionNames?: Record<string, string> }>('/api/auth/me', { params: { app: 'settings' } })
}


// ---------------- 字典管理 ----------------

export interface DictType {
  id: string
  code: string
  name: string
  appCode?: string | null
  remark?: string
  builtIn: number
  status: number
  itemCount?: number
  createdAt?: string
  updatedAt?: string
}

export interface DictItem {
  id: string
  typeCode: string
  typeName?: string
  value: string
  label: string
  sort: number
  status: number
  remark?: string
  builtIn: number
  createdAt?: string
  updatedAt?: string
}

export interface DictTypeSaveBody {
  code?: string
  name: string
  appCode?: string | null
  remark?: string
  status?: number
}

export interface DictItemSaveBody {
  typeCode?: string
  value?: string
  label: string
  sort?: number
  status?: number
  remark?: string
  /** true 时服务端按 prefix 自动生成「前缀-0001」4 位序号编码 */
  autoCode?: boolean
  prefix?: string
}

export interface DictItemQuery {
  typeCode?: string
  keyword?: string
  status?: number | undefined
}

export function listTypes(keyword?: string) {
  return request.get<never, DictType[]>('/api/settings/dicts/types', { params: { keyword } })
}

export function createType(body: DictTypeSaveBody) {
  return request.post<never, DictType>('/api/settings/dicts/types', body)
}

export function updateType(id: string, body: DictTypeSaveBody) {
  return request.patch<never, DictType>(`/api/settings/dicts/types/${id}`, body)
}

export function deleteType(id: string) {
  return request.delete(`/api/settings/dicts/types/${id}`)
}

export function listItems(typeCode: string, includeDisabled?: boolean) {
  return request.get<never, DictItem[]>('/api/settings/dicts/items', {
    params: { typeCode, includeDisabled: includeDisabled ? 'true' : undefined }
  })
}

/** 管理端「全部字典项」：跨类型、含停用项，支持关键字与状态过滤。 */
export function listAllItems(query: DictItemQuery) {
  return request.get<never, DictItem[]>('/api/settings/dicts/items/all', { params: query })
}

/** 预览「前缀-0001」自动编码。 */
export function nextDictItemValue(typeCode: string, prefix: string) {
  return request.get<never, string>('/api/settings/dicts/items/next-value', {
    params: { typeCode, prefix }
  })
}

export function createItem(body: DictItemSaveBody) {
  return request.post<never, DictItem>('/api/settings/dicts/items', body)
}

export function updateItem(id: string, body: DictItemSaveBody) {
  return request.patch<never, DictItem>(`/api/settings/dicts/items/${id}`, body)
}

/** 列表内快捷启用/停用，不改动其它字段。 */
export function updateItemStatus(id: string, status: number) {
  return request.patch<never, DictItem>(`/api/settings/dicts/items/${id}/status`, { status })
}

export function deleteItem(id: string) {
  return request.delete(`/api/settings/dicts/items/${id}`)
}

// ---------------- 应用清单（归属应用下拉，读统一登录中心） ----------------

export interface AppOption {
  id: string
  code: string
  name: string
}

export function listApps() {
  return request.get<never, AppOption[]>('/api/settings/apps')
}

// ---------------- 业务主数据（银行/学历/职位等，独立真表） ----------------

/** 主数据类别（固定六类，后端注册表决定） */
export interface BizCategory {
  type: string
  name: string
  remark?: string
  itemCount?: number
}

export interface BizItem {
  id: string
  type: string
  code: string
  name: string
  sort: number
  status: number
  remark?: string
  builtIn: number
  /** 职位类别（管理类 / 技术类），仅 position 类型有值，其余为 undefined */
  category?: string
  /** 职务族编码（DEV / TEST / ACC / MGMT …），同族 = 一条晋升通道 */
  jobFamily?: string
  /** 职务族展示名（开发工程师 / 会计 / 招聘专员 …） */
  jobFamilyName?: string
  /** M 管理序列 / P 专业序列 */
  series?: string
  /** 等级序号：P 1 助理 2 初级 3 中级 4 高级 5 资深；M 1 经理 2 总监 3 高管 */
  levelNo?: number
  /** 等级展示名 */
  levelName?: string
}

export interface BizItemSaveBody {
  code?: string
  name: string
  sort?: number
  status?: number
  remark?: string
  /** 职位类别（管理类 / 技术类），仅 position 类型使用，其余类型忽略 */
  category?: string
}

export function listBizCategories() {
  return request.get<never, BizCategory[]>('/api/settings/biz/categories')
}

export function listBizItems(type: string, includeDisabled?: boolean) {
  return request.get<never, BizItem[]>(`/api/settings/biz/${type}/items`, {
    params: { includeDisabled: includeDisabled ? 'true' : undefined }
  })
}

export function createBizItem(type: string, body: BizItemSaveBody) {
  return request.post<never, BizItem>(`/api/settings/biz/${type}/items`, body)
}

export function updateBizItem(type: string, id: string, body: BizItemSaveBody) {
  return request.patch<never, BizItem>(`/api/settings/biz/${type}/items/${id}`, body)
}

export function deleteBizItem(type: string, id: string) {
  return request.delete(`/api/settings/biz/${type}/items/${id}`)
}

// ---------------- App 版本更新 ----------------

export interface AppVersionInfo {
  id: string
  active?: number
  /** DRAFT=草稿 / ONLINE=已上线 / OFFLINE=已下线 */
  status?: 'DRAFT' | 'ONLINE' | 'OFFLINE'
  versionName: string
  versionCode: number
  changeLog?: string
  apkName?: string
  apkSize?: number
  sha256?: string
  uploaderId?: string
  uploaderName?: string
  downloadUrl?: string
  updatedAt?: string
  createdAt?: string
}

export interface AppVersionPage {
  records: AppVersionInfo[]
  total: number
  page: number
  size: number
}

/** 管理端查当前生效版本；未配置时后端返回 null。 */
export function fetchAppVersion() {
  return request.get<never, AppVersionInfo | null>('/api/settings/app/version')
}

/** 管理端查发布历史（真分页，按上传时间倒序）。 */
export function fetchAppVersionPage(page: number, size: number) {
  return request.get<never, AppVersionPage>('/api/settings/app/version/list', { params: { current: page, size } })
}

/** 上传 APK 存为草稿，不自动上线，也不影响当前上线版本。 */
export function uploadAppVersion(form: FormData) {
  return request.post<never, AppVersionInfo>('/api/settings/app/version', form)
}

/** 上线指定版本：原上线版本自动转为已下线。 */
export function launchAppVersion(id: string) {
  return request.post<never, AppVersionInfo>(`/api/settings/app/version/${encodeURIComponent(id)}/launch`)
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
