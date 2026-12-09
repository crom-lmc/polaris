import { AppstoreOutlined, CommentOutlined, DashboardOutlined, FlagOutlined, GiftOutlined, RiseOutlined, SettingOutlined, ShoppingOutlined, TrophyOutlined, AimOutlined } from '@ant-design/icons-vue'

import type { MenuRoute } from '@shared/dynamicMenu'

/**
 * 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定，
 * 这里只声明「这个菜单点了去哪个页面、用什么图标」。
 */
export const FORUM_ADMIN_MENU_ROUTES: Record<string, MenuRoute> = {
  'forum:overview': { path: '/', icon: DashboardOutlined },
  'forum:content': { path: '/threads', icon: AppstoreOutlined },
  'forum:comment': { path: '/comments', icon: CommentOutlined },
  'forum:report': { path: '/reports', icon: FlagOutlined },
  'forum:taxonomy': { path: '/taxonomy', icon: AppstoreOutlined },
  'forum:site': { path: '/site', icon: SettingOutlined },
  'forum:sensitive': { path: '/sensitive-words', icon: FlagOutlined },
  'forum:exchange': { path: '/exchanges', icon: GiftOutlined },
  'forum:gift': { path: '/gifts', icon: ShoppingOutlined },
  'forum:badge': { path: '/badges', icon: TrophyOutlined },
  'forum:level': { path: '/levels', icon: RiseOutlined },
  'forum:lottery': { path: '/lottery', icon: AimOutlined },
}
