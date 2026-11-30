import { computed, ref } from 'vue'
import dayjs from 'dayjs'

export type CreatedRange = [string, string] | null

/** 含今天的近一个月（同日回溯一个月），财务/合同模块查询默认口径 */
export function defaultCreatedRange(): [string, string] {
  const today = dayjs()
  return [today.subtract(1, 'month').format('YYYY-MM-DD'), today.format('YYYY-MM-DD')]
}

/**
 * 列表创建时间范围：默认近一个月，用户清空后传空参数查全部。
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
