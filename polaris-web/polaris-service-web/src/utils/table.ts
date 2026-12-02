import { computed, reactive, ref } from 'vue'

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
