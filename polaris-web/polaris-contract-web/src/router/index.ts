import { createRouter, createWebHistory } from 'vue-router'
import { firstAllowedRoutePath } from '@shared/firstAllowedRoute'
import { useUserStore } from '@/stores/user'
import { gotoAuthorize } from '@/api/contract'
import { renderAppTitle, resolveAppName } from '@/utils/appTitle'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/callback', component: () => import('@/views/CallbackView.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('@/layout/ContractLayout.vue'),
      children: [
        { path: '', redirect: '/overview' },
        { path: 'overview', component: () => import('@/views/OverviewView.vue'), meta: { title: '合同概览', perm: 'contract:overview:view' } },
        { path: 'purchase-plan', component: () => import('@/views/PurchasePlanView.vue'), meta: { title: '采购计划', perm: 'contract:plan:list' } },
        { path: 'partner', component: () => import('@/views/PartnerView.vue'), meta: { title: '往来单位维护', perm: 'contract:partner:list' } },
        { path: 'material', component: () => import('@/views/MaterialView.vue'), meta: { title: '物料库', perm: 'contract:material:list' } },
        { path: 'material-maintain', component: () => import('@/views/MaterialMaintainView.vue'), meta: { title: '物料维护', perm: 'contract:material-maintain:list' } },
        { path: 'project', component: () => import('@/views/ProjectView.vue'), meta: { title: '项目维护', perm: 'contract:project:list' } },
        { path: 'blacklist', component: () => import('@/views/BlacklistView.vue'), meta: { title: '供应商黑名单', perm: 'contract:blacklist:list:blacklist' } },
        { path: 'contract', redirect: '/contract/purchase' },
        { path: 'contract/purchase', component: () => import('@/views/ContractLedgerView.vue'), meta: { title: '采购合同', perm: 'contract:ledger:purchase:list', contractType: 'PURCHASE' } },
        { path: 'contract/sales', component: () => import('@/views/ContractLedgerView.vue'), meta: { title: '销售合同', perm: 'contract:ledger:sales:list', contractType: 'SALES' } },
        { path: 'payment-plan', redirect: '/contract/payment' },
        { path: 'contract/payment', component: () => import('@/views/PaymentPlanView.vue'), meta: { title: '付款计划', perm: 'contract:payment:purchase:list', direction: 'PURCHASE' } },
        { path: 'contract/receipt', component: () => import('@/views/PaymentPlanView.vue'), meta: { title: '收款计划', perm: 'contract:payment:sales:list', direction: 'SALES' } },
        { path: 'no-access', component: () => import('@/views/NoAccessView.vue'), meta: { title: '无权限', public: true } }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/overview' }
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
  void resolveAppName('contract').then(() => renderAppTitle(to.meta.title as string | undefined))
  if (to.meta.perm && !store.can(to.meta.perm as string)) {
    if (to.path === '/' || to.path === '/overview') {
      const fallback = firstAllowedRoutePath(router.options.routes, (code) => store.can(code))
      if (fallback) return fallback
    }
    return '/no-access'
  }
  return true
})

export default router
