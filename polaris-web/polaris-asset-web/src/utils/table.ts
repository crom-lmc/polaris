import { computed, reactive, ref, watch } from 'vue'
import { get, type PageShell } from '@/api/app'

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

export interface ServerListOptions<T> {
  /** 后端分页接口路径，如 /api/asset/uses */
  path: string
  /** 额外的固定查询参数（如 status / category），随每次请求下推后端 */
  extra?: () => Record<string, unknown>
  /** 后端行 -> 视图行映射 */
  map: (row: any) => T
  /** 分页单位，默认「条」 */
  unit?: string
  /** 初始页大小，默认 10 */
  pageSize?: number
  /** 加载成功后把当前页行同步到该数组（供详情/联动读取当前页数据） */
  syncTo?: any[]
}

/**
 * 后端真分页列表：keyword/current/size 下推后端，total 用后端返回值。
 * 遵守项目铁律：禁止固定 LIMIT 截断 + 前端 slice 假分页。
 * keyword 变化自动回到第 1 页并重新请求；extra 变化（如 tab 切换）由调用方触发 reload。
 */
export function serverList<T>(opts: ServerListOptions<T>) {
  const keyword = ref('')
  const current = ref(1)
  const size = ref(opts.pageSize ?? 10)
  const rows = ref<T[]>([]) as import('vue').Ref<T[]>
  const total = ref(0)
  const loading = ref(false)
  let seq = 0

  async function load() {
    const my = ++seq
    loading.value = true
    try {
      const res = await get<PageShell<any>>(opts.path, {
        keyword: keyword.value.trim() || undefined,
        current: current.value,
        size: size.value,
        ...(opts.extra?.() || {})
      })
      if (my !== seq) return // 丢弃过期响应
      const mapped = (res?.records || []).map(opts.map)
      rows.value = mapped
      if (opts.syncTo) opts.syncTo.splice(0, opts.syncTo.length, ...mapped)
      total.value = Number(res?.total || 0)
    } catch {
      if (my === seq) {
        rows.value = []; total.value = 0
        if (opts.syncTo) opts.syncTo.splice(0, opts.syncTo.length)
      }
    } finally {
      if (my === seq) loading.value = false
    }
  }

  /** 换 tab/筛选条件后重置到第 1 页并重新加载 */
  async function reload() { current.value = 1; await load() }

  watch(keyword, () => { void reload() })

  const pagination = computed(() => ({
    current: current.value,
    pageSize: size.value,
    total: total.value,
    hideOnSinglePage: false,
    showSizeChanger: true,
    showTotal: (t: number) => `共 ${t} ${opts.unit ?? '条'}`,
    position: ['bottomRight'] as ['bottomRight'],
    onChange: (page: number, pageSize: number) => {
      current.value = page
      size.value = pageSize
      void load()
    }
  }))

  // reactive 解包内部 ref/computed；模板用 list.keyword / list.rows / list.pagination
  return reactive({ keyword, current, size, rows, total, loading, pagination, reload, load })
}
