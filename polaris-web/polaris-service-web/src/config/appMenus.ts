/**
 * 服务台侧栏菜单：权限码 → 路由路径。
 *
 * 侧栏（ServiceLayout）与路由守卫（router/index.ts）共用这份映射，确保
 * 「进入应用时定位到第一个有权限的界面」与菜单展示顺序完全一致。
 * 菜单的实际先后顺序由后端 menus 的 sort 字段决定（升序）。
 */
export const SERVICE_MENU_PATH: Record<string, string> = {
  'service:dashboard:view': '/dashboard',
  'service:catalog:list': '/catalog',
  // 工单列表 / 新增 / 详情是同一功能：只显示「我的工单」菜单。
  'service:ticket:list': '/tickets',
  // 工单池 / 接单处理是同一工单的列表与处理详情视图：只显示「工单池」菜单。
  'service:pool:list': '/pool',
  'service:stats:list': '/stats',
  'service:rule:list': '/rules',
  'service:satisfaction:list': '/satisfaction',
  'service:faq:list': '/faqs',
  'service:todo:list': '/todos'
}

/**
 * 按侧栏相同顺序（menus.sort 升序）取当前账号有权限的第一个菜单路径。
 * 用于「无工作台权限时进入应用」自动落地，以及 403 页的返回入口。
 * 无任何权限时返回 null，由调用方决定降级（如保持 403）。
 */
export function firstAllowedMenuPath(
  menus: Array<{ code: string; sort?: number }>,
  can: (code: string) => boolean
): string | null {
  const first = menus
    .filter((m) => SERVICE_MENU_PATH[m.code] && can(m.code))
    .sort((a, b) => Number(a.sort || 0) - Number(b.sort || 0))[0]
  return first ? SERVICE_MENU_PATH[first.code] : null
}
