<script setup lang="ts">
import UserAvatar from '@shared/UserAvatar.vue'
import { getAvatar } from '@/utils/token'
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  BellOutlined,
  ClockCircleOutlined,
  ClusterOutlined,
  DownOutlined,
  FileTextOutlined,
  LogoutOutlined,
  MenuOutlined
} from '@ant-design/icons-vue'
import { appName, resolveAppName } from '@/utils/appTitle'
import { useUserStore } from '@/stores/user'
import { useThemeStore } from '@/stores/theme'
import ThemeToggleIcon from '@/components/ThemeToggleIcon.vue'
import AppCenterNav from '@shared/AppCenterNav.vue'
import DynamicMenu from '@shared/DynamicMenu.vue'
import { JOB_MENU_ROUTES } from '@/config/menuRoutes'

const route = useRoute()
const router = useRouter()
const user = useUserStore()
const theme = useThemeStore()

import { useResponsiveCollapsed } from '@shared/useResponsiveCollapsed'

const collapsed = useResponsiveCollapsed()

onMounted(async () => {
  await resolveAppName('job')
})

const currentPath = computed(() => {
  const seg = route.path.split('/')[1] || 'jobs'
  return '/' + (seg === 'dashboard' ? 'jobs' : seg)
})

const selectedKeys = computed(() => [currentPath.value])

function onMenuClick({ key }: { key: string }) {
  if (key !== currentPath.value) router.push(key)
}

function onUserMenuClick({ key }: { key: string }) {
  if (key === 'logout') user.logout()
}
</script>

<template>
  <a-layout class="shell">
    <a-layout-header class="header">
      <div class="logo" :class="{ 'is-collapsed': collapsed }">
        <menu-outlined
          class="menu-toggle"
          :title="collapsed ? '展开菜单' : '收起菜单'"
          @click="collapsed = !collapsed"
        />
        <span>{{ appName }}</span>
      </div>
      <div class="right">
        <AppCenterNav current-code="job" />
        <a-tag color="blue">本地环境</a-tag>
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
            {{ user.displayName || user.accountName || '未登录' }}
            <down-outlined class="caret" />
          </span>
          <template #overlay>
            <a-menu @click="onUserMenuClick">
              <a-menu-item key="logout">
                <logout-outlined style="margin-right: 8px" />退出登录
              </a-menu-item>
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
        <DynamicMenu
          :menus="user.menus"
          :routes="JOB_MENU_ROUTES"
          :selected-keys="selectedKeys"
          @select="(path: string) => router.push(path)"
        />
      </a-layout-sider>

      <a-layout-content class="content" :class="{ 'is-fixed': currentPath === '/jobs' || currentPath === '/logs' }">
        <RouterView />
      </a-layout-content>
    </a-layout>
  </a-layout>
</template>

<style scoped>
.who { display: inline-flex; align-items: center; gap: 6px; }
.who-avatar { flex: 0 0 auto; }
</style>
