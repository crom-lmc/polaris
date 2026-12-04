/** 服务台富文本展示清洗：不引入新依赖，按白名单保留常用排版标签与内联样式。 */
const ALLOWED_TAGS = new Set([
  'P', 'BR', 'DIV', 'SPAN', 'STRONG', 'B', 'EM', 'I', 'U', 'S', 'DEL',
  'H1', 'H2', 'H3', 'UL', 'OL', 'LI', 'BLOCKQUOTE', 'CODE', 'PRE',
  'A', 'TABLE', 'THEAD', 'TBODY', 'TR', 'TH', 'TD', 'IMG'
])
// 正文插图允许的相对直链前缀（service inline-upload 注册到 forum legacy 稳定路径）
const ALLOWED_IMG_PATH = /^\/api\/forum\/media\/file\//i
const ALLOWED_ATTR = new Set(['href', 'src', 'alt', 'title', 'target', 'rel', 'style'])
const DANGEROUS_STYLE = /expression|javascript|url\s*\(|@import/i

function cleanNode(node: Node): void {
  const children = Array.from(node.childNodes)
  children.forEach((child) => cleanNode(child))
  if (node.nodeType !== Node.ELEMENT_NODE) return
  const el = node as HTMLElement
  if (!ALLOWED_TAGS.has(el.tagName)) {
    el.replaceWith(...Array.from(el.childNodes))
    return
  }
  Array.from(el.attributes).forEach((attr) => {
    const name = attr.name.toLowerCase()
    const value = attr.value || ''
    if (!ALLOWED_ATTR.has(name) || name.startsWith('on') || DANGEROUS_STYLE.test(value)) {
      el.removeAttribute(attr.name)
      return
    }
    if (name === 'href' && /^\s*javascript:/i.test(value)) el.removeAttribute(attr.name)
    // src 仅允许：http(s)、data:image、以及服务台插图注册出的 forum 稳定别名路径。
    // 通用 "/" 相对路径不放行，避免把任意站内地址当图片源。
    if (name === 'src' && !/^(https?:|data:image\/)/i.test(value) && !ALLOWED_IMG_PATH.test(value)) {
      el.removeAttribute(attr.name)
    }
  })
  if (el.tagName === 'A' && el.getAttribute('href')) {
    el.setAttribute('target', '_blank')
    el.setAttribute('rel', 'noopener noreferrer')
  }
}

export function sanitizeRichText(value: string): string {
  if (!value) return ''
  const doc = new DOMParser().parseFromString(value, 'text/html')
  // 只清洗 body 的子节点：body 自身不在 ALLOWED_TAGS 内，若把它传给 cleanNode
  // 会被 el.replaceWith(children) 替换掉，导致 doc.body 变 null，下面读 innerHTML 抛错。
  Array.from(doc.body.childNodes).forEach((child) => cleanNode(child))
  return doc.body.innerHTML.trim()
}

function escapeHtml(value: string): string {
  return value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;').replace(/'/g, '&#39;')
}

export function legacyTextToHtml(value: string): string {
  return escapeHtml(value || '').replace(/\r\n?/g, '\n').replace(/\n/g, '<br>')
}

const RICH_TEXT_START = /^<(?:p|div|h[1-6]|ul|ol|li|blockquote|br|span|strong|b|em|i|u|s|a|table|pre|img)(?:\s[^>]*)?>/i

/** 富文本原样清洗展示；历史纯文本按换行转 <br>，不造富文本标签。 */
export function richTextDisplayHtml(value: string): string {
  const raw = String(value || '')
  if (!raw) return ''
  return RICH_TEXT_START.test(raw.trim()) ? sanitizeRichText(raw) : legacyTextToHtml(raw)
}

/** 发送前同样清洗一次，避免脚本类内容落库。 */
export function richTextForSave(value: string): string {
  return sanitizeRichText(String(value || ''))
}

/**
 * 富文本是否有可见内容（文字或插图）。提单未填问题描述时会存成 `<p></p>`/`<p><br></p>`，
 * 直接按字符串非空判断会在对话区生成一条空白的「发起人 · 问题描述」气泡。
 */
export function hasRichTextContent(value: string): boolean {
  const raw = String(value || '').trim()
  if (!raw) return false
  if (/<img\b/i.test(raw)) return true
  const doc = new DOMParser().parseFromString(raw, 'text/html')
  return Boolean(doc.body.textContent?.trim())
}

/**
 * 去掉富文本中的插图：工单「问题描述」只允许文字/排版，截图日志必须走独立附件字段；
 * 富文本插图只保留在处理记录（对话）里。
 */
export function stripRichTextImages(value: string): string {
  const raw = sanitizeRichText(String(value || ''))
  if (!raw || !/<img\b/i.test(raw)) return raw
  const doc = new DOMParser().parseFromString(raw, 'text/html')
  doc.querySelectorAll('img').forEach((img) => img.remove())
  return doc.body.innerHTML.trim()
}
