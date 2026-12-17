<template>
  <a-layout class="shell">
    <a-layout-header class="header">
      <div class="logo" :class="{ 'is-collapsed': collapsed }">
        <menu-outlined class="menu-toggle" :title="collapsed ? '展开菜单' : '收起菜单'" @click="toggleCollapse" />
        <span class="logo-text">{{ appName }}</span>
      </div>
      <div class="right">
        <AppCenterNav current-code="asset" />
        <a-button type="text" class="theme-toggle" :title="theme.mode === 'dark' ? '切换到白天模式' : '切换到黑夜模式'" @click="theme.toggle()">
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
import UserAvatar from '@shared/UserAvatar.vue'
import { getAvatar } from '@/utils/token'
import { computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import {
  AuditOutlined,
  CheckCircleOutlined,
  DashboardOutlined,
  DatabaseOutlined,
  DeleteOutlined,
  DownOutlined,
  ImportOutlined,
  InboxOutlined,
  LineChartOutlined,
  LogoutOutlined,
  MenuOutlined,
  SwapOutlined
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
const appName = '北极星仓·资产中心'
const collapsed = useResponsiveCollapsed()

function toggleCollapse() {
  collapsed.value = !collapsed.value
}

const menuRoutes: Record<string, { path: string; icon: any }> = {
  'asset:dashboard:view': { path: '/dashboard', icon: DashboardOutlined },
  'asset:card:list:asset': { path: '/cards', icon: DatabaseOutlined },
  'asset:inbound:list:inbound': { path: '/inbounds', icon: ImportOutlined },
  'asset:return:list': { path: '/uses', icon: SwapOutlined },
  'asset:consumable:list:low-value': { path: '/consumables', icon: InboxOutlined },
  'asset:transfer:list:transfer': { path: '/transfers', icon: SwapOutlined },
  'asset:check:list:inventory': { path: '/checks', icon: AuditOutlined },
  'asset:depreciation:manage': { path: '/depreciations', icon: LineChartOutlined },
  'asset:dispose:list:dispose': { path: '/disposes', icon: DeleteOutlined },
  'asset:reconcile:list': { path: '/reconcile', icon: CheckCircleOutlined }
}
/** 只渲染有权限的菜单：v-show 作用在 a-menu-item 上不可靠（组件重渲染会覆盖 display:none），
 *  必须在数据层过滤，无权限项不进入 v-for；与路由守卫口径一致，避免菜单可见但点进去 403。 */
const menus = computed(() => store.menus
  .filter((m) => menuRoutes[m.code] && store.can(m.code))
  .sort((a, b) => a.sort - b.sort)
  .map((m) => ({
    ...menuRoutes[m.code], perm: m.code, title: m.name
  })))

function logout() {
  Modal.confirm({
    title: '退出登录', content: '确定退出北极星仓·资产中心吗？', okText: '确定退出', cancelText: '取消',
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
.sider { background: var(--sider-bg) !important; }
.sider :deep(.ant-menu) { background: transparent !important; }
.content { padding: 16px; overflow: auto; display: flex; flex-direction: column; min-height: 0; }

.who { display: inline-flex; align-items: center; gap: 6px; }
.who-avatar { flex: 0 0 auto; }
</style>
