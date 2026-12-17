import { describe, it, expect } from 'vitest'
import { sanitizeRichText, richTextHasContent, richTextDisplayHtml } from '@/services/rich-text'

describe('服务工单富文本清洗', () => {
  it('保留白名单排版标签与文字', () => {
    const html = '<p>电脑<strong>频繁蓝屏</strong></p><ul><li>现象</li><li>期望</li></ul>'
    expect(sanitizeRichText(html)).toBe(html)
  })

  it('移除脚本/样式/事件属性/javascript 链接，防存储型 XSS', () => {
    const dirty = '<script>alert(1)</script><p onclick="x()">正文<a href="javascript:alert(1)">链接</a></p>'
    const clean = sanitizeRichText(dirty)
    expect(clean).not.toContain('<script')
    expect(clean).not.toContain('onclick')
    expect(clean).not.toContain('javascript:')
    expect(clean).toContain('正文')
  })

  it('img 只放行 http(s) 与 data:image', () => {
    expect(sanitizeRichText('<img src="https://x.com/a.png" onerror="x()" />')).toContain('src="https://x.com/a.png"')
    expect(sanitizeRichText('<img src="data:image/png;base64,AAA" />')).toContain('src="data:image/png;base64,AAA"')
    expect(sanitizeRichText('<img src="javascript:alert(1)" />')).not.toContain('src=')
  })

  it('非白名单标签被去掉但保留其文字', () => {
    expect(sanitizeRichText('<table><tr><td>表格文字</td></tr></table>')).toBe('表格文字')
  })

  it('空标签与空白视为无内容，文字或插图视为有内容', () => {
    expect(richTextHasContent('')).toBe(false)
    expect(richTextHasContent('<p></p>')).toBe(false)
    expect(richTextHasContent('<p><br></p>')).toBe(false)
    expect(richTextHasContent('<p>&nbsp;</p>')).toBe(false)
    expect(richTextHasContent('<p>蓝屏</p>')).toBe(true)
    expect(richTextHasContent('<p><img src="https://x.com/a.png" /></p>')).toBe(true)
  })

  it('展示 HTML 走同一套白名单清洗', () => {
    expect(richTextDisplayHtml('<p style="color:red">正文</p>')).toBe('<p>正文</p>')
  })
})
