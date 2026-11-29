<template>
  <div class="lf-wrap">
    <div ref="containerRef" class="lf-canvas"></div>
    <div class="lf-toolbar">
      <a-tooltip title="适应画布"><a-button size="small" @click="fitView">适应</a-button></a-tooltip>
      <a-tooltip title="放大 10%"><a-button size="small" @click="zoomIn">+</a-button></a-tooltip>
      <a-tooltip title="缩小 10%"><a-button size="small" @click="zoomOut">−</a-button></a-tooltip>
      <a-tooltip title="重置为 100%"><a-button size="small" @click="resetZoom">{{ zoomPct }}%</a-button></a-tooltip>
    </div>
    <div class="lf-legend">
      <span><i class="dot start"></i>发起</span>
      <span><i class="dot approver"></i>审批</span>
      <span><i class="dot parallel"></i>并行</span>
      <span><i class="dot gateway"></i>分流</span>
      <span><i class="dot branch"></i>分支</span>
    </div>
    <div class="lf-hint">拖拽节点可调整位置 · 滚轮缩放 · 按住空白处平移 · 点击节点在右侧配置</div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch, nextTick } from 'vue'
import LogicFlow, { h as lfH, RectNode, RectNodeModel } from '@logicflow/core'
import '@logicflow/core/dist/index.css'
import { LF_NODE, stepsToGraph, type FlowNodeProps, type LfNodeType } from '@/utils/flowGraph'
import type { FlowStep } from '@/api/approval'

const props = defineProps<{ steps: FlowStep[]; selected?: string }>()
const emit = defineEmits<{ (e: 'select', cid: string): void }>()

const containerRef = ref<HTMLElement | null>(null)
let lf: LogicFlow | null = null
let resizeObserver: ResizeObserver | null = null

/* ---------------- 自定义节点模型：双行卡片 ---------------- */
class CardModel extends RectNodeModel {
  initNodeData(data: any) {
    super.initNodeData(data)
    this.width = 200
    this.height = 62
    this.radius = 8
    const p = (data.properties || {}) as FlowNodeProps
    // 网关用菱形更醒目，但统一矩形 + 左侧色条，布局更可控
    this.draggable = !(p.role === 'start' || p.role === 'end' || p.role === 'join')
  }
  getNodeStyle() {
    const style = super.getNodeStyle()
    const p = (this.properties || {}) as unknown as FlowNodeProps
    const isSel = !!(this as any).isSelected || !!p.selected
    style.stroke = isSel ? '#1677ff' : (p.invalid ? '#ff7875' : '#d6deea')
    style.strokeWidth = isSel ? 2 : 1
    style.fill = '#ffffff'
    style.radius = 8
    return style
  }
}

const TYPE_THEME: Record<string, { accent: string; badge: string; bg: string }> = {
  [LF_NODE.START]: { accent: '#52c41a', badge: '发起', bg: '#f6ffed' },
  [LF_NODE.APPROVER]: { accent: '#fa8c16', badge: '审批', bg: '#fff' },
  [LF_NODE.PARALLEL]: { accent: '#1677ff', badge: '并行', bg: '#fff' },
  [LF_NODE.GATEWAY]: { accent: '#722ed1', badge: '分流', bg: '#f9f0ff' },
  [LF_NODE.BRANCH]: { accent: '#13c2c2', badge: '分支', bg: '#fff' },
  [LF_NODE.JOIN]: { accent: '#8c8c8c', badge: '汇合', bg: '#fafafa' },
  [LF_NODE.END]: { accent: '#8c8c8c', badge: '结束', bg: '#fafafa' }
}

/** 双行卡片：左侧色条 + 右上角类型徽标 + 标题 + 副标题 */
class CardView extends RectNode {
  getShape() {
    const model = this.props.model as any
    const p = (model.properties || {}) as FlowNodeProps
    const theme = TYPE_THEME[(model.type as string)] || { accent: '#8c8c8c', badge: '', bg: '#fff' }
    const isSel = !!model.isSelected || !!p.selected
    const { x, y } = model
    const w = model.width as number
    const h = model.height as number
    const left = x - w / 2
    const top = y - h / 2
    const noAnchor = p.role === 'start' || p.role === 'end' || p.role === 'join'
    const subtitle = p.subtitle || ''
    const short = subtitle.length > 20 ? subtitle.slice(0, 19) + '…' : subtitle
    return lfH('g', { class: 'af-card' }, [
      lfH('rect', {
        x: left, y: top, width: w, height: h, rx: 8, ry: 8,
        fill: p.invalid ? '#fff1f0' : theme.bg,
        stroke: isSel ? '#1677ff' : (p.invalid ? '#ff7875' : '#d6deea'),
        'stroke-width': isSel ? 2 : 1,
        class: 'af-card-body'
      }),
      lfH('rect', { x: left, y: top + 6, width: 3, height: h - 12, rx: 2, fill: theme.accent }),
      lfH('text', {
        x: left + w - 10, y: top + 16, 'text-anchor': 'end',
        fill: theme.accent, 'font-size': 10
      }, theme.badge),
      lfH('text', {
        x: left + 14, y: top + 25, fill: '#1f2937', 'font-size': 13, 'font-weight': 500
      }, p.title || ''),
      lfH('text', {
        x: left + 14, y: top + 46, fill: p.invalid ? '#ff4d4f' : '#6b7280', 'font-size': 11
      }, short),
      noAnchor ? null : lfH('circle', { cx: x, cy: top, r: 3, fill: '#c8d3e0' })
    ])
  }
}

/* ---------------- 注册 ---------------- */
function registerNodes(lfIns: LogicFlow) {
  const types: LfNodeType[] = [
    LF_NODE.START, LF_NODE.APPROVER, LF_NODE.PARALLEL,
    LF_NODE.GATEWAY, LF_NODE.BRANCH, LF_NODE.JOIN, LF_NODE.END
  ]
  for (const t of types) {
    lfIns.register({
      type: t,
      model: CardModel,
      view: CardView
    })
  }
}

/** 完整重建画布（树变更后调用） */
function renderGraph() {
  if (!lf) return
  const graph = stepsToGraph(props.steps || [], props.selected || '')
  lf.render(graph as any)
  nextTick(() => { try { lf?.fitView() } catch { /* noop */ } })
}

/* ---------------- 生命周期 ---------------- */
onMounted(() => {
  if (!containerRef.value) return
  lf = new LogicFlow({
    container: containerRef.value,
    grid: false,
    background: false,
    stopMoveGraph: false,
    allowRotate: false,
    isSilentMode: false,
    hideAnchors: true,
    edgeType: 'polyline',
    autoResize: true,
    keyboardEnabled: false,
    plugins: []
  } as any)
  registerNodes(lf)
  // 缩放限制与百分比回显：滚轮 / 适应 / 按钮缩放都会触发 graph:transform
  try { lf.setZoomMiniSize(ZOOM_MIN / 100); lf.setZoomMaxSize(ZOOM_MAX / 100) } catch { /* noop */ }
  lf.on('graph:transform', (evt: any) => { syncZoom((evt?.transform?.SCALE_X ?? 1) * 100) })
  lf.on('node:click', (evt: any) => {
    const cid = evt?.data?.properties?.cid
    if (cid && !['__start__', '__end__'].includes(cid) && !cid.startsWith('__join_')) {
      emit('select', String(cid))
    }
  })
  // 节点副标题等属性随树变化时，整图重建
  lf.on('node:dragend', () => { /* 位置只用于展示，不回写树 */ })
  renderGraph()

  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(() => {
      try { lf?.resize?.() } catch { /* noop */ }
    })
    resizeObserver.observe(containerRef.value)
  }
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  resizeObserver = null
  lf?.destroy()
  lf = null
})

watch(() => props.steps, () => { renderGraph() }, { deep: true })

/** 选中态变化：只同步高亮，不重建整图（避免丢失用户拖拽的位置与缩放） */
watch(() => props.selected, (cid) => {
  if (!lf) return
  try {
    lf.clearSelectElements()
    if (cid && lf.getNodeDataById(cid)) lf.select(cid as any)
  } catch { /* noop */ }
})

/* ---------------- 工具条 ---------------- */
/* LogicFlow 2.x 的 zoom(number) 是「设为绝对倍数」，不是在当前值上相乘；
   滚轮 / 适应画布会触发 graph:transform，这里统一把当前倍数回显成百分比。
   +/− 每次 10 个百分点，限制在 10%~300%。 */
const ZOOM_STEP = 10
const ZOOM_MAX = 300
const ZOOM_MIN = 10
const zoomPct = ref(100)

function syncZoom(pct?: number) {
  const raw = typeof pct === 'number' ? pct : (() => {
    try { return (lf?.getTransform?.().SCALE_X ?? 1) * 100 } catch { return 100 }
  })()
  zoomPct.value = Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, Math.round(raw)))
}

function applyZoom(pct: number) {
  if (!lf) return
  const next = Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, Math.round(pct)))
  lf.zoom(next / 100)
  zoomPct.value = next
}

function fitView() { try { lf?.fitView() } catch { /* noop */ }; nextTick(() => syncZoom()) }
function zoomIn() { applyZoom(zoomPct.value + ZOOM_STEP) }
function zoomOut() { applyZoom(zoomPct.value - ZOOM_STEP) }
function resetZoom() { applyZoom(100) }
</script>

<style scoped>
.lf-wrap { position: relative; flex: 1 1 0%; min-width: 0; height: calc(100vh - 330px); min-height: 460px;
  border: 1px solid var(--panel-border, #e3e8ef); border-radius: 10px; background: #f7f8fa; overflow: hidden; }
.lf-canvas { width: 100%; height: 100%; }
.lf-toolbar { position: absolute; top: 10px; right: 10px; display: flex; gap: 4px; z-index: 5; }
.lf-legend { position: absolute; top: 10px; left: 10px; display: flex; gap: 12px; z-index: 5;
  font-size: 12px; color: #64748b; background: rgba(255,255,255,.9); padding: 4px 8px; border-radius: 6px; }
.lf-legend span { display: inline-flex; align-items: center; gap: 4px; }
.lf-legend .dot { width: 8px; height: 8px; border-radius: 2px; display: inline-block; }
.lf-legend .start { background: #52c41a; } .lf-legend .approver { background: #fa8c16; }
.lf-legend .parallel { background: #1677ff; } .lf-legend .gateway { background: #722ed1; }
.lf-legend .branch { background: #13c2c2; }
.lf-hint { position: absolute; bottom: 8px; left: 10px; z-index: 5; font-size: 12px; color: #94a3b8; }
:deep(.lf-node-content) { cursor: pointer; }
:deep(.af-card-body) { transition: stroke .15s; }
</style>
