/**
 * 移动端矢量图标：统一白色线性 SVG，配彩色圆角底使用。
 * 以 data URI 内联，不依赖图片资源与网络请求，H5 / App(webview) 均可渲染。
 * 图标按功能语义设计：请假=日历、加班=时钟、工资=钞票、通讯录=通讯簿……
 */
const wrap = (body: string, strokeWidth = 2): string =>
  '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="24" height="24" ' +
  `fill="none" stroke="#ffffff" stroke-width="${strokeWidth}" stroke-linecap="round" stroke-linejoin="round">` +
  body + '</svg>'

/** 每个功能编码对应一份图标 body（24x24 线性描边） */
const ICON_BODIES: Record<string, string> = {
  // 工作台功能
  leave: wrap('<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M8 3v4M16 3v4M3 10h18"/><path d="m9 15 2 2 4-4"/>'),
  overtime: wrap('<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.5 2"/>'),
  // 转正申请：工牌 + 对勾，表达"转为正式员工、身份确认"
  regularize: wrap(
    '<path d="M9 5V3h6v2"/><rect x="3" y="5" width="18" height="15" rx="2"/>' +
    '<circle cx="9" cy="11" r="2"/><path d="M6 16c.4-1.7 1.4-2.6 3-2.6s2.6.9 3 2.6"/>' +
    '<path d="m14.5 13 1.8 1.8 3.5-3.6"/>',
    2,
  ),
  // 离职申请：门 + 向外箭头，表达"离职离开"，与转正形成进出对照
  resign: wrap(
    '<path d="M3 21V5a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v16"/><path d="M2 21h20"/>' +
    '<path d="M11 12h9"/><path d="m17 9 3 3-3 3"/>',
    2,
  ),
  punch: wrap('<path d="M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 0 1 16 0z"/><path d="m9 10 2 2 4-4"/>'),
  attendance: wrap('<rect x="4" y="3" width="16" height="18" rx="2"/><path d="M8 3v4M16 3v4M4 9h16"/><path d="M8 13h8M8 17h5"/>'),
  payslip: wrap('<rect x="2" y="6" width="20" height="12" rx="2"/><circle cx="12" cy="12" r="2.5"/><path d="M6 12h.01M18 12h.01"/>'),
  contacts: wrap('<rect x="4" y="3" width="16" height="18" rx="2"/><circle cx="12" cy="9" r="2.5"/><path d="M8.5 16c.5-2 1.8-3 3.5-3s3 1 3.5 3"/>'),
  expense: wrap('<path d="M5 3h14v18l-2.5-1.5L14 21l-2-1.5L10 21l-2.5-1.5L5 21z"/><path d="M9 8h6M9 12h6"/>'),
  booking: wrap('<rect x="2" y="6" width="14" height="12" rx="2"/><path d="m18 10 4-3v10l-4-3z"/>'),
  // 我的预约：日历 + 勾选，表达已预定的个人日程
  'my-booking': wrap('<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/><path d="m9 15 2 2 4-4"/>'),
  asset: wrap('<path d="m12 3 9 5-9 5-9-5 9-5z"/><path d="M3 8v8l9 5 9-5V8"/><path d="M12 13v8"/>'),
  // 领用归还：库门 + 一进一出双向箭头，表达"领出/归还"的出入库语义
  'asset-use': wrap(
    '<path d="M4 20V6a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v14" stroke-width="2"/>' +
    '<path d="M3 4h18" stroke-width="2"/>' +
    '<path d="M7 10h9" stroke-width="2"/>' +
    '<path d="m13.5 7.5 2.5 2.5-2.5 2.5" stroke-width="2"/>' +
    '<path d="M17 15H8" stroke-width="2"/>' +
    '<path d="m10.5 12.5L8 15l2.5 2.5" stroke-width="2"/>',
    2,
  ),
  // 调拨管理：两个部门建筑 + 单向调拨箭头，方向一眼可辨
  'asset-transfer': wrap(
    '<rect x="2" y="10" width="7" height="10" rx="1" stroke-width="2"/>' +
    '<path d="M4 10V6h3v4" stroke-width="2"/>' +
    '<rect x="15" y="10" width="7" height="10" rx="1" stroke-width="2"/>' +
    '<path d="M17 10V6h3v4" stroke-width="2"/>' +
    '<path d="M10 14h4" stroke-width="2"/>' +
    '<path d="m12 11.5 2.5 2.5L12 16.5" stroke-width="2"/>',
    2,
  ),
  ticket: wrap('<path d="M4 5h16v4a2 2 0 0 0 0 4v4H4v-4a2 2 0 0 0 0-4z"/><path d="M12 5v2M12 11v2M12 17v2"/>'),
  faq: wrap('<path d="M4 5.5A2.5 2.5 0 0 1 6.5 3H19v16H6.5A2.5 2.5 0 0 0 4 21.5z"/><path d="M4 18.5A2.5 2.5 0 0 1 6.5 16H19"/><path d="M8 7h7M8 11h5"/>'),
  // 知识浏览：展开的书本 + 放大镜，表达检索知识
  'wiki-browse': wrap(
    '<path d="M12 6.5C10 5 7.5 4.5 4 5v13c3.5-.5 6 0 8 1.5 2-1.5 4.5-2 8-1.5V5c-3.5-.5-6 0-8 1.5z"/>' +
    '<path d="M12 6.5v13"/>' +
    '<circle cx="18.5" cy="16.5" r="2.5"/><path d="m20.2 18.2 1.6 1.6"/>',
  ),
  // 我的收藏：书签 + 星标，表达已收藏的知识
  'wiki-favorite': wrap(
    '<path d="M6 3h12v18l-6-4-6 4z"/>' +
    '<path d="m12 7 1.3 2.6 2.9.4-2.1 2 .5 2.9-2.6-1.4-2.6 1.4.5-2.9-2.1-2 2.9-.4z"/>',
  ),
  // 我的页菜单
  scan: wrap('<path d="M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3"/><path d="M4 12h16"/>'),
  profile: wrap('<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-6 8-6s8 2 8 6"/>'),
  password: wrap('<rect x="4" y="10" width="16" height="11" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/><path d="M12 14v3"/>'),
  // 生物锁：指纹弧线
  biometric: wrap('<path d="M12 4a8 8 0 0 0-8 8v3M20 12a8 8 0 0 0-4-6.9M4 20v-2a2 2 0 0 1 4 0v1M10 20v-4a2 2 0 0 1 4 0v4M16 20v-3a2 2 0 0 1 4 0v3"/><path d="M8 11a4 4 0 0 1 8 0v1"/>'),
  cache: wrap('<path d="M4 7h16M9 7V4h6v3M6 7l1 14h10l1-14"/><path d="M10 11v6M14 11v6"/>'),
  about: wrap('<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>'),
  // 主题模式：明暗对比圆（左明右暗），表达浅色/深色/跟随系统的主题设置
  theme: wrap(
    '<circle cx="12" cy="12" r="9" stroke-width="2"/>' +
    '<path d="M12 3a9 9 0 0 0 0 18z" fill="#fff" stroke="none"/>',
    2,
  ),
  logout: wrap('<path d="M10 4H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h5"/><path d="M14 8l4 4-4 4M18 12H9"/>'),
  // 搜索 / 工作台布局：与工作台紧凑宫格共用线性语言
  search: wrap('<circle cx="11" cy="11" r="7"/><path d="m16 16 4.5 4.5"/>'),
  layout: wrap('<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>'),
  // 工作台布局选择器：实心圆角块，去掉描边方框的右侧/底部边角线
  classic:
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="24" height="24" fill="#fff">' +
    '<rect x="3" y="4" width="18" height="6.5" rx="2"/>' +
    '<rect x="3" y="13.5" width="18" height="6.5" rx="2"/>' +
    '</svg>',
  compact:
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="24" height="24" fill="#fff">' +
    '<rect x="3" y="3" width="8" height="8" rx="2"/>' +
    '<rect x="13" y="3" width="8" height="8" rx="2"/>' +
    '<rect x="3" y="13" width="8" height="8" rx="2"/>' +
    '<rect x="13" y="13" width="8" height="8" rx="2"/>' +
    '</svg>',
  // 常用应用：星形
  star: wrap('<path d="m12 3 2.7 5.5 6 .9-4.4 4.2 1.1 6-5.4-2.9-5.4 2.9 1.1-6L3.3 9.4l6-.9z"/>'),
  // 消息通知设置：铃铛，表达提醒开关
  notice: wrap(
    '<path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9z"/>' +
    '<path d="M10 21h4"/>',
    2,
  ),
  // 转签配置：两人之间带箭头的交接，表达审批权转交
  delegate: wrap(
    '<circle cx="6" cy="8" r="2.5"/><path d="M2.5 19c0-2.5 1.6-4 3.5-4s3.5 1.5 3.5 4"/>' +
    '<circle cx="18" cy="8" r="2.5"/><path d="M14.5 19c0-2.5 1.6-4 3.5-4s3.5 1.5 3.5 4"/>' +
    '<path d="M9 11h6m0 0-2-2m2 2-2 2"/>',
    2,
  ),
  // 常用审批语：对话气泡 + 对勾，表达预设意见
  opinion: wrap(
    '<path d="M4 5h13a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H9l-4 3v-3H4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z"/>' +
    '<path d="m7 10 2 2 4-4"/>',
    2,
  ),
  // 社区论坛：两个对话气泡重叠，表达交流讨论
  forum: wrap(
    '<path d="M4 5h11a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H9l-4 3v-3a2 2 0 0 1-1-2V7a2 2 0 0 1 2-2z"/>' +
    '<path d="M8 9h7M8 12h5"/>',
    2,
  ),
  // 论坛底部导航：三个统一线性图标（社区/消息/我的），配 currentColor 跟随主题与选中态
  'tab-community': wrap('<path d="M3 10.5 12 3l9 7.5"/><path d="M5 9.5V21h14V9.5"/><path d="M9 21v-7h6v7"/>'),
  'tab-message': wrap(
    '<path d="M4 5h16a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H9l-5 4V6a1 1 0 0 1 1-1z"/>' +
    '<path d="M8 9h8M8 12h5"/>',
  ),
  'tab-mine': wrap('<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4.5 3.6-7 8-7s8 2.5 8 7"/>'),
  // 社区我的：积分明细=清单、积分排行=奖杯、等级=盾牌星、抽奖兑换=礼物
  'forum-points': wrap('<path d="M9 6h12M9 12h12M9 18h12"/><path d="M4 6h.01M4 12h.01M4 18h.01"/><path d="m3.5 5.5 1 1 1.5-2"/>'),
  'forum-ranking': wrap(
    '<path d="M8 4h8v4a4 4 0 0 1-8 0z"/>' +
    '<path d="M8 6H5v2a3 3 0 0 0 3 3M16 6h3v2a3 3 0 0 1-3 3"/>' +
    '<path d="M12 12v4M9 20h6M10 16h4"/>',
  ),
  'forum-levels': wrap(
    '<path d="M12 3 5 6v6c0 4.4 3 7.4 7 9 4-1.6 7-4.6 7-9V6z"/>' +
    '<path d="m12 8 1.1 2.2 2.4.3-1.8 1.7.5 2.4-2.2-1.2-2.2 1.2.5-2.4-1.8-1.7 2.4-.3z"/>',
  ),
  'forum-rewards': wrap(
    '<rect x="3" y="9" width="18" height="11" rx="1"/><path d="M3 13h18M12 9v11"/>' +
    '<path d="M12 9C9 9 7 8 7 6a2 2 0 0 1 4 0c0 1.5 1 3 1 3zM12 9c3 0 5-1 5-3a2 2 0 0 0-4 0c0 1.5-1 3-1 3z"/>',
  ),
  /** 兜底图标：未知功能统一用圆圈加号 */
  default: wrap('<circle cx="12" cy="12" r="9"/><path d="M12 8v8M8 12h8"/>'),
}

/**
 * 密码可见性图标（睁眼/闭眼），用 currentColor 描边，供 CSS mask 染色为任意主题色。
 * - eye-open：明文可见；eye-off：密文隐藏（带斜杠）。
 */
export const EYE_OPEN_URI = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(
  '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#000" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7z"/><circle cx="12" cy="12" r="3"/></svg>',
)}`
export const EYE_OFF_URI = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(
  '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#000" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 3l18 18"/><path d="M10.6 5.2A10.8 10.8 0 0 1 12 5c6.5 0 10 7 10 7a17.8 17.8 0 0 1-3.2 4.2M6.2 6.3A17.4 17.4 0 0 0 2 12s3.5 7 10 7a10.7 10.7 0 0 0 4.2-.8"/><path d="M9.9 9.9a3 3 0 0 0 4.2 4.2"/></svg>',
)}`

/**
 * 消息中心分类图标：彩色描边（非白色），配浅色同色底，与设计稿通知卡片分色一致。
 * 用于消息列表左侧方块内的图形 logo，替代文字首字。
 */
const wrapTinted = (body: string, color: string, strokeWidth = 1.8): string =>
  '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="24" height="24" ' +
  `fill="none" stroke="${color}" stroke-width="${strokeWidth}" stroke-linecap="round" stroke-linejoin="round">` +
  body + '</svg>'

/** 分类编码 → 彩色描边图形 + 主题色（与设计稿：节假日红/任命蓝/招聘紫/晋升橙/部门青/表彰绿 对齐） */
const MESSAGE_ICON_DEFS: Record<string, { body: string; color: string }> = {
  // 通知公告（EHR 分类）
  HOLIDAY: { color: '#f53f3f', body: '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M8 3v4M16 3v4M3 10h18"/><path d="m9 15 2 2 4-4"/>' },
  APPOINTMENT: { color: '#2f54eb', body: '<circle cx="12" cy="8" r="3.5"/><path d="M4.5 20a7.5 7.5 0 0 1 15 0"/>' },
  RECRUITMENT: { color: '#722ed1', body: '<rect x="3" y="7" width="18" height="13" rx="2"/><path d="M8 7V5a4 4 0 0 1 8 0v2M3 12h18"/>' },
  PROMOTION: { color: '#d48806', body: '<path d="M8 4h8v4a4 4 0 0 1-8 0z"/><path d="M8 6H5v2a3 3 0 0 0 3 3M16 6h3v2a3 3 0 0 1-3 3"/><path d="M12 12v4M9 20h6M10 16h4"/>' },
  DEPARTMENT: { color: '#08979c', body: '<path d="M3 21V8l9-5 9 5v13"/><path d="M2 21h20"/><path d="M9 21v-5h6v5"/><path d="M8 11h.01M12 11h.01M16 11h.01"/>' },
  COMMENDATION: { color: '#389e0d', body: '<circle cx="12" cy="9" r="5"/><path d="m9 13-1 7 4-2 4 2-1-7"/><path d="m12 7 1 1.5 1.8.3-1.3 1.3.3 1.8-1.8-1-1.8 1 .3-1.8-1.3-1.3 1.8-.3z"/>' },
  // 站内消息/待办/审批
  system: { color: '#722ed1', body: '<path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9z"/><path d="M10 21h4"/>' },
  approval: { color: '#2f54eb', body: '<path d="M9 4H5a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2h-4"/><rect x="9" y="2" width="6" height="4" rx="1"/><path d="m8.5 13 2 2 4-4"/>' },
  remind: { color: '#e8860c', body: '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l3 2"/><path d="M9 2h6M12 2v3"/>' },
  leave: { color: '#2f54eb', body: '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M8 3v4M16 3v4M3 10h18"/><path d="m9 15 2 2 4-4"/>' },
  overtime: { color: '#2f54eb', body: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.5 2"/>' },
  expense: { color: '#2f54eb', body: '<rect x="2" y="6" width="20" height="12" rx="2"/><circle cx="12" cy="12" r="2.5"/><path d="M6 12h.01M18 12h.01"/>' },
  pending: { color: '#2f54eb', body: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>' },
  done: { color: '#12a06a', body: '<circle cx="12" cy="12" r="9"/><path d="m8 12 3 3 5-6"/>' },
  mine: { color: '#e8860c', body: '<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4.5 3.6-7 8-7s8 2.5 8 7"/>' },
}

const messageIconCache = new Map<string, string>()

/** 按分类编码取彩色描边图标 data URI；未知编码回退到部门图标。 */
export function messageIconUri(name: string): string {
  const cached = messageIconCache.get(name)
  if (cached) return cached
  const def = MESSAGE_ICON_DEFS[name] || MESSAGE_ICON_DEFS.DEPARTMENT
  const uri = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(wrapTinted(def.body, def.color))}`
  messageIconCache.set(name, uri)
  return uri
}

const uriCache = new Map<string, string>()

/** 按功能编码取图标 data URI；未知编码回退到默认图标。 */
export function iconUri(name: string): string {
  const cached = uriCache.get(name)
  if (cached) return cached
  const body = ICON_BODIES[name] || ICON_BODIES.default
  const uri = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(body)}`
  uriCache.set(name, uri)
  return uri
}

const tintedUriCache = new Map<string, string>()

/** 按功能编码取彩色描边图标 data URI，配浅色图标块使用（统一设计稿卡片风格）。 */
export function tintedIconUri(name: string, color: string): string {
  const key = `${name}|${color}`
  const cached = tintedUriCache.get(key)
  if (cached) return cached
  const body = ICON_BODIES[name] || ICON_BODIES.default
  const uri = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(
    body.replace(/stroke="#ffffff"/g, `stroke="${color}"`),
  )}`
  tintedUriCache.set(key, uri)
  return uri
}

/** 供测试用：已定义的图标编码集合 */
export function iconCodes(): string[] {
  return Object.keys(ICON_BODIES).filter((k) => k !== 'default')
}
