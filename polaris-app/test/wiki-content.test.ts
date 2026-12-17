import { describe, it, expect } from 'vitest'
import {
  sanitizeWikiHtml, renderWikiMarkdown, wikiContentHtml, wikiPlainText,
  isWikiFileType, WIKI_FILE_TYPES,
} from '@/services/wiki-content'

describe('知识正文渲染', () => {
  it('富文本清洗：保留排版与安全图片，剥离脚本/事件/危险协议', () => {
    const html = '<p onclick="alert(1)">正文<script>alert(2)</script>' +
      '<img src="https://cdn.example.com/a.png" onerror="x"/>' +
      '<a href="javascript:alert(3)">链接</a>' +
      '<iframe src="https://evil.com"></iframe></p>'
    const out = sanitizeWikiHtml(html)
    expect(out).toContain('正文')
    expect(out).toContain('https://cdn.example.com/a.png')
    expect(out).not.toMatch(/<script|onclick|onerror|alert|javascript:|<iframe/i)
    // 危险链接的 href 被剥离，但锚点文本保留
    expect(out).toContain('>链接</a>')
  })

  it('富文本清洗：内联样式只保留安全声明', () => {
    const out = sanitizeWikiHtml('<p style="color:red;background:url(javascript:x);position:fixed">OK</p>')
    expect(out).toContain('color:red')
    expect(out).not.toMatch(/url\(|position/i)
  })

  it('Markdown 转 HTML：标题/列表/引用/代码块/表格', () => {
    const md = '# 标题\n\n普通段落 **加粗** 与 `代码`。\n\n- 甲\n- 乙\n\n> 引用\n\n| 列A | 列B |\n| --- | --- |\n| 1 | 2 |\n\n```\ncode <b>\n```'
    const out = renderWikiMarkdown(md)
    expect(out).toContain('<h1>标题</h1>')
    expect(out).toContain('<strong>加粗</strong>')
    expect(out).toContain('<code>代码</code>')
    expect(out).toContain('<li>甲</li>')
    expect(out).toContain('<blockquote>引用</blockquote>')
    expect(out).toContain('<table>')
    expect(out).toContain('<pre><code>code &lt;b&gt;</code></pre>')
  })

  it('Markdown 链接：只放行 http(s) 链接', () => {
    const out = renderWikiMarkdown('[安全](https://a.com) 与 [危险](javascript:x)')
    expect(out).toContain('<a href="https://a.com">安全</a>')
    expect(out).not.toContain('javascript:')
    expect(out).toContain('危险')
  })

  it('按内容类型分派：RICH_TEXT 直接清洗，MARKDOWN 转换后清洗，文件类返回空', () => {
    expect(wikiContentHtml('<p>富文本</p>', 'RICH_TEXT')).toContain('富文本')
    expect(wikiContentHtml('# 标题', 'MARKDOWN')).toContain('<h1>标题</h1>')
    expect(wikiContentHtml('anything', 'PDF')).toBe('')
    expect(wikiContentHtml('', 'RICH_TEXT')).toBe('')
  })

  it('文件类型判定与摘要纯文本', () => {
    for (const t of WIKI_FILE_TYPES) expect(isWikiFileType(t)).toBe(true)
    expect(isWikiFileType('RICH_TEXT')).toBe(false)
    expect(isWikiFileType(undefined)).toBe(false)
    expect(wikiPlainText('<p>摘要 <b>内容</b></p>')).toBe('摘要 内容')
  })
})
