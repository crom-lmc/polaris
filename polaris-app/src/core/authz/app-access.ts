/**
 * 应用可见性（权限）预留层。
 *
 * 本期默认全放行：任何应用都不隐藏，页面行为与未接入权限时完全一致。
 * 后续权限接口就绪后，只需在此注入判定函数（见 setAppVisibility / fromAllowedCodes），
 * 或打开 VITE_APP_ACCESS_ENABLED 让令牌 apps 声明生效，无需改页面结构。
 *
 * 作用范围：仅「应用」tab 的分组清单（filterVisibleGroups）；
 * 待办 / 审批 / 我的 三个 tab 不经过本层，不受任何可见性策略影响。
 */
import { config } from '@/config'
import { decodeJwtClaims, tokenStore } from '@/auth/token-store'

export type AppVisibilityFn = (appCode: string) => boolean

const allowAll: AppVisibilityFn = () => true

/** 当前生效的可见性判定；默认全放行 */
let visibility: AppVisibilityFn = allowAll

/** 注入判定函数；传 null 恢复全放行。服务端权限接口就绪后在登录后调用即可。 */
export function setAppVisibility(fn: AppVisibilityFn | null): void {
  visibility = fn ?? allowAll
}

/**
 * 由允许编码列表构造判定函数（服务端下发列表 / 令牌 apps 声明通用）。
 * 未下发或空列表一律按全放行处理，避免权限数据缺失时误隐藏全部应用。
 */
export function fromAllowedCodes(codes: string[] | null | undefined): AppVisibilityFn {
  if (!Array.isArray(codes)) return allowAll
  const allowed = new Set(codes.filter((c): c is string => typeof c === 'string' && !!c))
  if (!allowed.size) return allowAll
  return (code) => allowed.has(code)
}

/** 单个应用是否可见 */
export function isAppVisible(appCode: string): boolean {
  return visibility(appCode)
}

/**
 * 过滤应用分组：隐藏无权限应用，移除过滤后为空的分组。
 * 默认策略下返回与入参等价的新数组，页面表现不变。
 */
export function filterVisibleGroups<G extends { apps: Array<{ code: string }> }>(groups: G[]): G[] {
  return groups
    .map((g) => ({ ...g, apps: g.apps.filter((a) => isAppVisible(a.code)) }))
    .filter((g) => g.apps.length > 0)
}

/**
 * 接入点：按配置从当前根令牌的 apps 声明初始化可见性。
 * - VITE_APP_ACCESS_ENABLED 默认 false → 全放行（本期不配置）。
 * - 后续打开开关且后端在令牌下发 apps 声明，即按声明显示/隐藏应用。
 * - 若改为服务端权限接口，登录后调 setAppVisibility(fromAllowedCodes(codes)) 即可覆盖。
 */
export function initAppAccess(): void {
  if (!config.appAccessEnabled) {
    setAppVisibility(null)
    return
  }
  const root = tokenStore.getRoot()
  const claims = root?.accessToken ? decodeJwtClaims(root.accessToken) : null
  setAppVisibility(claims ? fromAllowedCodes(claims.apps) : null)
}
