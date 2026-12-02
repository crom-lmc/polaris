import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { gotoAuthorize } from '@/api/app'
import { renderAppTitle, resolveAppName } from '@/utils/appTitle'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/callback', component: () => import('@/views/CallbackView.vue'), meta: { public: true } },
    {
      path: '/', component: () => import('@/layout/AssetLayout.vue'),
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '资产概览', perm: 'asset:dashboard:view' } },
        { path: 'cards', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '资产卡片', perm: 'asset:card:list', page: 'cards' } },
        { path: 'inbounds', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '入库管理', perm: 'asset:inbound:list', page: 'inbounds' } },
        { path: 'uses', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '领用归还', perm: 'asset:use:list', page: 'uses' } },
        { path: 'consumables', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '低值易耗品', perm: 'asset:consumable:list' } },
        { path: 'transfers', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '调拨管理', perm: 'asset:transfer:list', page: 'transfers' } },
        { path: 'repairs', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '维修管理', perm: 'asset:repair:list', page: 'repairs' } },
        { path: 'checks', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '盘点管理', perm: 'asset:check:list', page: 'checks' } },
        { path: 'depreciations', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '折旧管理', perm: 'asset:depreciation:list', page: 'depreciations' } },
        { path: 'disposes', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '报废处置', perm: 'asset:dispose:list', page: 'disposes' } },
        { path: 'reconcile', component: () => import('@/views/DesignAssetView.vue'), meta: { title: '账实核对', perm: 'asset:reconcile:list', page: 'reconcile' } },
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
  void resolveAppName('asset').then(() => renderAppTitle(to.meta.title as string | undefined))
  if (to.meta.perm && !store.can(to.meta.perm as string)) return '/no-access'
  return true
})

export default router
