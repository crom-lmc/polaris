import {
  AppstoreOutlined,
  CarryOutOutlined,
  DashboardOutlined,
  KeyOutlined,
  MessageOutlined,
  NotificationOutlined,
  SafetyCertificateOutlined,
  UserOutlined
} from '@ant-design/icons-vue'
import type { MenuRoute } from '@shared/dynamicMenu'

/**
 * 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定，
 * 这里只声明「这个菜单点了去哪个页面、用什么图标」。
 */
export const SSO_MENU_ROUTES: Record<string, MenuRoute> = {
  'my-apps': { path: '/my-apps', icon: AppstoreOutlined },
  'account:list': { path: '/accounts', icon: UserOutlined },
  'role:list': { path: '/roles', icon: SafetyCertificateOutlined },
  'permission:list': { path: '/permissions', icon: KeyOutlined },
  'app:list': { path: '/apps', icon: AppstoreOutlined },
  'sso:dashboard:overview': { path: '/dashboard', icon: DashboardOutlined },
  'approval:center': { path: '/approvals', icon: CarryOutOutlined },
  messages: { path: '/messages', icon: MessageOutlined },
  notice: { path: '/notices', icon: NotificationOutlined }
}
