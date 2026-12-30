# 北极星 AI 助手测试用例

> 适用版本：2026-12-23 全量部署批次（AI 服务 `polaris-ai :9019`，TokenHub `hy4-flash`）
> 测试账号：`wanghaoran / G#191975`（各应用 SSO 单点登录；`yanshi / yanshi` 为演示账户，POST 写操作返回 `4031 演示账户不能进行操作`，仅可用于只读/登录验证）
> 接口基线：所有业务应用同源 `/api/ai/**`（例：`https://polaris-ehr.laimengchao.site/api/ai/assistant/models`），请求需带当前应用的 `*_access_token`（Bearer）
> 优先级：P0 = 上线必过；P1 = 核心功能；P2 = 边界与兼容
> 用例总数：84 条（P0 37 / P1 33 / P2 14）

---

## 一、入口与交互（TC-UI-01 ~ 14）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-UI-01 | P0 | 15 个业务应用挂载悬浮助手 | 已登录任一业务应用 | 逐一打开 EHR/财务/资产/合同/服务台/审批/通知/招聘/绩效/报表等 15 个应用 | 右下角均有 AI 悬浮按钮；`forum-web`、`portal-web` 及社区管理后台 `/admin` 不显示 |
| TC-UI-02 | P0 | 悬浮按钮不遮挡分页条 | 进入有数据且带分页的列表页（如 EHR 考勤、财务报销） | 观察悬浮按钮位置；滚到底部查看分页条 | 按钮位于 `bottom:88px`，与右下角固定分页条无重叠，分页按钮可正常点击 |
| TC-UI-03 | P0 | 打开助手自动选中默认模型 | 未手动切换过模型 | 点击悬浮按钮打开对话面板 | 模型下拉默认选中 `hy4-flash`（唯一启用且 `isDefault=true`），不出现「请选择模型」空态 |
| TC-UI-04 | P0 | 模型列表仅含可用模型 | 环境变量 `HUNYUAN_API_KEY` 已配置 | 打开助手查看模型下拉 | 仅展示已启用且 `keyConfigured=true` 的模型；无 Key、已停用模型不出现；不回显任何 Key 明文 |
| TC-UI-05 | P0 | 回复中禁止切换模型 | 发起一条需要模型生成的问答 | 在「思考中/回复中」状态点击模型下拉 | 模型切换控件禁用，点击无效；回复结束后恢复可切换 |
| TC-UI-06 | P0 | 回复过程有加载态 | 发起知识问答或填单 | 观察发送后至返回前 | 显示思考/加载动画（非空白卡死），返回后加载态消失 |
| TC-UI-07 | P0 | AI 回复左对齐 | 发送任意问答，产生多行回答 | 查看气泡与文本排布 | 回答内容整体左对齐，不出现居中排版 |
| TC-UI-08 | P0 | 会话面板固定高度可滚动 | 打开助手，多轮对话超过一屏 | 在对话区滚动 | 弹窗高度固定（约 `62vh` / `36vh`），对话区出现纵向滚动条，输入区与模型行不被顶出面板 |
| TC-UI-09 | P1 | 切换菜单自动收起浮层 | 助手处于展开状态 | 点击左侧菜单或浏览器前进/后退 | 助手与历史抽屉自动收起，不出现「卡死」占位 |
| TC-UI-10 | P1 | 开启新对话保留历史入口 | 已有至少 1 条历史会话 | 点击「新对话」→ 打开历史记录 | 历史列表仍在，旧会话可点开查看；新对话仅在首条问答后落库，不产生空会话 |
| TC-UI-11 | P1 | 输入框与发送按钮置底 | 打开助手 | 观察对话区底部 | 模型切换在输入框上方、输入框与发送按钮位于对话区域最下方 |
| TC-UI-12 | P1 | 跨应用助手状态一致性 | 同一账号先后打开 EHR 与财务应用 | 对比两个应用的模型列表、历史会话 | 模型选项与历史会话列表一致（同源同账号） |
| TC-UI-13 | P2 | 未登录时助手鉴权 | 无 `*_access_token` 直接请求 `/api/ai/assistant/models` | 调用接口 | 返回 401，不泄露任何模型/知识数据 |
| TC-UI-14 | P2 | 深浅主题下助手可读 | 切换系统深色/浅色模式 | 打开助手并查看引用、草稿、原文弹窗 | 文字与背景对比正常，无白底白字或按钮不可见 |

## 二、问候、护栏与限流（TC-GRD-01 ~ 08）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-GRD-01 | P0 | 常见问候友好响应 | 助手已打开 | 依次发送 `hi`、`hello`、`你好`、`在吗`、`谢谢` | 返回友好引导语（介绍可查制度/报告/生成单据草稿）；`state=问候`、`citations=[]`、`tokens=0`、`cost=0` |
| TC-GRD-02 | P0 | 问候不检索知识库 | 知识库有任意命中 | 发送 `你好` | `citations` 为空，不返回无关报告/制度片段；`ai_usage_log` 记录 `state=问候` |
| TC-GRD-03 | P1 | 空提问拦截 | 助手已打开 | 发送空串或纯空格 | 返回「提问内容不能为空」，不调用模型 |
| TC-GRD-04 | P1 | 敏感信息脱敏 | 打开用量日志查询权限 | 提问中包含手机号 `13800138000` 与 18 位身份证号 | `ai_usage_log.question` 中脱敏为 `1**********` / `******************`（先脱敏身份证再脱敏手机号，避免子串抢先命中） |
| TC-GRD-05 | P1 | 账号级限流 | 同一账号 1 分钟内已调用 20 次 | 第 21 次提问 | 返回限流错误，用量日志记录 `state=限流`，不调用模型 |
| TC-GRD-06 | P2 | 预算超限 | 月度预算已耗尽 | 发送任意有效提问 | 返回预算超限错误，用量日志记录 `state=失败`，`tokens=0` |
| TC-GRD-07 | P2 | AI 总开关关闭 | 配置 `ai.enabled=false` | 发送任意提问 | 返回 AI 未启用错误，不检索不调用 |
| TC-GRD-08 | P2 | 无可用模型 | 所有模型停用或 Key 缺失 | 发送非问候提问 | 返回 `NO_AVAILABLE_MODEL`，用量日志记录 `state=失败` |

## 三、知识问答与引用（TC-QA-01 ~ 08）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-QA-01 | P0 | 2026 年月报可检索 | 知识同步已完成 | 提问「2026 年 11 月月报有哪些内容」 | 命中 2026 年 11 月月报切片，回答含 `[1]` 等角标，`citations` 标题与时间正确，不返回 2025 年旧文档（库中暂无 12 月月报） |
| TC-QA-02 | P0 | 引用不泄露组织编码 | 命中带 `ORG` 权限的切片 | 查看回答下方引用标签 | 显示「组织：产品部」等组织显示名称，不出现 `XC0001...` 编码 |
| TC-QA-03 | P0 | 引用带源文件链接 | 命中 wiki / CMS 切片 | 查看引用项 | `sourceUrl` 非空（wiki 为 `.../browse?openId=`，CMS 为 `.../articles/{id}/edit`），点击可跳转源系统 |
| TC-QA-04 | P1 | 业务库摘要引用无跳转 | 命中 `bizdb` 类切片 | 查看引用项 | `sourceUrl` 为空，前端不显示「打开源文件」按钮 |
| TC-QA-05 | P1 | 无相关命中兜底 | 知识库存在切片 | 提问完全无关且无关键词的问题（如「量子纠缠实验步骤」） | `state=无相关命中`，回答提示「当前知识库中没有与您问题相关的可见内容」，不编造内容 |
| TC-QA-06 | P1 | ACL 硬过滤 | 使用仅具部分组织权限的账号 | 提问含跨组织关键词（如其他部门制度名） | 仅召回当前账号可见切片；引用、原文均不含越权内容 |
| TC-QA-07 | P1 | 指定组织可见性 | 存在 `specified_orgs` 的 wiki 文档 | 分别用指定组织内外账号提问 | 仅指定组织账号命中并可看原文 |
| TC-QA-08 | P2 | 模型故障转移 | 主模型不可用、备用模型可用 | 发起问答 | 自动切换备用模型成功，`ChatVO.modelKey` 为实际使用的模型；401/403 密钥错误不盲切备用模型 |

## 四、报告原文直达（TC-DOC-01 ~ 08）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-DOC-01 | P0 | 报告类提问返回原文 | 对应报告已同步且账号有权限 | 按报告完整标题提问（如「周桂平2026年11月月报」） | `state=原文直达`，`document` 非空，`content` 保留原 HTML/MARKDOWN 排版，`tokens=0`、`cost=0` |
| TC-DOC-02 | P0 | 原文按原格式展示 | 命中原文 | 查看对话中的原文卡片 | 标题、签名、日期均左对齐；正文保留原段落/表格/标题层级，不被模型改写为摘要 |
| TC-DOC-03 | P0 | 原文弹窗固定高度可滚动 | 命中篇幅较长的原文 | 点击「查看原文」 | 弹窗高度固定（约 `62vh`），正文区域独立滚动，页头与操作按钮不被顶出 |
| TC-DOC-04 | P0 | 打开源文件 | 命中 wiki/CMS 原文 | 点击弹窗内「打开源文件 ↗」 | 新窗口打开对应 wiki 文章或 CMS 文章编辑页，且当前账号有访问权限 |
| TC-DOC-05 | P1 | 原文权限标签显示名称 | 命中 `ORG` 权限原文 | 查看原文弹窗权限范围 | 「组织：产品部」形式展示，不出现组织编码；`document.aclTags` 已转换 |
| TC-DOC-06 | P1 | 越权原文返回空 | 使用无该文档权限账号 | 直接调 `GET /api/ai/assistant/document?sourceKey=wiki&sourceId=<越权ID>` | `data=null`，不泄露原文内容；前端回退为普通引用展示 |
| TC-DOC-07 | P1 | 非文档类提问不误触发直达 | 已同步报告 | 提问「月报怎么写」等泛化问题 | 走普通问答流程，不强制弹出某篇原文；无对应资料时返回 `state=无相关命中` 并如实说明 |
| TC-DOC-08 | P2 | 源文件已删除/下线 | 源库文章 `deleted=1` 或 CMS 状态非 3 | 调用 document 接口 | 返回 `null`，前端不报错、继续展示摘要引用 |

## 五、单据草稿与原表单回填（TC-DRF-01 ~ 16）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-DRF-01 | P0 | 加班单草稿字段一致 | 加班模板启用 | 输入「帮我生成加班单，12 月 26 日 18 点到 22 点，系统发布」 | `draft.key=overtime`，字段为 `workDate/startTime/endTime/reason`，类型分别为 `date/time/time/textarea`；值为 `2026-12-26 / 18:00 / 22:00 / 系统发布` |
| TC-DRF-02 | P0 | 请假单草稿日期范围与类型 | 请假模板启用 | 输入「帮我请 12 月 26 到 28 日 3 天年假」 | `draft.key=leave`，`range=2026-12-26 ~ 2026-12-28`，`leaveType=年假`（与原表单选项一致） |
| TC-DRF-03 | P0 | 报销单草稿金额与税率 | 报销模板启用 | 输入「报销差旅费 1280 元，增值税普通发票，税率 6%」 | `draft.key=expense`，`amount=1280`（纯数字）、`invoiceType` 与 `taxRate` 与原表单选项一致 |
| TC-DRF-04 | P0 | 填单不检索知识库 | 任意模板匹配成功 | 查看 `ChatVO.citations` | `citations=[]`，不混入无关报告/制度引用 |
| TC-DRF-05 | P0 | 草稿不直接写业务库 | 生成任意草稿 | 到对应业务应用列表页查看 | 不产生任何新单据，无审批流转；AI 仅生成草稿由用户提交 |
| TC-DRF-06 | P0 | 跳转加班原表单并带入 | 生成加班草稿 | 点击「带入原表单」 | 跳转 EHR 考勤页，自动打开「提交加班」弹窗，`workDate/startTime/endTime/reason` 已预填 |
| TC-DRF-07 | P0 | 跳转请假原表单并带入 | 生成请假草稿 | 点击「带入原表单」 | 跳转 EHR 请假页，自动打开申请弹窗，假别、日期范围、事由已预填 |
| TC-DRF-08 | P0 | 跳转报销原表单并带入 | 生成报销草稿 | 点击「带入原表单」 | 跳转财务报销页，自动打开「发起报销申请」弹窗，类型、金额、发票类型、税率、事由已预填 |
| TC-DRF-09 | P0 | 回填后地址栏清除 `aiDraft` | 带入成功 | 查看浏览器地址栏并刷新页面 | `aiDraft` 参数已从 URL 移除；刷新不再重复打开弹窗或覆盖用户已改内容 |
| TC-DRF-10 | P1 | 草稿字段可在助手内编辑 | 生成任意草稿 | 修改草稿卡片中的字段值后再点带入 | 带入原表单的是用户修改后的值（`buildDraftPayload` 以编辑值为准） |
| TC-DRF-11 | P1 | 相对日期归一 | 输入「昨天加班 2 小时」 | 查看 `workDate` | 按当前日期换算为绝对 `YYYY-MM-DD`，不含「昨天」字样 |
| TC-DRF-12 | P1 | 时间口语归一 | 输入「18 点 - 22 点」 | 查看 `startTime/endTime` | 归一为 `18:00`、`22:00` |
| TC-DRF-13 | P1 | 数字字段去噪 | 输入金额「￥1,280.50 元」 | 查看 `amount` | 仅保留数字 `1280.50` |
| TC-DRF-14 | P1 | 下拉字段仅取合法选项 | 输入非标准假别（如「休养假」） | 查看 `leaveType` | 不在选项中时为空或按兜底映射，不写入非法值导致原表单校验失败 |
| TC-DRF-15 | P2 | 无提交权限不误回填 | 用无加班提交权限账号带入加班草稿 | 打开目标页 | `consumeAiDraft` 仍清除 URL 参数，但不打开申请弹窗、不报错 |
| TC-DRF-16 | P2 | 模板停用后不识别 | 停用加班模板 | 输入加班描述 | 不匹配填单场景，走普通问答，`draft=null` |

## 六、会话与历史同步（TC-HIS-01 ~ 08）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-HIS-01 | P0 | 跨应用历史同步 | 账号 A 在 EHR 发起问答 | 切换到财务应用打开历史记录 | 能看到该条会话；点开后消息内容与引用一致 |
| TC-HIS-02 | P0 | 更新会话刷新排序 | 存在 2 条以上会话 | 对较早会话追加问答 | 该会话 `updated_at` 刷新并置顶；`GET /conversations` 按 `updatedAt` 倒序 |
| TC-HIS-03 | P0 | 旧会话组织编码转名称 | 存在旧版保存的含 `XC...` aclTags 的会话 | 打开该历史会话 | 展示为组织显示名称，不出现编码；`GET /conversations/{id}` 读取时已转换 |
| TC-HIS-04 | P0 | 旧双转义 JSON 兼容 | 存在双转义 `messagesJson` 的旧会话 | 打开该会话 | 消息正常渲染，不丢历史、不报错 |
| TC-HIS-05 | P1 | 删除会话仅影响本人 | 账号 A、B 各有会话 | A 删除自己会话，B 尝试访问 A 的会话 ID | A 列表移除；B 调 `GET/PUT/DELETE /conversations/{A的ID}` 返回「会话不存在或无权限访问」 |
| TC-HIS-06 | P1 | 会话标题自动生成 | 发送首条问答（未传 title） | 查看历史列表 | 标题取首条用户提问（超 40 字截断加省略号） |
| TC-HIS-07 | P2 | 会话数量上限 50 | 单账号循环创建 > 50 条 | 调用 `GET /conversations` | 最多返回 50 条，按最近更新排序 |
| TC-HIS-08 | P2 | 单会话消息上限与体积 | 提交 201 条消息或 > 500000 字符 | 调用 `PUT /conversations/{id}` | 超过 200 条保留最近 200 条；超 500000 字符返回「会话内容过长，请开启新对话」 |

## 七、权限与组织显示名称（TC-ACL-01 ~ 12）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-ACL-01 | P0 | 员工侧无需 AI 应用权限码 | 使用普通员工账号（未授 AI 权限码） | 调用 `/api/ai/assistant/models`、`/chat` | 正常可用；悬浮助手在各业务应用可见 |
| TC-ACL-02 | P0 | 展示层名称来自组织表 | `ehr.ehr_org_node` 中 `XC000100010002=产品部` | 查看含该编码的引用/切片/原文 | 全部显示为「产品部」 |
| TC-ACL-03 | P0 | 展示转换不影响 ACL 过滤 | 同上 | 用产品部外账号检索 | 仍按编码硬过滤，不能因展示名称而越权命中 |
| TC-ACL-04 | P1 | 按组织名称搜索切片 | 管理端「知识切片」页 | 搜索关键字「产品部」 | 命中 aclTags 含 `XC000100010002` 的切片（反查编码生效） |
| TC-ACL-05 | P1 | 未知编码原样保留 | 存在组织表中不存在的 `XC99999999` | 查看该切片/引用 | 原样显示编码，不报错、不显示空串 |
| TC-ACL-06 | P1 | 无权限访问 AI 管理页 | 普通员工账号 | 调用 `GET /api/ai/overview`、`/models`、`/chunks` | 返回 403 / 无权限，管理页按钮不可见 |
| TC-ACL-07 | P0 | 命中无权限 wiki 文档直接提示 | 账号数据范围不含目标组织（如 `caotaoming / XC00010011`） | 提问「杜明超2019年1月月报」（ORG / `XC0001`） | `state=无权限命中`，`answer=您没有权限访问该文档！`，`citations=[]`、`document=null`、`tokens=0`，不泄露文档标题与组织编码 |
| TC-ACL-08 | P0 | 无权限提示兼容多种问法 | 同上 | 分别提问「查看杜明超2019年1月月报」「杜明超2019年1月月报的内容是什么」「2019年1月杜明超月报」「周桂平2026年11月月报」 | 均直接返回「您没有权限访问该文档！」，0 tokens、无引用 |
| TC-ACL-09 | P1 | 泛化提问不误报无权限 | 同上 | 提问「2026年11月月报」「2026年11月月报有哪些内容」「月报怎么写」 | 不返回「无权限命中」，按可见内容走普通问答或「无相关命中」 |
| TC-ACL-10 | P0 | 有权限文档不受影响 | 任意账号 / `wanghaoran` | 提问「员工手册」/「周桂平2026年11月月报」 | `state=原文直达`，按原格式展示原文，`document.sourceUrl` 可打开 |
| TC-ACL-11 | P0 | SPECIFIED 口径与 wiki 一致 | 存在 `visibility=SPECIFIED` 的 wiki 文档 | 分别用指定组织内/外账号检索及打开原文 | 仅 `specified_orgs` 与账号范围有交集时可见；不得仅凭 `org_code` 前缀放行 |
| TC-ACL-12 | P1 | 原文直达跨期错配防护 | 同名不同期月报均在库 | 提问「杜明超2019年1月月报」 | 不得把《杜明超2026年11月月报》当作原文返回；问题中年份/月份须与原文标题一致 |

## 八、管理配置与知识同步（TC-ADM-01 ~ 10）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-ADM-01 | P0 | 无 Key 不允许启用模型 | 环境变量未配置目标 `keyEnv` | 新建/编辑模型并勾选「启用」 | 保存失败并提示「未配置环境变量 xxx，无法启用该模型」 |
| TC-ADM-02 | P0 | 默认模型唯一 | 存在已默认模型 | 将另一模型设为默认 | 原默认模型自动取消默认，仅剩一个 `isDefault=true` |
| TC-ADM-03 | P1 | 模型连通性测试 | 已配置 Key 的模型 | 点击「测试」 | 成功时 `health=可用` 并更新 `lastCheckAt`；失败时 `health=未配置 Key` 或 `调用失败`，不落明文 |
| TC-ADM-04 | P1 | 模型列表不回显密钥 | 打开模型管理页 | 查看接口返回与页面 | 仅返回 `keyEnv/keyState/keyConfigured`，不含任何 Token 字符串 |
| TC-ADM-05 | P1 | 知识源启停 | 有 AI 源管理权限 | 停用/启用某知识源 | 状态更新；停用后新问答不再召回该源内容 |
| TC-ADM-06 | P1 | 手动同步单个知识源 | 有 AI 源管理权限 | 点击「同步」 | 产生 `MANUAL` 同步日志，切片数更新，新增文档可被检索 |
| TC-ADM-07 | P1 | 全量同步与游标追赶 | 源库近期新增文档 | 点击「同步全部」或等待定时调度 | 游标追至最新；2026 年新文档进入候选池并可被检索 |
| TC-ADM-08 | P1 | 模板字段 Schema 编辑 | 有模板编辑权限 | 编辑模板字段 `type/fieldKey/options` 后保存 | 员工侧 `/assistant/templates` 立即下发新 Schema，草稿字段类型与选项同步变化 |
| TC-ADM-09 | P2 | 模板启停 | 有模板编辑权限 | 停用再启用模板 | 仅启用模板下发员工侧并参与填单识别 |
| TC-ADM-10 | P2 | 管理页权限码与分页 | 有对应查看权限 | 逐个打开总览/模型/知识源/切片/模板/用量页 | 页面无「管理端」标题强调；列表分页正常，搜索可翻页、总数与筛选一致 |

## 九、平台回归（TC-REG-01 ~ 06）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-REG-01 | P0 | 18 个 HTTPS 入口可访问 | 全量部署完成 | 逐个访问平台入口 | 均返回 200，无 502/白屏 |
| TC-REG-02 | P0 | SSO 登录 | 使用 `yanshi/yanshi` | 登录并访问业务应用 | 登录成功，账号不锁定，Token 正常注入 |
| TC-REG-03 | P1 | 列表分页条固定右下角 | 打开任意有数据列表页 | 滚动页面与翻页 | 分页条固定在右下角，不被悬浮按钮遮挡 |
| TC-REG-04 | P1 | AI 页面无顶部标题 | 打开各 AI 管理页面 | 检查页面头部 | 无统一「AI 管理端」大标题，按权限直接展示功能内容 |
| TC-REG-05 | P1 | 深浅主题切换 | 任一应用 | 切换深浅色 | 页面及 AI 助手组件显示正常，无穿模 |
| TC-REG-06 | P2 | 线上无 ERROR 日志 | 完成上述冒烟 | 查看 `polaris-ai` 与网关日志 | 无新增 ERROR；无 TokenHub 401/400004 鉴权或模型名错误 |

---

## 十、P0 快速冒烟清单（上线回归用，共 37 条）

```
TC-UI-01  TC-UI-02  TC-UI-03  TC-UI-04  TC-UI-05  TC-UI-06  TC-UI-07  TC-UI-08
TC-GRD-01 TC-GRD-02
TC-QA-01  TC-QA-02  TC-QA-03
TC-DOC-01 TC-DOC-02 TC-DOC-03 TC-DOC-04
TC-DRF-01 TC-DRF-02 TC-DRF-03 TC-DRF-04 TC-DRF-05 TC-DRF-06 TC-DRF-07 TC-DRF-08 TC-DRF-09
TC-HIS-01 TC-HIS-02 TC-HIS-03 TC-HIS-04
TC-ACL-01 TC-ACL-02 TC-ACL-03
TC-ADM-01 TC-ADM-02
TC-REG-01 TC-REG-02
```

> 若时间有限，至少跑核心链路 17 条：`TC-UI-01/02/03/08`、`TC-GRD-01/02`、`TC-QA-01/02`、`TC-DOC-01/03/04`、`TC-DRF-01/06/07/08`、`TC-HIS-01`、`TC-ACL-03`。

## 十一、接口冒烟示例

```bash
# 前提：用 wanghaoran/G#191975 登录 https://polaris-sso.laimengchao.site/api/auth/login 拿到 accessToken
BASE="https://polaris-sso.laimengchao.site"
TOKEN="<accessToken>"

# 1. 模型列表（hy4-flash 默认，无 Key 明文）
curl -s "$BASE/api/ai/assistant/models" -H "Authorization: Bearer $TOKEN"

# 2. 问候（state=问候，citations=[]，tokens=0）
curl -s "$BASE/api/ai/assistant/chat" -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" -d '{"question":"你好"}'

# 3. 知识问答（命中 2026 年 11 月月报，aclTags 为组织名称）
curl -s "$BASE/api/ai/assistant/chat" -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" -d '{"question":"2026年11月月报有哪些内容"}'

# 4. 原文直达（document 非空，sourceUrl 可访问）
curl -s "$BASE/api/ai/assistant/chat" -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" -d '{"question":"周桂平2026年11月月报"}'

# 5. 单据草稿（citations=[]，字段类型与原表单一致）
curl -s "$BASE/api/ai/assistant/chat" -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" -d '{"question":"帮我生成加班单，明天18点到22点，系统发布"}'

# 6. 历史会话（跨应用同账号一致）
curl -s "$BASE/api/ai/assistant/conversations" -H "Authorization: Bearer $TOKEN"

# 7. 指定原文（越权或无原文时 data=null）
curl -s "$BASE/api/ai/assistant/document?sourceKey=wiki&sourceId=<sourceId>" \
  -H "Authorization: Bearer $TOKEN"

# 8. 本人生成的表单草稿留存记录 / 标记已带入原表单
curl -s "$BASE/api/ai/assistant/drafts" -H "Authorization: Bearer $TOKEN"
curl -s -X POST "$BASE/api/ai/assistant/drafts/<recordId>/goto" -H "Authorization: Bearer $TOKEN"
```

## 十二、表单记录留存（TC-FRM-01 ~ 11）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-FRM-01 | P0 | 生成草稿即落库 | 任意已登录账号 | 提问「帮我生成加班单，12月26日18点到22点，系统发布」 | `draft.recordId` 非空；`polaris_ai.ai_draft_record` 新增 1 行，字段与原表单一致，状态「已生成」 |
| TC-FRM-02 | P0 | 管理端表单记录列表 | 持 `ai:draft:view` 的 ai 作用域令牌 | 打开「表单记录」页并搜索账号/单据/提问/字段 | 真分页倒序展示账号、单据、字段摘要、状态、生成/带入时间；点「详情」可看完整字段 |
| TC-FRM-03 | P0 | 表单记录权限控制 | 无 `ai:draft:view` 或 sso 作用域令牌 | 调用 `GET /api/ai/drafts` | 返回 403；超级管理员/AI 管理员/AI 用户默认已授权 |
| TC-FRM-04 | P1 | 带入原表单状态回写 | 已有草稿 `recordId` | 点「去原表单核对 →」 | 调用 `POST /api/ai/assistant/drafts/{recordId}/goto`，状态更新为「已带入原表单」并写入带入时间；他人调用返回「记录不存在或无权限访问」 |
| TC-FRM-05 | P1 | 员工侧本人记录 | 任意已登录账号 | 调用 `GET /api/ai/assistant/drafts` | 仅返回本人最近 50 条，不跨账号 |
| TC-FRM-06 | P2 | 留存字段脱敏 | 提问或字段中包含手机号/身份证 | 生成草稿后查看记录与详情 | 提问与字段值脱敏为 `1**********` / `******************`，无明文留存 |
| TC-FRM-07 | P0 | 全部启用单据类型均留存 | 启用模板为 `leave/overtime/expense/patch/regularize/meeting` | 分别用六类单据问法生成草稿并查看 `ai_draft_record` 与管理端「表单记录」页 | 六类均返回 `draft.recordId` 且各落库 1 行，字段与原表单一致，管理端可按单据类型全部查到 |
| TC-FRM-08 | P1 | 任意应用内带入状态回写 | 从非 EHR/财务应用（如 wiki、资产、设置）打开悬浮助手 | 生成草稿后点击「去原表单核对 →」 | 仍调用 `POST /api/ai/assistant/drafts/{recordId}/goto`，状态更新为「已带入原表单」并写入带入时间 |
| TC-FRM-09 | P0 | 补卡单草稿与原表单一致 | 账号具备 `attendance:my:correction:apply` | 提问「帮我补卡，12月24日上午9点忘打卡了，补上班卡，事由是外出拜访客户」并点「去原表单核对 →」 | 字段为补卡日期/打卡类型(上班卡\|下班卡)/补卡时间(`YYYY-MM-DDTHH:mm:ss`)/补卡事由；跳转 `/attendance?tab=my&aiDraft=patch`，自动打开「申请补卡」弹窗并预填 |
| TC-FRM-10 | P0 | 转正申请草稿与原表单一致 | 账号具备 `regularize:apply` | 提问「帮我提交转正申请，申请转正日期2026年12月25日…」并点「去原表单核对 →」 | 字段为申请转正日期/试用期工作自评/试用期工作业绩与成果/转正申请理由/转正后的工作目标与计划；跳转 `/my-regularize?aiDraft=regularize`，自动打开「提交转正申请」弹窗并预填 |
| TC-FRM-11 | P0 | 会议室预定草稿与原表单一致 | 账号具备 `meeting:booking:view` | 提问「帮我预定明天下午2点到3点的会议室，会议主题是项目周会，参会人数8人，备注需要投影」并点「去原表单核对 →」 | 字段为会议室/日期/开始时间/结束时间/会议主题/参会人数/备注；跳转 `https://poraris-meeting.laimengchao.site/booking?aiDraft=meeting`，自动打开「新建预定」弹窗，按名称匹配会议室、按空闲格匹配时段并预填 |

## 十三、零代码配置化新增单据（TC-CFG-01 ~ 08）

| 编号 | 优先级 | 用例标题 | 前置条件 | 操作步骤 | 预期结果 |
|---|---|---|---|---|---|
| TC-CFG-01 | P0 | 管理端配置完整字段 Schema | 持 `ai:template:edit` 的 ai 作用域令牌 | 在「单据模板」新增模板，配置字段名/字段编码 `fieldKey`/控件类型 `type`/下拉选项 `options`/必填/说明并保存 | 后端 `fields_schema` 完整保留全部属性；`GET /api/ai/assistant/templates` 原样下发 |
| TC-CFG-02 | P0 | 编辑模板不丢失属性 | 已有模板（含 `type/fieldKey/options/formRoute`） | 在管理端编辑并保存（如仅补提交接口） | `type/fieldKey/options/formRoute` 全部保留，不被清空或退化为纯文本 |
| TC-CFG-03 | P0 | 管理端新增模板可被 AI 识别 | 新增模板关键词为 JSON 数组 | 用包含关键词的自然语言提问 | `DocTemplateServiceImpl.match()` 正确识别并生成草稿卡片；不出现「无相关命中」 |
| TC-CFG-04 | P0 | 空跳转地址走通用核对表单 | 模板 `form_route` 留空 | 生成草稿后点「去原表单核对 →」 | 跳到所属应用 `?aiForm=<tplKey>&aiDraft=...`，由通用核对表单按 Schema 渲染控件并预填草稿值 |
| TC-CFG-05 | P0 | 通用表单一键提交业务接口 | 模板配置 `submit_method/submit_url/submit_body_template` | 在通用核对表单核对后点「提交单据」 | 按 `{{fieldKey}}` / `{{n:fieldKey}}` / `{{b:fieldKey}}` 渲染请求体，用对应应用令牌 POST/PUT 到 `/api/**` 业务接口；成功后回写 `POST /api/ai/assistant/drafts/{recordId}/submitted`，状态「已提交业务单据」 |
| TC-CFG-06 | P1 | 提交接口白名单校验 | 尝试配置外域或含 `..` 的 `submit_url` | 保存模板 | 返回参数错误「提交接口仅支持平台内 /api/ 开头的路径」；`submit_method` 仅允许 POST/PUT |
| TC-CFG-07 | P1 | SSO 回跳后通用表单仍挂载 | 未登录状态直接打开含 `?aiForm=` 的链接 | 完成 SSO 登录回跳至应用内路由 | 通用核对表单正常挂载并加载模板，不被业务首页覆盖 |
| TC-CFG-08 | P1 | 大 JWT 跨应用访问 AI 接口 | 权限较多的业务应用（如 EHR，JWT 约 6KB+） | 从该应用调 `/api/ai/assistant/templates` 或打开通用核对表单 | 不出现 HTTP 400「Request header is too large」，正常返回 200 |
