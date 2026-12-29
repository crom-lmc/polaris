/**
 * AI 草稿与原业务表单之间的数据传递。
 * 悬浮助手可能在 polaris-ai / 各业务应用域名下，跨子域 localStorage 不共享，
 * 因此用 URL 查询参数携带压缩后的字段值；目标页读取后立即从地址栏移除，避免刷新重复回填。
 */
export interface DraftOptionItem {
  label: string
  value: string
}

export interface DraftFieldLike {
  label: string
  fieldKey?: string
  type?: string
  value?: string
  options?: string[]
  optionsSource?: string
  optionItems?: DraftOptionItem[]
  required?: boolean
  note?: string
}

export interface AiDraftPayload {
  key: string
  fields: Record<string, string>
  recordId?: string
}

/** 应用中文名 → 线上入口域名（用于通用核对表单自动落在正确的 SSO 应用下） */
export const APP_ORIGINS: Record<string, string> = {
  EHR: 'https://polaris-ehr.laimengchao.site',
  财务中心: 'https://polaris-finance.laimengchao.site',
  合同平台: 'https://polaris-contract.laimengchao.site',
  资产中心: 'https://polaris-asset.laimengchao.site',
  会议管理: 'https://poraris-meeting.laimengchao.site',
  服务台: 'https://polaris-service.laimengchao.site',
  知识库: 'https://polaris-kb.laimengchao.site',
  知识库中心: 'https://polaris-wiki.laimengchao.site'
}

/** 按原业务表单字段名整理用户核对后的草稿值 */
export function buildDraftPayload(
  key: string,
  fields: DraftFieldLike[],
  values: Record<string, string>,
  recordId?: string
): AiDraftPayload {
  const out: Record<string, string> = {}
  for (const f of fields) {
    const fieldKey = f.fieldKey || f.label
    const raw = values[f.label] ?? f.value ?? ''
    if (raw !== '' && raw != null) out[fieldKey] = String(raw)
  }
  return recordId ? { key, fields: out, recordId } : { key, fields: out }
}

/** 通用核对表单入口：每个应用挂载一次引导后，新单据无需再写任何页面代码 */
export function genericFormRoute(tplKey: string, app: string, payload: AiDraftPayload): string {
  const origin = APP_ORIGINS[app] || window.location.origin
  const url = new URL('/', origin)
  url.searchParams.set('aiForm', tplKey)
  url.searchParams.set('aiDraft', JSON.stringify(payload))
  return url.toString()
}

/** 只在新标签页打开地址，绝不跳转当前页签。
 * 注意：带 noopener 的 window.open 在 Chromium 中返回 null，不能用返回值判断是否被拦截，
 * 否则会误触发当前页跳转。这里用同步 <a target="_blank" rel="noopener noreferrer"> 点击，
 * 保持用户手势、不依赖返回值，被拦截时也只影响新标签，不影响当前页。 */
export function openInNewTab(url: string): void {
  const a = document.createElement('a')
  a.href = url
  a.target = '_blank'
  a.rel = 'noopener noreferrer'
  a.style.display = 'none'
  document.body.appendChild(a)
  a.click()
  a.remove()
}

/** 在新标签页打开原业务应用表单，并带上字段值 */
export function goToBusinessForm(route: string, payload: AiDraftPayload): void {
  if (!route) return
  const url = new URL(route, window.location.origin)
  url.searchParams.set('aiDraft', JSON.stringify(payload))
  openInNewTab(url.toString())
}

/** 业务表单页读取并清除 AI 草稿参数 */
export function consumeAiDraft(expectedKey?: string): AiDraftPayload | null {
  const url = new URL(window.location.href)
  const raw = url.searchParams.get('aiDraft')
  if (!raw) return null
  url.searchParams.delete('aiDraft')
  window.history.replaceState(null, '', url.toString())
  try {
    const parsed = JSON.parse(raw) as AiDraftPayload
    if (!parsed || typeof parsed.fields !== 'object' || !parsed.fields) return null
    if (expectedKey && parsed.key && parsed.key !== expectedKey) return null
    return parsed
  } catch {
    return null
  }
}
