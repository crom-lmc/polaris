import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { gotoAuthorize } from '@/api/cms'
import { renderAppTitle, resolveAppName } from '@/utils/appTitle'
import { firstMenuPath } from '@shared/firstMenuPath'
import { CMS_MENU_ROUTES } from '@/config/menuRoutes'

/** 首次进入应用才把概览改成左侧第一个菜单；应用内点概览保持原样 */
let entryHandled = false

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/callback', component: () => import('@/views/CallbackView.vue'), meta: { public: true } },
    {
      path: '/',
      component: () => import('@/layout/CmsLayout.vue'),
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', component: () => import('@/views/DashboardView.vue'), meta: { title: '概览' } },
        { path: 'articles', component: () => import('@/views/ArticleListView.vue'), meta: { title: '内容管理', perm: 'article:view' } },
        { path: 'articles/new', component: () => import('@/views/ArticleEditView.vue'), meta: { title: '新建文章', perm: 'article:create' } },
        { path: 'articles/:id/edit', component: () => import('@/views/ArticleEditView.vue'), meta: { title: '编辑文章', perm: 'article:view' } },
        { path: 'categories', component: () => import('@/views/CategoryView.vue'), meta: { title: '分类管理', perm: 'category:view' } },
        { path: 'tags', component: () => import('@/views/TagView.vue'), meta: { title: '标签管理', perm: 'tag:view' } },
        { path: 'media', component: () => import('@/views/MediaView.vue'), meta: { title: '媒体库', perm: 'media:view' } },
        { path: 'banners', component: () => import('@/views/BannerView.vue'), meta: { title: 'Banner 管理', perm: 'banner:view' } },
        { path: 'links', component: () => import('@/views/FriendLinkView.vue'), meta: { title: '友情链接', perm: 'link:view' } },
        { path: 'portal', component: () => import('@/views/PortalLayoutView.vue'), meta: { title: '门户设置', perm: 'portal:view' } },
        { path: 'demo-bookings', component: () => import('@/views/DemoBookingView.vue'), meta: { title: '演示预约', perm: 'demo:booking:view' } },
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
  // 应用名取登录接口登记的实际名称（北极星源·内容管理…），只取一次；就绪后刷新标签
  void resolveAppName(store.me?.appCode || 'cms').then(() => renderAppTitle(to.meta.title as string | undefined))
  // 首次进入应用（from 无 name）：默认落左侧第一个有权限菜单，而不是固定概览
  if (!entryHandled && !from.name && (to.path === '/' || to.path === '/dashboard')) {
    entryHandled = true
    const first = firstMenuPath(store.menus, CMS_MENU_ROUTES)
    if (first && first !== to.path) return first
  }
  entryHandled = true
  if (to.meta.perm && !store.can(to.meta.perm as string)) {
    return '/no-access'
  }
  return true
})

export default router
