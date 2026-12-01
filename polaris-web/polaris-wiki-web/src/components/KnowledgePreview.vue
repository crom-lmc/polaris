<script setup lang="ts">
/**
 * 知识正文预览：富文本/Markdown 使用服务端正文快照；PDF/Excel/PPT/Word 使用
 * 后端 FileApi.sign 签发的临时 URL 直接内嵌预览，不伪造任何正文内容。
 */
import { computed } from 'vue'
import type { ArticleVO } from '@/api/wiki'
import { CONTENT_TYPES } from '@/composables/useWikiDicts'

const props = defineProps<{ row: ArticleVO }>()

const FILE_TYPES = ['PDF', 'EXCEL', 'PPT', 'WORD']
const kindText = computed(() => CONTENT_TYPES.find((o) => o.value === props.row.contentType)?.label || props.row.contentType)
const isFile = computed(() => FILE_TYPES.includes(props.row.contentType))
const attachment = computed(() => (props.row.attachments || []).find((a) => !!a.url) || null)
const previewUrl = computed(() => attachment.value?.url || '')

const BLOCKED_TAGS = new Set(['script', 'style', 'iframe', 'object', 'embed', 'link', 'meta', 'form', 'input', 'button'])
const ALLOWED_ATTRS = new Set(['href', 'src', 'alt', 'title', 'colspan', 'rowspan', 'class', 'target', 'rel'])

function sanitize(html: string): string {
  if (!html) return ''
  const doc = new DOMParser().parseFromString(html, 'text/html')
  const walk = (parent: Element) => {
    for (const child of Array.from(parent.children)) {
      if (BLOCKED_TAGS.has(child.tagName.toLowerCase())) {
        child.remove()
        continue
      }
      for (const attr of Array.from(child.attributes)) {
        const name = attr.name.toLowerCase()
        const value = attr.value.trim()
        const unsafeUrl = (name === 'href' || name === 'src') &&
          !/^(https?:\/\/|\/|#|data:image\/(png|jpe?g|gif|webp);base64,)/i.test(value)
        if (name.startsWith('on') || !ALLOWED_ATTRS.has(name) || unsafeUrl) child.removeAttribute(attr.name)
      }
      walk(child)
    }
  }
  walk(doc.body)
  return doc.body.innerHTML
}

function esc(s: string): string {
  return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}
function inlineMd(s: string): string {
  return esc(s)
    .replace(/`([^`]+)`/g, '<code>$1</code>')
    .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
    .replace(/\[([^\]]+)\]\(([^)]+)\)/g, '<a href="$2" target="_blank" rel="noopener">$1</a>')
}
function renderMarkdown(src: string): string {
  const lines = (src || '').split('\n')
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
    const h = line.match(/^(#{1,3})\s+(.*)$/)
    if (h) { closeList(); out.push(`<h${h[1].length}>${inlineMd(h[2])}</h${h[1].length}>`); i++; continue }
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
    let para = line
    while (i + 1 < lines.length && lines[i + 1].trim() && !/^(#{1,3}\s|[-*]\s|\d+\.\s|>|```|\||---)/.test(lines[i + 1])) {
      para += ' ' + lines[++i].trim()
    }
    out.push(`<p>${inlineMd(para)}</p>`)
    i++
  }
  closeList()
  if (inCode && code.length) out.push(`<pre><code>${esc(code.join('\n'))}</code></pre>`)
  return out.join('')
}

const richHtml = computed(() => sanitize(props.row.content || ''))
const mdHtml = computed(() => sanitize(renderMarkdown(props.row.content || '')))
</script>

<template>
  <div class="kb-preview">
    <div class="kb-preview-bar">
      <span class="kb-preview-kind">{{ kindText }}预览</span>
      <span class="kb-preview-file">{{ attachment?.name || `${row.title}.${row.contentType}` }}</span>
      <a v-if="isFile && previewUrl" :href="previewUrl" target="_blank" rel="noopener" class="kb-preview-open">在新窗口打开</a>
    </div>

    <div v-if="row.contentType === 'RICH_TEXT'" class="kb-preview-body kb-rich-body" v-html="richHtml" />
    <div v-else-if="row.contentType === 'MARKDOWN'" class="kb-preview-body kb-md-body" v-html="mdHtml" />
    <div v-else-if="isFile && previewUrl" class="kb-preview-body kb-file-stage">
      <iframe :src="previewUrl" class="kb-file-frame" :title="`${row.title} 预览`" frameborder="0" />
    </div>
    <div v-else class="kb-preview-body kb-file-empty">
      <a-empty description="暂无可预览的正文或附件" />
    </div>
  </div>
</template>

<style scoped>
.kb-preview { flex: 1 1 auto; min-height: 0; display: flex; flex-direction: column; border: 1px solid var(--border-subtle, #e5e6eb); border-radius: 6px; overflow: hidden; background: var(--panel-bg, #fff); }
.kb-preview-bar { flex: 0 0 auto; display: flex; align-items: center; gap: 10px; padding: 7px 10px; background: var(--bg-page); border-bottom: 1px solid var(--border-subtle, #e5e6eb); font-size: 12px; }
.kb-preview-kind { padding: 1px 6px; border-radius: 3px; background: rgba(47, 84, 235, 0.14); color: var(--primary, #2f54eb); font-weight: 600; }
.kb-preview-file { flex: 1 1 auto; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--muted, #8a9099); }
.kb-preview-open { flex: 0 0 auto; }
.kb-preview-body { flex: 1 1 auto; min-height: 0; overflow: auto; font-size: 13px; line-height: 1.75; color: var(--text-base, #1f2329); }
.kb-rich-body, .kb-md-body { padding: 16px 20px; }
.kb-rich-body :deep(h1), .kb-md-body :deep(h1) { margin: 0 0 12px; font-size: 18px; font-weight: 600; }
.kb-rich-body :deep(h2), .kb-md-body :deep(h2) { margin: 16px 0 8px; font-size: 15px; font-weight: 600; }
.kb-rich-body :deep(h3), .kb-md-body :deep(h3) { margin: 12px 0 6px; font-size: 14px; font-weight: 600; }
.kb-rich-body :deep(p), .kb-md-body :deep(p) { margin: 6px 0; }
.kb-rich-body :deep(ul), .kb-rich-body :deep(ol), .kb-md-body :deep(ul), .kb-md-body :deep(ol) { padding-left: 22px; margin: 6px 0; }
.kb-rich-body :deep(table), .kb-md-body :deep(table) { width: 100%; border-collapse: collapse; margin: 10px 0; font-size: 12px; }
.kb-rich-body :deep(th), .kb-rich-body :deep(td), .kb-md-body :deep(th), .kb-md-body :deep(td) { border: 1px solid var(--border-subtle, #e5e6eb); padding: 5px 8px; text-align: left; }
.kb-rich-body :deep(th), .kb-md-body :deep(th) { background: var(--bg-page); font-weight: 600; }
.kb-md-body :deep(blockquote) { margin: 10px 0; padding: 6px 10px; border-left: 3px solid var(--primary, #2f54eb); background: rgba(47, 84, 235, 0.08); }
.kb-md-body :deep(code) { padding: 1px 4px; border-radius: 3px; background: var(--bg-page); font-family: ui-monospace, Consolas, monospace; font-size: 12px; }
.kb-md-body :deep(pre) { padding: 10px 12px; border-radius: 4px; background: var(--bg-page); overflow: auto; }
.kb-md-body :deep(pre code) { padding: 0; background: none; }
/* 正文模板套版生成的成品文档结构（收入证明 / 会议纪要等） */
.kb-rich-body :deep(.doc-paper) { max-width: 720px; margin: 0 auto; padding: 8px 4px 24px; }
.kb-rich-body :deep(.doc-title) { text-align: center; font-size: 26px; font-weight: 700; letter-spacing: 4px; margin: 24px 0 36px; }
.kb-rich-body :deep(.doc-banner) {
  display: flex; align-items: center; justify-content: space-between; gap: 16px;
  min-height: 118px; padding: 20px 24px; margin: 0 0 20px; border-radius: 10px;
  background: linear-gradient(120deg, #eef3ff 0%, #dce9ff 100%);
}
.kb-rich-body :deep(.doc-banner-title) { font-size: 22px; font-weight: 700; color: #1f2329; }
.kb-rich-body :deep(.doc-banner-badge) { font-size: 44px; line-height: 1; opacity: .85; }
.kb-rich-body :deep(.doc-card) {
  border: 1px solid var(--border-subtle, #e5e6eb); border-left: 3px solid var(--primary, #2f54eb);
  border-radius: 8px; padding: 12px 16px; margin: 0 0 22px; background: var(--panel-bg, #fff);
}
.kb-rich-body :deep(.doc-kv) { margin: 3px 0; font-size: 13px; line-height: 1.9; }
.kb-rich-body :deep(.doc-k) { display: inline-block; min-width: 52px; color: var(--muted, #8a9099); }
.kb-rich-body :deep(.doc-v) { color: var(--primary, #2f54eb); }
.kb-rich-body :deep(.doc-section) {
  margin: 22px 0 10px; font-size: 15px; font-weight: 700; color: var(--primary, #2f54eb);
  padding-left: 8px; border-left: 4px solid var(--primary, #2f54eb);
}
.kb-rich-body :deep(.doc-text) { margin: 8px 0; text-indent: 2em; }
.kb-rich-body :deep(.doc-note) { margin: 18px 0; padding: 10px 12px; border-radius: 6px; background: var(--bg-page); color: var(--text-secondary, #4e5969); }
.kb-rich-body :deep(.doc-blank) { display: inline-block; min-width: 90px; border-bottom: 1px solid var(--text-base, #1f2329); text-align: center; }
.kb-rich-body :deep(.doc-sign) { margin: 30px 0 6px; text-align: right; }
.kb-rich-body :deep(.doc-date) { margin: 6px 0; text-align: right; }
.kb-rich-body :deep(.doc-paper ol) { padding-left: 24px; margin: 8px 0; }
.kb-rich-body :deep(.doc-paper li) { margin: 4px 0; }
.kb-file-stage { display: flex; padding: 0; background: var(--bg-page); }
.kb-file-frame { width: 100%; height: 100%; border: 0; background: #fff; }
.kb-file-empty { display: flex; align-items: center; justify-content: center; }
</style>
