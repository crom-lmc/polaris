import { ApiOutlined, AuditOutlined, BellOutlined, ControlOutlined, DashboardOutlined, DatabaseOutlined, MobileOutlined, NumberOutlined, SafetyOutlined } from '@ant-design/icons-vue'

import type { MenuRoute } from '@shared/dynamicMenu'

/**
 * 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定，
 * 这里只声明「这个菜单点了去哪个页面、用什么图标」。
 */
export const SETTINGS_MENU_ROUTES: Record<string, MenuRoute> = {
  'settings:dashboard:view': { path: '/dashboard', icon: DashboardOutlined },
  'dict:view': { path: '/dicts', icon: ControlOutlined },
  biz: { path: '/biz-data/bank', icon: DatabaseOutlined },
  'biz:view:bank': { path: '/biz-data/bank', icon: DatabaseOutlined },
  'biz:view:education': { path: '/biz-data/education', icon: DatabaseOutlined },
  'biz:view:position': { path: '/biz-data/position', icon: DatabaseOutlined },
  'biz:view:leave_type': { path: '/biz-data/leave_type', icon: DatabaseOutlined },
  'biz:view:resign_reason': { path: '/biz-data/resign_reason', icon: DatabaseOutlined },
  'biz:view:family_relation': { path: '/biz-data/family_relation', icon: DatabaseOutlined },
  approval: { path: '/approvals', icon: AuditOutlined },
  'approval:template': { path: '/approvals', icon: AuditOutlined },
  'approval:scene': { path: '/approval-scenes', icon: AuditOutlined },
  'approval:bizpoint': { path: '/biz-points', icon: AuditOutlined },
  'approval:delegate:view': { path: '/approval-delegates', icon: AuditOutlined },
  'approval:opinion:view': { path: '/approval-opinions', icon: AuditOutlined },
  'security:view': { path: '/security', icon: SafetyOutlined },
  'notice:view': { path: '/notices', icon: BellOutlined },
  'embed:view': { path: '/embed-points', icon: ApiOutlined },
  'code:view': { path: '/code-rules', icon: NumberOutlined },
  'settings:appversion:view': { path: '/app-version', icon: MobileOutlined },
}
