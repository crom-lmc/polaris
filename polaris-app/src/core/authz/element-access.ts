/**
 * 菜单 / 页签 / 按钮级可见性与显示名称控制（权限预留层）。
 *
 * 本期默认全放行、名称走调用方给的兜底中文，页面行为与未接入权限时完全一致。
 * 后续权限接口就绪后：
 *   - 用 setElementAccess(fn) 注入判定函数（可见性 + 显示名称）；
 *   - 或打开 VITE_APP_ACCESS_ENABLED 由令牌 apps/perms 声明初始化。
 * 无需改页面结构——页面只调 isElementVisible / elementName，判定来源可随时替换。
 *
 * 与 app-access.ts 的分工：app-access 管「应用」tab 的应用分组显隐；
 * 本模块管应用内部的菜单 / 页签 / 按钮，粒度更细。
 */
import { config } from '@/config'
import { decodeJwtClaims, tokenStore } from '@/auth/token-store'

/** 元素权限判定结果：是否可见 + 服务端下发的显示名称（可选） */
export interface ElementAccess {
  visible: boolean
  name?: string
}

export type ElementAccessFn = (code: string) => ElementAccess

const allowAll: ElementAccessFn = () => ({ visible: true })

/** 当前生效的判定；默认全放行 */
let access: ElementAccessFn = allowAll

/** 注入判定函数；传 null 恢复全放行。 */
export function setElementAccess(fn: ElementAccessFn | null): void {
  access = fn ?? allowAll
}

/**
 * 由「允许编码集合 + 名称映射」构造判定函数。
 * 服务端权限接口 / 令牌声明就绪后可直接用本函数注入。
 * 空集合按全放行处理，避免权限数据缺失时误隐藏全部。
 */
export function fromAccessCodes(
  codes: string[] | null | undefined,
  names?: Record<string, string> | null,
): ElementAccessFn {
  if (!Array.isArray(codes) || !codes.length) return allowAll
  const allowed = new Set(codes.filter((c): c is string => typeof c === 'string' && !!c))
  if (!allowed.size) return allowAll
  return (code) => ({ visible: allowed.has(code), name: names?.[code] })
}

/** 元素是否可见（默认 true）。 */
export function isElementVisible(code: string): boolean {
  return access(code).visible
}

/** 元素显示名称：优先服务端下发，取不到用兜底中文。 */
export function elementName(code: string, fallback: string): string {
  return access(code).name || fallback
}

/**
 * 接入点：按配置从当前根令牌的 perms 声明初始化。
 * VITE_APP_ACCESS_ENABLED 默认 false → 全放行（本期不配置）。
 */
export function initElementAccess(): void {
  if (!config.appAccessEnabled) {
    setElementAccess(null)
    return
  }
  const root = tokenStore.getRoot()
  const claims = root?.accessToken ? decodeJwtClaims(root.accessToken) : null
  if (!claims) {
    setElementAccess(null)
    return
  }
  const perms = (claims as any).perms as string[] | undefined
  const permNames = (claims as any).permNames as Record<string, string> | undefined
  setElementAccess(fromAccessCodes(perms, permNames))
}
