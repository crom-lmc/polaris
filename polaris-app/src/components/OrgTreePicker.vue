<template>
  <view class="picker-wrap">
    <!-- 触发按钮：显示当前选中节点 -->
    <view class="trigger" @tap="open">
      <text class="trigger-icon">{{ icon }}</text>
      <text class="trigger-label">{{ selectedName }}</text>
      <text class="trigger-arrow" :class="{ up: visible }">▾</text>
    </view>

    <!-- 下拉面板：树形选择（组织 / 知识分类等通用） -->
    <view v-if="visible" class="mask" @tap="close">
      <view class="panel" @tap.stop>
        <view class="panel-head">
          <text class="panel-title">{{ title }}</text>
          <text class="panel-close" @tap.stop="close">关闭</text>
        </view>
        <scroll-view class="tree-scroll" scroll-y>
          <view class="node root-node" :class="{ active: !modelValue }" @tap="choose('', rootLabel)">
            <text class="node-name">{{ rootLabel }}</text>
            <text v-if="!modelValue" class="node-check">✓</text>
          </view>
          <view
            v-for="item in flatNodes"
            :key="item.node.id"
            class="node"
            :class="{ active: modelValue === item.node.id }"
            :style="{ paddingLeft: depthPad(item.depth) }"
            @tap="choose(item.node.id, item.node.name)"
          >
            <text
              class="node-toggle"
              :class="{ placeholder: !hasChildren(item.node) }"
              @tap.stop="toggle(item.node.id)"
            >{{ hasChildren(item.node) ? (expanded[item.node.id] ? '▾' : '▸') : '·' }}</text>
            <text class="node-name">{{ item.node.name }}</text>
            <text v-if="item.node.employeeCount" class="node-count">{{ item.node.employeeCount }}</text>
            <text v-if="modelValue === item.node.id" class="node-check">✓</text>
          </view>
          <view v-if="!nodes.length" class="tree-empty">{{ emptyText }}</view>
        </scroll-view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { OrgTreeNode } from '@/services/business-api'

const props = withDefaults(defineProps<{
  nodes: OrgTreeNode[]
  modelValue: string
  /** 面板标题 */
  title?: string
  /** 根节点（"全部"）文案 */
  rootLabel?: string
  /** 触发按钮图标 */
  icon?: string
  /** 树为空时的提示 */
  emptyText?: string
}>(), {
  title: '选择组织',
  rootLabel: '全部组织',
  icon: '🏢',
  emptyText: '组织数据加载中或不可用',
})
const emit = defineEmits<{ (e: 'update:modelValue', value: string): void; (e: 'change', value: string): void }>()

const visible = ref(false)
const expanded = reactive<Record<string, boolean>>({})

/** 当前选中节点名：在树中递归查找，未选中显示根节点文案 */
const selectedName = computed(() => {
  if (!props.modelValue) return props.rootLabel
  const find = (list: OrgTreeNode[]): string | undefined => {
    for (const n of list) {
      if (n.id === props.modelValue) return n.name
      const hit = n.children ? find(n.children) : undefined
      if (hit) return hit
    }
    return undefined
  }
  return find(props.nodes) || props.rootLabel
})

/** 已展开节点的子节点才参与渲染，实现折叠 */
function visibleNodes(): Array<{ node: OrgTreeNode; depth: number }> {
  const out: Array<{ node: OrgTreeNode; depth: number }> = []
  function walk(list: OrgTreeNode[], depth: number) {
    for (const n of list) {
      out.push({ node: n, depth })
      if (expanded[n.id] && n.children?.length) walk(n.children, depth + 1)
    }
  }
  walk(props.nodes, 0)
  return out
}

// 模板遍历用扁平化结果（含 depth 用于缩进）
const flatNodes = computed(() => visibleNodes())
function hasChildren(node: OrgTreeNode) {
  return !!(node.children && node.children.length)
}
function depthPad(depth: number) {
  return `${24 + depth * 36}rpx`
}
function toggle(id: string) {
  if (expanded[id]) delete expanded[id]
  else expanded[id] = true
}
function open() { visible.value = true }
function close() { visible.value = false }
function choose(id: string, _name: string) {
  emit('update:modelValue', id)
  emit('change', id)
  visible.value = false
}
</script>

<style scoped>
.picker-wrap { margin-top: 16rpx; }
.trigger {
  display: flex; align-items: center; height: 68rpx; padding: 0 24rpx;
  background:var(--bg-card); border-radius:12rpx; border:2rpx solid var(--line);
}
.trigger-icon { font-size: 28rpx; margin-right: 12rpx; }
.trigger-label { flex: 1; font-size: 26rpx; color:var(--text-2); }
.trigger-arrow { font-size: 24rpx; color:var(--text-5); transition: transform .2s; }
.trigger-arrow.up { transform: rotate(180deg); }

.mask {
  position: fixed; left: 0; top: 0; right: 0; bottom: 0; z-index: 90;
  background:rgba(0,0,0,0.4); display: flex; align-items: flex-end;
}
.panel {
  width: 100%; max-height: 70vh; background:var(--bg-card);
  border-radius:24rpx 24rpx 0 0; display: flex; flex-direction: column;
  padding-bottom: env(safe-area-inset-bottom);
}
.panel-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 28rpx 32rpx; border-bottom:2rpx solid var(--line);
}
.panel-title { font-size: 28rpx; font-weight: 600; color:var(--text-1); }
.panel-close { font-size: 26rpx; color:var(--text-4); }
.tree-scroll { max-height: 56vh; padding: 12rpx 0 20rpx; }
.node {
  display: flex; align-items: center; min-height: 76rpx; padding-right: 32rpx;
  font-size: 28rpx; color:var(--text-2);
}
.node.active { background:var(--tint-brand); color:var(--primary); }
.node-toggle { width: 44rpx; font-size: 26rpx; color:var(--text-4); text-align: center; }
.node-toggle.placeholder { color:var(--text-6); }
.node-name { flex: 1; }
.node-count { font-size: 22rpx; color:var(--text-5); margin-left: 12rpx; }
.node-check { color:var(--primary); font-weight: 600; margin-left: 12rpx; }
.root-node { padding-left: 24rpx; font-weight: 600; }
.tree-empty { text-align: center; padding: 60rpx 0; font-size: 26rpx; color:var(--text-5); }
</style>
