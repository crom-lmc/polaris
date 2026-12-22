/**
 * 功能页上下文：把需要后端字典的表单选项/过滤器在挂载时加载好。
 *
 * - 只处理标记了 api:true 的功能；其余功能直接用 features.ts 的静态表。
 * - 选项 value 用后端编码，确保提交给 DTO 的字段值与 PC 端一致。
 * - 加载失败时保留静态兜底选项，不阻断页面渲染（提交时后端仍会校验）。
 */
import { ref, type Ref } from 'vue'
import type { FeatureDef, FeatureFilter, SelectOption } from './features'
import {
  loadExpenseProfile,
  loadExpenseTypes,
  loadLeaveTypes,
  loadServiceCatalog,
  fetchMyEmployeeProfile,
  type CurrentEmployeeProfile,
  type DictOption,
  type ExpenseProfile,
  type ServiceCatalog,
} from './business-api'

export interface FeatureContext {
  /** 字段 key -> 动态选项（覆盖静态 options） */
  options: Record<string, SelectOption[]>
  /** 动态过滤器（覆盖静态 filters） */
  filters: FeatureFilter[] | null
  /** 报销提交所需的服务端反查身份 */
  expenseProfile: ExpenseProfile | null
  /** 服务工单提交所需的目录 */
  serviceCatalog: ServiceCatalog | null
  /** 当前登录人档案：给申请人/申请部门等只读字段自动带出 */
  myProfile: CurrentEmployeeProfile | null
  loading: Ref<boolean>
  error: Ref<string>
}

function toOptions(dict: DictOption[]): SelectOption[] {
  return dict.map((d) => ({ value: String(d.value), label: d.label }))
}

/**
 * 加载功能上下文。组件在 onMounted 调用并把结果合并进本地 feature 副本。
 * 任何字典加载失败都不抛错（保留静态兜底），只记录 error 供提交时提示。
 */
export function useFeatureContext(feature: FeatureDef): FeatureContext {
  const ctx: FeatureContext = {
    options: {},
    filters: null,
    expenseProfile: null,
    serviceCatalog: null,
    myProfile: null,
    loading: ref(true),
    error: ref(''),
  }
  if (!feature.api) {
    ctx.loading.value = false
    return ctx
  }
  return ctx
}

/** 真正发起加载（异步），由组件 onMounted 调用并 await。 */
export async function loadFeatureContext(feature: FeatureDef, ctx: FeatureContext): Promise<void> {
  if (!feature.api) { ctx.loading.value = false; return }
  ctx.loading.value = true
  ctx.error.value = ''
  const tasks: Array<Promise<void>> = []

  if (feature.dynamicFilters === 'leaveTypes' || feature.fields.some((f) => f.dynamic === 'leaveTypes')) {
    tasks.push(loadLeaveTypes().then((d) => {
      ctx.options.leaveType = toOptions(d)
      ctx.filters = [{ value: '', label: '全部' }, ...toOptions(d)]
    }))
  }
  if (feature.dynamicFilters === 'expenseTypes' || feature.fields.some((f) => f.dynamic === 'expenseTypes')) {
    tasks.push(loadExpenseTypes().then((d) => {
      ctx.options.expenseType = toOptions(d)
      ctx.filters = [{ value: '', label: '全部' }, ...toOptions(d)]
    }))
    tasks.push(loadExpenseProfile().then((p) => { ctx.expenseProfile = p }).catch(() => { /* 提交时再校验 */ }))
  }
  if (feature.dynamicFilters === 'serviceCategories' || feature.fields.some((f) => f.dynamic === 'serviceItems')) {
    tasks.push(loadServiceCatalog().then((c) => {
      ctx.serviceCatalog = c
      // 分类 value 为编码(IT/AD/HR)、label 为中文，与后端字典及 PC 端 CATEGORY_CODE 一致
      ctx.options.serviceCategory = c.categories.map((i) => ({ value: i.value, label: i.label }))
      ctx.options.itemCode = c.items.map((i) => ({ value: i.value, label: i.label }))
      ctx.filters = [{ value: '', label: '全部' }, ...c.categories.map((i) => ({ value: i.value, label: i.label }))]
    }))
  }
  // 存在自动带出字段（申请人/申请部门）或需校验员工状态（如转正仅试用期可发起）时加载当前登录人档案
  // 失败时不阻断表单：状态校验交给后端兜底，避免误拦可发起的员工
  if (feature.fields.some((f) => f.autoFrom) || feature.probationOnly) {
    tasks.push(fetchMyEmployeeProfile().then((p) => { ctx.myProfile = p }).catch(() => { /* 提交时后端按身份兜底 */ }))
  }

  const results = await Promise.allSettled(tasks)
  const failed = results.find((r) => r.status === 'rejected')
  if (failed && failed.status === 'rejected') {
    const reason = failed.reason as Error | undefined
    ctx.error.value = reason?.message || '字典加载失败'
  }
  ctx.loading.value = false
}
