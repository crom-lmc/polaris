import { computed, reactive, ref, watch } from 'vue'
import type { Ref } from 'vue'

/** 表格列（只关心宽度，供 scroll.x 计算使用） */
export interface WidthColumn {
  width?: number
}

/**
 * 按列宽合计生成横向滚动宽度。
 * scroll.x 必须 >= 所有列宽之和，否则窄屏下 AntD 会压缩列宽导致表头/字段换行。
 * 未声明宽度的列按 120px 估算，避免漏配时仍被压缩。
 */
export function scrollXOf(columns: readonly WidthColumn[]): { x: number } {
  const x = columns.reduce((sum, col) => sum + (Number(col?.width) || 120), 0)
  return { x }
}

/**
 * 设计稿演示数据的客户端搜索 + 分页配置。
 * 与线上管理列表口径一致：关键字多字段匹配、10 条/页、可切页、右下角「共 N 条」。
 * 传入 rows 为 getter，便于与已有的 tab/select 过滤结果联动。
 */
export function clientList<T>(
  rows: () => T[],
  searchable: (row: T) => Array<string | number | undefined>,
  unit = '条'
) {
  const keyword = ref('')
  const filtered = computed(() => {
    const kw = keyword.value.trim().toLowerCase()
    const list = rows()
    if (!kw) return list
    return list.filter(row =>
      searchable(row).map(v => String(v ?? '')).join(' ').toLowerCase().includes(kw)
    )
  })
  const pagination = {
    pageSize: 10,
    // 空列表/单页也要显示分页并固定在右下角，不能随内容流走
    hideOnSinglePage: false,
    showSizeChanger: true,
    showTotal: (t: number) => `共 ${t} ${unit}`,
    position: ['bottomRight'] as ['bottomRight']
  }
  // reactive 会解包内部的 ref/computed，模板里直接 list.keyword / list.filtered 即可用
  return reactive({ keyword, filtered, pagination })
}

/**
 * 服务端真分页：current/pageSize/total 全由后端驱动，搜索/筛选变化后重新拉第一页。
 * fetcher 返回 {rows, total}；提供 onChange 供 <a-table :pagination> 翻页回调。
 */
export function serverList<T>(
  fetcher: (p: { current: number; size: number; keyword: string }) => Promise<{ rows: T[]; total: number }>,
  unit = '条'
) {
  const keyword = ref('')
  const rows = ref<T[]>([]) as Ref<T[]>
  const total = ref(0)
  const current = ref(1)
  const pageSize = ref(10)
  const loading = ref(false)
  let seq = 0
  async function load() {
    const my = ++seq
    loading.value = true
    try {
      const res = await fetcher({ current: current.value, size: pageSize.value, keyword: keyword.value.trim() })
      if (my !== seq) return // 丢弃过期响应
      rows.value = res.rows
      total.value = res.total
      // 后端数据删到当前页空了则回退一页
      if (!res.rows.length && current.value > 1) {
        current.value -= 1
        await load()
      }
    } finally {
      if (my === seq) loading.value = false
    }
  }
  const filtered = computed(() => rows.value)
  const pagination = computed(() => ({
    current: current.value,
    pageSize: pageSize.value,
    total: total.value,
    hideOnSinglePage: false,
    showSizeChanger: true,
    showTotal: (t: number) => `共 ${t} ${unit}`,
    position: ['bottomRight'] as ['bottomRight']
  }))
  function onChange(pag: any) {
    const nextSize = Number(pag.pageSize) || 10
    // 切换每页条数后回到第一页，避免停留在越界页码导致空列表。
    if (nextSize !== pageSize.value) {
      pageSize.value = nextSize
      current.value = 1
    } else {
      current.value = Number(pag.current) || 1
    }
    void load()
  }
  function reload() {
    current.value = 1
    void load()
  }
  // 搜索输入防抖触发重新加载（300ms）
  let kwTimer: ReturnType<typeof setTimeout> | null = null
  watch(keyword, () => {
    if (kwTimer) clearTimeout(kwTimer)
    kwTimer = setTimeout(() => { current.value = 1; void load() }, 300)
  })
  return reactive({ keyword, filtered, pagination, loading, total, current, pageSize, onChange, reload, load })
}
