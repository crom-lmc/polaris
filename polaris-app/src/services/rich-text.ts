/**
 * 服务工单「问题描述」富文本工具。
 *
 * 与后端 ServiceHtmlSanitizer 白名单一致：p/br/strong/b/em/i/u/s/span/div/
 * ul/ol/li/blockquote/code/pre/h1-h6/img/a，img 只放行 http(s) 与 data:image。
 * 两端各自清洗一次：editor 输出落库前清洗（防存储型 XSS），展示前清洗
 * （uni-app <rich-text> 只渲染安全节点）。
 */

const ALLOWED_TAGS = new Set([
  'p', 'br', 'strong', 'b', 'em', 'i', 'u', 's', 'span', 'div',
  'ul', 'ol', 'li', 'blockquote', 'code', 'pre',
  'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'img', 'a',
])

function escapeAttr(v: string): string {
  return v.replace(/&/g, '&amp;').replace(/"/g, '&quot;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
}

function safeUrl(url: string, allowDataImage: boolean): boolean {
  const lower = String(url || '').trim().replace(/\s+/g, '').toLowerCase()
  if (/^(https?:\/\/|\/)/.test(lower)) return true
  return allowDataImage && lower.startsWith('data:image/')
}

/** 取标签属性中的 src / href 值 */
function attrValue(attrs: string, name: string): string {
  const m = attrs.match(new RegExp(`\\b${name}\\s*=\\s*("([^"]*)"|'([^']*)'|([^\\s>]+))`, 'i'))
  if (!m) return ''
  return String(m[2] ?? m[3] ?? m[4] ?? '').trim()
}

function safeAttrs(tag: string, attrs: string): string {
  if (!attrs) return ''
  if (tag === 'img') {
    const src = attrValue(attrs, 'src')
    return safeUrl(src, true) ? ` src="${escapeAttr(src)}"` : ''
  }
  if (tag === 'a') {
    const href = attrValue(attrs, 'href')
    return safeUrl(href, false) ? ` href="${escapeAttr(href)}"` : ''
  }
  return ''
}

/**
 * 富文本清洗：移除脚本/样式/注释与非白名单标签，只保留 img.src 与 a.href，
 * 与后端落库口径一致。editor 输出与展示前都调用。
 */
export function sanitizeRichText(value: string | null | undefined): string {
  let html = String(value || '')
  if (!html) return ''
  html = html.replace(/<script\b[^>]*>[\s\S]*?<\/script\s*>/gi, '')
  html = html.replace(/<style\b[^>]*>[\s\S]*?<\/style\s*>/gi, '')
  html = html.replace(/<!--[\s\S]*?-->/g, '')
  return html.replace(/<(\/?)([a-z0-9]+)([^>]*)>/gi, (full, slash: string, rawTag: string, attrs: string) => {
    const tag = rawTag.toLowerCase()
    if (!ALLOWED_TAGS.has(tag)) return ''
    if (slash) return `</${tag}>`
    return `<${tag}${safeAttrs(tag, attrs || '')}>`
  }).trim()
}

/**
 * 富文本是否有可见内容：纯空标签（<p></p>/<p><br></p>）视为空，
 * 含文字或插图视为有内容。用于必填校验，避免 editor 初始空壳被当成已填。
 */
export function richTextHasContent(value?: string | null): boolean {
  const raw = String(value || '').trim()
  if (!raw) return false
  if (/<img\b/i.test(raw)) return true
  const text = raw
    .replace(/<[^>]+>/g, '')
    .replace(/&nbsp;/gi, ' ')
    .trim()
  return Boolean(text)
}

/**
 * 富文本 → uni-app <rich-text> 可渲染的安全 HTML：
 * 仅保留白名单排版标签与 http(s)/data:image 图片，去掉所有属性（含 class/style/on*）。
 */
export function richTextDisplayHtml(value: string | null | undefined): string {
  return sanitizeRichText(value)
}
