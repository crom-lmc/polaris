import type { OrgNode } from '@/api/wiki'

export interface OrgTreeNode {
  key: string
  title: string
  raw: OrgNode
  children: OrgTreeNode[]
}

/**
 * EHR /internal/orgs/tree 返回扁平列表（parentId 指向父节点 id），
 * 前端必须按 parentId 组装层级树。不能用 code 建索引后再拿 parentId 查，
 * 否则所有节点都找不到父节点、会退化成平铺列表。
 */
export function buildOrgTree(rows: OrgNode[] = []): OrgTreeNode[] {
  const nodes = (rows || []).filter((n) => n && (n.id || n.code))
  const byKey = new Map<string, OrgTreeNode>()
  const created: OrgTreeNode[] = []

  for (const n of nodes) {
    const node: OrgTreeNode = {
      key: n.code || n.id,
      title: n.name,
      raw: n,
      children: []
    }
    created.push(node)
    if (n.id) byKey.set(String(n.id), node)
    if (n.code) byKey.set(String(n.code), node)
  }

  const roots: OrgTreeNode[] = []
  for (let i = 0; i < nodes.length; i++) {
    const n = nodes[i]
    const node = created[i]
    const rawParent = n.parentId
    const parent = rawParent === null || rawParent === undefined || rawParent === ''
      ? undefined
      : byKey.get(String(rawParent))
    if (parent && parent !== node) parent.children.push(node)
    else roots.push(node)
  }

  sortTree(roots)
  return roots
}

export function flattenOrgKeys(nodes: OrgTreeNode[] = []): string[] {
  const out: string[] = []
  const walk = (list: OrgTreeNode[]) => {
    for (const n of list) {
      out.push(n.key)
      walk(n.children || [])
    }
  }
  walk(nodes)
  return out
}

function sortTree(nodes: OrgTreeNode[]) {
  nodes.sort((a, b) => {
    const sa = typeof a.raw.sort === 'number' ? a.raw.sort : 0
    const sb = typeof b.raw.sort === 'number' ? b.raw.sort : 0
    return sa - sb || a.title.localeCompare(b.title, 'zh-CN')
  })
  for (const n of nodes) sortTree(n.children || [])
}
