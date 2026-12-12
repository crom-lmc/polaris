/**
 * 计算「左侧菜单第一个可点击菜单」的路由路径。
 *
 * 左侧菜单的真实顺序由后端下发的 menus[].sort 决定（见 DynamicMenu.vue），
 * 而不是前端路由表的声明顺序——很多应用路由表里概览排第一，但左侧菜单概览排在后面。
 * 进入应用默认落首个菜单时，必须复用这里的口径，才能和侧栏显示的第一项一致。
 *
 * 口径与 DynamicMenu.vue 保持一致：
 * - 只取后端下发、且前端有路由映射（code → path）的菜单；
 * - 按 sort 升序；
 * - 跳过父节点（a-sub-menu 本身不可点击，只有叶子菜单项才是「第一个可点击菜单」）；
 * - 首个叶子即目标；全部无映射时返回 null，由调用方决定兜底（一般保持原概览）。
 */
import type { MenuMetaLike, MenuRoute } from './dynamicMenu'

export function firstMenuPath(
  menus: readonly MenuMetaLike[],
  routes: Record<string, MenuRoute>
): string | null {
  const all = (menus || []).filter((m) => m && m.code)
  // 作为其他菜单 parentCode 的节点是分组标题，不可直接点击跳转
  const parentCodes = new Set(all.map((m) => m.parentCode).filter((c): c is string => !!c))
  const firstLeaf = all
    .filter((m) => routes[m.code]?.path && !parentCodes.has(m.code))
    .sort((a, b) => (a.sort || 0) - (b.sort || 0))[0]
  return firstLeaf ? routes[firstLeaf.code].path : null
}
