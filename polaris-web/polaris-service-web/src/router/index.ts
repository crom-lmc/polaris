import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { gotoAuthorize } from '@/api/app'
import { renderAppTitle, resolveAppName } from '@/utils/appTitle'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/callback', component: () => import('@/views/CallbackView.vue'), meta: { public: true } },
    {
      path: '/', component: () => import('@/layout/ServiceLayout.vue'),
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '工作台', perm: 'service:dashboard:view' } },
        { path: 'catalog', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '服务目录', perm: 'service:catalog:list' } },
        { path: 'submit', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '提交工单', perm: 'service:submit:create' } },
        { path: 'tickets', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '我的工单', perm: 'service:ticket:list', page: 'tickets' } },
        { path: 'detail', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '工单详情', perm: 'service:detail:list' } },
        { path: 'pool', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '工单池', perm: 'service:pool:list', page: 'pool' } },
        // 接单处理是工单池列表的处理详情视图：保留隐藏路由供列表按钮进入，不作为侧栏菜单。
        { path: 'handle', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '接单处理', perm: 'service:handle:list', page: 'handle', hidden: true } },
        { path: 'stats', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '基础统计', perm: 'service:stats:list' } },
        { path: 'rules', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '分派规则', perm: 'service:rule:list', page: 'rules' } },
        { path: 'duties', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '值班配置', perm: 'service:schedule:list', page: 'duties' } },
        { path: 'satisfaction', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '满意度评价', perm: 'service:satisfaction:list', page: 'satisfaction' } },
        { path: 'faqs', component: () => import('@/views/DesignServiceView.vue'), meta: { title: 'FAQ 知识', perm: 'service:faq:list', page: 'faqs' } },
        { path: 'todos', component: () => import('@/views/DesignServiceView.vue'), meta: { title: '统一待办', perm: 'service:todo:list', page: 'todos' } },
        { path: 'no-access', component: () => import('@/views/NoAccessView.vue'), meta: { title: '无权限', public: true } }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/no-access' }
  ]
})

router.beforeEach(async (to) => {
  renderAppTitle(to.meta.title as string | undefined)
  if (to.meta.public) return true
  const store = useUserStore()
  if (!(await store.bootstrap())) { gotoAuthorize(to.fullPath); return false }
  void resolveAppName('service').then(() => renderAppTitle(to.meta.title as string | undefined))
  if (to.meta.perm && !store.can(to.meta.perm as string)) return '/no-access'
  return true
})

export default router
