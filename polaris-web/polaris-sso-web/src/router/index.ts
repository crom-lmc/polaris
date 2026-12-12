import { createRouter, createWebHistory } from 'vue-router'
import LoginView from '@/views/LoginView.vue'
import AdminLayout from '@/views/admin/AdminLayout.vue'
import { useUserStore } from '@/stores/user'
import { renderAppTitle, resolveAppName } from '@/utils/appTitle'
import { firstMenuPath } from '@shared/firstMenuPath'
import { SSO_MENU_ROUTES } from '@/config/menuRoutes'

/** 首次进入应用才把概览改成左侧第一个菜单；应用内点概览保持原样 */
let entryHandled = false

/**
 * 路由表。
 * <p>
 * meta.perm 声明进入该页面所需的权限码——与后端 @Permit 的码一一对应。
 * 菜单是否显示、守卫是否放行都读这里，避免前后端两套硬编码走偏。
 */
const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: LoginView,
      meta: { title: '登录', public: true }
    },
    {
      // OAuth2 /authorize 落点：守卫保证已登录（未登录自动带 redirect 跳登录页），
      // 页面自身只负责静默签码并跳回应用
      path: '/authorize',
      name: 'authorize',
      component: () => import('@/views/AuthorizeView.vue'),
      meta: { title: '授权跳转' }
    },
    {
      path: '/',
      component: AdminLayout,
      redirect: '/dashboard',
      children: [
        {
          path: 'dashboard',
          name: 'dashboard',
          component: () => import('@/views/admin/DashboardView.vue'),
          meta: { title: '概览' }
        },
        {
          path: 'my-apps',
          name: 'my-apps',
          component: () => import('@/views/admin/MyApplicationsView.vue'),
          meta: { title: '我的应用', perm: 'my-apps' }
        },
        {
          path: 'approvals',
          name: 'approvals',
          component: () => import('@/views/admin/ApprovalListView.vue'),
          // 审批中心不挂权限码：能不能审某张单由「任务分派给谁」决定，
          // 待办列表永远只查 approver_id = 当前登录人，再加一层菜单权限只会挡住普通员工
          meta: { title: '审批中心' }
        },
        {
          path: 'messages',
          name: 'messages',
          component: () => import('@/views/admin/NoticeCenterView.vue'),
          // 待办/消息是员工基本能力：不挂权限码，和审批中心一致
          meta: { title: '待办提醒' }
        },
        {
          path: 'notices',
          name: 'notices',
          component: () => import('@/views/admin/NotificationCenterView.vue'),
          // 通知中心：展示人力中心发布的内部通知，所有员工可见
          meta: { title: '通知中心' }
        },
        {
          path: 'accounts',
          name: 'accounts',
          component: () => import('@/views/admin/AccountListView.vue'),
          meta: { title: '账户管理', perm: 'account:list' }
        },
        {
          path: 'roles',
          name: 'roles',
          component: () => import('@/views/admin/RoleListView.vue'),
          meta: { title: '角色管理', perm: 'role:list' }
        },
        {
          path: 'permissions',
          name: 'permissions',
          component: () => import('@/views/admin/PermissionListView.vue'),
          meta: { title: '权限管理', perm: 'permission:list' }
        },
        {
          path: 'apps',
          name: 'apps',
          component: () => import('@/views/admin/ApplicationListView.vue'),
          meta: { title: '应用管理', perm: 'app:list' }
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('@/views/admin/ProfileView.vue'),
          meta: { title: '个人信息' }
        },
        {
          path: 'password',
          name: 'password',
          component: () => import('@/views/admin/PasswordView.vue'),
          meta: { title: '修改密码' }
        }
      ]
    },
    // 未匹配的路径回首页；没有兜底会在 404 时白屏
    { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
  ]
})

router.beforeEach(async (to, from) => {
  if (to.meta.public) {
    return true
  }
  const store = useUserStore()
  const loggedIn = await store.bootstrap()
  if (!loggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  // 应用名取登录接口登记的实际名称（北极星钥·认证中心…），只取一次；就绪后刷新浏览器标签
  void resolveAppName('sso-center').then(() => renderAppTitle(to.meta.title as string | undefined))
  // 首次进入应用（from 无 name）：默认落左侧第一个有权限菜单，而不是固定概览。
  // 之后用户在应用内主动点概览不受影响，避免永远进不去概览页。
  if (!entryHandled && !from.name && (to.path === '/' || to.path === '/dashboard')) {
    entryHandled = true
    const first = firstMenuPath(store.menus, SSO_MENU_ROUTES)
    if (first && first !== to.path) return first
  }
  entryHandled = true
  const perm = to.meta.perm as string | undefined
  if (perm && !store.can(perm)) {
    // 没有该菜单权限：回概览并带上原因，由页面提示，而不是静默跳走
    return { path: '/dashboard', query: { denied: perm } }
  }
  return true
})

router.afterEach((to) => {
  renderAppTitle(to.meta.title as string | undefined)
})

export default router
