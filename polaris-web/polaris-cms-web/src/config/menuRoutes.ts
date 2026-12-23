import { CalendarOutlined, DashboardOutlined, FileTextOutlined, FolderOutlined, GlobalOutlined, LinkOutlined, PictureOutlined, TagsOutlined, FlagOutlined } from '@ant-design/icons-vue'

import type { MenuRoute } from '@shared/dynamicMenu'

/**
 * 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定，
 * 这里只声明「这个菜单点了去哪个页面、用什么图标」。
 */
export const CMS_MENU_ROUTES: Record<string, MenuRoute> = {
  dashboard: { path: '/dashboard', icon: DashboardOutlined },
  'article:view': { path: '/articles', icon: FileTextOutlined },
  'category:view': { path: '/categories', icon: FolderOutlined },
  'tag:view': { path: '/tags', icon: TagsOutlined },
  'media:view': { path: '/media', icon: PictureOutlined },
  'banner:view': { path: '/banners', icon: FlagOutlined },
  'link:view': { path: '/links', icon: LinkOutlined },
  'portal:view': { path: '/portal', icon: GlobalOutlined },
  'demo:booking:view': { path: '/demo-bookings', icon: CalendarOutlined },
}
