<script setup lang="ts">
/**
 * 动态侧栏菜单。
 *
 * 菜单项完全由后端下发的 menus（sso_permission 的菜单节点）驱动：
 * - 显示哪些：后端只下发当前账号已授权的菜单
 * - 显示顺序：按 menus.sort 升序
 * - 显示名称：取 menus[].name（后台改 sso_permission.name 即生效）
 * - 父子层级：按 menus[].parentCode
 *
 * 前端只保留 code → { path, icon } 映射（路由与图标没法从后端下发），
 * 映射里没有的 code 一律不渲染，避免出现点了没反应的菜单。
 */
import { computed } from 'vue'
import type { MenuMetaLike, MenuRoute } from './dynamicMenu'

const props = defineProps<{
  /** 后端下发的菜单（已授权，未排序） */
  menus: MenuMetaLike[]
  /** 权限码 → 路由/图标映射 */
  routes: Record<string, MenuRoute>
  /** 当前选中的 key（一般是 route.path） */
  selectedKeys?: string[]
  /** 菜单是否折叠 */
  collapsed?: boolean
  /** 默认展开的父菜单 key */
  openKeys?: string[]
}>()

const emit = defineEmits<{
  (e: 'select', key: string): void
}>()

interface Node extends MenuMetaLike {
  route: MenuRoute
  children: Node[]
}

/** 过滤出有路由映射的菜单，按 sort 升序，再按 parentCode 组装成树 */
const tree = computed<Node[]>(() => {
  const valid = (props.menus || [])
    .filter((m) => m && m.code && props.routes[m.code])
    .sort((a, b) => (a.sort || 0) - (b.sort || 0))
  const byCode = new Map<string, Node>()
  for (const m of valid) {
    byCode.set(m.code, { ...m, name: m.name || m.code, route: props.routes[m.code], children: [] })
  }
  const roots: Node[] = []
  for (const node of byCode.values()) {
    const parent = node.parentCode ? byCode.get(node.parentCode) : undefined
    if (parent) {
      parent.children.push(node)
    } else {
      roots.push(node)
    }
  }
  return roots
})

/** 模板与 script 共用，避免 noUnusedLocals 报未使用 */
function onMenuClick(info: { key: string }) {
  emit('select', info.key)
}

defineExpose({ tree, onMenuClick })
</script>

<template>
  <a-menu
    mode="inline"
    :inline-collapsed="collapsed"
    :selected-keys="selectedKeys"
    :open-keys="openKeys"
    @click="onMenuClick"
  >
    <template v-for="node in tree" :key="node.code">
      <a-sub-menu v-if="node.children.length" :key="'sub:' + node.code">
        <template #icon><component :is="node.route.icon" v-if="node.route.icon" /></template>
        <template #title>{{ node.name }}</template>
        <a-menu-item v-for="child in node.children" :key="child.route.path">
          <template v-if="child.route.icon"><component :is="child.route.icon" /></template>
          {{ child.name }}
        </a-menu-item>
      </a-sub-menu>
      <a-menu-item v-else :key="node.route.path">
        <template #icon><component :is="node.route.icon" v-if="node.route.icon" /></template>
        {{ node.name }}
      </a-menu-item>
    </template>
  </a-menu>
</template>
