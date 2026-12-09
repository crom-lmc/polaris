import { BellOutlined, ClusterOutlined, ExperimentOutlined } from '@ant-design/icons-vue'
import type { MenuRoute } from '@shared/dynamicMenu'

/** 菜单权限码 → 路由。名称、顺序、显隐全部由后端 menus 决定。 */
export const JOB_MENU_ROUTES: Record<string, MenuRoute> = {
  'job:tasks': { path: '/jobs', icon: ClusterOutlined },
  'job:logs': { path: '/logs', icon: BellOutlined },
  'job:executors': { path: '/executors', icon: ExperimentOutlined },
  'job:alarms': { path: '/alarms', icon: BellOutlined }
}
