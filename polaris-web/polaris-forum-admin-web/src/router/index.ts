import { createRouter, createWebHistory } from 'vue-router'
import { firstAllowedRoutePath } from '@shared/firstAllowedRoute'
import { firstMenuPath } from '@shared/firstMenuPath'
import { FORUM_ADMIN_MENU_ROUTES } from '@/config/menuRoutes'
import { gotoAuthorize } from '@/api/forum'
import { useUserStore } from '@/stores/user'
import { applyAppTitle } from '@/utils/appTitle'

/** 首次进入应用才把概览改成左侧第一个菜单；应用内点概览保持原样 */
let entryHandled = false

const router = createRouter({
  history: createWebHistory('/admin/'),
  routes: [
    { path: '/callback', component: () => import('@/views/CallbackView.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('@/layout/CmsLayout.vue'),
      children: [
        { path: '', name: 'home', component: () => import('@/views/OverviewView.vue'), meta: { title: '概览', perm: 'forum:overview' } },
        { path: 'threads', component: () => import('@/views/ThreadsView.vue'), meta: { title: '内容管理', perm: 'forum:content' } },
        { path: 'comments', component: () => import('@/views/CommentsView.vue'), meta: { title: '评论管理', perm: 'forum:comment' } },
        { path: 'reports', component: () => import('@/views/ReportsView.vue'), meta: { title: '举报管理', perm: 'forum:report' } },
        { path: 'taxonomy', component: () => import('@/views/TaxonomyView.vue'), meta: { title: '板块与标签', perm: 'forum:taxonomy' } },
        { path: 'site', component: () => import('@/views/SiteView.vue'), meta: { title: '站点管理', perm: 'forum:site' } },
        { path: 'sensitive-words', component: () => import('@/views/SensitiveWordsView.vue'), meta: { title: '敏感词管理', perm: 'forum:sensitive' } },
        { path: 'exchanges', component: () => import('@/views/ExchangesView.vue'), meta: { title: '礼品发放', perm: 'forum:exchange' } },
        { path: 'gifts', component: () => import('@/views/GiftsView.vue'), meta: { title: '礼品管理', perm: 'forum:gift' } },
        { path: 'badges', component: () => import('@/views/BadgesView.vue'), meta: { title: '勋章管理', perm: 'forum:badge' } },
        { path: 'levels', component: () => import('@/views/LevelsView.vue'), meta: { title: '等级晋升路线', perm: 'forum:level' } },
        { path: 'lottery', component: () => import('@/views/LotteryView.vue'), meta: { title: '抽奖配置', perm: 'forum:lottery' } },
        { path: 'no-access', component: () => import('@/views/NoAccessView.vue'), meta: { title: '无权限' } }
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ]
})

router.beforeEach(async (to, from) => {
  void applyAppTitle('forum-admin')
  if (to.meta.public) return true
  const store = useUserStore()
  if (!(await store.bootstrap())) {
    gotoAuthorize(to.fullPath)
    return false
  }
  void applyAppTitle(store.me?.appCode || 'forum-admin')
  // 首次进入应用（from 无 name）：默认落左侧第一个有权限菜单，而不是固定概览
  if (!entryHandled && !from.name && to.path === '/') {
    entryHandled = true
    const first = firstMenuPath(store.menus, FORUM_ADMIN_MENU_ROUTES)
    if (first && first !== to.path) return first
  }
  entryHandled = true
  if (to.meta.perm && !store.can(to.meta.perm as string)) {
    if (to.path === '/') {
      const fallback = firstAllowedRoutePath(router.options.routes, (code) => store.can(code))
      if (fallback) return fallback
    }
    return '/no-access'
  }
  return true
})

export default router
