import { computed, ref } from 'vue'
import dayjs from 'dayjs'

export type CreatedRange = [string, string] | null

/** 含今天的最近 7 个自然日，与全平台查询类日期范围口径一致 */
export function defaultCreatedRange(): [string, string] {
  const today = dayjs()
  return [today.subtract(6, 'day').format('YYYY-MM-DD'), today.format('YYYY-MM-DD')]
}

/**
 * 列表创建时间范围：默认最近一周，用户清空后传空参数查全部。
 * 返回的字符串参数是 YYYY-MM-DD，后端按 [from 00:00:00, to+1 00:00:00) 过滤 created_at。
 */
export function useCreatedRange() {
  const createdRange = ref<CreatedRange>(defaultCreatedRange())
  const createdParams = computed(() => ({
    from: createdRange.value?.[0] || undefined,
    to: createdRange.value?.[1] || undefined
  }))
  function resetCreatedRange() { createdRange.value = defaultCreatedRange() }
  return { createdRange, createdParams, resetCreatedRange }
}
