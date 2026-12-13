import { ApartmentOutlined, AppstoreOutlined, CalendarOutlined, ClockCircleOutlined, ExportOutlined, FundOutlined, NotificationOutlined, RiseOutlined, TeamOutlined, UserAddOutlined, WalletOutlined } from '@ant-design/icons-vue'

import type { MenuRoute } from '@shared/dynamicMenu'

/**
 * 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定，
 * 这里只声明「这个菜单点了去哪个页面、用什么图标」。
 */
export const EHR_MENU_ROUTES: Record<string, MenuRoute> = {
  'dashboard:overview': { path: '/dashboard', icon: AppstoreOutlined },
  'org:view': { path: '/orgs', icon: ApartmentOutlined },
  'employee:view': { path: '/employees', icon: TeamOutlined },
  leave: { path: '/leaves', icon: CalendarOutlined },
  resign: { path: '/my-resign', icon: ExportOutlined },
  regularize: { path: '/my-regularize', icon: RiseOutlined },
  recruit: { path: '/recruit', icon: UserAddOutlined },
  attendance: { path: '/attendance', icon: ClockCircleOutlined },
  'announcement:view': { path: '/announcements', icon: NotificationOutlined },
  ledger: { path: '/hr-ledgers', icon: FundOutlined },
  payroll: { path: '/payroll', icon: FundOutlined },
  'payroll:self': { path: '/payroll-self', icon: WalletOutlined },
}
