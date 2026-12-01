<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { Key } from 'ant-design-vue/es/_util/type'
import { fetchOrgArticleCounts, fetchOrgTree, type OrgNode } from '@/api/wiki'
import { buildOrgTree, flattenOrgKeys } from '@/utils/orgTree'

const props = defineProps<{ selected?: string }>()
const emit = defineEmits<{ (e: 'select', orgCode: string): void }>()

/** 组织层级标签配色与 EHR 员工页保持一致：集团/子公司/部门/项目一眼可辨。 */
const ORG_TYPE_COLOR: Record<string, string> = {
  GROUP: 'magenta',
  COMPANY: 'blue',
  DEPARTMENT: 'green',
  PROJECT: 'orange',
  SUB_PROJECT: 'purple'
}
function orgTypeColor(raw?: OrgNode) {
  return (raw?.type && ORG_TYPE_COLOR[raw.type]) || 'default'
}

const orgs = ref<OrgNode[]>([])
const orgCounts = ref<Record<string, number>>({})
const loading = ref(false)
const loadError = ref('')

/** EHR 组织树偶发返回空列表（服务降级不抛异常），空结果再取一次，避免误显示「暂无组织」。 */
async function loadOrgTree() {
  loading.value = true
  loadError.value = ''
  try {
    const fetchOnce = async () => {
      const [o, c] = await Promise.all([
        fetchOrgTree(),
        fetchOrgArticleCounts().catch(() => ({}))
      ])
      return { orgs: o || [], counts: c || {} }
    }
    let result = await fetchOnce()
    if (!result.orgs.length) result = await fetchOnce()
    orgs.value = result.orgs
    orgCounts.value = result.counts
    expandedOrgKeys.value = flattenOrgKeys(orgTreeData.value)
  } catch (e: any) {
    loadError.value = e?.message || '组织树加载失败'
    orgs.value = []
    orgCounts.value = {}
  } finally {
    loading.value = false
  }
}

// EHR /orgs/tree 是扁平列表，按 parentId（不是 code）组装层级树。
// 角标是文章数：后端给精确 org_code 计数，这里按 org_code 前缀汇总到父组织。
const orgTreeData = computed(() => {
  const tree = buildOrgTree(orgs.value)
  const entries = Object.entries(orgCounts.value || {})
  const walk = (nodes: typeof tree) => {
    for (const node of nodes) {
      const code = node.key
      let count = Number(orgCounts.value?.[code] || 0)
      if (code) {
        for (const [k, v] of entries) {
          if (k !== code && k.startsWith(code)) count += Number(v || 0)
        }
      }
      node.raw = { ...node.raw, articleCount: count }
      walk(node.children)
    }
  }
  walk(tree)
  return tree
})

const expandedOrgKeys = ref<Key[]>([])
function expandAllOrg() { expandedOrgKeys.value = flattenOrgKeys(orgTreeData.value) }
function collapseAllOrg() { expandedOrgKeys.value = [] }
function onSelect(keys: Key[]) {
  const key = keys.length ? String(keys[0]) : ''
  emit('select', props.selected === key ? '' : key)
}

onMounted(loadOrgTree)
</script>

<template>
  <div class="wiki-scope-side">
    <div class="side-head-row">
      <span class="side-title">可见组织</span>
      <span class="side-links">
        <a @click="expandAllOrg">展开全部</a>
        <a @click="collapseAllOrg">收起全部</a>
      </span>
    </div>
    <a-spin v-if="loading" class="org-tree-loading" />
    <a-tree v-else-if="orgTreeData.length" :tree-data="orgTreeData" block-node
            :expanded-keys="expandedOrgKeys" :selected-keys="selected ? [selected] : []"
            @expand="(k: Key[]) => (expandedOrgKeys = k)" @select="onSelect">
      <template #title="node">
        <span class="org-node-title">
          <a-tag v-if="(node.dataRef?.raw || node.raw)?.typeName" class="org-node-type" :color="orgTypeColor(node.dataRef?.raw || node.raw)">{{ (node.dataRef?.raw || node.raw).typeName }}</a-tag>
          <span class="org-node-name">{{ node.title }}</span>
          <span v-if="typeof (node.dataRef?.raw || node.raw)?.articleCount === 'number'" class="org-node-count">{{ (node.dataRef?.raw || node.raw).articleCount }} 篇</span>
        </span>
      </template>
    </a-tree>
    <a-empty v-else :image-style="{ height: '40px' }" :description="loadError || '暂无组织'">
      <a-button v-if="loadError" size="small" @click="loadOrgTree">重试</a-button>
    </a-empty>
  </div>
</template>

<style scoped>
.side-title { font-size: 12px; color: var(--muted); margin-bottom: 8px; }
.side-head-row { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 8px; }
.side-head-row .side-title { margin-bottom: 0; }
.side-links { display: inline-flex; gap: 8px; font-size: 12px; white-space: nowrap; }
.wiki-scope-side { height: 100%; min-height: 0; display: flex; flex-direction: column; overflow-x: hidden; }
.wiki-scope-side :deep(.ant-tree) { flex: 1 1 auto; min-height: 0; overflow-y: auto; overflow-x: hidden; }
.org-tree-loading { flex: 1 1 auto; min-height: 0; display: flex; align-items: flex-start; justify-content: center; padding-top: 32px; }
.org-node-title { display: inline-flex; align-items: center; gap: 6px; max-width: 100%; min-width: 0; }
.org-node-type { margin-inline-end: 0; font-size: 11px; line-height: 18px; padding: 0 5px; flex: 0 0 auto; }
.org-node-name { display: inline-block; min-width: 0; max-width: 190px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.org-node-count { font-size: 11px; color: var(--muted); flex: 0 0 auto; }
</style>
