import { AuditOutlined, DashboardOutlined, FileSearchOutlined, LoginOutlined, SettingOutlined } from '@ant-design/icons-vue'
import type { MenuRoute } from '@shared/dynamicMenu'

/** 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定。 */
export const AUDIT_MENU_ROUTES: Record<string, MenuRoute> = {
  'audit:overview:view': { path: '/overview', icon: DashboardOutlined },
  'audit:events:list': { path: '/events', icon: AuditOutlined },
  'audit:login:list': { path: '/login-audit', icon: LoginOutlined },
  'audit:system-log:list': { path: '/system-logs', icon: FileSearchOutlined },
  'audit:system-log:list:log-file': { path: '/log-files', icon: FileSearchOutlined },
  'audit:setting:view': { path: '/settings', icon: SettingOutlined }
}
