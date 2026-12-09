import { BarChartOutlined, CalendarOutlined, DashboardOutlined, EnvironmentOutlined, ScheduleOutlined, TeamOutlined, WarningOutlined } from '@ant-design/icons-vue'
import type { MenuRoute } from '@shared/dynamicMenu'

/**
 * 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定，
 * 这里只声明路由、图标与移动端 tab 的短标题。
 */
export const MEETING_MENU_ROUTES: Record<string, MenuRoute> = {
  'meeting:overview:view': { path: '/overview', icon: DashboardOutlined, short: '概览' },
  'meeting:room:list': { path: '/location', icon: EnvironmentOutlined, short: '位置' },
  'meeting:room:rooms': { path: '/rooms', icon: TeamOutlined, short: '会议室' },
  'meeting:booking:view': { path: '/booking', icon: CalendarOutlined, short: '预定', tabLabel: '会议室预定' },
  'meeting:booking:list': { path: '/my-bookings', icon: ScheduleOutlined, short: '我的', tabLabel: '预定列表' },
  'meeting:noshow:view': { path: '/no-shows', icon: WarningOutlined, short: '爽约' },
  'meeting:usage:view': { path: '/usage', icon: BarChartOutlined, short: '使用率' }
}
