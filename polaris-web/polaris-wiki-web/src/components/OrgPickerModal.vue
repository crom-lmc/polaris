<template>
  <a-modal
    v-model:open="visible"
    :title="multiple ? '选择组织（可多选）' : '选择组织'"
    :width="720"
    :footer="null"
    destroy-on-close
  >
    <div class="opm">
      <div class="opm-left">
        <a-input-search
          v-model:value="keyword"
          size="small"
          placeholder="搜索组织名称 / org_code"
          class="opm-search"
          allow-clear
        />
        <a-spin :spinning="loading" class="opm-spin">
          <div class="opm-tree">
            <a-tree
              v-if="treeData.length"
              :tree-data="treeData"
              :expanded-keys="expandedKeys"
              :selected-keys="selectedKeys"
              :checkable="multiple"
              :checked-keys="checkedKeys"
              :check-strictly="true"
              block-node
              @expand="(k: Key[]) => (expandedKeys = k)"
              @select="onSelect"
              @check="onCheck"
            >
              <template #title="node">
                <span class="opm-node-title">
                  <a-tag v-if="(node.dataRef?.raw || node.raw)?.typeName" class="opm-node-type" color="blue">{{ (node.dataRef?.raw || node.raw).typeName }}</a-tag>
                  <span>{{ node.title }}</span>
                  <span v-if="typeof (node.dataRef?.raw || node.raw)?.employeeCount === 'number'" class="opm-node-count">{{ (node.dataRef?.raw || node.raw).employeeCount }}人</span>
                </span>
              </template>
            </a-tree>
            <a-empty v-else :image-style="{ height: '40px' }" description="无匹配组织" />
          </div>
        </a-spin>
      </div>

      <div class="opm-right">
        <div class="opm-hd">已选组织{{ multiple ? `（${pickedList.length}）` : '' }}</div>
        <template v-if="pickedList.length">
          <div v-for="p in pickedList" :key="p.code" class="opm-picked">
            <div class="opm-name">
              {{ p.name }}
              <a v-if="multiple" class="opm-remove" @click="removePicked(p.code)">移除</a>
            </div>
            <div class="opm-path">{{ p.path }}</div>
            <div class="opm-code mono">{{ p.code }}</div>
          </div>
        </template>
        <div v-else class="opm-empty">在左侧组织树中点选组织</div>
      </div>
    </div>

    <div class="opm-footer">
      <a-button size="small" @click="visible = false">取消</a-button>
      <a-button type="primary" size="small" :disabled="!pickedList.length" @click="confirm">
        确定{{ pickedList.length ? `：${pickedList.length === 1 ? pickedList[0].name : `${pickedList.length} 个组织`}` : '' }}
      </a-button>
    </div>
  </a-modal>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { Key } from 'ant-design-vue/es/_util/type'
import { fetchOrgTree } from '@/api/wiki'
import { buildOrgTree, type OrgTreeNode } from '@/utils/orgTree'

/**
 * 公共组织选择弹窗：搜索 + EHR 组织树 + 完整层级路径。
 * 组织真相源是 EHR，wiki 只通过 /api/wiki/orgs/tree 代理读取；对外回传 org_code。
 */
const props = withDefaults(defineProps<{
  open: boolean
  multiple?: boolean
  value?: string | string[]
}>(), { multiple: false })

const emit = defineEmits<{
  (e: 'update:open', v: boolean): void
  (e: 'confirm', value: string | string[]): void
}>()

interface TreeNode { key: string; title: string; raw?: OrgTreeNode['raw']; children: TreeNode[] }
interface Picked { code: string; name: string; path: string }

const visible = computed({
  get: () => props.open,
  set: (v: boolean) => emit('update:open', v)
})

const loading = ref(false)
const nodes = ref<OrgTreeNode[]>([])
const keyword = ref('')
const expandedKeys = ref<Key[]>([])
const selectedKeys = ref<Key[]>([])
const checkedKeys = ref<Key[]>([])
const pickedList = ref<Picked[]>([])

async function loadNodes() {
  if (nodes.value.length) return
  loading.value = true
  try {
    nodes.value = buildOrgTree((await fetchOrgTree()) || [])
  } finally {
    loading.value = false
  }
}

const nodeByKey = computed(() => {
  const map = new Map<string, OrgTreeNode>()
  const walk = (list: OrgTreeNode[]) => {
    for (const n of list) {
      const key = n.key
      if (key) map.set(key, n)
      walk(n.children || [])
    }
  }
  walk(nodes.value)
  return map
})

const parentByKey = computed(() => {
  const map = new Map<string, string>()
  const walk = (list: OrgTreeNode[], parent?: string) => {
    for (const n of list) {
      const key = n.key
      if (!key) continue
      if (parent) map.set(key, parent)
      walk(n.children || [], key)
    }
  }
  walk(nodes.value)
  return map
})

const paths = computed(() => {
  const result = new Map<string, string>()
  for (const [key] of nodeByKey.value) {
    const names: string[] = []
    const guard = new Set<string>()
    let cur: string | undefined = key
    while (cur && !guard.has(cur)) {
      guard.add(cur)
      const node = nodeByKey.value.get(cur)
      if (!node) break
      names.unshift(node.title)
      cur = parentByKey.value.get(cur)
    }
    result.set(key, names.join(' / '))
  }
  return result
})

const treeData = computed<TreeNode[]>(() => {
  const k = keyword.value.trim().toLowerCase()
  const build = (list: OrgTreeNode[]): TreeNode[] => {
    const out: TreeNode[] = []
    for (const n of list) {
      const children = build(n.children || [])
      const key = n.key
      const selfHit = !k || n.title.toLowerCase().includes(k) || key.toLowerCase().includes(k)
      if (k && !selfHit && !children.length) continue
      out.push({ key, title: n.title, raw: n.raw, children })
    }
    return out
  }
  return build(nodes.value)
})

function makePicked(code: string): Picked | null {
  const node = nodeByKey.value.get(code)
  if (!node) return null
  return { code, name: node.title, path: paths.value.get(code) || node.title }
}

function onSelect(keys: Key[]) {
  if (props.multiple || !keys.length) return
  selectedKeys.value = keys
  const p = makePicked(String(keys[0]))
  pickedList.value = p ? [p] : []
}
function onCheck(keys: Key[]) {
  if (!props.multiple) return
  checkedKeys.value = keys as string[]
  pickedList.value = (keys as string[]).map(makePicked).filter(Boolean) as Picked[]
}
function removePicked(code: string) {
  pickedList.value = pickedList.value.filter((p) => p.code !== code)
  checkedKeys.value = pickedList.value.map((p) => p.code)
}
function confirm() {
  if (!pickedList.value.length) return
  emit('confirm', props.multiple ? pickedList.value.map((p) => p.code) : pickedList.value[0].code)
  visible.value = false
}

watch(() => props.open, async (v) => {
  if (!v) return
  await loadNodes()
  keyword.value = ''
  expandedKeys.value = [...nodeByKey.value.keys()]
  const cur = props.value
  const codes = props.multiple
    ? (Array.isArray(cur) ? cur : [])
    : (typeof cur === 'string' && cur ? [cur] : [])
  pickedList.value = codes.map(makePicked).filter(Boolean) as Picked[]
  selectedKeys.value = props.multiple ? [] : codes
  checkedKeys.value = props.multiple ? codes : []
})
</script>

<style scoped>
.opm { display: flex; gap: 12px; height: 400px; }
.opm-left {
  width: 54%; border: 1px solid var(--border-subtle, #eef0f4); border-radius: 6px;
  padding: 8px; display: flex; flex-direction: column; min-height: 0; overflow: hidden;
}
.opm-search { margin-bottom: 8px; flex: none; }
.opm-spin { flex: 1 1 auto; min-height: 0; display: block; }
.opm-tree { flex: 1; min-height: 0; overflow-y: auto; overflow-x: hidden; padding-right: 6px; }
.opm-node-title { display: inline-flex; align-items: center; gap: 6px; }
.opm-node-type { margin-inline-end: 0; font-size: 11px; line-height: 18px; padding: 0 5px; }
.opm-node-count { font-size: 11px; color: var(--muted, #8a9099); }
.opm-right {
  flex: 1; min-height: 0; border: 1px solid var(--border-subtle, #eef0f4); border-radius: 6px;
  padding: 10px 12px; display: flex; flex-direction: column; overflow-y: auto;
}
.opm-hd { font-size: 12px; color: var(--muted, #8a9099); margin-bottom: 8px; }
.opm-picked { padding: 8px 0; border-bottom: 1px dashed var(--border-subtle, #eef0f4); }
.opm-name { font-size: 14px; font-weight: 500; display: flex; align-items: center; gap: 8px; }
.opm-remove { font-size: 12px; }
.opm-path {
  font-size: 12px; line-height: 1.6; color: var(--text-base, #1f2329);
  background: rgba(47, 84, 235, 0.06); border: 1px solid rgba(47, 84, 235, 0.18);
  border-radius: 6px; padding: 6px 8px; margin-top: 6px; word-break: break-all;
}
.opm-code { font-size: 11px; color: var(--muted, #8a9099); margin-top: 4px; }
.opm-empty { color: var(--muted, #8a9099); font-size: 13px; padding: 12px 0; }
.opm-footer { margin-top: 12px; display: flex; justify-content: flex-end; gap: 8px; }
.mono { font-family: ui-monospace, Consolas, monospace; }
</style>
