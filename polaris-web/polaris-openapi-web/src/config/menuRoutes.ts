import { ApiOutlined, AppstoreOutlined, DashboardOutlined, FileSearchOutlined, SendOutlined, SettingOutlined, BarChartOutlined, SafetyCertificateOutlined } from '@ant-design/icons-vue'

import type { MenuRoute } from '@shared/dynamicMenu'

/**
 * 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定，
 * 这里只声明「这个菜单点了去哪个页面、用什么图标」。
 */
export const OPENAPI_MENU_ROUTES: Record<string, MenuRoute> = {
  'openapi:dashboard': { path: '/dashboard', icon: DashboardOutlined },
  'openapi:endpoint': { path: '/endpoints', icon: ApiOutlined },
  'openapi:app': { path: '/apps', icon: AppstoreOutlined },
  'openapi:app:auth': { path: '/authz', icon: SafetyCertificateOutlined },
  'openapi:channel': { path: '/channels', icon: SendOutlined },
  'openapi:log': { path: '/logs', icon: FileSearchOutlined },
  'openapi:stat': { path: '/stats', icon: BarChartOutlined },
  'openapi:setting': { path: '/settings', icon: SettingOutlined },
}
