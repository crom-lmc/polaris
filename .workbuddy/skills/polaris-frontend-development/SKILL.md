---
name: polaris-frontend-development
description: Polaris 一体化企业平台前端开发流程（polaris-web/，11 个独立 Vue3 + Vite5 + TS 应用 + _shared 共享目录）。当需要在该仓库新增或修改页面、组件、路由、API 封装、权限、主题、响应式、SSO 回调，或做前端类型检查与构建前应加载本 Skill；本 Skill 应在任何涉及 Polaris 前端代码的任务开始时优先加载。
agent_created: true
---

# Polaris 前端开发 Skill

## 角色

### 你是一名资深的前端开发工程师

先读代码再写代码：11 个应用的响应解包口径、token 键名、401 行为并不一致，动手前先确认本应用写法，不跨应用照抄。

## 规则层级（工作区根 `.workbuddy/rules/`，红线不在此重复）

- **L1 红线**：`../../rules/frontend-00-L1-redlines.md`（alwaysApply，MUST/MUST NOT）— 违反即拒绝交付。
- **L2 规范**：`../../rules/frontend-01-L2-conventions.md`（API/权限/表格/主题/响应式/回调）、`../../rules/frontend-02-L2-platform.md`（平台能力接入）。
- **L3 准则**：`../../rules/frontend-03-L3-guidelines.md`（SHOULD，不阻断）。

优先级：L1 > L2 > 本 Skill 流程 > L3 > 模型默认。规范与代码冲突时以代码为准，并提示同步修正文档。

## 双机部署拓扑（2026-11-29 15:16 起生效，发布前 MUST 先查本节）

**用户说「部署 / 发布 / 更新前端」时 MUST 先按本表定位目标机器；MUST NOT 把所有前端都发到一台机器，也 MUST NOT 把前端发到应用后端所在机器。** 所有域名 DNS 仍指向 209，由 209 Nginx 统一反代。

| 机器 | 角色 | 承载内容 | 发布路径 / 配置 |
| --- | --- | --- | --- |
| **49.232.40.106**（内网 `10.2.0.7`） | 底座 + 基础应用，**不再新增应用** | MySQL/Redis/Nacos；gateway `9080`、auth `9001`、account `9002`、settings `9007`、forum `9009`、portal `9005`、blog `9003`、vaultwarden `8083`。**blog 前端由 blog-server 自己提供** | `/opt/polaris/docker-compose.apps.yml` + `/opt/polaris/.env` |
| **81.70.80.209**（内网 `10.2.4.8`） | Nginx + 全部 `polaris-web` 前端静态 + 业务应用 | 静态：`sso / cms / portal / ehr / settings / job / forum / forum-admin / openapi / file / audit / meeting / finance / contract`（`design` 仅本地不部署）；后端：cms `9004`、ehr `9006`、job `9008`、openapi `9010`、file `9011`、audit `9012`、meeting `9013`、finance `9014`、contract `9015` | 静态 `/opt/polaris/www/<app>/`；`/opt/polaris/docker-compose.apps209.yml` + `/opt/polaris/.env209`；Nginx `/api/` → `10.2.0.7:9080`，`/uploads/` 按站点反代，blog → `10.2.0.7:9003`，vault → `10.2.0.7:8083` |

### 发布硬规则（MUST）

- **前端静态只发 209**：`polaris-web` 构建产物 MUST 只覆盖 209 的 `/opt/polaris/www/<app>/`，MUST NOT 部署到 106；`design` 应用本地不部署。
- **blog 例外**：blog 前端/接口由 106 的 `blog:9003` 提供，209 Nginx 只做反代；不要把 blog 静态再发到 `/opt/polaris/www/blog/`。
- **后端归属看后端 Skill**：本 Skill 管静态，JS 里调用的 `/api/**` 走 209 Nginx → 106 网关；若接口 502/404，先查 `../polaris-backend-development/SKILL.md` 的「双机部署拓扑」，MUST NOT 直接改前端 baseURL 指向某台机器绕行。
- **发布后验证**：`curl -k --resolve <域名>:443:127.0.0.1 https://<域名>/` 得到 200，且新哈希资源 200；不要只看本地构建通过。
- **回滚**：静态发布前备份目标 `/opt/polaris/www/<app>/`；后端回滚见后端 Skill（209 旧三件套容器保留）。

## 按需加载参考

1. **结构与工程写法**：`references/frontend-guide.md`（11 应用清单、API/路由/组件/样式、响应式、权限、构建）。
2. **代码实证的公共契约**：`references/common-ui-contracts.md`（`_shared` 三件套 API、三套解包口径、四套 401 行为、store/token 键名差异、`ft-*` 类定义位置、CRLF/BOM/监听器清理）。
3. **新业务功能**：`references/new-feature-guide.md`（前端能力读取口径 + UI 硬规范 + 自查）。
4. **已落地能力**：`references/platform-capabilities.md`（应用中心与 SSO、文件与水印、审计设置与导出、SLA 可视化、不存在的能力）。

## 标准流程

1. **定范围**：确认改动落在哪个应用；若改 `_shared/`，列出全部 11 个应用为影响面。
2. **查口径**：读本应用 `src/api/request.ts`、`stores/user.ts`、`stores/theme.ts`、路由守卫，确认解包口径/401 行为/token 键名/base 三件套。
3. **做决策**：新页面按 `../../rules/frontend-02-L2-platform.md` 判断是否接字典/应用中心/水印等能力，配置类数据不写死前端。涉及侧栏菜单时，先对照 SSO 权限树的 `name/sort/parentCode`（`/api/auth/me?app=<code>` 的 `menus`），前端只写路由/图标映射，不写菜单名称与顺序。
   - **侧栏菜单权限过滤 MUST 在数据层、MUST NOT 用 `v-show`（2026-12-03 用户截图反馈，MUST）**：无权限菜单必须在 `computed` 里 `filter(m => store.can(m.perm))` 后只渲染过滤结果，`v-for` 直接遍历过滤后的数组。**MUST NOT 写 `<a-menu-item v-for="m in menus" v-show="store.can(m.perm)">`**——`v-show` 作用在 AntDV `a-menu-item` 组件上不可靠：组件内部重渲染/折叠态 CSS（`_shared/styles/responsive.css` 对折叠态 `.ant-menu-item` 有 `display:flex !important`）会覆盖 `v-show` 写入的内联 `display:none`，导致无权限菜单照样显示、点击被路由守卫跳 403（用户反馈「没权限为什么还要展示菜单」）。菜单来源分两类：①`store.menus`（后端按权限返回）已过滤，模板直接用、不要叠加 `v-show`；②静态数组（meeting 等）必须先 computed 过滤再遍历。子菜单（`a-sub-menu`）同理，父项无可见子项时不渲染。全局 `grep -rn 'v-show="store.can' polaris-*/src/layout` 必须为 0。
4. **实现**：`<script setup lang="ts">`；选物料统一接 `_shared/components/MaterialPickerModal.vue`（懒加载分类树 + 分页搜索），禁止再写全量下拉；列表页用 `ft-scroll ft-bottom` + `.ft-table` CSS sticky 固定操作列 + 表头 `align` 一致（表头 `white-space: nowrap`，列宽合计超过 `scroll.x` 时同步加宽）；`ft-head` 加 `.toolbar`（gap/margin-bottom 12px）让标题、搜索栏、卡片之间留白；长文本用 `.cell-ellipsis` 省略 + `a-tooltip` 悬浮展示完整值；**合同/财务所有模块 MUST NOT 在表格上方加由选中节点或筛选值拼出的额外动态标题**（如「子分类：X」「物料清单：X」），静态区块标题保留；颜色走 CSS 变量。
   - **列表铺满 + 分页固定右下角（合同/财务所有模块统一，MUST）**：列表默认铺满页面剩余高度，分页条 MUST 用 `.ft-bottom` 的 sticky bottom:0 固定在右下角（z-index 5 高于操作列 3）、`margin:auto 0 0` 贴底，MUST NOT 让分页随内容流走或只固定在顶部；`pageSize` 默认 20、开 `showSizeChanger` 与 `showTotal`。树+表布局变体（如物料维护）用 `.panel-tree-main.ft-bottom` + `.tree-table-card` 让右侧表格撑满卡片、分页 sticky 贴底。列表骨架、空态铺满与树表变体细则见 `../../rules/frontend-01-L2-conventions.md`「表格与交互」。
   - **DesignLike 设计视图页分页固定（2026-12-03 反复漏项，MUST）**：`*DesignLike.vue`（服务台/资产中心）与线下设计稿 `ServiceDesign.vue` / `AssetDesign.vue` 用的是组件内自定义 `sd-fill-list` 链（不是全局 `.ft-bottom`），**只有带 `sd-fill-list` 类的 `<section class="ft-scroll sd-fill-list">` 分页才会贴底**。MUST 逐一核对：凡带 `:pagination="xxx.pagination"` 的列表页 section 必须带 `sd-fill-list`；只写 `class="ft-scroll"` 会导致分页跟着表格走、下方大片留白（用户多次截图反馈）。新增列表 section 时先 grep 组件内所有 `:pagination=` 与 `<section class="ft-scroll">` 对齐检查。特殊地，表格卡片在两列 `sd-grid-2-1` / `sd-grid-side` grid 内的页面，必须额外给分栏容器 `flex:1 1 0;min-height:0;align-items:stretch` + 栏内卡片 body `flex:1 1 0;min-height:0;display:flex;flex-direction:column;overflow:hidden`，否则 `> :deep(.ant-card)` 只命中直接子卡片、grid 内表格不会贴底。线上与两份设计稿三处必须同步。
   - **进度列百分比只显示一次（合同/财务所有模块统一，MUST）**：AntDV `a-progress` 默认 `showInfo=true` 自带百分比文字；若同时渲染 `<span class="rate-text">{{ rate }}%</span>` 会重复。进度条 + 外部百分比文字的形态 MUST 给 `a-progress` 加 `:show-info="false"`（合同台账执行进度、财务预算执行率、设计稿对应列）；只用进度条时不加外部文字。
   - **操作列不折叠 + 横向滚动条置顶（所有后台应用统一，MUST，2026-12-12 用户定稿）**：操作列最后一列的单元格/表头 MUST `white-space:nowrap`，`a-space` 与 `.action-links` MUST `flex-wrap:nowrap` 且 item `flex:0 0 auto`；按钮按状态最多可同时出现几个就给足列宽，并同步加宽 `scroll.x` 与 `--ft-min-width`（合同台账 170、采购计划 180、项目档案 200、凭证 220），MUST NOT 让「详情 / 清单」「删除」等断行。横向滚动条 MUST 放在表格上方、看第一行数据时就能横向滚动：给承载横向滚动的容器加 `v-top-scrollbar`（`_shared/directives/topScrollbar.ts`，settings/ehr/contract/finance 的 `main.ts` 已注册），指令在容器前插入 `.ft-hscrollbar` 代理条并双向同步 `scrollLeft`，隐藏原生底部横向滚动条；MUST NOT 让滚动条停在表格底部、需要滑到下面才能看第一行右侧。`_shared/styles/responsive.css` 仍须给 `.ft-scroll.ft-bottom .ant-table-container` 设 flex 链让分页贴底，但横向滚动不再依赖内容区高度。
   - **窄屏列不折叠（所有后台应用统一，MUST）**：列表列宽在任何屏宽下 MUST NOT 被压缩/折叠；`_shared/styles/responsive.css` MUST NOT 在 `@media (max-width:768px)` 把 `--ft-min-width` 覆写为 `0px`。≤768px 时各页 `--ft-min-width` 继续生效（选择器限定 `[style*='--ft-min-width']` 的后代表格，避免无声明表格被 0px `!important` 压扁），多出的宽度由 `.ft-scroll` 出横向滚动条，表头与操作列保持单行；MUST NOT 用隐藏列、换行或省略号代替横向滚动。
   - **置灰操作按钮口径（合同/财务所有模块统一，MUST）**：禁用的链接式操作（删除/编辑等）只置灰、不改字号，MUST 用 `.link-disabled { color: var(--muted); cursor: not-allowed }`（继承 `<a>` 默认 14px，与相邻的「编辑/停用」同字号）；MUST NOT 用 `.muted`（带 `font-size:12px` 会让置灰按钮比其它操作小一号），也 MUST NOT 用 `a-button disabled` 的缩小样式。禁用原因用 `a-tooltip` hover 展示即可。
   - **字典/枚举类字段展示名称（所有应用统一，MUST，2026-12-01 用户定稿）**：字典/枚举字段（`category`/`status`/`visibility`/类型/阶段/评级/方式等）在列表、详情、抽屉等**一切展示位 MUST 显示名称，MUST NOT 显示编码**（TECH/GENERAL、PUBLISHED、1/2 都不行）。下拉 value 存编码、label 存名称；展示统一走映射函数（wiki=`useWikiDicts().categoryText/statusText/visibilityText`，其它=`fetchPublicDict(typeCode)` 或 `*Label`）。**新开应用/新页面 MUST 逐列核对 `dataIndex`：凡是字典字段，`#bodyCell` 里必须有映射，MUST NOT 靠 `dataIndex` 直接渲染原始值**——wiki「我的收藏」页曾因此把分类显示成 TECH/GENERAL 返工；字典异步加载时 `onMounted` 先 `await dicts.load()` 再拉列表。**组织编码（如 `XC0001`/`XC000100010001`）同样 MUST NOT 直接展示**：列表/详情/报表统一显示 EHR 组织树 `code→name` 解析后的组织名称；后端返回 `orgName` 或前端用 `fetchOrgTree()` 做兜底映射，列名也不能叫「组织编码」（wiki 统计报表曾因此把 XC0001 暴露给业务人员，2026-12-01 返工）。
   - **常驻说明提示口径（合同/财务所有模块统一，MUST）**：列表页 MUST NOT 放常驻的说明性 `a-alert`（如「维护口径」）、顶部 `hint` 编码说明、左侧「共 N 个分类/条」计数等提示文字；页面只保留标题、搜索栏、操作按钮与表格。禁用原因、字段来源等解释只在 hover（`a-tooltip`/`title`）或弹窗里出现，不在页面常驻。
   - **字段标签不放说明文字（所有应用统一，MUST，2026-12-01 用户定稿）**：`a-form-item` / `a-descriptions-item` 的 `label` MUST 只写字段名，MUST NOT 在标签里塞括号说明（如「专题文章（按选择顺序展示）」「所属目录（自建）」「归属空间（EHR 组织）」「上传文件（PDF）」），也 MUST NOT 用 `extra` 或字段下方的 `field-tip` 小字 div 常驻解释文字。必要的补充说明 MUST 改成 `a-tooltip` + `QuestionCircleOutlined`（`import { QuestionCircleOutlined } from '@ant-design/icons-vue'`）的悬浮提示：用 `<template #label><span>字段名</span><a-tooltip title="说明"><QuestionCircleOutlined class="ft-tip-icon" /></a-tooltip></template>`，图标样式 `margin-left:5px; font-size:13px; color:var(--muted, #999); cursor:help`。数据结构/取号/过滤口径等业务解释一律走这种 hover 提示或弹窗，绝不常驻在标签或字段旁。此规则对 `polaris-design-web` 设计稿同步适用（2026-12-01 专题专辑新建弹窗截图反馈）。
   - **正文/内容模板 MUST 让业务人员可维护，禁止只给 HTML textarea（2026-12-01 用户定稿，MUST）**：凡是「模板正文 / 通知正文 / 文档套版」这类由业务人员填写的富内容，MUST NOT 只给一个 `a-textarea` 让其手写 HTML（「除了开发没人能维护」）。正确做法：模板声明内容格式（`bodyFormat`：RICH_TEXT/MARKDOWN），维护页用所见即所得编辑器（`WikiRichEditor` / `WikiMarkdownEditor`）。**字段骨架概念已取消（2026-12-01 用户定稿，MUST）**：模板列表/表单 MUST NOT 再出现「字段骨架」列、字段录入或「插入字段占位符」按钮；模板保存 MUST NOT 强制要求 fields 非空；新建/编辑知识 MUST NOT 逐章录入再汇总正文，选择模板 MUST 直接把 `bodyTemplate` 载入正文编辑器（按模板格式切换富文本/Markdown），之后按普通正文修改。数据库历史列 `fields_json` / `skeleton_json` 只保留兼容存量数据，代码 MUST NOT 再读写。存量手写 HTML 模板按 RICH_TEXT 兜底，保持向后兼容。共享编辑器 `WikiRichEditor` / `WikiMarkdownEditor` 的工具栏 MUST 尽量完整（wangEditor：标题/行内代码/上下标/颜色/字号/字体/列表/左中右两端对齐/缩进/行高/引用/链接/表格/代码块/分割线/表情/撤销重做/全屏；md-editor：上下标/标题/引用/任务列表/行内代码/代码块/链接/表格/撤销重做/页面全屏/全屏/预览/HTML 预览/目录），且 MUST 提供显眼「放大编辑」按钮（富文本 fixed 覆盖视口撑满正文区，Markdown 用 `togglePageFullscreen`），MUST NOT 只留 H2/H3/B/I/U 等最基础按钮（2026-12-01 截图反馈）。**wangEditor 全灰死锁修复（2026-12-01，MUST）**：`handleCreated(editor)` 回调里 MUST 同步调用 `editor.focus()`（不要放 requestAnimationFrame/setTimeout，延迟调用无效）——否则编辑器未聚焦时格式按钮全带 `disabled` class 且点不动（点灰按钮无法反向聚焦，用户看到「按钮全灰用不了」）；编辑区容器 MUST 设 `min-height:300px`（`:deep(.w-e-text-container)` 单独设可能不生效，需同时在组件根 `.wiki-rich-content` 上设）；Toolbar 外层 MUST NOT 加 `@mousedown.prevent`（与聚焦冲突，论坛可用版本无此写法）。
   - **工具栏不重复放页面标题 / 右侧说明（合同/财务/采购计划所有模块统一，MUST）**：`ft-head.toolbar` MUST NOT 放 `<h2>` 独立页面标题及紧随的 `divider`，也 MUST NOT 在右侧放 `hint`/`panel-hint` 常驻说明（如「审批通过后转采购合同并带入清单」）；侧栏/页签已标明页面名，工具栏只留筛选控件、`grow` 与操作按钮。卡片/表单内的静态区块标题保留。`polaris-design-web` 设计稿对应页面同步适用。
   - **刷新按钮文案与位置（列表/设计视图工具栏统一，MUST，2026-12-02 用户定稿）**：刷新按钮 MUST 只写文字「刷新」，MUST NOT 带 `ReloadOutlined`/`↻` 等图标，也 MUST NOT 写「刷新（读取门户待办）」等长文案（说明放 `title` hover）。位置 MUST 放在全部搜索/筛选控件右侧、`grow` 之后、新建/导出等主操作按钮之前，MUST NOT 夹在搜索框与筛选控件之间。卡片 `#extra` 里的链接式「刷新」不受此限。服务台/资产中心设计视图与通用 `ResourceTable` 必须同口径。
   - **后台顶栏范式（所有后台应用统一，MUST，2026-12-02 用户定稿）**：顶栏 MUST 复用人事中心范式——左侧为 `menu-outlined` 汉堡折叠按钮 + 应用名，`.header` 为 `padding:0` + `border-bottom:1px solid var(--header-border)`，`.logo` `padding-left:24px`（折叠态 29px）；右侧顺序 MUST 为 `AppCenterNav` → 主题切换 → 用户 `who` 带 `DownOutlined` caret 的 hover 下拉，菜单项为「退出登录」，`a-layout-sider` 必须 `collapsible` + `:trigger="null"` + `useResponsiveCollapsed()`。MUST NOT 用独立 `a-button`「退出」或省略汉堡图标。新应用（service/asset）必须同款。**侧栏折叠态 MUST 彻底收起（2026-12-02 用户截图反馈，MUST）**：`a-menu-item` 图标 MUST 用 `<template #icon><component :is="m.icon" /></template>` 插槽，MUST NOT 把图标与标题一起写成默认子节点；折叠后 `.ant-menu-title-content`、`.ant-menu-item-group-title` 必须 `max-width:0; opacity:0; overflow:hidden`，不得出现「图标旁还露出半截菜单文字」的假折叠。窄屏（≤1024px）仍由 `_shared/styles/responsive.css` 把侧栏整块移出屏幕。
   - **侧栏折叠态图标 MUST 水平居中（2026-12-02 用户截图反馈，MUST）**：AntDV 4.x `.ant-menu-item` 默认 `display:block`，折叠态靠 `padding-inline:calc(50% - Npx)` 把图标推到中间。MUST NOT 只把 `padding-inline` 清零再写 `justify-content:center`——对 block 元素 `justify-content` 无效，图标会贴左、选中块错位（服务台曾因此错乱）。正确做法：`_shared/styles/responsive.css` 折叠态对 `.ant-menu-item`/`.ant-menu-submenu-title` 写 `display:flex!important; align-items:center!important; justify-content:center!important; padding-inline:0!important`，并给 `.ant-menu-item-icon` 写 `margin-inline-end:0!important; flex:0 0 auto`；配合 `.ant-menu-title-content{max-width:0;width:0;opacity:0;overflow:hidden}` 才能真正居中。改完须 DOM 实测 `iconCenter - liCenter ≈ 0`，并检查四应用构建产物 CSS 含该 flex 规则。
   - **详情抽屉内嵌区块同样不放常驻说明（合同/财务，MUST）**：合同/财务详情抽屉里的内嵌区块（如合同清单、付款计划）工具栏 MUST NOT 放 `hint`（如「合同金额由清单合计派生」「付款计划从属于合同」）常驻说明；区块标题（`drawer-section-title`）只写短名（「合同清单」「付款计划」），MUST NOT 带括号说明（如「（在详情内维护，不做独立菜单）」）。需要留按钮时用 `<span class="grow" />` 占位保持靠右。字段来源、派生口径等解释只在 hover 或弹窗出现，不在页面常驻。
   - **主子表新建后引导到编辑页（合同，MUST）**：合同主信息与清单/付款计划是主子表关系，清单依赖合同号、付款计划依赖清单合计派生的金额，MUST NOT 在新建表单里内嵌清单/付款计划的子表编辑（避免先建号再批量落子的复杂事务与校验时序）。新建合同保存成功后 MUST 用返回的合同 VO 自动打开**编辑抽屉**（`openEdit(saved)`），在编辑页维护清单与付款计划，MUST NOT 提示「可在详情中维护」（详情已改为纯只读）。
   - **合同主信息不放「合同标的 / 付款条款」（合同/采购计划转合同，MUST）**：这两个字段的语义已由合同清单（标的具体化）和付款计划（付款条款执行明细）完整承载，主信息表单与详情描述列表 MUST NOT 再出现「合同标的」「付款条款 / 付款 / 验收条款」录入位或展示位（含采购计划转合同抽屉、设计稿对应页面）；仅保留后端字段兼容历史数据，不作为新增/编辑的录入项。用户 2026-11-27 明确取消。
   - **合同详情只读 / 编辑页承载子表（MUST，2026-11-27 用户定稿）**：合同详情抽屉 MUST 纯查看——状态 `a-tag` 只读、无按钮，所属项目/变更原因等写操作 MUST NOT 出现在详情；内嵌的清单与付款计划编辑器 MUST 传 `readonly`，隐藏工具栏按钮与操作列。`ContractItemsEditor`/`PaymentPlanEditor` 用 `readonly` prop 统一控制，readOnly 时工具栏与操作列不渲染、数据仍可读。列表操作列「详情 / 清单」文案统一为「查看」，状态流转按钮按状态收敛到操作列（草稿→提交审批；销售审批中→审批通过/退回草稿；已生效→开始执行/终止合同；执行中→完成合同/终止合同）。合同列表操作列 MUST 仅在 `status === 'DRAFT'` 且有编辑权限时显示「编辑」，点击复用新增合同抽屉并回填完整主信息（`openEdit(row)` + `editingId`），抽屉标题/保存按钮文案随编辑态变化，保存走 `updateContract(id, payload)`；合同类型在编辑态 MUST 禁用。编辑抽屉内 MUST 内嵌「合同清单」「付款计划」编辑器（可新增/编辑），footer「保存修改」旁 MUST 有「提交审批」按钮，点击先校验并保存主信息、再走状态机 `changeContractStatus(id, 'PENDING')`；新建态不显示该按钮。MUST NOT 在详情抽屉里再塞任何写操作。
   - **合同详情抽屉全站复用（MUST，2026-11-27 定稿）**：合同详情 MUST 抽成 `@/components/ContractDetailDrawer.vue` 公共组件（只读，含步骤条/合同信息/变更记录/只读清单与付款计划），合同台账「查看」与采购计划「关联合同号」/详情「关联采购合同」MUST 共用，MUST NOT 在各页面复制详情抽屉模板。组件支持 `contractId`（id）与 `contractNo`（合同编号）两种入参：按编号走 `getContractByNo`（`GET /api/contract/contracts/by-no/{no}`）。点合同编号 MUST 打开合同详情而不是采购计划详情。
   - **采购计划转入清单的预览与禁删（MUST，2026-11-27 定稿）**：转合同抽屉（`isConvert`，合同号未生成）MUST 只读预览即将带入的 `convertPlan.items`（行号/物料/规格/单位/数量/单价/金额 + 合计），MUST NOT 渲染依赖合同号的 `ContractItemsEditor`（会按空 contractNo 查不到数据而显示空）；保存成功后父页面切回编辑态才由编辑器加载真实清单。采购计划转入的清单行以备注前缀「由采购计划 」标记为来源行：`ContractItemsEditor` MUST 对来源行隐藏「删除」、用 `.link-disabled` + `a-tooltip` 说明（编辑/验收仍保留），编辑弹窗里来源行备注框只读；后端 `ContractItemServiceImpl.delete()` MUST 对来源前缀行拒绝删除、编辑时强制保留该前缀，防止抹掉备注绕过禁删。二者双防线，MUST NOT 只做前端隐藏。
   - **合同表单抽屉跨页面复用（MUST，2026-11-27 定稿）**：合同台账的新增/编辑与采购计划「转合同」MUST 共用 `@/components/ContractFormDrawer.vue`，MUST NOT 在采购计划页另写简化版转合同抽屉（四字段版已废弃）。组件通过 `contract` / `convertPlan` 两个 props 区分编辑与计划转入：计划转入时预填合同名称=计划名称、归属部门=计划需求部门、负责人=计划申请人、签订/生效日期=计划日期、到期日期=计划需求日期、附件与 orgCode 沿用计划；往来单位/所属项目仍由主数据弹窗选择（计划无这两个字段）。保存时组件按模式调 `saveContract` / `updateContract` / `convertPurchasePlan`，`saved` 事件回传合同 VO；父页面在新建/转合同成功后把该 VO 作为 `contract` 回传，抽屉切换为编辑态展示清单与付款计划（后端转合同时已复制计划明细），MUST NOT 让用户关掉抽屉再手工找合同。
   - **表单标签左对齐口径（合同/财务所有模块统一，MUST）**：表单（含抽屉/弹窗内表单）字段标签文字 MUST 左对齐，必填星号 MUST NOT 挤占标签文字位置——必填项与非必填项的标签文字起点 MUST 在同一条竖线上。AntDV 4 的 `required` 靠 `label::before` 的 `inline-block + margin-inline-end` 占位，会推右必填项文字，因此两个应用的 `src/styles/global.css` MUST 统一覆盖（选择器 MUST 带 `.ant-form .ant-form-item` 前缀提高特异性，压过 AntDV CSS-in-JS 运行时的 `:not()` 规则）：`.ant-form .ant-form-item .ant-form-item-label > label { padding-left: 14px }` 预留星号位；`.ant-form .ant-form-item .ant-form-item-label > label.ant-form-item-required::before { position:absolute; left:0; top:50%; transform:translateY(-50%); margin-inline-end:0 }` 让星号落在预留区不占文字流。MUST NOT 让必填标签文字被星号推后、与非必填标签错位（2026-11-27 客户/供应商新增抽屉曾因此被要求整改）。
5. **自检**：按 L1 + L2 检查权限、表格、长文本、响应式、主题、回调、监听器清理、换行符与 BOM。
6. **验证**：`vue-tsc --noEmit` + `vite build` 通过；改 `_shared/` 时 11 个应用全量验证；本地清理守卫拦截时用 `--outDir /tmp/<唯一目录> --emptyOutDir false`。
7. **收尾**：在仓库外 `F:\code\迭代文档\polaris-server\update.md` 顶部追加记录；最终回复列明需发布的应用、**按「双机部署拓扑」确认的发布机器**、无需重启后端、未提交/未部署状态；未经明确指令不提交不部署。提交时备注用中文（格式 `类型(范围): 中文概述`），三端必须分开提交——`polaris-web/` 走 `feat(web)`/`fix(web)` 一个 commit，`polaris-app/` 走 `feat(app)`/`fix(app)` 一个 commit，后端代码及平台侧配套（SQL/Nacos/网关/部署）走 `feat(server)`/`fix(server)` 一个 commit；MUST NOT 把 web 与 app 合进同一个 commit（如 `feat(web/app)` 违规），不混提。

## 列表与选择弹窗 MUST 后端真实分页（2026-12-05 用户定稿，MUST）

- 所有列表页、选择弹窗（`EntityPickerModal` / `MaterialPickerModal` 及自建 picker）MUST 走**后端真实分页**：前端传 `page/size`（+ keyword / 筛选条件），后端返回本页 `records` + 总数 `total`，前端只渲染返回的当前页。MUST NOT 一次性把全量拉到前端再 `slice()` 假分页，也 MUST NOT 后端用 `LIMIT N` 截图当分页。
- **搜索 MUST 服务端过滤**：keyword 下推到查询参数，后端按编号/名称/合同号 `like` 命中后分页；MUST NOT 只取一页再对这一页做前端关键词过滤——目标记录排在截断线之后时会永远搜不到（实证：资产入库验收单弹窗只取最近 200 条，`JD-20261205-900001` 因有 339 条更晚日期被挤出，用户按单号搜索显示「暂无数据」）。
- 选择器 `load(params) => {records,total}` 的 `params` MUST 含 `page/size/keyword`，翻页与搜索都重新请求后端；显示 `total` 用后端返回的总数，MUST NOT 用已加载数组长度。
- 历史接口暂时无法改真分页的，放大 LIMIT 只能作临时兜底，MUST 在代码注释标注「临时 + 待真分页改造」并登记迭代文档待办；禁止把放大后的 LIMIT 当长期方案。

## 主数据弹窗选择口径（合同/财务所有模块统一，MUST）

- 往来单位、所属项目、负责人、归属部门等主数据字段 MUST 用弹窗选择（表格 + 搜索 + 分页 + 单选），MUST NOT 用 `a-select` 下拉或 `a-input` 手输。统一用 `_shared/components/EntityPickerModal.vue`：组件 API 无关，调用方注入 `load(params) => {records,total}` 与动态列 `columns`，`rowKey` 指定唯一字段，`confirm` 回传完整行对象（便于联动带出其它字段）。若业务限制部分行不可选（如资产入库只允许采购合同资产类验收单），调用方 MUST 在 `load` 映射里生成 `disabled` 标记并传 `disabled-key`，弹窗列 MUST 同时展示「入库属性」等标签说明为何不可选；MUST NOT 只在后端过滤却让用户看不到被排除原因。

  - **弹窗 rowKey MUST 用唯一编码，MUST NOT 用名称（2026-11-28 bug，MUST）**：`row-key="name"` 会让同名实体（两个公司下都有「研发部」、同名人员）在 `a-table` radio 选择时被一起勾选。部门用 `code`（`orgRows` 已带）、负责人用 `empNo`。库存字段只存名称时，回填用组件的可选 `initial-match-key="name"`（内部按该字段匹配 `initialValue` 再高亮），落库仍存名称，口径不变。已改：finance 的 ArApView/BudgetView/VoucherView 归属部门、contract 的 ContractFormDrawer 负责人。
- 表单里用 `a-input readonly`（`cursor:pointer`）点击打开弹窗，不再渲染下拉箭头；选中后把所需字段写入表单（value 存名称/编码与库中一致）。
- **选择弹窗从表单弹窗/抽屉内打开必须置顶居中（2026-12-02 截图反馈 + 修复，MUST）**：`EntityPickerModal`（及任何 `a-modal` 选择器）几乎总是从父 `a-modal` / `a-drawer` 里的字段触发。AntDV 4.x 里两个弹窗默认同为 `z-index:1000`，后打开的选择弹窗会被父弹窗压住、只露出左侧一截（值班安排→选择值班人即此 bug）。正确做法：`a-modal` 加 `centered` + `wrap-class-name="entity-picker-modal"`，层级由 `_shared/styles/responsive.css` 的 `.entity-picker-modal.ant-modal-wrap { z-index:2000!important }` 单一规则控制。MUST NOT 用 `display:flex!important` / `inset` / `transform` 覆盖 `.ant-modal-wrap`——外部 `!important` 会压过 AntDV 关闭弹窗时写入的内联 `style="display:none"`，导致遮罩残留、关闭后再次点击无反应（2026-12-02 线上 bug）；MUST NOT 用 `:get-container` 挂到父节点规避。改完须检查各消费应用（service/asset/contract/finance）构建产物 CSS 只含 z-index 规则、不含 display:flex。
- **设计稿同款视图禁止硬编码演示统计（2026-12-02 用户定稿，MUST）**：从 design-web 移植到线上的 `*DesignLike.vue` MUST NOT 保留设计稿里的假指标数字（如「7 单」「96.4%」「1,284 单」「↑18% 较昨日」）与写死的图例/环形图比例。统计一律由 `runtime` 真实数据 `computed` 派生；没有数据源的指标显示「—」并写「暂无 XX 统计」，MUST NOT 造数或沿用静态稿数字。页签计数也 MUST 由真实列表长度生成（固定 key + 动态 label），不能用「全部 18」这类写死标签。
- **设计视图页签统一为下划线 tab（2026-12-02 用户截图定稿，MUST）**：服务台 / 资产中心所有 `a-tabs.seg-tabs` MUST 使用平台下划线样式——选中项蓝字 + 蓝色 2px 下划线，未选中灰字，无蓝底白字方块、无边框块、无背景块；`.ant-tabs-ink-bar` 必须显示，`.ant-tabs-tab` 必须 `background:transparent; border:0`。MUST NOT 再改回 segmented 分段按钮样式（用户已多次反馈）。design-web 的 `panels.css` 与两个线上应用的 `global.css` 必须同口径。
- **设计视图禁止双层滚动条（2026-12-02 用户定稿，MUST）**：`Layout` 的 `.content` 与 `DesignXxxView` 外层容器 MUST `overflow:hidden`，唯一滚动容器为页内 `.ft-scroll`；MUST NOT 因外层 `overflow:auto` 或占位 `min-height` 过大产生第二根滚动条。数据区必须铺满可用高度。统计卡 + 卡片表格类列表页整页 MUST NOT 出现垂直滚动条（见下面 `sd-fill-list` 条目），MUST NOT 再用 `calc(100vh - 320px)` 之类固定高度撑空态——固定高度叠加统计卡/图表后会超出视口重新引发滚动条。
- **统计/图表页内容区必须铺满（2026-12-02 用户定稿，MUST）**：基础统计、报表图表、工作台/资产概览等聚合页 MUST 让内容区撑满剩余可视高度，卡片与图表随可用高度拉伸（外层 `display:flex; flex-direction:column; overflow:hidden`，图表区 `flex:1 1 0; min-height:0`）；MUST NOT 只在顶部显示一屏卡片后底部留白。无数据或空态时同样按剩余高度铺满。scoped 样式穿透 AntDV 卡片 body 时 MUST 用单次 `:deep`（如 `.ad-fill > .ad-grid-2 :deep(.ant-card-body)`），MUST NOT 连续写 `> :deep(.ant-card) > :deep(.ant-card-body)`——后者会被编译器整条丢弃，导致卡片看似拉高但内容仍堆在顶部。
- **统计卡 + 卡片表格列表页整页不滚动，`sd-fill-list` 弹性铺满（2026-12-02 用户截图反馈，MUST）**：服务台「我的工单 / 工单池 / 满意度评价」这类「统计卡 + `a-card` 包裹表格」页面 MUST 整页不出现垂直滚动条、数据区铺满视口。在页内唯一滚动容器 `.ft-scroll` 上追加 `sd-fill-list` 类，样式口径固定为：section `display:flex; flex-direction:column; overflow:hidden`；`.sd-stats`/`.sd-grid-2` 等固定区 `flex:0 0 auto`；直接子 `a-card` 与单次 `:deep(.ant-card > .ant-card-body)` 用 `flex:1 1 0; min-height:0; display:flex; flex-direction:column; overflow:hidden`；再逐层让 `.sd-table-wrap`、`.ant-table-wrapper`、`.ant-spin-nested-loading`、`.ant-spin-container`、`.ant-table`、`.ant-table-container`、`ant-table-content` 都 `flex:1 1 0; min-height:0; display:flex; flex-direction:column`；**table 高度 MUST 条件化：`.ant-table-content > table { height:auto }` 让有数据时数据行按内容自然高度，**仅空态** `.ant-table-content:has(.ant-table-placeholder) > table { height:100% }` 才撑满——MUST NOT 无条件写 `height:100%`，否则数据少（如 1 条）时浏览器会把该行拉伸到整屏高度、中间大片空白（2026-12-03 用户截图反馈，scrollCfg 仅设 x 无 y 时必现）；空态 `.ant-table-placeholder > td` 用 `height:100%; min-height:200px; vertical-align:middle` 填满；分页 `.ant-table-pagination` 用 `flex:0 0 auto; position:sticky; bottom:0; z-index:5` 贴底（分页贴底靠 flex 链，与 table 高度无关）。穿透 AntDV MUST 用单次 `:deep(...)`，MUST NOT 写成连续 `> :deep(.ant-card) > :deep(.ant-card-body)`。线上 `*DesignLike.vue` 与 design-web 同名视图 MUST 同口径同步，改完须用 `vue-tsc --noEmit` + `vite build` 验证，并检查产物 CSS 含完整 `sd-fill-list` 规则（未被编译器丢弃）。
- **工作台内小卡片表格 MUST 用自然高度空态，不套列表页固定高度（2026-12-02 用户截图反馈，MUST）**：工作台（dashboard）`sd-grid-2-1` 内的「我的待办」等小卡片表格 `:pagination="false"`、最多显示 3 行，其空态 MUST NOT 继承列表页 `.sd-design :deep(.ant-table-placeholder>td){height:calc(100vh - Npx)}` 这类随视口膨胀的高度——否则大视口下空态高度远超卡片 body，卡片内部出现滚动条。做法：给卡片加专属 class（如 `.sd-todo-card`），覆盖 `:deep(.ant-table-placeholder){min-height:0}`、`:deep(.ant-table-placeholder>td){height:160px;min-height:160px}` 为固定自然高度，并把卡片 body `overflow:hidden`；线上与 design-web 同名视图同口径。改完须 DOM 实测卡片 body `scrollHeight===clientHeight`（无内部滚动条）。
- **独立菜单 MUST 映射独立页面 section（2026-12-02 用户定稿，MUST）**：权限树/侧栏里分开的菜单（如服务台「分派规则」与「值班配置」） MUST 对应不同路由与不同 `section`，点击后 MUST 切换主体内容；MUST NOT 为省事把两个路径映射到同一个 `section` 导致「点击菜单没反应」。线下设计稿 MUST 与线上菜单和 section 同步拆分，不得再把两个功能画成一张合并页。
- **同一业务对象的列表 / 新增 / 详情 / 处理视图 MUST 合并为一个菜单（2026-12-02 用户定稿，MUST）**：如服务台工单只允许侧栏保留「我的工单」一个菜单，新增与详情 MUST 由列表页「＋ 新建工单」、工单号/「详情」按钮进入隐藏路由或抽屉；工单池与接单处理是同一工单的列表与处理详情视图，侧栏只保留「工单池」，处理视图由列表「处理」按钮进入 `/handle` 隐藏路由；MUST NOT 把「提交工单 / 我的工单 / 工单详情」或「工单池 / 接单处理」拆成两个/三个一级菜单凑数。设计稿侧栏同步只保留一个入口，新增/详情/处理作为内部 section 允许 URL 直达但不显菜单。
- **空态铺满 + 分页固定右下角在整页移植后必须重新验证（2026-12-02 用户定稿，MUST）**：用设计稿组件整页替换 `ResourceTable` 后，原先 `.tbl-empty-mode` 三件套与 sticky 分页会丢失。设计视图所有列表 MUST 保留 `clientList` 分页的 `hideOnSinglePage: false`（空列表也显示分页）；统计卡 + 卡片表格页 MUST 走 `sd-fill-list` 弹性铺满（见上面条目），空态 `.ant-table-placeholder > td { height:100%; min-height:200px }`、分页 sticky bottom:0，确保「暂无数据」铺满内容区、分页固定在右下角，不得只占顶部一小块。MUST NOT 再用 `.ant-table-placeholder { min-height: calc(100vh - 250px) }` 这类固定高度（叠加统计卡后会重新出现整页滚动条）。
- **设计视图 `ft-head + 裸表格` 列表页整页不滚动（2026-12-02 资产中心截图反馈，MUST）**：资产中心「领用归还 / 资产卡片 / 入库管理」这类「tabs/toolbar `ft-head` + `a-table.ft-table` 直接放 `ft-scroll`」页面 MUST 整页不出现垂直滚动条、空态铺满。做法固定为：每个列表 `<section class="ft-scroll ft-bottom">`（走 global.css 已验证的表格 flex 铺满 + 分页 sticky 链），`<a-table class="ft-table tbl-empty-mode">`（`tbl-empty-mode` 三件套让空态 td `height:100%` 铺满、分页贴底）；组件内 MUST NOT 再用 `.asset-design :deep(.ant-table-placeholder>td){height:calc(100vh - 250px)}` 固定高度（叠加 ft-head 后超出 `.ft-page` 可用高度产生整页滚动条），改为 `.ft-scroll.ft-bottom :deep(.ant-table-placeholder>td){height:100%;min-height:200px}`。概览页（`ad-fill`）无表格，保持不动。改完须 `vue-tsc` + `vite build`，并用真实 global.css DOM 实测 `pageHasVScroll=false` 且空态 td 填满内容区。
- **日期字段必须用日期选择器（2026-12-02 用户定稿，全站 MUST）**：所有日期字段（领用日期、盘点日期、值班日期、验收日期、生效日期等）MUST 用 `a-date-picker`，并显式写 `value-format="YYYY-MM-DD"`，让 v-model 直接拿到 `yyyy-MM-dd` 字符串提交；MUST NOT 用 `a-input` + `placeholder="yyyy-MM-dd"` 让用户手输日期（截图反馈「日期不是输入的，是日期选择器」）。同一口径写入 `src/config/pages.ts` 的 `FieldDef.type: 'date'` 分支与所有自建表单；新增日期字段时同步设必填校验。**只到月的字段（会计期间 `yyyy-MM` 等）MUST 用 `a-date-picker picker="month"` + `value-format="YYYY-MM"`（`FieldDef.type: 'month'`），MUST NOT 用普通日期选择器或文本输入**，2026-12-02 折旧管理截图反馈。
- **设计视图表单禁止预填演示值（2026-12-02 用户定稿，MUST）**：从 design-web 移植的 `*DesignLike.vue` 表单字段 MUST 默认空值，MUST NOT 预填示例标题、描述、附件名或任何演示数据；录入引导只能放 `placeholder` / `a-tooltip` 形式的 hint。非业务实际需要的字段（如仅设计稿有的「抄送」占位）MUST NOT 保留在表单中。
- **提交表单下方禁止业务流转说明 alert（2026-12-02 用户截图反馈，MUST）**：提交工单等表单在「提交/保存」按钮上方 MUST NOT 放置 `a-alert` 跨域流转说明（如「该申请将走低值易耗品领用（费用）…不生成固定资产卡片」「将流转至资产中心/采购计划」等），用户明确要求去掉。移除时 MUST 连同仅供该 alert 服务的 computed/常量（如 `kindFlow`/`submitFlow`/`selectedKind`/`AlertType`）一起清理，MUST NOT 留死代码；线上 `*DesignLike.vue` 与 design-web 同名视图同步删除。
- **联动字段变化必须同步关联展示区（2026-12-02 用户定稿，MUST）**：服务分类/服务事项等联动字段切换后，右侧「相关知识推荐」「服务承诺/负责坐席组」等派生展示区 MUST 由同一 reactive 状态 computed 派生并同步切换，MUST NOT 保留写死的上一个分类文案或通用示例。
- **期望完成时间可选且自动计算必须按工作小时（2026-12-02 用户定稿，MUST）**：工单/任务的「期望完成时间」MUST 允许留空或手工选择，MUST NOT 写死演示时间；按优先级自动带出时必须累计“工作小时”，跳过午休、下班后与周末（如 14:00 开始低优 8 小时不能直接加 8 小时得出 22:00），并在用户手改后保留手动值、提供“按优先级重算”入口。时间控件 MUST 用 `a-date-picker show-time` + `value-format="YYYY-MM-DD HH:mm"`，提交给后端的 `LocalDate` 仍取日期部分。
- **设计视图按钮必须接真实后端（2026-12-02 用户定稿，MUST）**：从 design-web 整页移植到线上的 `*DesignLike.vue`，复制页面视觉不等于完成功能；每个业务动作按钮（提交/保存草稿/认领/确认/派单/转派/催单/解决/评价/归还/维修/盘点/报废/新建规则/保存配置等）MUST 调用真实后端接口并在成功后刷新 runtime 数据，状态流转 MUST 对应后端状态机接口，导出 MUST 生成真实文件。MUST NOT 使用 `demo()`、`message.success('xxx')`、只打开空表单却无保存链路等方式伪装保存或流转。平台已有能力（字典、埋点、SLA、审批中心、财务凭证等）允许用 `message.info` 明确指向正确维护位置，MUST NOT 在业务应用内伪造配置写入入口。整页移植后必须逐按钮盘点，禁止残留设计稿演示交互。
- **服务目录卡片/分类计数禁止写死假数据（2026-12-03 用户截图反馈，MUST）**：服务目录卡片 MUST NOT 展示写死的「月均 N 单」等无数据源计数——该值来自 `service.item` 字典 remark 的 `hot`（152-service-item-remark-detail.sql 演示期写入），已确认为假数据并清理；卡片第二行改为展示真实 `sla`（服务时效）。目录配置页左侧「全部/IT/行政/HR N 项」计数 MUST 用 `computed` 按 `services.filter(cat)` 实时计算，MUST NOT 写死 `15/5/7/3` 或 `12/6/5/1`。settings 字典维护弹窗 MUST NOT 再提供「月均单量」输入项，`buildRemark` MUST `delete meta.hot` 防止回写扩散。线上 `*DesignLike.vue`、`serviceRuntime.ts`、`polaris-settings-web/DictView.vue` 与设计稿 `ServiceDesign.vue`、`serviceDemo.ts` 五处必须同步；改字典后 60s 本地缓存自然过期生效，无需重启。
- **弹窗保持紧凑（2026-11-27 截图反馈，MUST）**：`EntityPickerModal` 搜索栏右侧 MUST NOT 放「单击行选中，确定后回填」等常驻提示（`ep-tip`），操作说明只经按钮 `title` 或 hover 呈现。
- **详情空值不写解释性提示（2026-11-28 截图反馈，MUST）**：`a-descriptions-item` 等只读详情字段为空统一显示 `-`，MUST NOT 把「尚未生成（审批通过后由财务域建单回写）」这类流程说明塞进字段值里；需要解释时只放 tooltip 或帮助入口。
- **弹窗宽度三档（2026-11-27 定稿，MUST）**：**大弹窗 1200px** = 物料树+表格双栏的 `MaterialPickerModal`；**中弹窗 800px** = 供应商/项目/人员/部门等主数据单选的 `EntityPickerModal`（搜索框最大宽 260、`a-table` 滚动高 300）；**小弹窗 480px** = 仅需少量字段的简单确认/选择弹窗。MUST NOT 自行引入其它宽度档。
- **弹窗宽度 MUST 用数字绑定 `:width="数字"`（2026-11-27 bug，MUST）**：AntDV `a-modal` 的 `width` 写成字符串 `width="700"` 会渲染成无效 CSS（`width:700` 无单位被浏览器忽略），弹窗被表格内容撑到 `max-width:94vw`（约 1000px），视觉上远大于设定值。所有 `a-modal` 宽度 MUST 用 `:width="数字"` 绑定，`_shared` 的 `EntityPickerModal`/`MaterialPickerModal` 尤其注意，MUST NOT 写回裸字符串。
- **弹窗内分页固定右下角（2026-11-27 定稿，MUST）**：带表格分页的弹窗（`EntityPickerModal`/`MaterialPickerModal`）MUST 遵守与列表页 `.ft-bottom` 相同的规则——表格体高度恒定（`scroll.y` 对应加 `:deep(.ant-table-body) { min-height: <y>px !important }`），分页 `:deep(.ant-table-pagination)` MUST `position:sticky; bottom:0; z-index:5; margin:auto 0 0` 贴底，数据少时也不得上移；MUST NOT 让分页随内容流走。
- **Teleport 弹窗的 footer/内容样式 MUST 用 `:global()`（2026-11-28 bug，MUST）**：`a-modal` 通过 Teleport 渲染到 body，组件根节点没有 `data-v-xxx`，`<style scoped>` 里的 `.batch-modal :deep(.ant-modal-footer)` 编译成 `.batch-modal[data-v-xxx] .ant-modal-footer` 永远匹配不上，样式静默失效（按钮紧贴 textarea 的 `0/200` 计数、反复调 padding 无效）。正确写法：`:global(.batch-modal .ant-modal-footer) { padding: 30px 16px 18px !important }` + `:global(.batch-modal .batch-footer) { display:flex; width:100%; justify-content:flex-end }`。自定义 footer 容器 MUST 加 `width:100%` 才能真右对齐。仅 `a-modal`/`a-drawer` 被 teleport 的根节点需要 `:global`，弹窗内部普通子元素仍可 scoped。`vite build` 后检查产物 CSS 是否带 `[data-v-` 即可验证。
- 合同类型联动：采购合同的往来单位只能选 SUPPLIER/BOTH（label 显示「供应商」），销售合同只能选 CUSTOMER/BOTH（label 显示「客户」）；切换类型时清空已选避免角色错配。服务端也做同样校验，前端过滤不是唯一防线。
- 负责人选中后 MUST 自动带出其所属部门写入归属部门（只读、不可手改）；部门为空时给出提示不允许保存。
- **申请人/处理人只展示姓名，组织字段自动带出所在部门（2026-12-02 用户定稿，MUST）**：`申请人`、`处理人`、`值班人`、`备份人` 等人员字段在表单与弹窗中 MUST 通过 `EntityPickerModal` 弹窗选择，MUST NOT 用 `a-input` 手输或 `a-select` 下拉；字段只写入/展示姓名，MUST NOT 拼接「姓名 · 部门」「姓名_部门」等组合值；关联的「所属组织 / 所属部门」MUST 由所选人员的 EHR 部门（`orgName`）自动带出并只读，MUST NOT 让用户手选公司/集团等上级组织。默认值可用当前用户姓名，部门从 EHR 在职人员数据按姓名/工号匹配带出；无匹配时留空待用户选择，不得写死演示公司或部门。派单/转派/分派规则/值班安排中的处理人类字段同口径，选中后只回填姓名并按业务需要带出部门。
- 财务侧选项多为一次性加载的候选，用 `useEntityPickers.ts` 的 `paginatePicker`/`orgRows` 做本地过滤分页；合同侧可直连后端分页接口。
- 字典枚举字段（企业类型、结算账期、账期天数、付款阶段、评级等）不属于主数据实体，MUST 用 settings 字典下拉，MUST NOT 手输；与主数据弹窗口径不冲突。往来单位档案「结算账期」复用 `finance.credit_period`（30/60/90/180/365），存量「30 天账期」文本在展示/编辑时归一化为档位值（提取数字匹配字典 value）后再保存；提交时若字典已加载 MUST 校验选中值为字典档位，字典加载失败可降级放行。

## 合同台账采购/销售菜单拆分口径（2026-11-27 落地，MUST）

- 合同台账在 SSO 权限树拆为父菜单 `contract:ledger:list` + 两个二级菜单 `contract:ledger:purchase:list` / `contract:ledger:sales:list`；侧栏 MUST 按权限树 `parentCode` 渲染 `a-sub-menu`，前端只写权限码→路由/图标映射（父码映射 `/contract` 仅作目录，子码映射各自路由）。业务接口 `@Permit` 仍用父码，角色授权 MUST 同时含父子码，否则子菜单可见但接口 403。
- 两个二级菜单 MUST 复用同一个 `ContractLedgerView`（路由 `meta.contractType` 固定 `PURCHASE`/`SALES`），组件监听 `route.path` 变化按新类型重查（Vue Router 复用同一组件实例，`onMounted` 只触发一次）。列表 MUST 隐藏类型筛选（菜单已定类型），列名、搜索占位、表单与详情标签按类型显示「供应商」/「客户」，新增表单锁定当前菜单类型并清空往来单位避免角色错配。

## 收付款计划菜单拆分口径（2026-11-29 落地，MUST）

- 底层仍是**一张 `contract_payment_plan` 表 + `direction` 列**（PURCHASE=FK 付款计划 / SALES=SK 收款计划），MUST NOT 为收/付款复制表或接口。侧栏按合同台账范式拆为父菜单 `contract:payment:list`（名称「收付款计划」）+ 二级菜单 `contract:payment:purchase:list`（付款计划）/ `contract:payment:sales:list`（收款计划）；按钮码 `contract:payment:edit`、`contract:payment:attachment:upload` 仍挂父菜单，接口 `@Permit` 仍用父码，角色授权 MUST 同时含父子码与按钮码。
- 两个二级菜单复用同一 `PaymentPlanView`，路由 `/contract/payment`、`/contract/receipt` 由 `meta.direction` 固定方向；旧 `/payment-plan` 仅做重定向。页面 MUST 用 `listContracts({ type: direction })` + `listPaymentPlans(contractNo, direction)` 双重隔离，并按 `p.direction` 前端二次过滤；`direction` 不传时后端不过滤，合同详情 `ContractDetailDrawer` 内嵌的 `PaymentPlanEditor` 保持原行为。
- 文案按方向切换：付款显示「付款节点/本期付款金额/应付日期/已审批待付/已付款」，收款显示「收款节点/本期收款金额/应收日期/已审批待收/已收款」；审批提示埋点分别读 `contract.payment.approval-amount` 与 `contract.receipt.approval-amount`。列表仍用中性列头「计划单号/本期金额/计划状态」，统计卡与空态按菜单方向显示收款或付款。

## 合同状态流转口径（2026-11-27 落地，MUST）

- 合同详情里的「状态」MUST 只读展示（`a-tag`），MUST NOT 用 `a-select` 让用户直接选 DRAFT/PENDING/EFFECTIVE/EXECUTING/COMPLETED/TERMINATED；状态是流程结果，不是可编辑业务字段。
- 状态流转 MUST 由明确按钮或服务端条件推进，**按钮统一放在合同列表操作列**（详情纯只读不放任何状态按钮；草稿编辑页 footer 另有「提交审批」入口）。按当前状态收敛：草稿→「提交审批 / 编辑 / 删除」；采购/销售合同审批中均不提供手工审批按钮（接入审批中心后等回调，只保留「审批信息」）；已生效 / 执行中→「验收 / 终止合同」；已完成/已终止无按钮。**「编辑 / 提交审批 / 删除」MUST 仅在 `status === 'DRAFT'` 显示**（2026-11-27 用户定稿），非草稿合同是业务凭证不可编辑/删除；服务端 `update()`/`delete()` 同步硬校验。危险流转（终止）先 `Modal.confirm`，确认后再调状态接口。
- **执行中 / 完成不提供手工按钮（2026-11-27 定稿）**：首次验收由服务端自动推进「已生效→执行中」，全部付款结清自动推进「执行中→完成」，前端 MUST NOT 再显示「开始执行 / 完成合同」按钮。已生效/执行中的合同在列表操作点「验收」打开独立抽屉，复用 `ContractItemsEditor` 并传 `contract-status`，此时只开放验收与验收记录、隐藏清单增删改。
- **清单/付款按钮按状态显隐（2026-11-27 定稿）**：`ContractItemsEditor` 收 `contract-status`，新增/编辑/删除仅 DRAFT（`canEditItems`），验收仅 EFFECTIVE/EXECUTING（`canAccept`）；`PaymentPlanEditor` 收 `contract-status`，「发起申请」仅 EFFECTIVE/EXECUTING 显示，且服务端会再校验验收完成度。前端显隐只是可见入口，服务端校验才是防线。
- 前端按钮 MUST NOT 自行拼状态值绕过状态机，统一调 `changeContractStatus(id, target)`；服务端按状态机白名单校验，前端按钮集合只是可见入口，不是唯一防线。
- 提交审批（`target=PENDING`）前端校验：列表操作列用 `row.itemCount` / `row.paymentTermList` 静态判断；编辑抽屉清单用 `listItems(contract.no)` 实时查，为空 `message.warning('请先维护合同清单，再提交审批')` 并中止，不弹确认框。**付款节点 MUST NOT 用 `listPaymentTerms` 静态查库判断（2026-11-28 bug）**：用户在 `PaymentTermsEditor` 填了节点看到「合计 100%」却没点「保存节点」，库中仍为空，静态查库会误拦「请先配置付款节点」。正确做法：`PaymentTermsEditor` 通过 `defineExpose({ save })` 暴露保存能力（`save(silent)` 校验比例=100%/含验收款/比例>0，返回 boolean），`ContractFormDrawer` 用 `termsRef` 在提交审批前 `await termsRef.value.save()` 自动保存编辑态节点，失败才中止；确认弹窗 `onOk` 内再保存一次防期间修改。付款计划可后建（在付款申请页发起时创建），MUST NOT 作为提交审批的前置校验。
- **所有合同提交审批一律进审批中心（2026-11-28 用户定稿）**：确认文案 MUST NOT 再出现「未达审批线直接生效」等绕过审批的措辞，统一为「提交后将进入审批流程，由审批中心审批通过后合同才生效，确认吗？」。提交后状态停在 PENDING 等回调，前端不得假设低金额合同会直接生效。
- 验收弹窗的「验收日期」MUST 必填：`a-form-item` 带 `required` 星号，`submitAccept` 未选日期时 `message.warning('请选择验收日期')` 并中止；后端 `accept()` 同步硬校验 `ACCEPTANCE_DATE_REQUIRED`，前端校验只是可见入口（2026-11-27 用户定稿）。验收结果值 MUST 用中文：采购「合格/不合格」、销售「通过/不通过」，与后端入库、付款埋点及推应收口径一致。
- **已发起审批的单据 MUST 在操作列提供「审批信息」入口（2026-11-27 用户定稿，全站通用；2026-11-29 修正）**：任何接入审批中心的业务列表（付款计划、采购计划、采购/销售合同、报销等），操作列 MUST 有只读「审批信息」按钮，**MUST NOT 用 `status !== 'WAITING'/'DRAFT'` 之类初始态做显隐条件**——驳回/撤回后单据回退到初始态，入口一旦消失用户就看不到驳回意见；统一"只要能反查到审批实例就能点开"，反查不到由接口提示「尚未发起审批」。**详情页面 MUST 与审批中心「我发起的」点开的详情是同一张页面（2026-11-27 用户定稿）**：展示表单快照（版式配置 sections / 未配置时铺开 formData）、流程进度步骤条（发起申请 + 各审批节点）、每个步骤的审批人/状态/意见；MUST NOT 另造「标题+状态+发起人+tasks timeline」的简化抽屉。取数口径：业务域后端按 `bizType+bizId` 反查拿 instanceId（`approvalApi.latest`，多模板取雪花 ID 最大，String 下发防精度丢失），前端用该 ID 调账号中心 `GET /api/accounts/approvals/{id}` + `/context` 渲染同款详情——与审批中心共用同一套接口/版式，不做第二套展示。合同域范式：后端 `ContractApprovalInfoSupport.latest/toVO` 收口 + `GET /api/contract/{resource}/{id}/approval` 反查 ID；前端共用 `components/ApprovalDetailDrawer.vue`（props `open/instanceId/width`，`v-model:open`，不渲染通过/驳回/转办/加签；但保留发起人撤回入口），三个列表（付款计划/采购计划/合同台账）都复用它，MUST NOT 复制详情模板；已删除的旧 `ApprovalInfoDrawer.vue` 不得再引入。**撤回（2026-11-29 用户定稿：没有撤回不合理）**：详情抽屉在 `detail.status === 0`（进行中，含尚未有人审批）且是发起人时 MUST 显示 danger「撤回审批」按钮，口径与 EHR `ApprovalDetailDrawer`/审批中心一致；点击 `Modal.confirm` 后调 `withdrawApproval(id)` → `POST /api/accounts/approvals/{id}/withdraw`（账号中心代理 settings `engine.withdraw`，服务端二次校验发起人 + 进行中并取消全部待办、置为已撤回、回调业务方 PENDING→可编辑态）。撤回成功后组件关抽屉并 emit `done`，各父列表 MUST 绑 `@done="load"` 刷新状态。前端只控制入口显隐，权限与身份 MUST 由后端校验；终态/已通过的审批单 MUST NOT 显示撤回。**雪花 ID 比对坑（2026-11-29 实测）**：settings `ApprovalInstanceVO.applicantId` 经 `@JsonSerialize(ToStringSerializer)` 下发**字符串**，而 `/api/auth/me` 的 `AuthUser.accountId` 是 Long **直出数字**，19 位 JS 精度丢失导致 `String()` 两侧不等、按钮静默消失；MUST 用 `aid===mid || Number(aid)===Number(mid)`，并用 `applicantName === 登录名` 兜底。**列表撤回入口（2026-11-29）**：审批中（PENDING）行操作列额外给「撤回」链接，复用 `composables/useApprovalWithdraw.ts`（合同/财务各一份，反查实例→校验 status===0+发起人→确认→withdraw→刷新），服务端按 Long 精确校验所以前端放宽安全。注意：详情接口有「参与者」校验（发起人/审批人/委托人/抄送人），非参与者打开显示空态，与审批中心口径一致。**详情抽屉右下角同样 MUST 有「查看审批」按钮**（与操作列同口径，不受业务状态限制，复用同一详情抽屉），用户从详情即可查看审批过程、驳回原因，无需退回列表（2026-11-27 补充，2026-11-29 修正）。**财务域报销范式（2026-11-29 落地）**：报销单超阈值走审批中心后，finance-web 操作列 `status!=='DRAFT'` 显示「审批信息」，复用 `components/ApprovalDetailDrawer.vue`（与合同域同款，含撤回）；反查走 `fetchExpenseApprovalInfo(id)` → `GET /api/finance/expenses/{id}/approval`（后端 `ExpenseServiceImpl.approvalInfo` 双 bizType 取最大 ID，带 dataScope）。报销发起审批 MUST 传 `applicantId=AccountContext.getAccountId()`（否则撤回校验失败），回调撤回 `result=3` 回退 `DRAFT`、驳回/终止仍 `REJECTED`。
- **接入审批中心后 MUST 撤掉手工审批按钮（2026-11-27 定稿）**：单据提交后审批/驳回由审批中心回调推进，列表操作列与详情 footer MUST NOT 再显示「审批 / 驳回 / 审批通过」手工入口（否则绕过审批中心、无审批记录）。服务端同步拒绝在途实例的 `approve/reject/changeStatus`。采购计划 PENDING 只保留「审批信息 + 转合同（APPROVED 时）」，销售合同 PENDING 无手工动作按钮。
- **撤手工审批按钮 MUST 同时保留「提交审批」入口（2026-11-28 踩坑）**：撤掉的是「审批/驳回/审批通过」等中途手工决策按钮，NOT 初始态的「提交审批」。每个接入审批中心的单据（DRAFT/REJECTED 等初始态）MUST 在操作列与详情 footer 保留「提交审批」按钮，点击调后端 `POST /{id}/submit` 走审批中心发起。采购计划曾因只撤按钮未补提交入口，导致草稿单据只有「详情」、流程卡死无法往下流转。判定口径：初始态（DRAFT/WAITING/REJECTED）=「提交审批」；在途/终态 =「审批信息」，APPROVED 才出下游动作（转合同/付款等）。
- **创建/编辑抽屉 MUST 提供「保存并提交审批」直达按钮（2026-11-30 用户定稿，合同/财务所有带审批功能通用）**：凡创建/编辑后需另点「提交审批」的业务（采购计划、项目档案、供应商黑名单、报销、应收应付、收付款计划等），抽屉 footer MUST 有「保存草稿/保存」与「保存并提交审批」两个按钮（原"提交报销单"这类实为保存的按钮文案改为"保存草稿"，避免误解）。实现范式：抽出 `validateForm()`（或 `validateAndBuild()`）与 `buildPayload()` 复用，新增 `saveAndSubmit()` = 校验 → 保存（新增取返回 VO 的 `id`，编辑用 `editingId`）→ 紧接调 `submitXxx(id)`；提交失败时**草稿已落库 MUST NOT 回滚**，提示「已保存，但提交审批失败：…请在列表中重试」并关抽屉，列表「提交审批」入口兜底。按钮显隐 MUST 用 `store.can('对应submit权限码')`：黑名单保存码 `contract:blacklist:edit` 与提交码 `contract:blacklist:submit` 不同，必须按提交码显示；其余模块两码相同。新建态若已实现「保存并发起」（如付款计划）则保留该文案，编辑态补同样的「保存并发起审批」。已有复合实现的合同编辑抽屉（`ContractFormDrawer.submitAndApprove()`）不再重复改造，但新建/转合同态因必须先维护清单与付款节点，MUST NOT 在保存瞬间发起审批。

## 审批业务字段变更同步口径（2026-11-29 落地，MUST）

- 任何接入审批中心的业务（合同、采购/销售合同、收付款计划、采购计划、报销、项目档案等），业务页面 / 新增编辑表单 / 详情抽屉**增加或移除字段时 MUST 同步增加或移除该业务审批单详情的对应字段**，MUST NOT 只改业务页面而让审批详情停留在旧字段集。
- 同步落点（settings 侧）：审批页面配置 `cfg_approval_page`（`view='APPROVAL'` 的 `config.sections[].fields[]`）、业务场景字段定义 `cfg_biz_scene`（`form_schema` / `field_schema`）、值来源（字典 `cfg_dict_type` / `cfg_dict_item` 或主数据 `table_bindings` 的 `MAIN_ROW` / `BIZ_ROW`）。新增字段 MUST 有字段 key、中文 label、正确 format 与 valueSource，审批详情要能取到真实值并显中文标签；移除字段 MUST 从上述配置一并删除，MUST NOT 留空占位或残留列。
- 同一业务的多档模板 MUST 同步保持一致（如 `contract_payment_default` / `contract_payment_senior`、`contract_receipt_default` / `contract_receipt_senior` 共用一份页面配置）；分档只体现在模板选择与审批线，不体现在详情字段集。
- **版式列数 MUST 与业务页面一致**：业务页面 / 详情抽屉是 1 列展示的，审批单对应 section 的 `config.sections[].columns` MUST 设为 1，字段 `span` 同步收敛（MUST NOT 跨列）；业务页面是多列时才按实际列数（1~3）配置。MUST NOT 沿用设计器默认 `columns=3` 或照抄其它单据的列数；字段增删后要重新确认列数仍与页面一致。
- 交付自查：字段变更后 MUST 用审批实例调 `/internal/approval/instances/{id}/context` 验证字段值与 label（详见后端 Skill 同节）；配套 SQL 迁移 MUST 幂等并在执行前备份 settings 相关表。**审批配置未同步的页面字段变更视为未完成，MUST NOT 交付。**

## 付款节点与销售客户验收交互口径（2026-11-27 落地，MUST）

- **合同编辑抽屉内付款节点配置**：`PaymentTermsEditor` 嵌在合同清单之后（合同编辑抽屉不显示付款计划区），仅 DRAFT 可编辑；保存前 MUST 校验比例合计 100%、包含验收款、每项比例 > 0，比例合计非法时红色提示。金额由服务端按清单合计锁定；**编辑态「锁定金额」列 MUST 实时预览**（`listItems` 求 amount 合计 × 比例，四舍五入两位，带「预览」标记，hover 说明"保存后锁定"），不能显示后端旧快照的 ¥0 让用户以为算错（2026-11-28 截图反馈）。清单增删后须刷新预览合计：`ContractItemsEditor` 在 add/edit/delete 后 emit `changed`，表单层维护 `itemsVersion` 传给节点组件 watch 重算合计（只重算合计，不覆盖用户正在编辑的比例/阶段）。只读态直接显示后端 `amount`。`contract_header.warranty_due_date` 用独立日期字段（质保金节点需填，到期后才可申请），详情抽屉也要展示。合同详情只读复用同一组件传 `readonly`，MUST NOT 复制第二张节点表。
- **提交审批前置校验（2026-11-28 用户定稿）**：DRAFT 合同点「提交审批」前 MUST 校验已有清单 AND 付款节点（`ContractVO.paymentTermList` 非空），缺项分别提示「请先维护合同清单」「请先配置付款节点，再提交审批（比例合计 100%，须含验收款）」，不弹确认框；服务端 `changeStatus(PENDING)` 同步硬校验防绕过。已生效存量合同不受影响。
- **付款申请按节点选择**：`PaymentPlanEditor` / `PaymentPlanView` 申请时 MUST 先 `listPaymentTerms(contractNo)`，选择 `termId` 后阶段与可申请金额由节点决定；阶段展示用 `paymentStageLabel`，MUST NOT 再让用户手输阶段。`WARRANTY` 未到期节点置灰不可选；`GOODS` 阶段 MUST 出现已签收清单行多选（`itemIds`，`signedQty > 0`，签收与验收独立），否则后端 8434/8440；金额按 `min(节点可申请余额, 所选行金额 × 节点比例)` 带出，随勾选实时重算；节点余额已扣过已申请额，**MUST NOT** 再减一次，否则最后一行额度被扣成 0 无法发起。金额上限 = 节点「可申请金额」而非合同剩余金额，超限后端 8432。编辑 WAITING 计划 MUST 把该计划 ID 同时传给 `listPaymentTerms`/`listAppliedPaymentItems` 的 `excludePlanId`，排除自身占用，否则节点显示可申请 ¥0 无法保存。列表/详情展示节点名称与所选清单行。存量无节点合同沿用原「全验收」逻辑，不必强制补节点。
- **合同编辑抽屉不显示付款计划区（2026-11-28 用户定稿）**：付款节点取代手工付款计划后，`ContractFormDrawer` 编辑态 MUST NOT 渲染 `PaymentPlanEditor`（原空区块无意义，用户截图要求去掉）；付款计划只在「付款申请」页发起时创建，`ContractDetailDrawer` 仍传 `readonly` 只读展示。删区块时同步移除未用的 import。
- **到期提醒独立列（2026-11-28 截图反馈）**：付款计划列表的 `overdue` / `dueSoon`（「已逾期」红色 / 「临近到期」橙色）MUST 单独成列展示，MUST NOT 混在「应付日期」列里；新增列后必须同步加宽 `scroll.x`（1410→1530）与列宽合计，避免 sticky 操作列被挤压。
- **销售客户验收**：`ContractItemsEditor` MUST 收 `contractType`，`SALES` 时弹窗标题「客户验收」、结果「通过/不通过」、显示「客户验收单号」选填；提交 `customerNo`。验收记录弹窗在销售下列出客户验收单号、应收单号（仅存量历史自动推应收数据）、推应收失败原因（hover tooltip）与「重试推应收」按钮（`pushAcceptanceAr`，仅存量 `ar_error`），只读态隐藏重试；新验收无 `arNo`/`arError` 时显示「按收款计划建应收」，MUST NOT 显示「待推送」，成功提示也不得写「应收将自动推送」。验收记录按钮只读态也要可见。**2026-11-28 起停用验收自动推应收**：销售收款统一走「付款申请」页建收款计划（SK，`PaymentPlanVO.direction='SALES'`）→ 审批 → 财务应收单按该计划建；`PaymentPlanView` 列头用中性措辞（计划单号/本期金额/计划状态），按 `direction` 决定「收款/付款」文案；合同详情 `ContractDetailDrawer` 按合同类型传 `planWord` 给 `PaymentPlanEditor`，销售显示「收款计划/本期收款金额」，采购显示「付款计划/本期付款金额」。收付款计划列表与合同详情只读表均展示 `PaymentPlanVO.settledAmount`（财务过账/核销回写的累计结算金额），销售合同的核销进度不再依赖验收单 `arNo`。财务 `ArApView` 的 AR 表单 MUST 选收款计划（`fetchReceivablePaymentPlans`），当前应收取该计划剩余额度，与 AP 按付款申请对称；MUST NOT 再取合同 `pendingAmount`（清单合计）当当前应收。
- **到货清单行下拉过滤已申请行（2026-11-28 用户定稿）**：`PaymentPlanView.vue`/`PaymentPlanEditor.vue` 的 `goodsRows` MUST 用 `listAppliedPaymentItems(contractNo, excludeId?)` 返回的 ID 过滤掉已被付款申请占用的清单行；编辑待申请计划时传自身 id 排除占用，避免自己已选的行消失。服务端 `validateGoodsItems` 同步硬校验防绕过。
- **付款申请额度为 0 必须提示原因（2026-11-28 用户定稿）**：`PaymentPlanView.vue` 与 `PaymentPlanEditor.vue` 的「可申请金额」为 0 且选中了付款节点时，MUST 显示 `a-alert` 警告「该付款节点已发起付款申请（已占用 X 元），当前可申请金额为 0，请重新选择清单行或到付款计划列表查看」，并在 `submit/submitApply` 开头先拦截该提示，MUST NOT 退化为「请填写必填项：本期付款金额」。占用额 = 节点金额 - availableAmount（WAITING 等状态均占用）。
- **权限与显隐**：验收按钮统一 `EFFECTIVE/EXECUTING` 且 `deliveredQty < qty` 且 `!acceptanceDone`（列表由 `acceptanceDone` 派生字段隐藏），销售验收通过后同样隐藏，不再显示「验收完」的中间状态或手工完成按钮。**签收是验收前置（2026-11-28 定稿）**：列表「验收」按钮 MUST 再加 `record.acceptReady`（存在任一行已签收即出现，按行单独验收；MUST NOT 用整单 `signDone` 卡验收，签收入口仍由 `!signDone` 控制）；`ContractItemsEditor` 逐行验收按钮 MUST 再加 `signedReady(row)`（该行 `signedQty > 0`，存量已验收行兼容），验收抽屉「本次验收数量」上限 = `min(qty, max(signedQty, deliveredQty)) - deliveredQty`，并展示「已签收」只读字段与前置提示。所有调用 `ContractItemsEditor` 的地方（合同编辑抽屉、合同台账验收抽屉、合同详情抽屉）MUST 传 `contractType`，否则销售会误显示采购的「合格/不合格」。

## 作者/发起人身份精确比对口径（所有应用统一，MUST，2026-12-01 wiki 返工定稿）

- 前端要判断「当前登录人 == 业务数据里的作者/发起人/上传人」（如 wiki 历史版本入口、审批撤回按钮、本人可见 tab）时，**MUST 用精确账号 ID**，MUST NOT 用 `/api/auth/me` 的 `me.accountId` 数字值：该字段是 `Long` 直出 JSON number，19 位雪花 ID 经 JS `JSON.parse` 丢精度（`2119703016825098241`→`...200`），与后端按字符串下发的 `authorId/applicantId` 比对恒 false，入口静默消失（2026-12-01 wiki 作者本人看不到「历史版本/回滚」即此根因）。
- 精确取法：从 **JWT `sub` claim** 读（登录令牌 `sub=String.valueOf(accountId)` 是字符串，不丢精度）。在 `utils/token.ts` 抽 `readClaims()` + `getAccountId()`，`stores/user.ts` 暴露 `accountId`（JWT sub 优先，回退 `me.accountId`）；比对用 `String(row.authorId) === store.accountId`。注意 client_credentials 机器令牌的 sub 是 appId，业务页面走登录令牌。
- 兜底 MUST 用**中文昵称** `store.displayName` / `getNickname()` 对 `authorName`，MUST NOT 用 `store.username`（登录名，与业务表存的中文作者名不等）。
- 后端侧 `AccountContext.getAccountId()` 是 Long 精确值，服务端校验不受影响，不要因为前端看不到就放宽服务端身份校验。

## 当前登录人/部门默认带出口径（合同/财务所有模块统一，MUST）

- 「申请人/需求部门/归属部门」默认当前登录人及其部门时，MUST 先调服务端 `my-profile` 端点（finance `/api/finance/expenses/my-profile`、contract `/api/contract/purchase-plans/my-profile`）取服务端按 `AccountContext` 从 EHR 反查的值；本地用 `store.me.accountId` 匹配 `employees` 推导仅作 EHR 不可用时的兜底。
- **MUST NOT 只用 `accountId` 本地匹配带出部门**：19 位雪花 ID 在浏览器以 number 解析会丢精度，匹配失败时部门静默为空（2026-11-27 采购计划「需求部门」带不出来即此根因）；申请人有 `store.displayName` 兜底才显示正常，容易掩盖部门缺失。
- `openCreate` 类方法改为 async 先等 profile 返回再打开抽屉，避免 readonly 输入框在 profile 到达前先渲染空值。

## 单号配置备注口径（所有配置页统一，MUST，2026-12-02 用户定稿）

- settings-web「单号配置」新增/编辑表单 MUST 把「备注」设为必填，并读写 `cfg_code_rule.remark` 持久化字段；列表展示优先取数据库备注，元数据表注释/前端映射只允许作为未迁移存量数据的兼容兜底，MUST NOT 代替持久化备注。

## 财务报销特有口径（2026-11-27 落地）

- 发起报销先调 `/api/finance/expenses/my-profile` 取服务端反查的申请人/归属部门，禁止再用 `store.me.accountId` 本地匹配 EHR 员工（19 位雪花 ID 会丢精度导致部门为空）。
- 报销类型 MUST 读 settings 字典 `finance.expense_type`；会计科目是**只读展示**，由报销类型 `remark` 映射经后端带出，不给非财务人员暴露科目下拉。
- 报销凭证附件 MUST 调 `/api/finance/expense/files/upload`（FileReader→base64），表单只暂存 `fileId` 与签名预览 URL，提交 `fileIds` 数组；不得直连文件服务或另存 URL。

## 统一附件上传口径（2026-11-27 落地）

- 上传组件统一用 `_shared/components/AttachmentUpload.vue`（API 无关，调用方注入 `upload` 函数与 `fileIds` v-model；错误通过 `error` 事件交给应用提示，共享组件不 import 应用 UI 库）。
- 业务表单只存 `fileId` 数组，FileReader→base64 调业务服务代理接口；预览走后端签发的 `attachmentUrls`，MUST NOT 直连文件服务或把签名 URL 当长期地址存库。
- 采购计划新建抽屉（2026-11-27 追加）：上传附件区 MUST 放在「计划明细（从物料库选料）」上方，明细行与计划金额在其后。
- `AttachmentUpload` 自带 `a-form-item`（含 `label`），调用方 MUST NOT 再用 `<a-form-item label="...">` 包裹，否则出现重复标签（2026-11-27 新增凭证抽屉出现两个「凭证附件」被用户指出）；直接把组件放在表单内并用 `label` 属性命名即可。
- **附件上传说明不常驻（2026-11-27 截图反馈，MUST）**：`AttachmentUpload` MUST NOT 用 `#extra` 把「支持 jpg/png/...（最多 N 个，单文件不超过 M MB）」常驻在表单下方；格式/数量/大小说明只放上传按钮的 `title`（hover 呈现），组件内不再渲染 `#extra`。与弹窗 `ep-tip` 常驻提示口径一致。
- 合同侧三类附件走 `uploadContractAttachment(file, owner)`，owner 取 `purchase-plan`/`contract`/`acceptance`；上传按钮按独立权限码显示，列表加附件列时同步加宽 `scroll.x` 与 `--ft-min-width`。

## 预算科目业务归属口径（2026-11-27 落地）

- 预算科目是财务模块选择/维护的字段，**合同域（采购计划、合同台账）的表单、列表、详情 MUST NOT 出现预算科目**，前置业务员不掌握该概念；由财务域主数据页面与预算归集侧使用。
- 合同应用 MUST NOT 请求预算科目选项接口；design-web 设计稿中合同/计划的预算科目字段也须同步移除，避免「设计稿字段全补」时把错误归属字段补回。

## 合同/财务闭环字段完整性口径（2026-11-27 落地）

- 表单字段以设计稿为准，设计稿画出的字段 MUST 全部有录入位与列表/详情展示，不能只做流程；长文本列 `.cell-ellipsis` + `a-tooltip`，加列同步加宽 `scroll.x` 与 `--ft-min-width`。
- 合同付款计划：新增付款事由、关联凭证、附件列与录入（`uploadContractAttachment(file, 'payment-plan')`）；合同详情加执行步骤条，来源计划转入展示 `planNo`；变更所属项目时支持填变更原因（`updateContract(..., { remark })`）。
- 付款申请表单（2026-11-27 追加）：付款阶段 MUST 读 settings 字典 `contract.payment_stage` 下拉（列表/详情显示 label，不显示裸 value）；「应付金额」改名为「合同剩余金额」，选中合同后用合同 VO 的 `pendingAmount`（合同金额 - 已付 - 在途）只读自动带出；另加必填「本期付款金额」与必填「应付日期」，本期金额 MUST <= 合同剩余金额。合同详情内嵌编辑器通过父级传入 `remainingAmount`，不另造查询接口。
- 付款申请派生金额口径（2026-11-27 追加）：付款申请/付款计划表单 MUST 有只读「剩余未付金额」= 合同剩余金额 - 本期付款金额，随两者变化实时重算（金额按 2 位小数四舍五入，避免浮点误差）；该字段为纯展示派生值，MUST NOT 落库或作为提交参数，服务端仍以本期付款金额 <= 合同剩余金额为准校验。
- 付款计划列表页按钮口径（2026-11-27 追加）：MUST NOT 同时放「新增计划」与「发起付款申请」两个都打开同一抽屉的按钮；列表页只保留「发起付款申请」，点击后保存计划并立即发起申请（保存到 WAITING 后调 apply），抽屉标题/按钮文案与行为一致。仅生成待申请计划（WAITING）的入口放合同详情的付款计划编辑器，再由列表行「发起申请」推进；发起失败（如验收未完成/合同状态不符）时保留已存的 WAITING 计划供重试。付款申请不以验收单过账（POSTED）为前提——验收登记完成即可发起，过账在应付单之后发生。
- 凭证：凭证类型读字典 `finance.voucher_type`，状态草稿/待审核/已入账（DRAFT/REVIEW/POSTED），列表展示审核人/过账人、附件列，新增/详情可上传凭证附件；操作列按状态给 提交审核/审核/过账。
- 报销（2026-11-27 追加）：报销类型读 `finance.expense_type` 并映射会计科目；「报销事由（字典）」`finance.expense_reason` 与类型重复，MUST NOT 出现在新建表单（历史列与字典保留兼容存量数据），自由文本「费用事由」保留用于凭证摘要/搜索。发票类型/税率读公共字典；**税额 = 金额 × 税率（字典值为百分数）自动计算且只读**，金额或税率变化即重算，MUST NOT 提供手输位。字典项走 `fetchPublicDict(typeCode)`，新增字典 MUST 已在 `PublicReferenceController.DICT_ALLOWED` 白名单，否则返回空数组。
- 应收应付旧口径（2026-11-27，已被下条覆盖）：往来单位曾取 `/api/finance/partners/options?role=...` 手工选。
- 应收应付新增单（2026-11-28 用户定稿）：字段顺序 MUST 为 类型 → 合同 → 往来单位 → 当前应收/应付 + 本次实收/实付 + 剩余应收/应付 → 会计科目 → 摘要 → 发票号/发票类型 → 账期天数/到期日 → 发生日期/归属部门 → 附件。**除摘要外全部必填**（前端逐项列缺失字段 + 后端 `validateStrict` 双重校验）。先选类型再选合同：应付只出 PURCHASE 合同、应收只出 SALES 合同（`filteredContractOptions` 按 `c.type` 过滤）；选中合同自动带出 `partnerName` 且往来单位只读，MUST NOT 再提供手工选择弹窗；类型切换清空合同、往来单位与金额。账期或发生日期变化推算到期日（`date + creditDays`），到期日必填且可手改。附件用 `_shared/components/AttachmentUpload.vue`，上传函数注入 `uploadArApAttachment`（`/api/finance/files/ar-ap/upload`）。会计科目取 `subjectOptions()`，账期取字典 `finance.credit_period`。
- 应收应付金额三栏（2026-11-28 用户追加）：AR **当前应收**取合同选项 `pendingAmount`（合同清单合计 − 已付款 − 在途付款，只读）；AP **当前应付**取所选付款申请金额而非合同余额。本次实收/实付为可输金额且选中后默认自动填满当前金额，剩余应收/应付 = 当前 − 本次（只读派生不落库）；标签随类型切换（AR 应收/实收，AP 应付/实付），本次金额 `:max` 为当前金额且提交时二次校验不超限。数据源由合同域透出，MUST NOT 在前端自行虚构金额。
- 应付单付款申请选择（2026-11-28 定稿，同日改为按剩余额度分批建单）：AP 表单在合同后增加「付款申请」下拉（`fetchPayablePaymentPlans`，`/api/finance/ar-ap/payment-plan-options`，列已审批待付且 `remainAmount > 0` 的 FK 单），必选。同一付款申请可分批建多张应付单：选项 `createdAmount/remainAmount` 由财务域透出，下拉 label 显示「可建 ¥剩余（申请 ¥总额）」，选中后「当前可建应付」取 `remainAmount`（回退 `amount` 兼容旧数据）、默认填满本次实付，提交上限为剩余可建金额（非申请总额）。列表加「付款申请」列，表格 `--ft-min-width` 与 `scroll.x` 同步加到 1970。AR 不显示该字段。
- 应收应付会计科目下拉（2026-11-28 定稿）：MUST NOT 用科目**名称**作 `a-select` 的 value——同名科目（如销售费用 660101 与管理费用 660201 都叫「职工薪酬」）会撞车导致 AntDV 重复渲染。原始科目存 `allSubjects`（code/name/category），下拉 `accountSubjectOptions` 为 computed：value = `s.code`（唯一）、label = `${code} · ${name}`，按单据类型过滤 category（AR=ASSET 资产类往来科目如 1122 应收账款/112201 销售客户款；AP=LIABILITY 负债类往来科目如 2202 应付账款/220201 供应商货款），杜绝把费用类科目挂到往来单。类型切换清空已选科目；提交时按 code 反查 name 再落库，`fin_ar_ap.subject` 仍存名称（凭证/账龄口径不变）。凭证页 VoucherView 需全部科目且存名称语义不同，本次不动。

## 服务台分派规则界面口径（2026-12-02 用户定稿）

- 分派规则简化为「指定人 + 负责事项 + 负责部门」，服务台设计视图弹窗用「负责事项」多选与「负责部门」弹窗多选，列表展示负责事项/负责部门/处理人；不再展示坐席负载、轮询、负载建议等演示文案。
- 多选主数据统一走 `EntityPickerModal` 的 `multiple` / `confirmMulti` / `initialValues`，单选调用方不受影响；回显按 `initialMatchKey` 匹配，关闭再打开 MUST 清空上次选择。
- 服务台设计视图不得保留设计稿演示统计或负载建议文案；线上与 design-web 同名视图同口径同步。

## 资源索引

- `references/frontend-guide.md`：前端完整规范与 11 应用公共契约。
- `references/common-ui-contracts.md`：从源码实证的公共模式与应用差异（含路径证据）。
- `references/new-feature-guide.md`：前端读取口径、UI 硬规范、交付自查。
- `references/platform-capabilities.md`：前端视角的横向能力复用清单。
