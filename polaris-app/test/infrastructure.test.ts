import { describe, it, expect, vi } from 'vitest'
import { generateVerifier, challengeS256, generateState, sha256 } from '@/auth/pkce'
import { buildPasswordLoginPayload, buildEmailLoginPayload } from '@/auth/auth'
import {
  decodeJwtClaims,
  makePair,
  tokenStore,
  type TokenPair,
} from '@/auth/token-store'
import { formBody, withQuery } from '@/core/network/http'
import { shouldRetry } from '@/core/network/api-client'
import {
  getLastDeepLink,
  handleDeepLink,
  parseDeepLink,
  register,
  unregister,
  trustedHosts,
} from '@/core/deeplink/router'
import { verifyPin } from '@/core/security/certificate-pinner'
import {
  filterVisibleGroups,
  fromAllowedCodes,
  isAppVisible,
  setAppVisibility,
} from '@/core/authz/app-access'
import { fetchWorkList, feedToWorkItem, messageToWorkItem, markMessageRead, workFilters } from '@/services/worklist'
import type { PageParams } from '@/shared/use-paged-list'
import { config, parseCertPins, resolveAssetUrl } from '@/config'
import { getAboutDoc, ABOUT_DOC_TYPES } from '@/services/about-docs'

function jwt(payload: Record<string, unknown>): string {
  const encode = (value: string) =>
    btoa(value).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
  return `${encode(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))}.${encode(JSON.stringify(payload))}.sig`
}

function pairWith(expiresAt: number): TokenPair {
  return {
    accessToken: 'token',
    refreshToken: 'refresh',
    tokenType: 'Bearer',
    expiresIn: 3600,
    expiresAt,
  }
}

describe('PKCE / S256', () => {
  it('code_verifier 是 URL 安全的 43 字符 Base64', () => {
    const v = generateVerifier()
    expect(v).toHaveLength(43)
    expect(v).toMatch(/^[A-Za-z0-9\-_]+$/)
  })

  it('S256 challenge 与 verifier 对应且稳定', () => {
    const v = 'abcdefghijklmnopqrstuvwxyz0123456789-_1234567'
    const c = challengeS256(v)
    expect(c).toHaveLength(43)
    expect(c).toMatch(/^[A-Za-z0-9\-_]+$/)
    expect(challengeS256(v)).toBe(c)
    expect(c).not.toBe(v)
  })

  it('S256 匹配 RFC 7636 官方向量', () => {
    const verifier = 'dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk'
    const expected = 'E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM'
    expect(challengeS256(verifier)).toBe(expected)
  })

  it('无 TextEncoder 的 App 引擎下也能算出 S256 challenge', () => {
    const verifier = 'dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk'
    const original = globalThis.TextEncoder
    // 模拟雷电/App 端 JS 引擎缺少 TextEncoder
    vi.stubGlobal('TextEncoder', undefined)
    try {
      expect(challengeS256(verifier)).toBe('E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM')
    } finally {
      vi.stubGlobal('TextEncoder', original)
    }
  })

  it('SHA-256 已知向量正确（abc）', () => {
    const hex = Array.from(sha256(new TextEncoder().encode('abc')))
      .map((b) => b.toString(16).padStart(2, '0')).join('')
    expect(hex).toBe('ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad')
  })

  it('state 每次不同且 URL 安全', () => {
    const a = generateState()
    const b = generateState()
    expect(a).not.toBe(b)
    expect(a).toMatch(/^[A-Za-z0-9\-_]+$/)
  })
})

describe('App 直连登录请求体', () => {
  it('账号密码登录透传 clientType=app 与认证域 appCode，用户名去空白', () => {
    const payload = buildPasswordLoginPayload('  zhangsan  ', 'p@ss')
    expect(payload).toEqual({
      username: 'zhangsan',
      password: 'p@ss',
      appCode: config.authAppCode,
      clientType: 'app',
    })
    expect(payload.appCode).toBe('polaris-app')
  })

  it('邮箱登录透传 clientType=app，邮箱与验证码去空白', () => {
    const payload = buildEmailLoginPayload('  a@b.com ', ' 123456 ')
    expect(payload).toEqual({ email: 'a@b.com', code: '123456', clientType: 'app' })
  })
})

describe('令牌声明与有效期', () => {
  it('解析 JWT payload 中的 app/ct/sid 声明', () => {
    const claims = decodeJwtClaims(jwt({ app: 'ehr', ct: 'app', sid: 'session-1', sub: 'user-1' }))
    expect(claims?.app).toBe('ehr')
    expect(claims?.ct).toBe('app')
    expect(claims?.sid).toBe('session-1')
    expect(claims?.sub).toBe('user-1')
  })

  it('非法令牌返回 null', () => {
    expect(decodeJwtClaims('not-a-jwt')).toBeNull()
    expect(decodeJwtClaims('')).toBeNull()
  })

  it('缺失或非法 expiresAt 按过期处理', () => {
    expect(tokenStore.isExpired(null)).toBe(true)
    expect(tokenStore.isExpired(pairWith(Date.now() + 60_000))).toBe(false)
    expect(tokenStore.isExpired(pairWith(Number.NaN))).toBe(true)
    expect(makePair({ access_token: 'a', expires_in: '0' }).expiresAt).toBe(0)
  })
})

describe('深链解析与路由', () => {
  it('polaris://open/<app>/<path> 解析出 app/path/参数', () => {
    const r = parseDeepLink('polaris://open/ehr/approval/detail?id=123')
    expect(r).not.toBeNull()
    expect(r!.app).toBe('ehr')
    expect(r!.path).toBe('/approval/detail')
    expect(r!.params.id).toBe('123')
  })

  it('oauth 回跳被忽略（不当作业务路由）', () => {
    expect(parseDeepLink('polaris://oauth/callback?code=abc')).toBeNull()
  })

  it('其他 scheme 被忽略', () => {
    expect(parseDeepLink('weixin://dl/business/?x=1')).toBeNull()
  })

  it('HTTPS 受信 host 可解析，未受信 host 被忽略', () => {
    const host = trustedHosts()[0]
    const r = parseDeepLink(`https://${host}/open/ehr/leave/detail?id=9`)
    expect(r?.app).toBe('ehr')
    expect(r?.params.id).toBe('9')
    expect(parseDeepLink('https://evil.example/open/ehr/x')).toBeNull()
  })

  it('无 new URL / URLSearchParams 的 App 引擎下仍能解析深链', () => {
    const origUrl = globalThis.URL
    const origParams = globalThis.URLSearchParams
    vi.stubGlobal('URL', undefined)
    vi.stubGlobal('URLSearchParams', undefined)
    try {
      const r = parseDeepLink('polaris://open/debug/ping?source=emulator&ts=123')
      expect(r?.app).toBe('debug')
      expect(r?.path).toBe('/ping')
      expect(r?.params.source).toBe('emulator')
      expect(r?.params.ts).toBe('123')
      expect(trustedHosts()[0]).toBeTruthy()
    } finally {
      vi.stubGlobal('URL', origUrl)
      vi.stubGlobal('URLSearchParams', origParams)
    }
  })

  it('缺 app 段的深链被忽略', () => {
    expect(parseDeepLink('polaris://open/')).toBeNull()
  })

  it('注册前缀后命中路由并记录最近深链', () => {
    let hit = ''
    register('debug/ping', (route) => { hit = `${route.app}${route.path}` })
    const raw = 'polaris://open/debug/ping?source=test'
    expect(handleDeepLink(raw)).toBe(true)
    expect(hit).toBe('debug/ping')
    expect(getLastDeepLink()?.params.source).toBe('test')
    unregister('debug/ping')
    expect(handleDeepLink(raw)).toBe(false)
  })
})

describe('网络与请求编码', () => {
  it('GET 对 408/429/5xx/网络错误重试，401 不重试', () => {
    expect(shouldRetry(0)).toBe(true)
    expect(shouldRetry(408)).toBe(true)
    expect(shouldRetry(429)).toBe(true)
    expect(shouldRetry(503)).toBe(true)
    expect(shouldRetry(401)).toBe(false)
    expect(shouldRetry(200)).toBe(false)
  })

  it('query 与 form 参数正确编码', () => {
    expect(withQuery('/authorize', { a: '1 2', b: undefined })).toBe('/authorize?a=1%202')
    expect(formBody({ code: 'a+b', scope: 'openid profile' })).toBe('code=a%2Bb&scope=openid%20profile')
  })
})

describe('站内资源地址解析（App 头像等 <image> 场景）', () => {
  it('相对 API 路径补网关域名，绝对地址与本地资源保持原样', () => {
    expect(resolveAssetUrl('/api/file/legacy/avatar/abc.png')).toBe(`${config.apiBase}/api/file/legacy/avatar/abc.png`)
    expect(resolveAssetUrl('api/file/legacy/avatar/abc.png')).toBe(`${config.apiBase}/api/file/legacy/avatar/abc.png`)
    expect(resolveAssetUrl('https://cdn.example.com/a.png')).toBe('https://cdn.example.com/a.png')
    expect(resolveAssetUrl('//cdn.example.com/a.png')).toBe('https://cdn.example.com/a.png')
    expect(resolveAssetUrl('/static/avatars/avatar-1.png')).toBe('/static/avatars/avatar-1.png')
    expect(resolveAssetUrl('data:image/png;base64,xxx')).toBe('data:image/png;base64,xxx')
    expect(resolveAssetUrl('')).toBe('')
  })
})

describe('证书锁定配置解析', () => {
  it('解析 host=fp1,fp2;host2=fp3', () => {
    const pins = parseCertPins('api.a.com=fp1,fp2;api.b.com=fp3')
    expect(pins['api.a.com']).toEqual(['fp1', 'fp2'])
    expect(pins['api.b.com']).toEqual(['fp3'])
  })

  it('空字符串返回空 map', () => {
    expect(parseCertPins('')).toEqual({})
  })

  it('未配置的 host 放行，已配置 host 比对指纹', () => {
    config.certPins['pin.test'] = ['fp1', 'fp2']
    expect(verifyPin('pin.test', 'fp1')).toBe(true)
    expect(verifyPin('pin.test', 'fp3')).toBe(false)
    expect(verifyPin('other.test', 'anything')).toBe(true)
    delete config.certPins['pin.test']
  })
})

describe('应用可见性（权限预留，仅作用于应用 tab）', () => {
  const sample = [
    { name: 'EHR', apps: [{ code: 'leave' }, { code: 'overtime' }] },
    { name: '财务', apps: [{ code: 'expense' }] },
  ]

  it('默认全放行：所有应用可见，分组不变', () => {
    setAppVisibility(null)
    expect(isAppVisible('leave')).toBe(true)
    expect(isAppVisible('anything')).toBe(true)
    expect(filterVisibleGroups(sample).map((g) => g.apps.length)).toEqual([2, 1])
  })

  it('注入允许列表：隐藏无权限应用', () => {
    setAppVisibility(fromAllowedCodes(['leave', 'expense']))
    expect(isAppVisible('leave')).toBe(true)
    expect(isAppVisible('overtime')).toBe(false)
    const result = filterVisibleGroups(sample)
    expect(result[0].apps.map((a) => a.code)).toEqual(['leave'])
    expect(result[1].apps.map((a) => a.code)).toEqual(['expense'])
    setAppVisibility(null)
  })

  it('分组内应用全部隐藏时整组移除，且不修改原数据', () => {
    setAppVisibility(fromAllowedCodes(['expense']))
    const result = filterVisibleGroups(sample)
    expect(result.map((g) => g.name)).toEqual(['财务'])
    expect(sample[0].apps).toHaveLength(2)
    setAppVisibility(null)
  })

  it('空/未下发的允许列表按全放行处理，避免误隐藏', () => {
    setAppVisibility(fromAllowedCodes([]))
    expect(isAppVisible('leave')).toBe(true)
    setAppVisibility(fromAllowedCodes(undefined))
    expect(isAppVisible('leave')).toBe(true)
    setAppVisibility(null)
  })

  it('权限开关默认关闭', () => {
    expect(config.appAccessEnabled).toBe(false)
  })
})

describe('通用分页列表数据服务（消息/待办/审批）', () => {
  const q = (over: Partial<PageParams> = {}): PageParams => ({
    page: 1, size: 10, keyword: '', type: '', ...over,
  })

  it('分页：第一页条数正确、total 稳定、第二页不重复', async () => {
    const p1 = await fetchWorkList('todo', q())
    const p2 = await fetchWorkList('todo', q({ page: 2 }))
    expect(p1.list).toHaveLength(10)
    expect(p1.total).toBeGreaterThan(10)
    expect(p2.list).toHaveLength(10)
    expect(p2.list[0].id).not.toBe(p1.list[0].id)
  })

  it('末页之后返回空列表', async () => {
    const total = (await fetchWorkList('message', q())).total
    const beyond = await fetchWorkList('message', q({ page: Math.ceil(total / 10) + 1 }))
    expect(beyond.list).toHaveLength(0)
    expect(beyond.total).toBe(total)
  })

  it('类型过滤：只返回该类型', async () => {
    const res = await fetchWorkList('todo', q({ type: 'leave' }))
    expect(res.list.length).toBeGreaterThan(0)
    expect(res.list.every((r) => r.category === 'leave')).toBe(true)
  })

  it('关键字搜索：命中标题或摘要，不区分大小写', async () => {
    const res = await fetchWorkList('todo', q({ keyword: '报销' }))
    expect(res.list.length).toBeGreaterThan(0)
    expect(res.list.every((r) => r.title.indexOf('报销') >= 0 || r.summary.indexOf('报销') >= 0)).toBe(true)
    expect((await fetchWorkList('todo', q({ keyword: 'NOT_EXIST_XYZ' }))).total).toBe(0)
  })

  it('类型与关键字可叠加', async () => {
    const res = await fetchWorkList('todo', q({ type: 'leave', keyword: '申请' }))
    expect(res.list.every((r) => r.category === 'leave' && r.title.indexOf('申请') >= 0)).toBe(true)
  })

  it('消息与待办共用完整类型过滤，审批保留独立过滤器', () => {
    const allTypes = ['system', 'approval', 'remind', 'leave', 'overtime', 'expense', 'other']
    expect(workFilters.message.map((f) => f.value).filter(Boolean)).toEqual(allTypes)
    expect(workFilters.todo.map((f) => f.value).filter(Boolean)).toEqual(allTypes)
    expect(workFilters.approval.some((f) => f.value === 'pending')).toBe(true)
  })

  it('两个 tab 按任一共用类型过滤均有结果', async () => {
    for (const kind of ['message', 'todo'] as const) {
      for (const type of ['leave', 'system', 'expense']) {
        const res = await fetchWorkList(kind, q({ type }))
        expect(res.list.length).toBeGreaterThan(0)
        expect(res.list.every((r) => r.category === type)).toBe(true)
      }
    }
  })

  it('消息中心待办 feed 映射：module 作分类、未读按 readAt、详情链接不混入摘要', () => {
    const row = feedToWorkItem({
      id: '2132668986852704257', kind: 1,
      title: '待办：薪资核算单 PAY-202611-9632',
      content: '薪资核算单已保存，申请人：wanghaoran。请及时处理好。详情：https://polaris-ehr.laimengchao.site/payroll?no=PAY-202611-9632',
      bizType: 'ehr.todo.payroll', bizNo: 'PAY-202611-9632', applicantName: 'wanghaoran',
      module: '人事中心', createdAt: '2026-12-15T10:48:04', readAt: null,
    })
    expect(row).toMatchObject({
      id: '2132668986852704257', kind: 'todo', category: '人事中心', categoryName: '人事中心',
      status: '待处理', unread: true, time: '2026-12-15 10:48',
    })
    expect(row.summary).not.toContain('https://')
    expect(row.summary).toContain('薪资核算单已保存')
    const read = feedToWorkItem({ id: '2', kind: 1, module: '合同平台', readAt: '2026-12-13T01:44:25', createdAt: '2026-12-13T01:42:48', title: '待办：合同' })
    expect(read).toMatchObject({ category: '合同平台', status: '已读', unread: false })
  })

  it('消息中心消息 feed 映射：按业务归一分类、未读按 readAt、摘要去详情链接', () => {
    const alarm = messageToWorkItem({
      id: '2132741291658248193', kind: 2,
      title: '调度任务报警：吊销名单同步',
      content: '任务「吊销名单同步」触发报警。', module: '调度中心',
      createdAt: '2026-12-15T15:35:23', readAt: '2026-12-16T09:44:49',
    })
    expect(alarm).toMatchObject({
      kind: 'message', category: 'system', categoryName: '调度中心',
      status: '已读', unread: false, time: '2026-12-15 15:35',
    })

    const approval = messageToWorkItem({
      id: '2', kind: 2, title: '审批结果通知', content: '您的请假已通过。详情：https://example.com/a',
      module: '审批中心', createdAt: '2026-12-14T10:20:00',
    })
    expect(approval).toMatchObject({ category: 'approval', categoryName: '审批中心', unread: true, status: '未读' })
    expect(approval.summary).not.toContain('https://')
    expect(approval.summary).toContain('您的请假已通过')

    const payroll = messageToWorkItem({ id: '3', kind: 2, title: '发薪完成：PAY-1', module: '人事中心' })
    expect(payroll.category).toBe('expense')
  })

  it('消息标记已读后列表即时反映：未读消失、状态改为已读', async () => {
    const before = await fetchWorkList('message', q())
    const target = before.list.find((r) => r.unread)
    expect(target).toBeDefined()
    markMessageRead(target!.id)
    const after = await fetchWorkList('message', q())
    const updated = after.list.find((r) => r.id === target!.id)
    expect(updated?.unread).toBe(false)
    expect(updated?.status).toBe('已读')
    // 再次标记幂等，不影响其他消息
    markMessageRead(target!.id)
    const again = await fetchWorkList('message', q())
    expect(again.list.find((r) => r.id === target!.id)?.unread).toBe(false)
  })
})

describe('关于页文档内容', () => {
  it('四类文档均有标题且长文本按段落拆分', () => {
    expect(ABOUT_DOC_TYPES).toEqual(['release', 'terms', 'privacy', 'copyright'])
    for (const type of ABOUT_DOC_TYPES) {
      const doc = getAboutDoc(type, '1.0.0')
      expect(doc).not.toBeNull()
      expect(doc!.title).toBeTruthy()
      // 服务协议 / 隐私政策属于长文本，必须拆成多段
      expect(doc!.paragraphs.length).toBeGreaterThanOrEqual(5)
      expect(doc!.paragraphs.some((p) => !!p.heading)).toBe(true)
      expect(doc!.paragraphs.some((p) => !!p.text)).toBe(true)
    }
  })

  it('版本说明注入运行时版本号，未知类型返回 null', () => {
    const release = getAboutDoc('release', '2.3.4')!
    expect(release.paragraphs.some((p) => (p.heading || '').includes('2.3.4'))).toBe(true)
    expect(getAboutDoc('unknown', '1.0.0')).toBeNull()
  })
})
