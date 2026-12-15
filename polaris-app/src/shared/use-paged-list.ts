/**
 * 通用分页列表逻辑：所有列表页（消息、待办、审批及后续业务列表）统一复用。
 * - reload：重置到第 1 页重新拉取（切换 tab / 关键字 / 类型时调用）
 * - loadMore：页面触底追加下一页，已加载完或正在加载时自动忽略
 * - 搜索防抖在 composable 内部处理，页面只需绑定 keyword
 */
import { ref, computed, type Ref } from 'vue'

export interface PageParams {
  page: number
  size: number
  keyword: string
  type: string
}
export interface PageData<T> {
  list: T[]
  total: number
}
export type PageFetcher<T> = (params: PageParams) => Promise<PageData<T>>

export function usePagedList<T>(fetcher: PageFetcher<T>, options?: { size?: number; debounce?: number }) {
  const size = options?.size ?? 10
  const debounce = options?.debounce ?? 300

  const items: Ref<T[]> = ref([]) as Ref<T[]>
  const keyword = ref('')
  const type = ref('')
  const page = ref(0)
  const total = ref(0)
  const loading = ref(false)
  const loadingMore = ref(false)
  const error = ref('')

  const finished = computed(() => page.value > 0 && items.value.length >= total.value)
  const empty = computed(() => !loading.value && page.value > 0 && items.value.length === 0)

  let requestSeq = 0
  let debounceTimer: ReturnType<typeof setTimeout> | null = null

  async function reload(): Promise<void> {
    if (debounceTimer) {
      clearTimeout(debounceTimer)
      debounceTimer = null
    }
    const seq = ++requestSeq
    loading.value = true
    loadingMore.value = false
    error.value = ''
    try {
      const res = await fetcher({ page: 1, size, keyword: keyword.value.trim(), type: type.value })
      if (seq !== requestSeq) return // 已有更新的请求，丢弃旧结果
      items.value = res.list
      total.value = res.total
      page.value = 1
    } catch (e) {
      if (seq === requestSeq) error.value = (e as Error).message || '加载失败'
    } finally {
      if (seq === requestSeq) loading.value = false
    }
  }

  function reloadDebounced(): void {
    if (debounceTimer) clearTimeout(debounceTimer)
    debounceTimer = setTimeout(() => { reload() }, debounce)
  }

  function setType(next: string): void {
    if (type.value === next) return
    type.value = next
    reload()
  }

  function setKeyword(next: string): void {
    keyword.value = next
    reloadDebounced()
  }

  async function loadMore(): Promise<void> {
    if (loading.value || loadingMore.value || finished.value || error.value) return
    const seq = requestSeq
    loadingMore.value = true
    try {
      const res = await fetcher({ page: page.value + 1, size, keyword: keyword.value.trim(), type: type.value })
      if (seq !== requestSeq) return
      items.value = items.value.concat(res.list)
      total.value = res.total
      page.value += 1
    } catch (e) {
      if (seq === requestSeq) error.value = (e as Error).message || '加载更多失败'
    } finally {
      if (seq === requestSeq) loadingMore.value = false
    }
  }

  return {
    items,
    keyword,
    type,
    total,
    loading,
    loadingMore,
    error,
    finished,
    empty,
    reload,
    reloadDebounced,
    loadMore,
    setType,
    setKeyword,
  }
}
