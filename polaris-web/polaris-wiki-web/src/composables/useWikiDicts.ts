import { computed, ref } from 'vue'
import { fetchPublicDict, type DictOption } from '@/api/wiki'

/** 字典由 settings 维护；接口不可用时保留与 SQL 种子一致的兜底，避免页面控件空白。 */
const FALLBACK: Record<string, DictOption[]> = {
  'wiki.article.category': [
    { value: 'GENERAL', label: '通用知识' },
    { value: 'POLICY', label: '制度规范' },
    { value: 'TECH', label: '技术文档' },
    { value: 'PRODUCT', label: '产品资料' },
    { value: 'MANUAL', label: '操作手册' },
    { value: 'PROCESS', label: '业务流程' },
    { value: 'PROJECT', label: '项目文档' },
    { value: 'TRAINING', label: '培训资料' },
    { value: 'MEETING', label: '会议纪要' },
    { value: 'FAQ', label: '常见问题' },
    { value: 'CASE', label: '案例复盘' },
    { value: 'REPORT', label: '月度报告' },
    { value: 'ANNUAL_REPORT', label: '年度报告' },
    { value: 'GOAL', label: '绩效目标' }
  ],
  'wiki.article.status': [
    { value: 'DRAFT', label: '草稿' },
    { value: 'PENDING', label: '审批中' },
    { value: 'PUBLISHED', label: '已发布' },
    { value: 'ARCHIVED', label: '已下线' }
  ],
  'wiki.article.visibility': [
    { value: 'PUBLIC', label: '公开知识' },
    { value: 'ORG', label: '本组织及下级' },
    { value: 'SPECIFIED', label: '指定组织' }
  ]
}

export const CONTENT_TYPES: DictOption[] = [
  { value: 'RICH_TEXT', label: '富文本' },
  { value: 'MARKDOWN', label: 'Markdown' },
  { value: 'PDF', label: 'PDF' },
  { value: 'EXCEL', label: 'Excel' },
  { value: 'PPT', label: 'PPT' },
  { value: 'WORD', label: 'Word' }
]

const cache = new Map<string, DictOption[]>()

function loadOne(typeCode: string): Promise<DictOption[]> {
  const cached = cache.get(typeCode)
  if (cached) return Promise.resolve(cached)
  return fetchPublicDict(typeCode)
    .then((rows) => {
      const list = rows && rows.length ? rows : (FALLBACK[typeCode] || [])
      cache.set(typeCode, list)
      return list
    })
    .catch(() => {
      const list = FALLBACK[typeCode] || []
      cache.set(typeCode, list)
      return list
    })
}

export function useWikiDicts() {
  const categories = ref<DictOption[]>(FALLBACK['wiki.article.category'])
  const statuses = ref<DictOption[]>(FALLBACK['wiki.article.status'])
  const visibilities = ref<DictOption[]>(FALLBACK['wiki.article.visibility'])

  async function load() {
    const [c, s, v] = await Promise.all([
      loadOne('wiki.article.category'),
      loadOne('wiki.article.status'),
      loadOne('wiki.article.visibility')
    ])
    categories.value = c
    statuses.value = s
    visibilities.value = v
  }

  const statusMap = computed(() => new Map(statuses.value.map((o) => [o.value, o.label])))
  const categoryMap = computed(() => new Map(categories.value.map((o) => [o.value, o.label])))
  const visibilityMap = computed(() => new Map(visibilities.value.map((o) => [o.value, o.label])))

  const statusText = (value?: string) => (value && statusMap.value.get(value)) || value || '-'
  const categoryText = (value?: string) => (value && categoryMap.value.get(value)) || value || '-'
  const visibilityText = (value?: string) => (value && visibilityMap.value.get(value)) || value || '-'
  const contentTypeText = (value?: string) =>
    CONTENT_TYPES.find((o) => o.value === value)?.label || value || '-'

  return {
    categories, statuses, visibilities, load,
    statusText, categoryText, visibilityText, contentTypeText
  }
}
