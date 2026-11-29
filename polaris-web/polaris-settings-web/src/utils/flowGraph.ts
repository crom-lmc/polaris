import type { FlowStep, FlowBranch, NodeEdit } from '@/api/approval'

/**
 * FlowStep 树 → LogicFlow 图 的投影转换。
 *
 * 设计原则：FlowStep 树是唯一数据源，LogicFlow 图只是可视化投影。
 * - 节点 id = step.cid / branch.cid / branch.card.cid，保证属性面板选中态一一对应。
 * - 用户在画布上的增删仍走 ApprovalFlowEditor 现有的 onAction（改的是 FlowStep 树），
 *   改完后整图重建；图本身不反向写回树，避免两套数据源打架。
 * - 坐标只用于展示，不参与保存报文，也不落库。
 */

/** 自定义节点类型名 */
export const LF_NODE = {
  START: 'af-start',
  APPROVER: 'af-approver',
  PARALLEL: 'af-parallel',
  GATEWAY: 'af-gateway',
  BRANCH: 'af-branch',
  JOIN: 'af-join',
  END: 'af-end'
} as const

export type LfNodeType = (typeof LF_NODE)[keyof typeof LF_NODE]

/** 节点携带的可视化属性（不落库） */
export interface FlowNodeProps {
  /** 对应 FlowStep.cid / FlowBranch.cid / NodeEdit.cid，用于选中联动 */
  cid: string
  role: 'step' | 'branchCard' | 'start' | 'end' | 'join'
  title: string
  subtitle: string
  invalid?: boolean
  selected?: boolean
  branchCount?: number
  depth?: number
  fallback?: boolean
}

export interface LfNode {
  id: string
  type: LfNodeType
  x: number
  y: number
  properties: FlowNodeProps
  draggable?: boolean
}

export interface LfEdge {
  id: string
  type: 'polyline'
  sourceNodeId: string
  targetNodeId: string
  text?: string
  properties?: { dashed?: boolean; branch?: boolean; selected?: boolean }
}

export interface LfGraph {
  nodes: LfNode[]
  edges: LfEdge[]
}

/* ---------------- 布局常量 ---------------- */
const CARD_W = 200
const CARD_H = 62
const GAP_Y = 42
const GAP_X = 24
const START_Y = 54
const CENTER_X = 340

/** 审批人规则摘要（与 FlowNode.vue 的 ruleText 口径一致） */
function ruleText(r: { type: string; levelOffset?: number; code?: string; userName?: string; userId?: number | string | null }): string {
  switch (r.type) {
    case 'ORG_LEADER': return r.levelOffset ? `上溯${r.levelOffset}级负责人` : '直属负责人'
    case 'ROLE': return `角色:${r.code || '?'}`
    case 'ORG_LEADER_BY_NAME': return `指定组织:${r.code || '?'}`
    case 'USER': return r.userName || (r.userId ? `账号:${r.userId}` : '?')
    case 'APPLICANT': return '发起人本人'
    default: return r.type
  }
}

function nodeOk(n?: NodeEdit) { return !!n && (n.approvers || []).length > 0 }

function approverSummary(n?: NodeEdit): string {
  if (!n || !n.approvers.length) return '请设置审批人'
  return n.approvers.map(ruleText).join(' / ')
}

function stepTitle(s: FlowStep): string {
  if (s.kind === 'gateway') return s.name || '条件分流'
  if (s.kind === 'parallel') return s.name || '并行会签'
  return s.name || '审批人节点'
}

function stepSubtitle(s: FlowStep): string {
  if (s.kind === 'gateway') return `${s.branches?.length || 0} 个分支 · 命中后汇合`
  if (s.kind === 'parallel') return `${s.nodes.length} 人同时审批`
  return approverSummary(s.nodes[0])
}

/** 生成一条链的节点，返回链头 / 链尾 / 下一个可用 y */
interface ChainResult { head: string; tail: string; nextY: number }

/**
 * 把流程树投影为 LogicFlow 图。
 * @param steps 流程树（主干）
 * @param selCid 选中节点 cid，用于画布高亮
 */
export function stepsToGraph(steps: FlowStep[], selCid = ''): LfGraph {
  const nodes: LfNode[] = []
  const edges: LfEdge[] = []
  let eid = 0
  const edge = (s: string, t: string, branch = false, text = '') => {
    edges.push({
      id: `e${++eid}`,
      // LogicFlow 的 render() 不会替边补默认 type：不显式声明时模型 type 为空，
      // Graph.getView('') 拿不到视图，节点能显示但连线会全部消失。
      type: 'polyline',
      sourceNodeId: s,
      targetNodeId: t,
      text: text || undefined,
      properties: { dashed: branch, branch, selected: !!selCid && (s === selCid || t === selCid) }
    })
  }

  const startId = '__start__'
  const endId = '__end__'
  nodes.push({
    id: startId, type: LF_NODE.START, x: CENTER_X, y: START_Y,
    properties: { cid: startId, role: 'start', title: '发起人', subtitle: '所有人' }
  })

  const walkChain = (list: FlowStep[], centerX: number, startY: number, depth: number): ChainResult | null => {
    if (!list || !list.length) return null
    let y = startY
    let head = ''
    let prev = ''

    const push = (id: string, type: LfNodeType, props: FlowNodeProps) => {
      nodes.push({ id, type, x: centerX, y, properties: props })
      if (prev) edge(prev, id)
      if (!head) head = id
      prev = id
      y += CARD_H + GAP_Y
    }

    for (const s of list) {
      const selected = s.cid === selCid
      if (s.kind === 'approver') {
        push(s.cid, LF_NODE.APPROVER, {
          cid: s.cid, role: 'step', title: stepTitle(s), subtitle: stepSubtitle(s),
          invalid: !nodeOk(s.nodes[0]), selected
        })
      } else if (s.kind === 'parallel') {
        push(s.cid, LF_NODE.PARALLEL, {
          cid: s.cid, role: 'step', title: stepTitle(s), subtitle: stepSubtitle(s),
          invalid: !s.nodes.length, selected
        })
        // 并行审批人作为分支卡挂在节点下方，再汇合回主干
        const laneY = y
        const laneXs = s.nodes.length > 1 ? s.nodes.map((_, i) => centerX + (i - (s.nodes.length - 1) / 2) * (CARD_W + GAP_X)) : [centerX]
        const laneTails: string[] = []
        s.nodes.forEach((lane, i) => {
          nodes.push({
            id: lane.cid, type: LF_NODE.BRANCH, x: laneXs[i], y: laneY,
            properties: {
              cid: lane.cid, role: 'branchCard', title: lane.name || '并行审批人',
              subtitle: approverSummary(lane), invalid: !nodeOk(lane), selected: lane.cid === selCid
            }
          })
          edge(s.cid, lane.cid, true, '并行')
          laneTails.push(lane.cid)
        })
        // 汇合点：全部审批人通过后才继续主干
        const joinId = `__join_${s.cid}`
        nodes.push({
          id: joinId, type: LF_NODE.JOIN, x: centerX, y: laneY + CARD_H + GAP_Y,
          properties: { cid: joinId, role: 'join', title: '汇合', subtitle: '全部通过继续' }
        })
        for (const t of laneTails) edge(t, joinId, true, '汇合')
        // 主干 prev 直接连到汇合点，跳过并行主节点下方的悬空连线
        prev = joinId
        y = laneY + 2 * (CARD_H + GAP_Y)
      } else {
        // 条件网关：节点 + 横向分支 + 汇合点
        push(s.cid, LF_NODE.GATEWAY, {
          cid: s.cid, role: 'step', title: stepTitle(s), subtitle: stepSubtitle(s),
          selected, branchCount: (s.branches || []).length, depth
        })
        const gwY = y - (CARD_H + GAP_Y)
        const branches = s.branches || []
        const totalW = Math.max(branches.length, 1) * CARD_W + Math.max(branches.length - 1, 0) * GAP_X
        const leftX = centerX - totalW / 2 + CARD_W / 2
        const branchY = y
        const tails: string[] = []
        let branchBottom = branchY

        branches.forEach((b: FlowBranch, bi: number) => {
          const bx = leftX + bi * (CARD_W + GAP_X)
          const condText = b.isFallback ? '兜底分支' : (b.conditionExpr || '未设置条件')
          nodes.push({
            id: b.cid, type: LF_NODE.BRANCH, x: bx, y: branchY,
            properties: {
              cid: b.cid, role: 'step', title: b.name || `条件${bi + 1}`, subtitle: condText,
              invalid: !b.isFallback && !b.conditionExpr, selected: b.cid === selCid,
              fallback: b.isFallback
            }
          })
          edge(s.cid, b.cid, true, condText.length > 13 ? condText.slice(0, 12) + '…' : condText)

          const bCard = b.card
          const cardY = branchY + CARD_H + GAP_Y
          nodes.push({
            id: bCard.cid, type: LF_NODE.APPROVER, x: bx, y: cardY,
            properties: {
              cid: bCard.cid, role: 'branchCard', title: bCard.name || '审批人',
              subtitle: approverSummary(bCard), invalid: !nodeOk(bCard), selected: bCard.cid === selCid
            }
          })
          edge(b.cid, bCard.cid)

          const sub = walkChain(b.chain || [], bx, cardY + CARD_H + GAP_Y, depth + 1)
          let tail = bCard.cid
          if (sub) { edge(tail, sub.head); tail = sub.tail; branchBottom = Math.max(branchBottom, sub.nextY) }
          else branchBottom = Math.max(branchBottom, cardY + CARD_H + GAP_Y)
          tails.push(tail)
        })

        const joinId = `__join_${s.cid}`
        const joinY = branchBottom
        nodes.push({
          id: joinId, type: LF_NODE.JOIN, x: centerX, y: joinY,
          properties: { cid: joinId, role: 'join', title: '汇合', subtitle: '分支完成后继续' }
        })
        for (const t of tails) edge(t, joinId, true, '汇合')
        prev = joinId
        y = joinY + CARD_H + GAP_Y
        void gwY
      }
    }
    return { head, tail: prev, nextY: y }
  }

  const main = walkChain(steps || [], CENTER_X, START_Y + CARD_H + GAP_Y, 0)
  if (main) {
    edge(startId, main.head)
    nodes.push({
      id: endId, type: LF_NODE.END, x: CENTER_X, y: main.nextY,
      properties: { cid: endId, role: 'end', title: '流程结束', subtitle: '' }
    })
    edge(main.tail, endId)
  } else {
    nodes.push({
      id: endId, type: LF_NODE.END, x: CENTER_X, y: START_Y + CARD_H + GAP_Y,
      properties: { cid: endId, role: 'end', title: '流程结束', subtitle: '' }
    })
    edge(startId, endId)
  }

  return { nodes, edges }
}
