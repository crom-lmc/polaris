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
  punch: wrap('<path d="M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 0 1 16 0z"/><path d="m9 10 2 2 4-4"/>'),
  attendance: wrap('<rect x="4" y="3" width="16" height="18" rx="2"/><path d="M8 3v4M16 3v4M4 9h16"/><path d="M8 13h8M8 17h5"/>'),
  payslip: wrap('<rect x="2" y="6" width="20" height="12" rx="2"/><circle cx="12" cy="12" r="2.5"/><path d="M6 12h.01M18 12h.01"/>'),
  contacts: wrap('<rect x="4" y="3" width="16" height="18" rx="2"/><circle cx="12" cy="9" r="2.5"/><path d="M8.5 16c.5-2 1.8-3 3.5-3s3 1 3.5 3"/>'),
  expense: wrap('<path d="M5 3h14v18l-2.5-1.5L14 21l-2-1.5L10 21l-2.5-1.5L5 21z"/><path d="M9 8h6M9 12h6"/>'),
  booking: wrap('<rect x="2" y="6" width="14" height="12" rx="2"/><path d="m18 10 4-3v10l-4-3z"/>'),
  asset: wrap('<path d="m12 3 9 5-9 5-9-5 9-5z"/><path d="M3 8v8l9 5 9-5V8"/><path d="M12 13v8"/>'),
  // 领用归还：加粗循环回流箭头环绕中心资产箱，箭头为主角，小尺寸也能看清“借出→归还”闭环
  'asset-use': wrap(
    '<g stroke-width="2.8">' +
      '<path d="M19.5 11a7.7 7.7 0 1 1-2.1-5.3"/><path d="M20.8 3.8v3.9h-3.9"/>' +
    '</g>' +
    '<path d="M9.2 10.5 12 9l2.8 1.5v3L12 15l-2.8-1.5z"/><path d="m9.2 10.5 2.8 1.5 2.8-1.5M12 12v3"/>',
    1.9,
  ),
  // 调拨管理：两张资产卡片 + 中间加粗的双向流转箭头，箭头明显区别于卡片线条
  'asset-transfer': wrap(
    '<rect x="2.5" y="6.5" width="6.5" height="11" rx="1.6"/><rect x="15" y="6.5" width="6.5" height="11" rx="1.6"/>' +
    '<g stroke-width="2.8">' +
      '<path d="M10 9.5h4.5"/><path d="m13 7.8 1.8 1.7-1.8 1.7"/>' +
      '<path d="M14.5 14.5H10"/><path d="m11.5 12.8-1.8 1.7 1.8 1.7"/>' +
    '</g>',
    1.9,
  ),
  ticket: wrap('<path d="M4 5h16v4a2 2 0 0 0 0 4v4H4v-4a2 2 0 0 0 0-4z"/><path d="M12 5v2M12 11v2M12 17v2"/>'),
  faq: wrap('<path d="M4 5.5A2.5 2.5 0 0 1 6.5 3H19v16H6.5A2.5 2.5 0 0 0 4 21.5z"/><path d="M4 18.5A2.5 2.5 0 0 1 6.5 16H19"/><path d="M8 7h7M8 11h5"/>'),
  // 我的页菜单
  scan: wrap('<path d="M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3"/><path d="M4 12h16"/>'),
  profile: wrap('<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-6 8-6s8 2 8 6"/>'),
  cache: wrap('<path d="M4 7h16M9 7V4h6v3M6 7l1 14h10l1-14"/><path d="M10 11v6M14 11v6"/>'),
  about: wrap('<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>'),
  logout: wrap('<path d="M10 4H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h5"/><path d="M14 8l4 4-4 4M18 12H9"/>'),
  /** 兜底图标：未知功能统一用圆圈加号 */
  default: wrap('<circle cx="12" cy="12" r="9"/><path d="M12 8v8M8 12h8"/>'),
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

/** 供测试用：已定义的图标编码集合 */
export function iconCodes(): string[] {
  return Object.keys(ICON_BODIES).filter((k) => k !== 'default')
}
