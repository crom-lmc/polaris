<script setup lang="ts">
/** AI 回答富文本渲染：围栏代码块 + 轻量语法高亮 + 行内代码/加粗，零第三方依赖。 */
import { computed } from 'vue'

const props = defineProps<{ content: string }>()

type Segment = { kind: 'text' | 'code'; lang: string; content: string }

const KEYWORDS: Record<string, string> = {
  java: 'abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try void volatile while true false null record var yield',
  python: 'and as assert async await break class continue def del elif else except False finally for from global if import in is lambda None nonlocal not or pass raise return True try while with yield match case',
  js: 'async await break case catch class const continue default delete do else export extends false finally for from function if import in instanceof let new null of return static super switch this throw true try typeof undefined var void while with yield interface type enum implements public private protected readonly any number string boolean',
  sql: 'SELECT FROM WHERE INSERT INTO UPDATE DELETE SET JOIN LEFT RIGHT INNER OUTER FULL ON GROUP BY ORDER HAVING LIMIT OFFSET AS AND OR NOT NULL IS IN LIKE BETWEEN EXISTS DISTINCT UNION ALL CREATE TABLE VIEW INDEX DROP ALTER ADD COLUMN PRIMARY KEY FOREIGN REFERENCES VALUES CASE WHEN THEN ELSE END COUNT SUM AVG MIN MAX',
  go: 'break case chan const continue default defer else fallthrough for func go goto if import interface map package range return select struct switch type var true false nil make new len cap append',
  sh: 'if then else elif fi for in do done while case esac function export local echo cd ls grep sed awk curl chmod sudo return exit set unset true false'
}

function escapeHtml(s: string): string {
  return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
}

function langOf(raw: string): string {
  const s = (raw || '').trim().toLowerCase()
  if (/^(java|jsp)$/.test(s)) return 'java'
  if (/^(py|python|python3)$/.test(s)) return 'python'
  if (/^(js|jsx|ts|tsx|javascript|typescript|vue)$/.test(s)) return 'js'
  if (/^(sql|mysql|postgres)$/.test(s)) return 'sql'
  if (s === 'go' || s === 'golang') return 'go'
  if (/^(sh|bash|shell|zsh)$/.test(s)) return 'sh'
  if (/^(json|html|css|xml|yaml|yml|markdown|md|text|txt)$/.test(s)) return s
  return 'auto'
}

function keywordSet(lang: string): Set<string> {
  if (lang === 'auto') {
    return new Set((KEYWORDS.java + ' ' + KEYWORDS.python + ' ' + KEYWORDS.js + ' ' + KEYWORDS.sql).split(' '))
  }
  return new Set((KEYWORDS[lang] || KEYWORDS.java).split(' '))
}

/** 单次扫描高亮，避免替换结果被二次匹配；输入必须是已转义文本。 */
function highlight(code: string, lang: string): string {
  const words = keywordSet(lang)
  const kwPattern = Array.from(words).sort((a, b) => b.length - a.length)
          .map(w => w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|')
  const comments = lang === 'sql'
          ? '(--[^\\n]*|\\/\\*[^\\n]*?\\*\\/)'
          : lang === 'python' || lang === 'sh'
                  ? '(#[^\\n]*)'
                  : lang === 'auto'
                          ? '(\\/\\/[^\\n]*|\\/\\*[\\s\\S]*?\\*\\/|#[^\\n]*)'
                          : '(\\/\\/[^\\n]*|\\/\\*[\\s\\S]*?\\*\\/)'
  const re = new RegExp(
          comments
          + '|("(?:\\\\.|[^"\\\\])*"|\'(?:\\\\.|[^\'\\\\])*\'|`(?:\\\\.|[^`\\\\])*`)'
          + '|(@[A-Za-z_][A-Za-z0-9_]*)'
          + '|\\b(' + kwPattern + ')\\b'
          + '|\\b(\\d+(?:\\.\\d+)?)\\b',
          'g'
  )
  return code.replace(re, (m, comment, str, anno, kw, num) => {
    if (comment) return '<span class="ai-tok-comment">' + m + '</span>'
    if (str) return '<span class="ai-tok-string">' + m + '</span>'
    if (anno) return '<span class="ai-tok-anno">' + m + '</span>'
    if (kw) return '<span class="ai-tok-kw">' + m + '</span>'
    if (num) return '<span class="ai-tok-num">' + m + '</span>'
    return m
  })
}

/** 普通文本里的行内代码、加粗、标题；所有内容先转义，不执行外部 HTML。 */
function formatText(raw: string): string {
  let s = escapeHtml(raw)
  s = s.replace(/`([^`\n]+)`/g, '<code class="ai-inline-code">$1</code>')
  s = s.replace(/\*\*([^*\n]+)\*\*/g, '<strong>$1</strong>')
  s = s.replace(/^(#{1,4})\s+([^\n]+)$/gm, '<div class="ai-md-heading">$2</div>')
  return s
}

const segments = computed<Segment[]>(() => {
  const src = props.content || ''
  const out: Segment[] = []
  const re = /```([A-Za-z0-9_+#.-]*)[ \t]*\r?\n([\s\S]*?)(?:\r?\n)?```/g
  let last = 0
  let m: RegExpExecArray | null
  while ((m = re.exec(src)) !== null) {
    if (m.index > last) out.push({ kind: 'text', lang: '', content: src.slice(last, m.index) })
    out.push({ kind: 'code', lang: langOf(m[1]), content: m[2].replace(/\r\n/g, '\n') })
    last = re.lastIndex
  }
  // 流式输出或缺少闭合围栏时，把剩余内容按代码块处理，避免泄漏 ``` 标记
  const rest = src.slice(last)
  const open = rest.match(/```([A-Za-z0-9_+#.-]*)[ \t]*\r?\n([\s\S]*)$/)
  if (open) {
    const idx = open.index ?? 0
    if (idx > 0) out.push({ kind: 'text', lang: '', content: rest.slice(0, idx) })
    out.push({ kind: 'code', lang: langOf(open[1]), content: open[2].replace(/\r\n/g, '\n') })
  } else if (rest) {
    out.push({ kind: 'text', lang: '', content: rest })
  }
  return out
})

function codeHtml(seg: Segment): string {
  return highlight(escapeHtml(seg.content), seg.lang)
}

function copyCode(seg: Segment): void {
  const btn = document.activeElement as HTMLElement | null
  navigator.clipboard?.writeText(seg.content).then(() => {
    if (btn) {
      const old = btn.textContent
      btn.textContent = '已复制'
      window.setTimeout(() => { btn.textContent = old }, 1400)
    }
  }).catch(() => {})
}
</script>

<template>
  <div class="ai-rich-text">
    <template v-for="(seg, i) in segments" :key="i">
      <div v-if="seg.kind === 'code'" class="ai-code-block">
        <div class="ai-code-bar">
          <span class="ai-code-lang">{{ seg.lang === 'auto' ? 'code' : seg.lang }}</span>
          <button type="button" class="ai-code-copy" @click="copyCode(seg)">复制</button>
        </div>
        <pre><code v-html="codeHtml(seg)" /></pre>
      </div>
      <div v-else class="ai-rich-paragraph" v-html="formatText(seg.content)" />
    </template>
  </div>
</template>

<style scoped>
/* 独立命名空间，避免与各应用全局 --code-bg（浅色 #f2f3f5 / 深色半透明白）混用导致浅底浅字 */
.ai-rich-text {
  --ai-code-bg: #f6f8fa;
  --ai-code-bar-bg: #eaeef2;
  --ai-code-bar-fg: #57606a;
  --ai-code-border: #d8dee4;
  --ai-code-fg: #24292f;
  --ai-code-kw: #cf222e;
  --ai-code-str: #0a3069;
  --ai-code-comment: #6e7781;
  --ai-code-num: #0550ae;
  --ai-code-anno: #8250df;
  --ai-code-inline-bg: rgba(47, 84, 235, .08);
  --ai-code-inline-fg: #0550ae;
  font-size: 13px; color: var(--text-base, #1f2329); line-height: 1.8;
}
:global(html[data-theme="dark"] .ai-rich-text) {
  --ai-code-bg: #161b22;
  --ai-code-bar-bg: #21262d;
  --ai-code-bar-fg: #8b949e;
  --ai-code-border: #30363d;
  --ai-code-fg: #e6edf3;
  --ai-code-kw: #ff7b72;
  --ai-code-str: #a5d6ff;
  --ai-code-comment: #8b949e;
  --ai-code-num: #79c0ff;
  --ai-code-anno: #d2a8ff;
  --ai-code-inline-bg: rgba(139, 148, 158, .16);
  --ai-code-inline-fg: #79c0ff;
}
.ai-rich-paragraph { white-space: pre-wrap; word-break: break-word; }
.ai-rich-paragraph :deep(.ai-md-heading) { font-weight: 600; font-size: 14px; margin: 4px 0; }
.ai-code-block {
  margin: 8px 0; border: 1px solid var(--ai-code-border); border-radius: 8px;
  overflow: hidden; background: var(--ai-code-bg); color: var(--ai-code-fg);
}
.ai-rich-paragraph :deep(.ai-inline-code),
.ai-code-block :deep(.ai-inline-code) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px; padding: 1px 4px; border-radius: 4px;
  background: var(--ai-code-inline-bg, rgba(47, 84, 235, .08));
  color: var(--ai-code-inline-fg, #0550ae);
}
.ai-code-bar {
  display: flex; align-items: center; justify-content: space-between;
  padding: 4px 10px; font-size: 11px; color: var(--ai-code-bar-fg);
  background: var(--ai-code-bar-bg); border-bottom: 1px solid var(--ai-code-border);
}
.ai-code-lang { text-transform: uppercase; letter-spacing: .04em; font-weight: 600; }
.ai-code-copy {
  border: none; background: transparent; color: inherit; cursor: pointer;
  font-size: 11px; padding: 2px 4px; border-radius: 4px;
}
.ai-code-copy:hover { color: var(--ai-code-inline-fg); background: var(--ai-code-inline-bg); }
.ai-code-block pre {
  margin: 0; padding: 10px 12px; overflow-x: auto;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px; line-height: 1.65; white-space: pre; tab-size: 4;
}
.ai-code-block :deep(.ai-tok-kw) { color: var(--ai-code-kw); font-weight: 600; }
.ai-code-block :deep(.ai-tok-string) { color: var(--ai-code-str); }
.ai-code-block :deep(.ai-tok-comment) { color: var(--ai-code-comment); font-style: italic; }
.ai-code-block :deep(.ai-tok-num) { color: var(--ai-code-num); }
.ai-code-block :deep(.ai-tok-anno) { color: var(--ai-code-anno); }
</style>
