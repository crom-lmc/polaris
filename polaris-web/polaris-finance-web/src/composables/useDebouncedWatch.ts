import { onScopeDispose, watch, type WatchSource } from 'vue'

/** 关键字等高频筛选的防抖监听：避免每敲一个字就打一次后端查询。 */
export function useDebouncedWatch<T>(source: WatchSource<T>, callback: () => void, delay = 300) {
  let timer: ReturnType<typeof setTimeout> | undefined
  const stop = watch(source, () => {
    if (timer) clearTimeout(timer)
    timer = setTimeout(callback, delay)
  })
  onScopeDispose(() => {
    if (timer) clearTimeout(timer)
    stop()
  })
}
