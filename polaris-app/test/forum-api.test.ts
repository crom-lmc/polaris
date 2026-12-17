import { describe, it, expect, vi } from 'vitest'
import {
  forumPlainText, forumAssetUrl, forumContentHtml, forumTime, forumFileSize,
  forumBoardName, forumChildNames, forumChildOptions, forumMergeColumnTag, forumMatchColumnTag, FORUM_APP_CODE,
  type BoardVO,
} from '@/services/forum-api'

vi.mock('@/core/network/api-client', () => ({ apiRequest: vi.fn() }))

describe('社区论坛展示纯函数', () => {
  it('appCode 与后端 forum 应用编码一致', () => {
    expect(FORUM_APP_CODE).toBe('forum')
  })

  it('富文本转纯文本：去标签、解实体、压缩空白', () => {
    expect(forumPlainText('<p>你好 <strong>世界</strong></p>')).toBe('你好 世界')
    expect(forumPlainText('<p>a&nbsp;&amp;&nbsp;b</p>')).toBe('a & b')
    expect(forumPlainText(null)).toBe('')
  })

  it('相对图片路径拼网关域名，绝对地址原样保留', () => {
    expect(forumAssetUrl('/api/forum/media/file/123.jpg')).toContain('/api/forum/media/file/123.jpg')
    expect(forumAssetUrl('https://cdn.example.com/a.png')).toBe('https://cdn.example.com/a.png')
    expect(forumAssetUrl('')).toBe('')
  })

  it('正文富文本清洗后把站内图片 src 换成绝对地址', () => {
    const html = forumContentHtml('<p>正文<img src="/api/forum/media/file/9.png"/></p><script>alert(1)</script>')
    expect(html).not.toContain('<script')
    expect(html).toContain('src="http')
    expect(html).toContain('/api/forum/media/file/9.png')
  })

  it('时间截取到分钟', () => {
    expect(forumTime('2026-12-17T09:35:12')).toBe('12-17 09:35')
    expect(forumTime('')).toBe('')
  })

  it('文件大小按 B/KB/MB 分档', () => {
    expect(forumFileSize(512)).toBe('512 B')
    expect(forumFileSize(2048)).toBe('2.0 KB')
    expect(forumFileSize(2 * 1024 * 1024)).toBe('2.0 MB')
    expect(forumFileSize(undefined)).toBe('0 B')
  })

  it('版块名支持树形查找', () => {
    const boards: BoardVO[] = [
      { key: 'tech', name: '技术', description: '', count: 0, color: '#000' },
      { key: 'hr', name: '人力', description: '', count: 0, color: '#000', children: [
        { key: 'recruit', name: '招聘', description: '', count: 0, color: '#000' },
      ] },
    ]
    expect(forumBoardName(boards, 'tech')).toBe('技术')
    expect(forumBoardName(boards, 'recruit')).toBe('招聘')
    expect(forumBoardName(boards, '')).toBe('全部')
    expect(forumBoardName(boards, 'unknown')).toBe('unknown')
  })

  it('取一级版块下的二级栏目名', () => {
    const boards: BoardVO[] = [
      { key: 'hr', name: '人力', description: '', count: 0, color: '#000', children: [
        { key: 'recruit', name: '招聘', description: '', count: 0, color: '#000' },
        { key: 'welfare', name: '福利', description: '', count: 0, color: '#000' },
      ] },
      { key: 'tech', name: '技术', description: '', count: 0, color: '#000' },
    ]
    expect(forumChildNames(boards, 'hr')).toEqual(['招聘', '福利'])
    expect(forumChildNames(boards, 'tech')).toEqual([])
    expect(forumChildNames(boards, 'none')).toEqual([])
  })

  it('二级栏目选项：全部时汇总所有一级版块并补齐 parentKey', () => {
    const boards: BoardVO[] = [
      { key: 'hr', name: '人力', description: '', count: 0, color: '#000', children: [
        { key: 'p1', name: '招聘', description: '', count: 0, color: '#000' },
        { key: 'p2', name: '福利', description: '', count: 0, color: '#000', parentKey: 'hr' },
      ] },
      { key: 'tech', name: '技术', description: '', count: 0, color: '#000', children: [
        { key: 'p3', name: '架构', description: '', count: 0, color: '#000' },
      ] },
    ]
    expect(forumChildOptions(boards).map((c) => [c.name, c.parentKey])).toEqual([
      ['招聘', 'hr'], ['福利', 'hr'], ['架构', 'tech'],
    ])
    expect(forumChildOptions(boards, 'tech').map((c) => c.name)).toEqual(['架构'])
    expect(forumChildOptions(boards, 'none')).toEqual([])
  })

  it('二级栏目名合入标签：去重并最多 5 个', () => {
    expect(forumMergeColumnTag(['经验', '分享'], '招聘')).toEqual(['招聘', '经验', '分享'])
    expect(forumMergeColumnTag(['招聘', '经验'], '招聘')).toEqual(['招聘', '经验']) // 去重
    expect(forumMergeColumnTag([], '')).toEqual([])
    expect(forumMergeColumnTag(['a', 'b', 'c', 'd', 'e'], 'f')).toEqual(['f', 'a', 'b', 'c', 'd']) // 截断到 5
  })

  it('草稿恢复从标签反查二级栏目并剔除', () => {
    expect(forumMatchColumnTag(['招聘', '经验', '分享'], ['招聘', '福利']))
      .toEqual({ columnTag: '招聘', tags: ['经验', '分享'] })
    expect(forumMatchColumnTag(['经验', '分享'], ['招聘', '福利']))
      .toEqual({ columnTag: '', tags: ['经验', '分享'] })
  })
})
