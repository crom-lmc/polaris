import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { gotoAuthorize } from '@/api/ehr'
import { renderAppTitle, resolveAppName } from '@/utils/appTitle'
import { firstMenuPath } from '@shared/firstMenuPath'
import { EHR_MENU_ROUTES } from '@/config/menuRoutes'

/** 首次进入应用才把概览改成左侧第一个菜单；应用内点概览保持原样 */
let entryHandled = false

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/callback', component: () => import('@/views/CallbackView.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('@/layout/EhrLayout.vue'),
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', component: () => import('@/views/DashboardView.vue'), meta: { title: '概览' } },
        { path: 'orgs', component: () => import('@/views/OrgView.vue'), meta: { title: '组织架构', perm: 'org:view' } },
        { path: 'employees', component: () => import('@/views/EmployeeView.vue'), meta: { title: '人员管理', perm: 'employee:view' } },
        {
          path: 'leaves',
          component: () => import('@/views/LeaveView.vue'),
          meta: { title: '请假管理', perms: ['leave:mine', 'leave:all', 'leave:team'] }
        },
        {
          path: 'my-resign',
          component: () => import('@/views/MyResignView.vue'),
          meta: {
            title: '离职申请',
            perms: ['resign:apply', 'resign:view-all']
          }
        },
        {
          path: 'my-regularize',
          component: () => import('@/views/MyRegularizeView.vue'),
          meta: { title: '转正申请', perms: ['regularize:apply', 'regularize:view-all'] }
        },
        {
          path: 'approvals',
          component: () => import('@/views/ApprovalView.vue'),
          meta: {
            title: '审批中心',
            perms: [
              'approval:todo',
              'approval:approved',
              'approval:started',
              'approval:cc',
              'approval:delegated',
              'approval:handover',
              'resign'
            ]
          }
        },
        {
          path: 'recruit',
          component: () => import('@/views/RecruitView.vue'),
          meta: { title: '招聘管理', perms: ['recruit:board', 'recruit:offers', 'recruit:jobs', 'recruit:interviews'] }
        },
        { path: 'announcements', component: () => import('@/views/AnnouncementView.vue'), meta: { title: '通知管理', perm: 'announcement:view' } },
        {
          path: 'hr-ledgers',
          component: () => import('@/views/HrLedgerView.vue'),
          meta: {
            title: '人力台账',
            perms: [
              'ledger:workforce',
              'ledger:regularization',
              'ledger:recruitment',
              'ledger:contract',
              'ledger:movement',
              'ledger:leaves',
              'ledger:overtimes',
              'ledger:attendance'
            ]
          }
        },
        {
          path: 'attendance',
          component: () => import('@/views/AttendanceView.vue'),
          meta: {
            title: '考勤管理',
            perms: [
              'attendance:overtime',
              'attendance:monthly',
              'attendance:my',
              'attendance:daily',
              'attendance:punches',
              'attendance:corrections',
              'attendance:rules',
              'attendance:calendar',
              'attendance:annual'
            ]
          }
        },
        { path: 'no-access', component: () => import('@/views/NoAccessView.vue'), meta: { title: '无权限', public: true } }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
  ]
})

router.beforeEach(async (to, from) => {
  renderAppTitle(to.meta.title as string | undefined)
  if (to.meta.public) return true
  const store = useUserStore()
  const loggedIn = await store.bootstrap()
  if (!loggedIn) {
    gotoAuthorize(to.fullPath)
    return false
  }
  // 应用名取登录接口登记的实际名称（北极星宿·人事中心…），只取一次；就绪后刷新标签
  void resolveAppName(store.me?.appCode || 'ehr').then(() => renderAppTitle(to.meta.title as string | undefined))
  // 首次进入应用（from 无 name）：默认落左侧第一个有权限菜单，而不是固定概览
  if (!entryHandled && !from.name && (to.path === '/' || to.path === '/dashboard')) {
    entryHandled = true
    const first = firstMenuPath(store.menus, EHR_MENU_ROUTES)
    if (first && first !== to.path) return first
  }
  entryHandled = true
  if (to.meta.perm && !store.can(to.meta.perm as string)) {
    return '/no-access'
  }
  const perms = to.meta.perms as string[] | undefined
  if (perms?.length && !store.canAny(...perms)) {
    return '/no-access'
  }
  return true
})

export default router
