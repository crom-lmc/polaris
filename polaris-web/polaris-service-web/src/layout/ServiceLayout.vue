<template>
  <a-layout class="shell">
    <a-layout-header class="header">
      <div class="logo" :class="{ 'is-collapsed': collapsed }">
        <menu-outlined class="menu-toggle" :title="collapsed ? '展开菜单' : '收起菜单'" @click="toggleCollapse" />
        <span class="logo-text">{{ appName }}</span>
      </div>
      <div class="right">
        <AppCenterNav current-code="service" />
        <a-button type="text" class="theme-toggle" :title="theme.mode === 'dark' ? '切换到白天模式' : '切换到黑夜模式'" @click="theme.toggle()">
          <ThemeToggleIcon :mode="theme.mode" />
        </a-button>
        <a-dropdown :trigger="['hover']">
          <span class="who">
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
        class="sider"
        :theme="theme.mode === 'dark' ? 'dark' : 'light'"
        width="208"
        collapsible
        :collapsed="collapsed"
        :trigger="null"
        @collapse="(v: boolean) => (collapsed = v)"
      >
        <a-menu mode="inline" :inline-collapsed="collapsed" :selected-keys="[route.path]">
          <a-menu-item v-for="m in menus" :key="m.path" @click="router.push(m.path)">
            <template #icon><component :is="m.icon" /></template>
            {{ m.title }}
          </a-menu-item>
        </a-menu>
      </a-layout-sider>
      <a-layout-content class="content"><router-view /></a-layout-content>
    </a-layout>
  </a-layout>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import {
  AppstoreOutlined,
  BarChartOutlined,
  CalendarOutlined,
  CheckSquareOutlined,
  DashboardOutlined,
  DeploymentUnitOutlined,
  DownOutlined,
  LogoutOutlined,
  MenuOutlined,
  QuestionCircleOutlined,
  SolutionOutlined,
  StarOutlined,
  UnorderedListOutlined
} from '@ant-design/icons-vue'
import { Modal } from 'ant-design-vue'
import AppCenterNav from '@shared/AppCenterNav.vue'
import ThemeToggleIcon from '@/components/ThemeToggleIcon.vue'
import { useUserStore } from '@/stores/user'
import { useThemeStore } from '@/stores/theme'
import { gotoAuthorize, logoutSso } from '@/api/app'
import { getRefreshToken } from '@/utils/token'
import { useResponsiveCollapsed } from '@shared/useResponsiveCollapsed'

const router = useRouter()
const route = useRoute()
const store = useUserStore()
const theme = useThemeStore()
const appName = '北极星驿·服务台'
const collapsed = useResponsiveCollapsed()

function toggleCollapse() {
  collapsed.value = !collapsed.value
}

const menuRoutes: Record<string, { path: string; icon: any }> = {
  'service:dashboard:view': { path: '/dashboard', icon: DashboardOutlined },
  'service:catalog:list': { path: '/catalog', icon: AppstoreOutlined },
  // 工单列表 / 新增 / 详情是同一功能：只显示「我的工单」菜单，新增和详情通过列表按钮进入。
  'service:ticket:list': { path: '/tickets', icon: UnorderedListOutlined },
  // 工单池 / 接单处理是同一工单的列表与处理详情视图：只显示「工单池」菜单，处理视图由列表按钮进入。
  'service:pool:list': { path: '/pool', icon: SolutionOutlined },
  'service:stats:list': { path: '/stats', icon: BarChartOutlined },
  'service:rule:list': { path: '/rules', icon: DeploymentUnitOutlined },
  'service:schedule:list': { path: '/duties', icon: CalendarOutlined },
  'service:satisfaction:list': { path: '/satisfaction', icon: StarOutlined },
  'service:faq:list': { path: '/faqs', icon: QuestionCircleOutlined },
  'service:todo:list': { path: '/todos', icon: CheckSquareOutlined }
}
const menus = computed(() => store.menus
  .filter((m) => menuRoutes[m.code] && store.can(m.code))
  .sort((a, b) => a.sort - b.sort)
  .map((m) => ({
    ...menuRoutes[m.code], perm: m.code, title: m.name
  })))

function logout() {
  Modal.confirm({
    title: '退出登录', content: '确定退出北极星驿·服务台吗？', okText: '确定退出', cancelText: '取消',
    onOk: async () => {
      try { await logoutSso(getRefreshToken()) } catch { /* ignore */ }
      store.logout(); gotoAuthorize('/')
    }
  })
}

function onUserMenuClick({ key }: { key: string }) {
  if (key === 'logout') logout()
}
</script>
<style scoped>
/* 与人事中心等其他后台应用保持同一顶栏范式 */
.shell { height: 100vh; overflow: hidden; }
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0;
  flex: 0 0 auto;
  background: var(--header-bg);
  color: var(--header-text);
  border-bottom: 1px solid var(--header-border);
}
.logo {
  display: flex;
  align-items: center;
  gap: 6px;
  padding-left: 24px;
  color: var(--header-text);
  font-weight: 600;
  font-size: 14px;
  flex: 0 0 auto;
  white-space: nowrap;
  transition: padding-left 0.2s;
}
.logo.is-collapsed { padding-left: 29px; }
.logo-text { white-space: nowrap; }
.menu-toggle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  font-size: 16px;
  border-radius: 5px;
  cursor: pointer;
  transition: background 0.2s, color 0.2s;
  color: var(--header-text);
}
.menu-toggle:hover { background: var(--header-hover); }
.right { display: flex; align-items: center; gap: 8px; line-height: normal; padding-right: 16px; }
.right .theme-toggle {
  color: var(--header-text);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  min-width: 32px;
  padding: 0;
  line-height: 1;
}
.right .theme-toggle :deep(svg) { display: block; }
.right .who {
  color: var(--header-text);
  font-size: 13px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  height: 32px;
  padding: 0 10px;
  border-radius: 6px;
  transition: background 0.2s;
}
.right .who:hover { background: var(--header-hover); }
.right .caret { font-size: 11px; opacity: 0.7; }
.mi { margin-right: 8px; }
.body { min-height: 0; }
/* 与人事中心同款侧栏样式（展开态左内边距 + 未选中透明底），保证折叠/展开表现一致 */
.sider :deep(.ant-menu-inline.ant-menu-root:not(.ant-menu-inline-collapsed) > .ant-menu-item),
.sider :deep(.ant-menu-inline.ant-menu-root:not(.ant-menu-inline-collapsed) > .ant-menu-submenu > .ant-menu-submenu-title) {
  padding-inline-start: 24px;
}
.sider { background: var(--sider-bg) !important; }
.sider :deep(.ant-menu) { background: transparent !important; }
.sider :deep(.ant-menu-item:not(.ant-menu-item-selected):not(:hover)),
.sider :deep(.ant-menu-submenu-title:not(:hover)) {
  background: transparent !important;
}
/* 侧栏占满剩余高度，菜单过长时侧栏内部滚动，不推动页面 */
.sider :deep(.ant-layout-sider-children) { height: 100%; overflow-y: auto; }
.content { padding: 16px; overflow: hidden; display: flex; flex-direction: column; min-height: 0; }
</style>
