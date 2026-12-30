# Polaris 前端统一 UI 规范（v1.1）

> 适用范围：**15 个后台管理应用**（settings / ehr / cms / job / audit / finance / contract / asset / service / meeting / file / openapi / wiki / forum-admin / sso-admin）。
> 前台门户 `polaris-portal-web`、论坛 `polaris-forum-web` 与设计稿 `polaris-design-web` 不在本规范覆盖范围。
> 技术栈锁定 Vue 3.5 / Vite 5 / TS 5.6 / Pinia / Ant Design Vue 4.2.6，**不引入新依赖、新 CSS 框架**。
> 与 `.workbuddy/rules/frontend-00..03` 分工：那四份管代码、接口、权限与数据口径；本规范管**视觉、布局、组件与交互**。冲突时以代码与本规范最新结论为准。

---

## 1. 设计原则

| 原则 | 要求 |
|---|---|
| 变量优先 | 颜色/圆角/字号/间距一律走 CSS 变量，**禁止组件内硬编码主题色值**；共享组件写兜底 `var(--primary, #2f54eb)` |
| 深浅同构 | 每个变量在 `:root[data-theme='light']` 与 `:root[data-theme='dark']` 必须成对定义，禁用深/浅专属结构 |
| 唯一浮起面 | 深色下页面、顶栏、侧栏、卡片、表格、抽屉底色统一 `--bg-page`，靠 1px 边框分隔，不堆叠多层亮块 |
| 8px 栅格 | 间距取 4 / 8 / 12 / 16 / 24 / 32；**留白只由外层 `.content` 的 16px padding 提供**，禁止重复 padding 叠成 32px |
| 高信息密度 | 紧凑表格、单行表头、省略+悬浮看全文；列表页不放常驻说明性 `a-alert` / `hint` |
| 个人化不破坏基线 | 外观偏好只调预设档位，不开放自由取色，保证任意组合下深浅对比度达标 |

---

## 2. 色彩系统

### 2.1 语义变量（标准表，15 个后台统一）

| 变量 | 浅色 | 深色 | 用途 |
|---|---|---|---|
| `--bg-page` | `#f5f6f8` | `#0f1115` | 页面底色、深色下所有容器底色 |
| `--panel-bg` | `#ffffff` | `var(--bg-page)` | 面板、卡片、表格弹层 |
| `--header-bg` | `#ffffff` | `#0f1115` | 顶栏底色 |
| `--sider-bg` | `#ffffff` | `#0f1115` | 侧栏底色 |
| `--text-base` | `#1f2329` | `rgba(255,255,255,.85)` | 正文主色 |
| `--muted` | `#8a9099` | `#9aa6b2` | 次要文字、占位、表头 |
| `--header-border` | `#e8e8e8` | `rgba(255,255,255,.08)` | 顶栏/侧栏分隔线 |
| `--border-subtle` | `#eef0f4` | `rgba(255,255,255,.12)` | 面板/表格内边框 |
| `--header-hover` | `rgba(0,0,0,.04)` | `rgba(255,255,255,.12)` | 顶栏悬浮 |
| `--code-bg` | `#f2f3f5` | `rgba(255,255,255,.12)` | 代码片段/只读块 |
| `--primary` | `#2f54eb` | `#2f54eb`（个人可选档） | 主按钮、链接、选中态、焦点 |
| `--color-background-primary` | `#ffffff` | `var(--bg-page)` | AntDV 语义兼容变量 |
| `--color-border-tertiary` | `#eef0f4` | `rgba(255,255,255,.08)` | AntDV 语义兼容变量 |
| `--color-text-primary` | `#1f2329` | `rgba(255,255,255,.85)` | AntDV 语义兼容变量 |
| `--color-text-secondary` | `#8a9099` | `#9aa6b2` | AntDV 语义兼容变量 |

`antTheme` 统一由各应用 `theme.ts` 的 `computed` 提供：`colorPrimary: var(--primary)` 对应值、`borderRadius: 6`、`darkAlgorithm` / `defaultAlgorithm`；`Menu` / `Card` / `Tree` token 与 `--selected-bg` 对齐。

### 2.2 主色预设（个人外观偏好可选档）

| 名称 | 色值 | 名称 | 色值 |
|---|---|---|---|
| 星海蓝（默认） | `#2f54eb` | 暖橙 | `#fa8c16` |
| 暮光紫 | `#722ed1` | 绛红 | `#cf1322` |
| 樱粉 | `#eb2f96` | 墨黑 | `#1d1f27` |
| 青碧 | `#13c2c2` | 粉紫蓝绿渐变 | `linear-gradient(135deg,#c084fc,#2f54eb,#2dd4bf)` |
| 森绿 | `#389e0d` | | |

**品牌渐变使用边界**：仅用于登录页背景、品牌标识、外观配置主按钮与推广页；**不得**铺满业务页面大背景或表格。

### 2.3 状态色与标签

| 语义 | 浅色前景/底色 | 深色前景/底色 | 典型场景 |
|---|---|---|---|
| 成功 / 公开 | `#52c41a` / `#f6ffed` | `#73d13d` / `rgba(82,196,26,.16)` | 公开、已生效、通过 |
| 信息 / 私有 | `#1677ff` / `#e6f4ff` | `#69b1ff` / `rgba(22,119,255,.16)` | 私有、处理中、草稿 |
| 警告 | `#faad14` / `#fffbe6` | `#fadb14` / `rgba(250,173,20,.16)` | 待办、临期、告警 |
| 错误 / 危险 | `#ff4d4f` / `#fff2f0` | `#ff7875` / `rgba(255,77,79,.16)` | 删除、驳回、异常 |

状态标签统一 `padding:1px 8px; border-radius:4px; font-size:12px`；**字典/枚举字段任何展示位必须显示 label，不得直出 value/编码**。

---

## 3. 字体与字号

- 字体栈：`-apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif`
- 等宽字体栈（编号、代码、密钥）：`'SFMono-Regular', Consolas, 'Liberation Mono', Menlo, monospace`
- 基准 `--font-size-base: 14px`（个人偏好可切换 13 / 14 / 15px）
- **层级约束**（参考 Arco / Ant Design）：全平台字号层级固定 **5 档**，相邻层级差 2~4px；**界面正文最小 12px**（11px 仅允许侧栏/抽屉分组标签），不新增第 6 档；字重只用 `400` 正文 / `500` 强调 / `600` 标题与表头，禁 300 及 700 以上

| 层级 | 字号 | 字重 | 行高 | 场景 |
|---|---|---|---|---|
| 页面标题 | 18px | 600 | 1.4（25px） | 独立页头（菜单栏已表达页面名时不重复放） |
| 区块标题 | 15px | 600 | 1.4（21px） | 抽屉标题、卡片分组 |
| 正文 / 表格 | 13~14px | 400 | 1.5（21px @14px） | 列表、表单、详情描述 |
| 辅助 / 表头 | 12px | 600（表头）/ 400（辅助） | 20px | 表头、提示、分页、时间 |
| 分组标签 | 11px | 600 | 16px | 侧栏分组、抽屉分组标题 |

- 长文本段落行高 1.5~1.6，段间距 ≥ 1.5×字号（14px 对应 21px）；中英混排全角标点不与英文/数字间硬加空格。
- 金额、编号、时间等数值列用 `font-variant-numeric: tabular-nums`；列表时间统一带年份 `YYYY-MM-DD HH:mm`。

---

## 4. 间距、圆角与阴影

**间距以 8px 为基数，4px 作微调档**（参考 TDesign / Arco / Ant Design）；**禁止 magic number**（`padding:11px`、`gap:13px`），一律取下表 token：

| Token | 数值 | 场景绑定 |
|---|---|---|
| `--space-1` | 4px | 图标与文字、标签内边距微调 |
| `--space-2` | 8px | 按钮组、表单行内元素、卡片内部小间距 |
| `--space-3` | 12px | 工具栏 `gap`、卡片内边距、区块间距 |
| `--space-4` | 16px | **页面留白唯一来源**（`.content` padding）、栅格 gutter、面板间距 |
| `--space-5` | 24px | 弹窗/抽屉内大分组、详情页区块间距 |
| `--space-6` | 32px | 登录页、概览页大区块 |

- 页面留白 16px，`.ft-page` 已抹掉 `.page-container` 重复 padding；工具栏 `gap:12px; margin-bottom:12px`。
- 控件内边距：按钮/输入框 `0 12px`，卡片内容 `12px 14px`，表格单元格 `11px 16px`（AntDV 表格原生基准，属历史例外，不新增同类值）。

| 圆角 | 用途 |
|---|---|
| 4px | tag、tooltip、popover、小徽标 |
| 6px | 按钮、输入框、选择器、菜单选中（AntDV `borderRadius: 6`） |
| 8px | 卡片、面板、抽屉、弹窗、通知 |
| 9999px | 仅圆形头像、状态圆点；**禁用于按钮与标签** |

相邻元素圆角不混搭（8px 卡片内不放 16px 按钮）；表格与分段控件内边保持直角。

| 阴影 / 遮罩 | 数值 | 用途 |
|---|---|---|
| 常驻容器阴影 | 浅 `0 8px 32px rgba(20,25,40,.08)`；深 `0 8px 32px rgba(0,0,0,.45)` | 卡片、面板 |
| 浮层阴影 | 浅 `0 6px 24px rgba(0,0,0,.14)`；深 `0 8px 32px rgba(0,0,0,.55)` | 弹窗、抽屉、下拉 |
| 遮罩 `--mask` | 浅 `rgba(0,0,0,.32)`；深 `rgba(0,0,0,.60)` | 抽屉/弹窗背景遮罩 |

**只用两级阴影**，禁多层叠加与毛玻璃；深色下靠 1px 边框区分层级，不靠提亮底色。

---

## 5. 布局骨架（后台统一）

```
.shell (100vh, overflow:hidden)
├─ .header          48px，logo + 顶栏应用导航 + 主题切换 + 用户菜单
└─ .body (flex:1)
   ├─ .sider        208px（个人可调 180/240），DynamicMenu 来自 SSO 权限树
   └─ .content      padding:16px，flex column，唯一留白来源
      └─ .page-container.ft-page (高度 calc(100vh-96px)，padding:0)
         └─ section.panel.ft-grow
            ├─ .panel-head.ft-head.toolbar
            └─ .panel-body.table-body.ft-table
```

### 5.1 五条硬约束（MUST，所有后台应用一次到位）

**1. 列表四项能力**
- **操作列固定**：`.ft-table` 用 CSS `sticky right` + `white-space:nowrap`，按钮 `nowrap`、列宽按所有按钮文案并集给足并同步 `scroll.x`；**禁用 AntDV `fixed:'right'`**（会破坏空态铺满与顶部横向滚动条）。
- **长文本省略**：超长字段统一 `.cell-ellipsis` + `a-tooltip`（同一字段），不得换行撑高行高。
- **列宽可拖拽放大/缩小**：表头右边缘 6px 拖拽手柄（`_shared/` 共享指令/组合式函数实现，零新依赖），最小 80px、最大 640px，拖拽中实时生效，结束同步 `scroll.x` 与 `--ft-min-width`；双击手柄恢复默认列宽；宽度按 `应用:路由:表格 key` 存 localStorage；操作列固定不参与拖拽。表格整体宽度始终铺满容器。
- **动态排序**：可排序列声明 `sorter: true` + `sortDirections: ['ascend','descend']`，`a-table @change` 取 `sorter.field` / `sorter.order` 下推后端 `sortField` / `sortOrder`；**后端字段白名单校验，禁止只对当前页前端 slice 排序**；排序与筛选、分页同时生效，切页保留排序，默认排序由后端给定。

**2. 各应用 Tab 与卡片样式一致**
- 统一用 `_shared/styles/appearance.css`（或 `responsive.css`）收口一套基线，各应用不再各写各的 `seg-tabs` / `settings-tabs` / `panel-card` / `stat-card` 私有变体：
  - **Tab**：`a-tabs` 下划线型（`type="line"`），导航底边 1px `--border-subtle`，tab 间距 24px、字号 13px、`padding:8px 0 10px`，未选中 `--muted`、激活 `--primary` + 600 字重 + 2px 下划线；横排不折行、溢出可横滚。
  - **卡片/面板**：`--panel-bg` + 1px `--border-subtle` + 8px 圆角，`size="small"`；内容卡 `padding:12px 14px`、下间距 12px；统计卡标题 `--muted` 12px、数值 18~20px 600 `tabular-nums`；深色下与页面同底色、靠边框分隔。

**3. 暂无数据铺满页面屏幕**
- 空态 `v-if` 把 `a-table` 整体换成 `.tbl-empty-fill`（`.tbl-empty-head` 按 columns 渲染静态表头并尊重 width + `.tbl-empty-body` `flex:1` 垂直居中 `a-empty`），撑满 `.panel-body` 剩余高度；**禁用 `empty-fill` / `tbl-empty-mode` 的 tr/td `height:100%` 链**（AntDV 4.2.6 vc-table 空态是 `<tr class="ant-table-placeholder">`，td 的 100% 需 tbody 明确高度才生效，实测只撑到 min-height 240px、下方留大片空白）。卡片/详情类空态同样 `flex:1` 撑满，不得缩在顶部。

**4. 分页固定在右下角**
- 外层 `.page-container.ft-page`（受控高度 `calc(100vh-96px)` + flex column，`padding:0` 抹掉 `.page-container` 重复 16px 留白），面板 `<section class="panel ft-grow">` 包 `.panel-head.ft-head` + `.panel-body.table-body.ft-table`；分页条 `.ft-pager-bar` / `ft-bottom` 置于滚动区外、`flex:0 0 auto`、`justify-content:flex-end`，固定在右下角，**不随数据纵向滚动**。

**5. 横向滚动条固定在分页条上方**
- 表格横向滚动由 `v-top-scrollbar`（`_shared/directives/topScrollbar.ts`）在表格滚动容器**正上方**插入代理条 `.ft-hscrollbar`，隐藏原生底部横向滚动条并双向同步 `scrollLeft`；**用户不必把数据滑到最底部才能操作横向滚动条**。无横向溢出时代理条自动隐藏；分页条始终在代理条下方。

**其他列表约束**：
- 表格空数据时不传 `:scroll.x`；有数据时按按钮并集给足列宽并同步 `scroll.x` 与 `--ft-min-width`。
- 断点遵循 `_shared/styles/responsive.css`：1024 / 768 / 640 / 480，禁止各应用自写媒体查询；用 `useResponsiveCollapsed()`。

---

## 6. 组件规范（AntDV 4.2.6）

| 组件 | 统一约定 |
|---|---|
| 按钮 | 高度 30px（工具栏）/ 32px（表单）；主按钮 `--primary`、次按钮描边、文字按钮用于行内操作；危险动作先确认；禁用链接式按钮用 `.link-disabled { color:var(--muted); cursor:not-allowed }`，**不改字号** |
| 表格 | 表头单行 `white-space:nowrap`、`align` 与内容一致（数字右/状态居中/文本左）；行内操作列 `.ft-table` CSS `sticky right` + `nowrap`，**不用 `fixed:'right'`**；长文本 `.cell-ellipsis` + `a-tooltip`（同一字段）；**列宽可拖拽、动态排序下推后端**；默认 `pageSize:20` 且开 `showSizeChanger`；**后端真分页** |
| Tab / 卡片 | 全平台统一下划线 Tab 与 8px 圆角卡片基线（见 5.1 第 2 条），禁止应用内自定义颜色/字号/圆角变体 |
| 表单 | 标签左对齐；必填星号绝对定位在左侧 14px 预留区，非必填与必填文字起点对齐；`label` 只写字段名，说明走 `QuestionCircleOutlined` + `a-tooltip`；禁止 `extra` / `field-tip` 常驻小字；超过一屏或含上传/多段列表用 `a-drawer` |
| 弹窗 | 居中一律 `centered` prop；**禁止 `display:flex !important` 覆盖 `.ant-modal-wrap`**（会导致关不掉）；嵌套选择弹窗只抬 z-index（如 `.entity-picker-modal` 留 `2000 !important`） |
| 抽屉 | `placement="right"`，body 留底部 padding 避免被 footer 遮挡；移动端宽度 100% |
| 空态/结果 | `a-empty` 统一描述；403 用 `a-result status="403"` 并标 public |
| 反馈 | `message` / `Modal.confirm({ centered:true })`；错误优先展示后端业务 message |
| 悬浮助手 | AI 助手按钮右下角固定，不与分页/操作列冲突 |

---

## 7. 交互与动效

| 交互 | 时长 / 曲线 | 约束 |
|---|---|---|
| hover / focus / active | 150~200ms ease | 只过渡背景、边框、文字色 |
| **深浅主题切换** | **620ms `cubic-bezier(.22,1,.36,1)`** | **从点击位置圆形向外扩散**：优先 `document.startViewTransition()`，新主题 `::view-transition-new(root)` 用 `clip-path: circle(0 at x y) → circle(R at x y)`（`R` 为点击点到视口四角最大距离）覆盖旧主题；不支持时降级为目标主题底色的同款圆形扩散层；点击坐标取触发事件的 `clientX/clientY`，演示/无坐标时取触发元素中心。**首屏加载与日常操作不带动画**；`prefers-reduced-motion: reduce` 直接切换 |
| 抽屉进出 | 260ms `cubic-bezier(.2,.8,.2,1)` | 遮罩淡入 220ms |
| 菜单折叠/宽度 | 220ms ease | 不触发整页重排滚动 |

---

## 8. 深浅主题与个人外观偏好

- 首屏 `index.html` 内联脚本设 `data-theme`，优先级：共享 cookie `polaris_theme` > 本应用 `<app>_theme` > `prefers-color-scheme`；避免闪白。
- 个人外观偏好为**浏览器级个人配置**，不是管理员全局下发：
  - **深浅模式独立于配置抽屉**：保留各后台顶栏原有 ☀/☾ 按钮，切换时带点击处圆形扩散动画，不并入「外观设置」抽屉；通过共享 cookie `polaris_theme` 跨应用同步。
  - **外观设置唯一入口**：`polaris-settings-web` 顶栏「外观设置」齿轮；其余 14 个后台应用仅通过共享 cookie 同步，Layout 不加按钮。
  - 可配项：主色预设、顶栏/侧栏主题、侧栏宽度、折叠/固定展开菜单、字体基准、灰色模式、色弱模式、恢复默认、清空缓存并刷新（不含深浅模式）。
  - 存储：共享 cookie `polaris_appearance` + `polaris_theme`（同顶级域）+ 本应用 localStorage 兜底；`focus` 时同步其他应用变更。
- 灰色/色弱模式通过 `html` 属性 + CSS `filter` 实现，不修改业务色值。

---

## 9. 控件尺寸、栅格、可访问性与文案

### 9.1 控件与图标尺寸
| 类别 | 规格 |
|---|---|
| 按钮 / 输入框 / 选择器 | `small` 24px、工具栏默认 30px、表单默认 32px、`large` 36px；同一行控件高度必须一致 |
| 表格行高 | 紧凑 40~44px，表头 38~40px，单行不换行 |
| 图标 | 14 / 16 / 18 / 20px 四档，线性风格、颜色继承文字色；纯图标按钮热区 ≥28px（顶栏 `.icon-btn` 30px） |

### 9.2 栅格系统
- 12 列栅格为主，复杂概览页可用 24 列；gutter 统一 16px，安全边距 16px（高于 TDesign 24px 以适配高信息密度后台）。
- 断点沿用 `_shared/styles/responsive.css`：1024 / 768 / 640 / 480，禁止各应用自写媒体查询。

### 9.3 焦点、对比度与可访问性
- 键盘焦点统一 `:focus-visible { outline: 2px solid var(--primary); outline-offset: 2px; }`，禁用 `outline: none` 而不给替代样式。
- 对比度：正文 ≥ 4.5:1、大字号与控件边界 ≥ 3:1（浅/深两套主题均需核对 `--muted` 与状态色）；禁用态 `opacity:.45` + `cursor:not-allowed`。
- 交互元素提供 `aria-label` / `title`；保留灰色模式、色弱模式与 `prefers-reduced-motion: reduce`。

### 9.4 z-index 层级表
| 层级 | 用途 |
|---|---|
| 5 | 表格 sticky 表头/操作列、分页条 |
| 1000 | 弹窗/抽屉遮罩、侧栏抽屉（1024px 以下 1001） |
| 2000 | 嵌套选择弹窗 `.entity-picker-modal` |
| 2010 | `message` / `notification` |
| 自动 | `tooltip` / `popover` / `dropdown`（由 AntDV 管理） |

**禁止用 `display:flex !important` 覆盖 `.ant-modal-wrap`**（会覆盖关闭时的 `display:none`，导致弹窗关不掉）；层级冲突只抬 z-index。

### 9.5 文案与格式化
- 金额 `¥1,234.56`（千分位 + 两位小数，财务按业务精度）；百分比保留 1 位小数；日期时间 `YYYY-MM-DD HH:mm`；列表时间带年份。
- 空值统一显示 `-`，**禁直出 `null` / `undefined` / `NaN` / `0` 代替空值**；字典/枚举字段显示 label。
- 错误提示优先展示后端业务 message，不暴露堆栈与 SQL；确认类弹窗写清动作对象与后果。

---

## 10. 上线前验收清单

- [ ] 浅色 / 深色两套主题均验证，无硬编码主题色值、无白底/浅边框残留
- [ ] PC / Pad 两种宽度验证；侧栏收起、表格横向滚动正常
- [ ] 列表页铺满：留白 16px、空态铺满整屏、分页固定右下、横向滚动条固定在分页条上方
- [ ] 表头不换行、操作列固定不折叠、长文本省略+悬浮、字典字段显示 label
- [ ] 列宽可拖拽放大/缩小并记住宽度、双击手柄恢复默认；可排序列点击排序下推后端且与筛选分页共存
- [ ] 各应用 Tab 与卡片样式一致（下划线 Tab、8px 圆角卡片），无应用私有变体
- [ ] 表单标签左对齐、必填星号不挤字、说明走 hover
- [ ] 弹窗 `centered`、嵌套弹窗层级正确、无 `display:flex !important`
- [ ] 无演示提示（tag/alert/「设计稿演示：」/demoInfo）、无写死计数与角标
- [ ] 深浅切换从点击位置圆形扩散（620ms）、首屏无动画、减少动态效果时直接切换
- [ ] 字号仅 5 档、最小 12px、字重 400/500/600、行高 1.5；间距全部走 4/8/12/16/24/32 token，无 magic number
- [ ] 同行控件高度一致、图标 14/16/18/20px、纯图标热区 ≥28px；浅深两套对比度与 `:focus-visible` 达标
- [ ] 金额/百分比/日期/空值格式统一，无 `null`/`undefined` 直出；z-index 层级不越表
- [ ] `vue-tsc --noEmit` + `vite build` 通过；改 `_shared/` 时 15 个后台应用全量验证
