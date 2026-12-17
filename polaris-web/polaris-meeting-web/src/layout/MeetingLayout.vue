import { DownOutlined, LogoutOutlined, MenuOutlined, MoreOutlined } from '@ant-design/icons-vue'
<template>
  <a-layout class="shell">
    <a-layout-header class="header">
      <div class="logo" :class="{ 'is-collapsed': collapsed }">
        <menu-outlined v-if="!mobile" class="menu-toggle" :title="collapsed ? '展开菜单' : '收起菜单'" @click="toggleCollapse" />
        <span class="logo-text">{{ appName }}</span>
      </div>
      <strong v-if="mobile" class="mobile-title">{{ pageTitle }}</strong>
      <div class="right">
        <a-dropdown v-if="mobile && moreMenus.length" :trigger="['click']">
          <a-button type="text" class="more-btn" aria-label="更多菜单"><more-outlined /></a-button>
          <template #overlay>
            <a-menu @click="handleMenuClick">
              <a-menu-item v-for="m in moreMenus" :key="m.path">
                <component :is="m.icon" /> {{ m.title }}
              </a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
        <AppCenterNav v-if="!mobile" current-code="meeting" />
        <a-button
          type="text"
          class="theme-toggle"
          :title="theme.mode === 'dark' ? '切换到白天模式' : '切换到黑夜模式'"
          @click="theme.toggle()"
        >
          <ThemeToggleIcon :mode="theme.mode" />
        </a-button>
        <a-dropdown :trigger="['hover']">
          <span class="who">
            <UserAvatar class="who-avatar" name="用户" :avatar-url="getAvatar()" :size="26" />
            {{ store.displayName || '未登录' }}
            <down-outlined class="caret" />
          </span>
          <template #overlay>
            <a-menu @click="onUserMenuClick">
              <a-menu-item key="logout"><logout-outlined class="mi" />退出登录</a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
      </div>
    </a-layout-header>
    <a-layout class="body">
      <a-layout-sider
        v-if="!mobile"
        class="sider"
        :theme="theme.mode === 'dark' ? 'dark' : 'light'"
        width="208"
        collapsible
        :collapsed="collapsed"
        :trigger="null"
        @collapse="(v: boolean) => (collapsed = v)"
      >
        <a-menu mode="inline" :selected-keys="selectedKeys" @click="handleMenuClick">
          <a-menu-item v-for="m in visibleMenus" :key="m.path">
            <template #icon><component :is="m.icon" /></template>
            {{ m.title }}
          </a-menu-item>
        </a-menu>
      </a-layout-sider>
      <a-layout-content class="content" :class="{ 'has-tabs': mobile }">
        <router-view />
      </a-layout-content>
    </a-layout>
    <nav v-if="mobile" class="mobile-tabs">
      <a v-for="m in visibleMobileMenus" :key="m.path"
         :class="{ active: route.path === m.path }" @click="router.push(m.path)">
        <component :is="m.icon" />
        <span>{{ m.tabLabel || m.short }}</span>
      </a>
    </nav>
  </a-layout>
</template>

<script setup lang="ts">
import UserAvatar from '@shared/UserAvatar.vue'
import { getAvatar } from '@/utils/token'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'

import { Modal } from 'ant-design-vue'
import { useUserStore } from '@/stores/user'
import { useThemeStore } from '@/stores/theme'
import { gotoAuthorize, logoutSso } from '@/api/meeting'
import { getRefreshToken } from '@/utils/token'
import { appName } from '@/utils/appTitle'
import { useSessionGuard } from '@/composables/useSessionGuard'
import ThemeToggleIcon from '@/components/ThemeToggleIcon.vue'
import AppCenterNav from '@shared/AppCenterNav.vue'
import { MEETING_MENU_ROUTES } from '@/config/menuRoutes'
import { useResponsiveCollapsed } from '@shared/useResponsiveCollapsed'

const router = useRouter()
const route = useRoute()
const store = useUserStore()
const theme = useThemeStore()

const collapsed = useResponsiveCollapsed()
useSessionGuard()

/** 菜单完全由后端下发的 store.menus 驱动：名称/顺序/显隐只认 SSO 配置；这里只补路由、图标与移动端短标题 */
const menus = computed(() => store.menus
  .filter((m) => MEETING_MENU_ROUTES[m.code])
  .map((m) => {
    const meta = MEETING_MENU_ROUTES[m.code]
    return {
      path: meta.path,
      title: m.name,
      short: meta.short || m.name,
      ...(meta.tabLabel ? { tabLabel: meta.tabLabel } : {}),
      icon: meta.icon,
      perm: m.code
    }
  }))

const mobile = ref(false)
const mq = window.matchMedia('(max-width: 767px)')
const syncMobile = () => { mobile.value = mq.matches }
onMounted(() => {
  syncMobile()
  mq.addEventListener('change', syncMobile)
})
onBeforeUnmount(() => mq.removeEventListener('change', syncMobile))
/** 只渲染有权限的菜单：v-show 作用在 a-menu-item 组件上不可靠（组件重渲染会覆盖内联 display:none），
 *  必须在数据层过滤，无权限项根本不进入 v-for。前后端口径一致，避免菜单可见但点进去 403。 */
const visibleMenus = computed(() => menus.value)
/** 手机端只保留预定主流程两个入口：概览、维护、爽约记录、使用率一律不在手机端出现 */
const mobileMenus = computed(() => menus.value.filter(m => ['/booking', '/my-bookings'].includes(m.path)))
const visibleMobileMenus = computed(() => mobileMenus.value.filter(m => store.can(m.perm)))
const MOBILE_HIDDEN_PATHS = ['/overview', '/location', '/rooms', '/no-shows', '/usage']
const moreMenus = computed(() => visibleMenus.value.filter(m =>
  !mobileMenus.value.includes(m) && !MOBILE_HIDDEN_PATHS.includes(m.path)))
const pageTitle = computed(() => (route.meta.title as string) || appName)

function toggleCollapse() {
  collapsed.value = !collapsed.value
}
const selectedKeys = computed(() => [route.path])
function handleMenuClick({ key }: { key: string }) {
  router.push(key as string)
}
function onUserMenuClick({ key }: { key: string }) {
  if (key === 'logout') {
    Modal.confirm({
      title: '退出登录',
      content: '退出后需要重新登录才能继续使用北极星会·会议管理，确定吗？',
      okText: '确定退出',
      cancelText: '取消',
      okButtonProps: { danger: true },
      centered: true,
      onOk: async () => {
        try {
          await logoutSso(getRefreshToken())
        } catch { /* 忽略：本地照样退出 */ }
        store.logout()
        gotoAuthorize('/')
      }
    })
  }
}
</script>

<style scoped>
.shell { height: 100vh; overflow: hidden; }
.body { min-height: 0; }
.header {
  display: flex; align-items: center; justify-content: space-between; padding: 0;
  flex: 0 0 auto; background: var(--header-bg); color: var(--header-text);
  border-bottom: 1px solid var(--header-border);
}
.logo {
  display: flex; align-items: center; gap: 6px; padding-left: 24px;
  color: var(--header-text); font-weight: 600; font-size: 14px;
  flex: 0 0 auto; white-space: nowrap; transition: padding-left 0.2s;
}
.logo.is-collapsed { padding-left: 29px; }
.menu-toggle {
  display: inline-flex; align-items: center; justify-content: center;
  width: 22px; height: 22px; font-size: 16px; border-radius: 5px;
  cursor: pointer; transition: background 0.2s, color 0.2s; color: var(--header-text);
}
.menu-toggle:hover { background: var(--header-hover); }
.right { display: flex; align-items: center; gap: 8px; line-height: normal; padding-right: 16px; }
.sider { background: var(--sider-bg) !important; }
.sider :deep(.ant-menu) { background: transparent !important; }
.mobile-title {
  flex: 1 1 auto; min-width: 0; text-align: center; font-size: 14px; color: var(--header-text);
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.right .more-btn {
  color: var(--header-text); display: inline-flex; align-items: center; justify-content: center;
  width: 32px; height: 32px; min-width: 32px; padding: 0; line-height: 1;
}
.right .theme-toggle {
  color: var(--header-text); display: inline-flex; align-items: center; justify-content: center;
  width: 32px; height: 32px; min-width: 32px; padding: 0; line-height: 1;
}
.right .theme-toggle :deep(svg) { display: block; }
.right .who {
  color: var(--header-text); font-size: 13px; cursor: pointer; display: inline-flex;
  align-items: center; gap: 4px; padding: 4px 8px; border-radius: 6px;
}
.right .who:hover { background: var(--header-hover); }
.right .caret { font-size: 11px; opacity: 0.7; }
.mi { margin-right: 8px; }
.content { padding: 16px; overflow-y: auto; overflow-x: hidden; display: flex; flex-direction: column; }
.content.has-tabs { padding-bottom: 72px; }
.mobile-tabs {
  position: fixed; left: 0; right: 0; bottom: 0; z-index: 20; height: 56px;
  display: flex; align-items: stretch; background: var(--panel-bg, var(--header-bg));
  border-top: 1px solid var(--border);
}
.mobile-tabs a {
  flex: 1 1 0; display: flex; flex-direction: column; align-items: center; justify-content: center;
  gap: 2px; font-size: 11px; color: var(--text-secondary, #8c8c8c); cursor: pointer;
}
.mobile-tabs a.active { color: var(--primary, #2f54eb); font-weight: 600; }
.mobile-tabs a .anticon { font-size: 17px; }
/* 移动端顶栏收紧两侧留白，保证中文昵称完整露出且不贴屏幕边缘 */
@media (max-width: 767px) {
  .logo { padding-left: 12px; font-size: 13px; gap: 4px; }
  .mobile-title { font-size: 13px; padding: 0 4px; }
  .right { padding-right: 20px; gap: 4px; flex: 0 0 auto; }
  .right .theme-toggle { width: 28px; min-width: 28px; }
  .right .who { padding: 4px 2px; font-size: 12px; white-space: nowrap; }
  .right .caret { font-size: 10px; }
}

.who { display: inline-flex; align-items: center; gap: 6px; }
.who-avatar { flex: 0 0 auto; }
</style>
