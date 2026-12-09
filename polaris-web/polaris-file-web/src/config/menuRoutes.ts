import { DashboardOutlined, DeleteOutlined, FolderOutlined, SettingOutlined, ShareAltOutlined } from '@ant-design/icons-vue'

import type { MenuRoute } from '@shared/dynamicMenu'

/**
 * 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定，
 * 这里只声明「这个菜单点了去哪个页面、用什么图标」。
 */
export const FILE_MENU_ROUTES: Record<string, MenuRoute> = {
  'file:overview': { path: '/overview', icon: DashboardOutlined },
  'file:files': { path: '/files', icon: FolderOutlined },
  'file:files:recycle': { path: '/recycle', icon: DeleteOutlined },
  'file:share:list': { path: '/shares', icon: ShareAltOutlined },
  'file:policy': { path: '/policy', icon: SettingOutlined },
  'file:attachment-setting': { path: '/attachment-setting', icon: SettingOutlined },
}
