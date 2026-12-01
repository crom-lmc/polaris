<template>
  <div :class="node ? 'wiki-dir-branch' : 'wiki-dir-tree'">
    <template v-if="!node">
      <div class="wiki-dir-root" :class="{ active: selected === '' }" @click="$emit('select', '')">
        <span class="wd-caret" />
        <FolderOpenOutlined class="wd-icon" />
        <span class="wd-name">全部公开知识</span>
        <a-button v-if="!readonly" type="link" size="small" title="新建根目录" @click.stop="$emit('create', '')">
          <PlusOutlined />
        </a-button>
      </div>
      <WikiDirTree
        v-for="n in nodes" :key="n.id" :nodes="n.children || []" :node="n" :level="0"
        :selected="selected" :readonly="readonly"
        @select="$emit('select', $event)" @create="$emit('create', $event)"
        @rename="$emit('rename', $event)" @delete="$emit('delete', $event)"
      />
    </template>

    <template v-else>
      <div class="wiki-dir-node" :class="{ active: selected === node.id }"
           :style="{ paddingLeft: `${8 + level * 14}px` }" @click="$emit('select', node.id)">
        <span class="wd-caret" :class="{ open: expanded }" @click.stop="expanded = !expanded">
          <span v-if="node.children && node.children.length">{{ expanded ? '▾' : '▸' }}</span>
        </span>
        <FolderOutlined class="wd-icon" />
        <a-tooltip :title="`创建人：${node.creatorName}${node.mine ? '（你）' : ''}`">
          <span class="wd-name">{{ node.name }}</span>
        </a-tooltip>
        <span v-if="!readonly" class="wd-actions">
          <a-button v-if="node.mine" type="link" size="small" title="新建子目录" @click.stop="$emit('create', node.id)">
            <PlusOutlined />
          </a-button>
          <a-button v-if="node.mine" type="link" size="small" title="重命名" @click.stop="$emit('rename', node)">
            <EditOutlined />
          </a-button>
          <a-tooltip v-if="!node.mine" title="仅创建人可维护该目录">
            <span class="wd-del-disabled"><EditOutlined /><DeleteOutlined /></span>
          </a-tooltip>
          <a-popconfirm v-else title="删除该目录及其子目录？目录内知识将移到「未分类」"
                        ok-text="删除" cancel-text="取消" @confirm="$emit('delete', node)">
            <a-button type="link" size="small" danger title="删除目录" @click.stop>
              <DeleteOutlined />
            </a-button>
          </a-popconfirm>
        </span>
      </div>
      <WikiDirTree
        v-if="expanded && node.children && node.children.length"
        v-for="c in node.children" :key="c.id" :nodes="c.children || []" :node="c" :level="level + 1"
        :selected="selected" :readonly="readonly"
        @select="$emit('select', $event)" @create="$emit('create', $event)"
        @rename="$emit('rename', $event)" @delete="$emit('delete', $event)"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { FolderOutlined, FolderOpenOutlined, PlusOutlined, EditOutlined, DeleteOutlined } from '@ant-design/icons-vue'
import type { DirVO } from '@/api/wiki'

withDefaults(defineProps<{
  nodes: DirVO[]
  node?: DirVO
  level?: number
  selected: string
  readonly?: boolean
}>(), { level: 0, readonly: false })

defineEmits<{
  (e: 'select', id: string): void
  (e: 'create', parentId: string): void
  (e: 'rename', node: DirVO): void
  (e: 'delete', node: DirVO): void
}>()

const expanded = ref(true)
</script>

<style scoped>
.wiki-dir-tree, .wiki-dir-branch { font-size: 13px; }
.wiki-dir-root, .wiki-dir-node {
  display: flex; align-items: center; gap: 4px; height: 32px; padding-right: 6px;
  border-radius: 4px; cursor: pointer; color: var(--text-base, #1f2329);
}
.wiki-dir-root:hover, .wiki-dir-node:hover { background: rgba(47, 84, 235, 0.08); }
.wiki-dir-root.active, .wiki-dir-node.active { background: rgba(47, 84, 235, 0.14); color: var(--primary, #2f54eb); font-weight: 500; }
.wd-caret { flex: 0 0 14px; width: 14px; text-align: center; font-size: 10px; color: var(--muted, #8a9099); }
.wd-icon { flex: 0 0 auto; color: #faad14; font-size: 14px; }
.wd-name { flex: 1 1 auto; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.wd-actions { flex: 0 0 auto; display: none; align-items: center; }
.wiki-dir-node:hover .wd-actions, .wiki-dir-root:hover .wd-actions { display: inline-flex; }
.wd-actions :deep(.ant-btn) { padding: 0 3px; height: 20px; font-size: 11px; }
.wd-del-disabled { color: var(--muted, #8a9099); opacity: .5; padding: 0 3px; cursor: not-allowed; }
</style>
