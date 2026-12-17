/** 工作台布局偏好：仅两种，工作台与「我的」共用同一份定义与存储键。 */
export type WorkbenchLayout = 'classic' | 'compact'

export const LAYOUT_KEY = 'polaris_workbench_layout'

export interface LayoutOption {
  code: WorkbenchLayout
  name: string
  desc: string
  badge?: string
}

export const layoutOptions: LayoutOption[] = [
  { code: 'classic', name: '原版分组卡片', desc: '按一级分类展示，分类边界清楚' },
  { code: 'compact', name: '紧凑宫格', desc: '打卡置顶，搜索加分类筛选，宫格更紧凑', badge: '推荐' },
]

export function readWorkbenchLayout(): WorkbenchLayout {
  try {
    const saved = String(uni.getStorageSync(LAYOUT_KEY) || '')
    return layoutOptions.some((o) => o.code === saved) ? (saved as WorkbenchLayout) : 'compact'
  } catch {
    return 'compact'
  }
}

export function saveWorkbenchLayout(mode: WorkbenchLayout): void {
  try {
    uni.setStorageSync(LAYOUT_KEY, mode)
  } catch {
    // 本地存储不可用时仅保留内存态
  }
}

export function layoutName(mode: WorkbenchLayout): string {
  return layoutOptions.find((o) => o.code === mode)?.name || '紧凑宫格'
}
