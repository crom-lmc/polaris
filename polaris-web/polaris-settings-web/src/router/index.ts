import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { gotoAuthorize } from '@/api/settings'
import { renderAppTitle, resolveAppName } from '@/utils/appTitle'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/callback', component: () => import('@/views/CallbackView.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('@/layout/SettingsLayout.vue'),
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', component: () => import('@/views/DashboardView.vue'), meta: { title: '概览' } },
        { path: 'dicts', component: () => import('@/views/DictView.vue'), meta: { title: '字典配置', perm: 'dict:view' } },
        { path: 'biz-data', redirect: '/biz-data/bank' },
        { path: 'biz-data/:type', component: () => import('@/views/BizDataView.vue'), meta: { title: '主数据', perm: 'biz:view' } },
        { path: 'approvals', component: () => import('@/views/ApprovalView.vue'), meta: { title: '审批模板', perm: 'approval:template' } },
        { path: 'approval-scenes', component: () => import('@/views/ApprovalSceneView.vue'), meta: { title: '业务场景', perm: 'approval:scene' } },
        { path: 'biz-points', component: () => import('@/views/BizPointView.vue'), meta: { title: '业务点配置', perm: 'approval:bizpoint' } },
        { path: 'approval-delegates', component: () => import('@/views/ApprovalDelegateView.vue'), meta: { title: '转签配置', perm: 'approval:delegate:view' } },
        { path: 'approval-opinions', component: () => import('@/views/ApprovalOpinionView.vue'), meta: { title: '常用意见', perm: 'approval:opinion:view' } },
        { path: 'security', component: () => import('@/views/SecurityView.vue'), meta: { title: '安全配置', perm: 'security:view' } },
        { path: 'notices', component: () => import('@/views/NoticeConfigView.vue'), meta: { title: '消息配置', perm: 'notice:view' } },
        { path: 'embed-points', component: () => import('@/views/EmbedPointView.vue'), meta: { title: '埋点配置', perm: 'embed:view' } },
        { path: 'code-rules', component: () => import('@/views/CodeRuleView.vue'), meta: { title: '单号配置', perm: 'code:view' } },
        { path: 'app-version', component: () => import('@/views/AppVersionView.vue'), meta: { title: 'App 版本', perm: 'settings:appversion:view' } },
        { path: 'no-access', component: () => import('@/views/NoAccessView.vue'), meta: { title: '无权限', public: true } }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
  ]
})

router.beforeEach(async (to) => {
  renderAppTitle(to.meta.title as string | undefined)
  if (to.meta.public) return true
  const store = useUserStore()
  const loggedIn = await store.bootstrap()
  if (!loggedIn) {
    gotoAuthorize(to.fullPath)
    return false
  }
  // 应用名取登录接口登记的实际名称（北极星典·配置中心…），只取一次；就绪后刷新标签
  void resolveAppName(store.me?.appCode || 'settings').then(() => renderAppTitle(to.meta.title as string | undefined))
  if (to.meta.perm && !store.can(to.meta.perm as string)) {
    return '/no-access'
  }
  return true
})

export default router
