import { createRouter, createWebHistory } from 'vue-router'
import { firstAllowedRoutePath } from '@shared/firstAllowedRoute'
import { useUserStore } from '@/stores/user'
import { gotoAuthorize } from '@/api/wiki'
import { renderAppTitle, resolveAppName } from '@/utils/appTitle'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/callback', component: () => import('@/views/CallbackView.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('@/layout/WikiLayout.vue'),
      children: [
        { path: '', redirect: '/overview' },
        { path: 'overview', component: () => import('@/views/OverviewView.vue'), meta: { title: '知识工作台', perm: 'wiki:overview:view' } },
        { path: 'browse', component: () => import('@/views/BrowseView.vue'), meta: { title: '知识浏览', perm: 'wiki:browse:list:kb-browse' } },
        { path: 'articles', component: () => import('@/views/ArticleManageView.vue'), meta: { title: '知识管理', perm: 'wiki:article:list:kb-manage' } },
        { path: 'templates', component: () => import('@/views/TemplateView.vue'), meta: { title: '知识模板', perm: 'wiki:template:list:kb-template' } },
        { path: 'topics', component: () => import('@/views/TopicView.vue'), meta: { title: '专题专辑', perm: 'wiki:topic:list' } },
        { path: 'favorites', component: () => import('@/views/FavoriteView.vue'), meta: { title: '我的收藏', perm: 'wiki:favorite:list' } },
        { path: 'stats', component: () => import('@/views/StatsView.vue'), meta: { title: '统计报表', perm: 'wiki:stats:list:stats' } },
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
  const loggedIn = await store.bootstrap()
  if (!loggedIn) {
    gotoAuthorize(to.fullPath)
    return false
  }
  void resolveAppName('wiki').then(() => renderAppTitle(to.meta.title as string | undefined))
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
