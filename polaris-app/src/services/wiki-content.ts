/**
 * 知识正文渲染：把后端 ArticleVO.content 转成 uni-app <rich-text> 可安全渲染的 HTML。
 * - RICH_TEXT：白名单清洗，移除脚本/事件/危险协议，只留排版与安全图片。
 * - MARKDOWN：纯函数转 HTML（标题/列表/引用/表格/代码块/行内样式），再走同一清洗。
 * - PDF/EXCEL/PPT/WORD：正文无内联内容，展示附件信息（App 端不内嵌 iframe）。
 * 全部为纯函数，无 DOM 依赖，H5 / App(webview) 通用且可单测。
 */

/** 文件类内容类型：正文是附件，不是可内嵌 HTML */
export const WIKI_FILE_TYPES = ['PDF', 'EXCEL', 'PPT', 'WORD'] as const

export function isWikiFileType(contentType?: string): boolean {
  return !!contentType && (WIKI_FILE_TYPES as readonly string[]).includes(contentType)
}

/** 允许的标签；rich-text 支持的子集，其余标签退化为纯文本保留内容 */
const ALLOWED_TAGS = new Set([
  'p', 'div', 'span', 'br', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6',
  'strong', 'b', 'em', 'i', 'u', 's', 'small',
  'ul', 'ol', 'li', 'blockquote', 'pre', 'code', 'hr',
  'table', 'thead', 'tbody', 'tr', 'th', 'td',
  'a', 'img',
])

/** 标签属性白名单：只保留内联 style 与安全链接/图片源 */
const ALLOWED_ATTRS = new Set(['href', 'src', 'alt', 'style'])

function esc(s: string): string {
  return String(s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function safeUrl(value: string): boolean {
  return /^(https?:\/\/|\/)/i.test(value.trim())
}

/**
 * 富文本清洗：保留白名单标签与安全属性，剥离 script/style/iframe 与 on* 事件、
 * javascript: 协议。样式仅保留安全声明（去掉 url()/expression/position 等）。
 */
export function sanitizeWikiHtml(html: string): string {
  let out = String(html || '')
  // 整块移除危险区域（含内容）
  out = out.replace(/<(script|style|iframe|object|embed|form|svg|link|meta)\b[^>]*>[\s\S]*?<\/\1>/gi, '')
  out = out.replace(/<(script|style|iframe|object|embed|form|svg|link|meta)\b[^>]*\/?>/gi, '')
  out = out.replace(/<!--[\s\S]*?-->/g, '')

  // 逐个标签过滤
  out = out.replace(/<\/?([a-zA-Z][\w-]*)\b([^>]*)>/g, (whole, rawName: string, rawAttrs: string) => {
    const name = rawName.toLowerCase()
    if (!ALLOWED_TAGS.has(name)) return ''
    const isClose = whole.startsWith('</')
    if (isClose) return `</${name}>`

    const attrs: string[] = []
    // 属性名=值 或 裸属性
    const attrRe = /([:\w-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))|([:\w-]+)/g
    let m: RegExpExecArray | null
    while ((m = attrRe.exec(rawAttrs)) !== null) {
      const key = (m[1] || m[5] || '').toLowerCase()
      const value = m[2] ?? m[3] ?? m[4] ?? ''
      if (!ALLOWED_ATTRS.has(key)) continue
      if (key.startsWith('on')) continue
      if (key === 'style') {
        const safe = safeStyle(value)
        if (safe) attrs.push(`style="${esc(safe)}"`)
        continue
      }
      if ((key === 'href' || key === 'src') && !safeUrl(value)) continue
      if (key === 'src') attrs.push(`src="${esc(value)}" style="max-width:100%;"`)
      else if (key === 'href') attrs.push(`href="${esc(value)}"`)
      else attrs.push(`${key}="${esc(value)}"`)
    }
    const tail = name === 'img' || name === 'br' || name === 'hr' ? '/>' : '>'
    return `<${name}${attrs.length ? ' ' + attrs.join(' ') : ''}${tail}`
  })
  return out
}

/** 内联样式只放行安全声明，阻断 url()/expression/定位/行为类属性 */
function safeStyle(value: string): string {
  return String(value)
    .split(';')
    .map((s) => s.trim())
    .filter(Boolean)
    .filter((s) => !/(url\s*\(|expression|position\s*:|behavior|@import|-moz-binding)/i.test(s))
    .filter((s) => /^[a-z-]+\s*:/i.test(s))
    .join(';')
}

function inlineMd(s: string): string {
  return esc(s)
    .replace(/`([^`]+)`/g, '<code>$1</code>')
    .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
    .replace(/\*([^*]+)\*/g, '<em>$1</em>')
    .replace(/\[([^\]]+)\]\(([^)]+)\)/g, (_m, text: string, href: string) =>
      safeUrl(href) ? `<a href="${esc(href)}">${text}</a>` : text)
}

/** Markdown → HTML（与 PC KnowledgePreview.renderMarkdown 同口径的纯函数实现） */
export function renderWikiMarkdown(src: string): string {
  const lines = String(src || '').replace(/\r\n/g, '\n').split('\n')
  const out: string[] = []
  let i = 0
  let inCode = false
  let code: string[] = []
  let listType: 'ul' | 'ol' | '' = ''
  const closeList = () => { if (listType) { out.push(`</${listType}>`); listType = '' } }
  while (i < lines.length) {
    const line = lines[i]
    if (line.startsWith('```')) {
      if (inCode) { out.push(`<pre><code>${esc(code.join('\n'))}</code></pre>`); code = []; inCode = false }
      else { closeList(); inCode = true }
      i++; continue
    }
    if (inCode) { code.push(line); i++; continue }
    if (!line.trim()) { closeList(); i++; continue }
    const h = line.match(/^(#{1,4})\s+(.*)$/)
    if (h) { closeList(); const n = Math.min(h[1].length, 4); out.push(`<h${n}>${inlineMd(h[2])}</h${n}>`); i++; continue }
    if (/^---+$/.test(line.trim())) { closeList(); out.push('<hr/>'); i++; continue }
    if (line.startsWith('> ')) { closeList(); out.push(`<blockquote>${inlineMd(line.slice(2))}</blockquote>`); i++; continue }
    if (line.startsWith('|') && i + 1 < lines.length && /^\|[\s:|-]+\|$/.test(lines[i + 1])) {
      closeList()
      const head = line.slice(1, -1).split('|').map((c) => c.trim())
      i += 2
      const rows: string[][] = []
      while (i < lines.length && lines[i].startsWith('|')) {
        rows.push(lines[i].slice(1, -1).split('|').map((c) => c.trim()))
        i++
      }
      out.push(`<table><thead><tr>${head.map((c) => `<th>${inlineMd(c)}</th>`).join('')}</tr></thead><tbody>${rows.map((r) => `<tr>${r.map((c) => `<td>${inlineMd(c)}</td>`).join('')}</tr>`).join('')}</tbody></table>`)
      continue
    }
    const ul = line.match(/^[-*]\s+(.*)$/)
    const ol = line.match(/^\d+\.\s+(.*)$/)
    if (ul || ol) {
      const t = ul ? 'ul' : 'ol'
      if (listType !== t) { closeList(); out.push(`<${t}>`); listType = t }
      out.push(`<li>${inlineMd((ul || ol)![1])}</li>`)
      i++; continue
    }
    closeList()
    let para = line.trim()
    while (i + 1 < lines.length && lines[i + 1].trim() && !/^(#{1,4}\s|[-*]\s|\d+\.\s|>|```|\||---)/.test(lines[i + 1])) {
      para += ' ' + lines[++i].trim()
    }
    out.push(`<p>${inlineMd(para)}</p>`)
    i++
  }
  closeList()
  if (inCode && code.length) out.push(`<pre><code>${esc(code.join('\n'))}</code></pre>`)
  return out.join('')
}

/** 按内容类型产出可渲染 HTML：RICH_TEXT 直接清洗，MARKDOWN 转换后清洗，文件类返回空 */
export function wikiContentHtml(content: string | undefined, contentType: string | undefined): string {
  if (isWikiFileType(contentType)) return ''
  const raw = String(content || '')
  if (!raw) return ''
  return contentType === 'MARKDOWN'
    ? sanitizeWikiHtml(renderWikiMarkdown(raw))
    : sanitizeWikiHtml(raw)
}

/** 摘要兜底：去标签取纯文本，列表卡片展示用 */
export function wikiPlainText(summaryOrContent: string | undefined): string {
  return String(summaryOrContent || '')
    .replace(/<[^>]+>/g, ' ')
    .replace(/&nbsp;/gi, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}
