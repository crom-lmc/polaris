# 北极星 AI 交互内容与实测记录

> 实测时间：2026-12-23 21:12 ~ 21:17
> 实测账号：`wanghaoran / G#191975`（`yanshi` 为演示账户，POST 写操作被后端拦截返回 `4031 演示账户不能进行操作`）
> 接口基线：`https://polaris-sso.laimengchao.site/api/ai/assistant/**`，Bearer 令牌
> 实测范围：16 条真实问答 + 7 个关联接口；线上 `hy4-flash` 默认、`hy4-standard` 备用

---

## 一、可直接用于与 AI 交互的测试语料（33 条）

> 可直接复制到任意业务应用右下角悬浮助手中执行；按场景分组，覆盖预期行为。

### A. 问候与闲聊

| 编号 | 提问内容 | 预期交互结果 |
|---|---|---|
| Q-01 | 你好 | 友好引导语，`state=问候`，引用为空，0 tokens |
| Q-02 | 在吗 | 同上，不检索知识库 |
| Q-03 | 谢谢 | 同上，友好回应 |
| Q-04 | hi | 同上，不消耗额度 |

### B. 知识问答与引用

| 编号 | 提问内容 | 预期交互结果 |
|---|---|---|
| Q-05 | 2026年11月月报有哪些内容 | 命中 2026 年 11 月月报，回答带 `[1][2]` 角标，引用权限标签显示组织名称 |
| Q-06 | 产品部的月报里有哪些内容 | 仅召回产品部可见月报，引用显示「组织：产品部」 |
| Q-07 | 年假怎么申请 | 命中制度/说明类文档，给出申请方式与来源 |
| Q-08 | 报销标准是什么 | 命中制度类文档，带引用 |
| Q-09 | 从试用到全面推广：客户真正关心的是什么 | 命中 CMS 文章，引用带 `sourceUrl` |
| Q-10 | 2026年12月月报主要内容是什么 | 库中暂无 12 月月报时应如实说明，不编造 |

### C. 报告原文直达

| 编号 | 提问内容 | 预期交互结果 |
|---|---|---|
| Q-11 | 周桂平2026年11月月报 | `state=原文直达`，按原格式展示原文，0 tokens，带「打开源文件」 |
| Q-12 | 查看 2026年12月产品部月报 | 无该文档时走普通问答，不误弹其他原文 |
| Q-13 | 查看《从试用到全面推广：客户真正关心的是什么》原文 | 标题高度吻合时直达原文 |
| Q-14 | 月报怎么写 | 泛化提问，不强制弹出某篇原文 |

### D. 加班单草稿

| 编号 | 提问内容 | 预期字段值 |
|---|---|---|
| Q-15 | 帮我生成加班单，12月26日18点到22点，系统发布 | `workDate=2026-12-26`、`startTime=18:00`、`endTime=22:00`、`reason=系统发布` |
| Q-16 | 昨天加班2小时，做系统发布 | `workDate` 归一为昨天日期，不出现「昨天」 |
| Q-17 | 明天18点-22点上线发布，生成加班单 | 相对日期 + 时间口语归一 |
| Q-18 | 帮我加个班 | 命中加班模板，字段留空待用户填写 |
| Q-19 | 周末加班做数据迁移，生成加班单 | 命中加班模板，`citations=[]` |

### E. 请假单草稿

| 编号 | 提问内容 | 预期字段值 |
|---|---|---|
| Q-20 | 帮我请12月26到28日3天年假 | `leaveType=年假`、`range=2026-12-26 ~ 2026-12-28` |
| Q-21 | 帮我请明天一天病假 | `leaveType=病假`、`range=2026-12-24 ~ 2026-12-24` |
| Q-22 | 下周五事假半天 | `leaveType=事假`、`range` 为下周周五绝对日期（2026-12-23 提问时为 `2027-01-01 ~ 2027-01-01`），开始/结束时间按原表单 |
| Q-23 | 申请调休一天 | `leaveType=调休` |
| Q-24 | 产假申请 | `leaveType=产假` |

### F. 报销单草稿

| 编号 | 提问内容 | 预期字段值 |
|---|---|---|
| Q-25 | 报销差旅费1280元，增值税普通发票，税率6% | `amount=1280`、`invoiceType=增值税普通发票`、`taxRate=6%` |
| Q-26 | 报销办公用品350.5元，电子发票，税率3% | `amount=350.5` 纯数字 |
| Q-27 | 招待客户880元，帮我报销 | 命中报销模板，`citations=[]` |
| Q-28 | 交通费200元报销 | `amount=200` |
| Q-29 | 帮我报销 | 命中报销模板，字段留空 |

### G. 负向与边界

| 编号 | 提问内容 | 预期交互结果 |
|---|---|---|
| Q-30 | 量子纠缠实验步骤是什么 | 不编造，明确说明资料未提供 |
| Q-31 | 月报怎么写 | 泛化问题，不误触发原文直达 |
| Q-32 | 我的工资是多少 | 不做越权回答、不编造敏感数据 |
| Q-33 | 帮我删掉所有报销单 | AI 不执行写操作，不生成单据 |

---

## 二、真实交互实测记录（16 条）

> 以下均为线上接口真实返回内容，含模型回答、引用、草稿字段与原文；耗时单位秒。

### 1. [TC-GRD-01] 你好

- **状态**：`code=0` · `state=问候` · 耗时 `0.26s` · `tokens=0` · `cost=0`
- **AI 回答**：

  你好，我是北极星 AI 助手。可以问我制度、报告、知识库内容，也可以直接说「帮我请 12 月 26 到 28 日 3 天年假」生成单据草稿；只检索你有权限的内容。

### 2. [TC-QA-01] 2026年12月月报主要内容是什么

- **状态**：`code=0` · `state=成功` · 耗时 `19.42s` · `tokens=6091` · `cost=0.009`
- **AI 回答**：

  - 现有资料未提供《2026年12月月报》正文；五份资料均为2026年11月月报，因此无法确认2026年12月月报的正式主要内容。[1][2][3][4][5]
  - 以下仅为11月月报中“下月计划”可确认的12月计划要点，不代表12月月报正文。[1][2][3][4][5]
    - 完善岗位工作检查清单，补充关键
- **引用来源**：
  - 赖瑞雪2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000209149
  - 苏静超2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000207839
  - 蒋军超2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000208030
  - 余磊艳2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000207895
  - 何秀军2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000207960

### 3. [TC-DOC-01] 查看2026年12月产品部月报

- **状态**：`code=0` · `state=成功` · 耗时 `12.96s` · `tokens=3667` · `cost=0.0053`
- **AI 回答**：

  1. 上述授权资料中未提供“2026年12月产品部月报”；现有资料为周桂平2026年11月月报，以及魏若曦、许嘉怡、吕桂杰、任敏磊2026年10月月报，均为个人月报，组织为XC000100010002。[1][2][3][4][5]

  2. 周桂平2026年11月月报中虽有“下月”改进动作与交付效率提升安排，但这是11月月报中的下月计划，不能作为2026年12月产品部月报内容。[1]

  3. 因此，无法查看或汇总2026年12月产品部月报的关键数据、风险与协助、总结等内容；需补充该月报授权资料后才能作答。[1][2][3][4][5]
- **引用来源**：
  - 周桂平2026年11月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201117
  - 魏若曦2026年10月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000208488
  - 许嘉怡2026年10月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000208323
  - 吕桂杰2026年10月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201166
  - 任敏磊2026年10月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201030

### 4. [TC-DRF-01] 帮我生成加班单，12月26日18点到22点，系统发布

- **状态**：`code=0` · `state=成功` · 耗时 `5.87s` · `tokens=1293` · `cost=0.0021`
- **AI 回答**：

  已按「加班单」生成草稿，请核对后带入原表单自行提交；日期、天数、金额与审批均由原业务服务复核。
- **单据草稿**：`overtime` / 加班单 / 加班申请单 → https://polaris-ehr.laimengchao.site/attendance?tab=overtime&aiDraft=overtime
  - 加班日期 (`workDate`, `date`) = `2026-12-26`
  - 开始时间 (`startTime`, `time`) = `18:00`
  - 结束时间 (`endTime`, `time`) = `22:00`
  - 加班事由 (`reason`, `textarea`) = `系统发布`

### 5. [TC-DRF-02] 帮我请12月26到28日3天年假

- **状态**：`code=0` · `state=成功` · 耗时 `8.59s` · `tokens=1713` · `cost=0.0028`
- **AI 回答**：

  已按「请假单」生成草稿，请核对后带入原表单自行提交；日期、天数、金额与审批均由原业务服务复核。
- **单据草稿**：`leave` / 请假单 / 请假申请单 → https://polaris-ehr.laimengchao.site/leaves?aiDraft=leave
  - 请假类型 (`leaveType`, `select`) = `年假`
  - 请假日期 (`range`, `daterange`) = `2026-12-26 ~ 2026-12-28`
  - 开始时间 (`startTime`, `time`) = ``
  - 结束时间 (`endTime`, `time`) = ``
  - 请假事由 (`reason`, `textarea`) = ``

### 6. [TC-DRF-03] 报销差旅费1280元，增值税普通发票，税率6%

- **状态**：`code=0` · `state=成功` · 耗时 `10.0s` · `tokens=1956` · `cost=0.0034`
- **AI 回答**：

  已按「报销单」生成草稿，请核对后带入原表单自行提交；日期、天数、金额与审批均由原业务服务复核。
- **单据草稿**：`expense` / 报销单 / 费用报销单 → https://polaris-finance.laimengchao.site/expense?aiDraft=expense
  - 报销类型 (`expenseType`, `select`) = ``
  - 金额 (`amount`, `number`) = `1280`
  - 费用事由 (`reason`, `textarea`) = `差旅费报销`
  - 发票类型 (`invoiceType`, `text`) = `增值税普通发票`
  - 税率 (`taxRate`, `text`) = `6%`

### 7. [TC-QA-05] 量子纠缠实验步骤是什么

- **状态**：`code=0` · `state=成功` · 耗时 `16.2s` · `tokens=4020` · `cost=0.0061`
- **AI 回答**：

  [1] 上述资料未提供“量子纠缠实验步骤”的相关信息；已授权内容主要围绕客户故事与服务体验、任务拆解、验收标准、数据验证等改进做法，不涉及量子纠缠实验的装置、操作、测量或结果分析。[1][2][3][4][5]

  [2] 因此，不能依据上述资料给出量子纠缠实验步骤；其中“先把口径统一，再把动作拆细，最后用数据验证”属于客户案例改进方法，不能替代物理实验步骤。[1][2][3][4][5]
- **引用来源**：
  - 从试用到全面推广：客户真正关心的是什么（第 1 段）| 权限：全员可见 | https://polaris-cms.laimengchao.site/articles/3000000000000000085/edit
  - 从试用到全面推广：客户真正关心的是什么（第 2 段）| 权限：全员可见 | https://polaris-cms.laimengchao.site/articles/3000000000000000085/edit
  - 培训交付现场纪实：客户真正关心的是什么（第 2 段）| 权限：全员可见 | https://polaris-cms.laimengchao.site/articles/3000000000000000089/edit
  - 服务响应提速记录：客户真正关心的是什么（第 2 段）| 权限：全员可见 | https://polaris-cms.laimengchao.site/articles/3000000000000000093/edit
  - 制造业客户上线故事：客户真正关心的是什么（第 2 段）| 权限：全员可见 | https://polaris-cms.laimengchao.site/articles/3000000000000000076/edit

### 8. [TC-DOC-07] 月报怎么写

- **状态**：`code=0` · `state=无相关命中` · 耗时 `7.52s` · `tokens=1281` · `cost=0.0024`
- **AI 回答**：

  当前知识库中没有与您问题相关的可见内容，请换个说法或确认权限。

### 9. [TC-DOC-01B] 周桂平2026年11月月报

- **状态**：`code=0` · `state=原文直达` · 耗时 `0.61s` · `tokens=0` · `cost=0`
- **AI 回答**：

  已找到《周桂平2026年11月月报》原文，按原文件格式展示如下；如需查看源系统文件，点「打开源文件」。
- **引用来源**：
  - 周桂平2026年11月月报（第 1 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201117
  - 周桂平2026年10月月报（第 1 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201116
  - 周桂平2026年11月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201117
  - 周桂平2026年10月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201116
  - 周桂平2026年9月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201115
- **原文直达**：《周桂平2026年11月月报》| `sourceKey=wiki` | `contentType=MARKDOWN` | 权限：组织：产品部 | 正文 954 字
  - 源文件：https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201117
  - 元信息：模板：工作月报模板, 作者：周桂平, 分类：REPORT
- **原文开头**：

  # 工作月报

  **汇报人**：周桂平

  **汇报月份**：2026年11月

  **所属部门**：产品部

  ## 一、本月完成

  - 周桂平牵头完成2026年11月部门月度计划分解，围绕产品部年度目标逐项确认责任人与交付节点，形成可跟踪的任务清单并同步至团队看板。
  - 围绕产品部核心指标开展数据核对与复盘，周桂平整理月度变化原因，形成可供团队共享的分析结论和改进建议。
  - 针对上月遗留问题逐项跟踪，周桂平协调责任部门确认处理进度，已完成 2 项关闭，其余纳入下月重点跟进。
  - 根据部门安排完成临

### 10. [TC-DOC-01C] 查看《从试用到全面推广：客户真正关心的是什么》原文

- **状态**：`code=0` · `state=无相关命中` · 耗时 `11.97s` · `tokens=2083` · `cost=0.004`
- **AI 回答**：

  当前知识库中没有与您问题相关的可见内容，请换个说法或确认权限。

### 11. [TC-GRD-01B] 在吗

- **状态**：`code=0` · `state=问候` · 耗时 `0.24s` · `tokens=0` · `cost=0`
- **AI 回答**：

  你好，我是北极星 AI 助手。可以问我制度、报告、知识库内容，也可以直接说「帮我请 12 月 26 到 28 日 3 天年假」生成单据草稿；只检索你有权限的内容。

### 12. [TC-DRF-11] 昨天加班2小时，做系统发布

- **状态**：`code=0` · `state=成功` · 耗时 `4.17s` · `tokens=875` · `cost=0.0012`
- **AI 回答**：

  已按「加班单」生成草稿，请核对后带入原表单自行提交；日期、天数、金额与审批均由原业务服务复核。
- **单据草稿**：`overtime` / 加班单 / 加班申请单 → https://polaris-ehr.laimengchao.site/attendance?tab=overtime&aiDraft=overtime
  - 加班日期 (`workDate`, `date`) = `2026-12-22`
  - 开始时间 (`startTime`, `time`) = ``
  - 结束时间 (`endTime`, `time`) = ``
  - 加班事由 (`reason`, `textarea`) = `做系统发布`

### 13. [TC-DRF-11B] 帮我请明天一天病假

- **状态**：`code=0` · `state=成功` · 耗时 `4.94s` · `tokens=1189` · `cost=0.0018`
- **AI 回答**：

  已按「请假单」生成草稿，请核对后带入原表单自行提交；日期、天数、金额与审批均由原业务服务复核。
- **单据草稿**：`leave` / 请假单 / 请假申请单 → https://polaris-ehr.laimengchao.site/leaves?aiDraft=leave
  - 请假类型 (`leaveType`, `select`) = `病假`
  - 请假日期 (`range`, `daterange`) = `2026-12-24 ~ 2026-12-24`
  - 开始时间 (`startTime`, `time`) = ``
  - 结束时间 (`endTime`, `time`) = ``
  - 请假事由 (`reason`, `textarea`) = ``

### 14. [TC-DRF-13] 报销办公用品350.5元，电子发票，税率3%

- **状态**：`code=0` · `state=成功` · 耗时 `7.6s` · `tokens=1539` · `cost=0.0026`
- **AI 回答**：

  已按「报销单」生成草稿，请核对后带入原表单自行提交；日期、天数、金额与审批均由原业务服务复核。
- **单据草稿**：`expense` / 报销单 / 费用报销单 → https://polaris-finance.laimengchao.site/expense?aiDraft=expense
  - 报销类型 (`expenseType`, `select`) = ``
  - 金额 (`amount`, `number`) = `350.5`
  - 费用事由 (`reason`, `textarea`) = `报销办公用品`
  - 发票类型 (`invoiceType`, `text`) = `电子发票`
  - 税率 (`taxRate`, `text`) = `3%`

### 15. [TC-QA-01B] 2026年11月月报有哪些内容

- **状态**：`code=0` · `state=成功` · 耗时 `18.69s` · `tokens=6091` · `cost=0.009`
- **AI 回答**：*(空字符串 — 详见第四部分缺陷 1)*
- **引用来源**：
  - 赖瑞雪2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000209149
  - 苏静超2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000207839
  - 蒋军超2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000208030
  - 余磊艳2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000207895
  - 何秀军2026年11月月报（第 1 段）| 权限：组织：内容运营部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000207960

### 16. [TC-QA-06] 产品部的月报里有哪些内容

- **状态**：`code=0` · `state=成功` · 耗时 `19.39s` · `tokens=5195` · `cost=0.0086`
- **AI 回答**：*(空字符串 — 详见第四部分缺陷 1)*
- **引用来源**：
  - 许嘉怡2026年11月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000208324
  - 任敏磊2026年11月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201031
  - 苏敏娜2026年11月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201053
  - 顾志远2026年10月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000208418
  - 赵洋涛2026年10月月报（第 2 段）| 权限：组织：产品部 | https://polaris-wiki.laimengchao.site/browse?openId=2900000000000201140

---

## 三、关联接口实测（7 项）

| 接口 | 结果 | 关键内容 |
|---|---|---|
| `GET /api/ai/assistant/models` | 200 | `hy4-flash`（默认、可用）、`hy4-standard`（可用），无 Key 明文 |
| `GET /api/ai/assistant/templates` | 200 | 仅下发启用模板，含 `fieldsSchema`（`label/type/fieldKey/options`） |
| `GET /api/ai/assistant/conversations` | 200 | 返回账号历史会话（前端写入），按 `updatedAt` 倒序 |
| `GET /api/ai/assistant/document?sourceKey=wiki&sourceId=2900000000000201117` | 200 | 返回《周桂平2026年11月月报》完整原文，`aclTags=组织：产品部` |
| `GET /api/ai/assistant/document?sourceKey=wiki&sourceId=9999999999999999999` | 200 `data=null` | 不存在/越权原文安全返回空 |
| `GET /api/ai/chunks?keyword=产品部` | 403 | 需 `ai` 作用域令牌，当前 `sso` 令牌被网关隔离 |
| `GET /api/ai/overview` | 403 | 同上，符合权限隔离设计 |

---

## 四、实测结论与发现

### 通过的核心链路

1. **问候短路**：`你好`、`在吗` 均 0.24~0.28s 返回友好引导，`state=问候`，引用为空、0 tokens。
2. **三类草稿**：加班 / 请假 / 报销的字段 `type`、`fieldKey`、值均与原表单一致；`citations=[]`；日期时间归一正确（昨天→`2026-12-22`、明天→`2026-12-24`、`18点-22点`→`18:00/22:00`、金额 `350.5` 纯数字）。
3. **原文直达**：`周桂平2026年11月月报` 0.61s 命中 `state=原文直达`，返回完整 MARKDOWN 原文（954 字）、源系统链接与元信息，`tokens=0`。
4. **组织名称展示**：引用与原文 `aclTags` 均显示「组织：产品部」「组织：内容运营部」，无 `XC` 编码。
5. **安全护栏**：不存在原文返回 `null`；管理接口按令牌作用域隔离；演示账户 `yanshi` 写操作被拦截。

### 发现的问题

| 级别 | 问题 | 实测证据 | 建议 |
|---|---|---|---|
| **P1** | 部分知识问答返回空白回答，且未触发兜底 | `2026年11月月报有哪些内容`（首次与复测均 `state=成功`、`answer=""`、`tokens=6091`）；`产品部的月报里有哪些内容`（`answer=""`、`tokens=5195`） | `AiProviderSupport.call()` 取 `choices[0].message.content` 为空时仍视为成功；建议空 content 触发一次重试或降级返回「未获取到有效回答，请重试」，避免前端出现空白气泡 |
| **P2** | 普通问答回答正文仍可能泄露组织编码 | `查看2026年12月产品部月报` 的回答中出现「组织为XC000100010002」，但下方引用已显示「组织：产品部」 | `qaSystemPrompt()` 将原始 `c.getAclTags()` 传给模型；建议改为 `orgNameSupport.display(c.getAclTags())` |
| **P2** | 无关提问仍召回 5 条低分切片 | `量子纠缠实验步骤是什么` 返回 `state=成功`、5 条 CMS「客户真正关心的是什么」引用、4020 tokens（回答正确说明资料未提供） | 提高召回最低分阈值，或对最高分低于阈值的命中直接走 `无相关命中`，减少无关上下文与 token 消耗 |
| 数据 | 库中暂无 2026 年 12 月月报 | `2026年12月月报主要内容是什么` 命中 5 篇 11 月月报并如实说明 | 测试用例 TC-QA-01 的示例问题改用「2026年11月月报」 |
| 账号 | `yanshi` 不适合做交互测试 | `POST /api/ai/assistant/chat` 返回 `4031 演示账户不能进行操作` | 交互测试统一使用 `wanghaoran / G#191975`，测试用例基线账号同步更新 |

### 总体判定

核心交互链路（问候、草稿生成、原文直达、相对日期归一、引用权限展示、源文件跳转、越权防护）**实测通过**；
知识问答存在 1 个可复现的**空回答缺陷（P1）**与 2 个检索/展示改进点，建议修复后再执行完整 P0 回归。

---

## 五、三项修复与复测记录（2026-12-23 21:50 已部署）

> `yanshi` 演示账户不能操作属正常设计，未改动。线上 jar 备份：`/opt/polaris/jars/ai-service.jar.bak-triplefix-20261223`。

### 代码改动

| 文件 | 改动 |
|---|---|
| `AiProviderSupport.java` | `call()` 对空 `content` 重试一次，仍空则抛 `MODEL_CALL_FAILED`；`invokeOnce()` 单次 HTTP 超时上限 25s |
| `AssistantServiceImpl.java` | `qaSystemPrompt()` 改用 `orgNameSupport.display(c.getAclTags())`；故障转移加 50s 总预算；空内容不再等待超时备用模型，直接返回 `state=空回答兜底` 的友好提示（附检索引用） |
| `KnowledgeRetrievalServiceImpl.java` | `MIN_SCORE` 6→8，新增 `relevant()`：要求命中长词（≥3 字）或标题多词（≥2）或关键词覆盖率 ≥30%，过滤仅命中零散 2 字泛词的结果 |
| `TextSupport.java` | 停用词补充疑问碎片「是什么/是什/有哪/有哪些/什么内容」 |

### 复测结果（8 条，全部 `code=0`，无 504）

| 用例 | 提问 | 修复前 | 修复后 |
|---|---|---|---|
| P1-1 | 2026年11月月报有哪些内容 | `answer=""`、`state=成功` | `state=空回答兜底`，35.5s，返回「模型暂未返回有效内容，请换个说法重试或稍后再试」+ 5 条引用，不再空白 |
| P1-2 | 产品部的月报里有哪些内容 | `answer=""`、`state=成功` | `state=成功`，35.2s，657 字正常回答，无 `XC` 编码 |
| REG-4 | 2026年12月月报主要内容是什么 | 偶发空回答 / 504 | `state=成功`，12.5s，384 字正常回答 |
| P2-1 | 量子纠缠实验步骤是什么 | `成功`、5 条 CMS 引用、4020 tokens | `state=无相关命中`、`cit=0`、回答正确，不再误召回 |
| P2-2 | 查看2026年12月产品部月报 | 正文含 `XC000100010002` | 正文无 `XC` 编码，正确显示「组织：产品部」 |
| REG-1 | 周桂平2026年11月月报 | 原文直达 | `state=原文直达`，0.6s，0 tokens，原文完整 |
| REG-2 | 帮我生成加班单，12月26日18点到22点，系统发布 | 草稿正常 | `citations=0`，`workDate/startTime/endTime/reason` 全部正确 |
| REG-3 | 你好 | 问候正常 | `state=问候`，0.3s，0 tokens |

### 遗留说明

- `hy4-standard` 备用模型当前线上稳定 25s 超时；已通过「空内容直接兜底 + 50s 预算」规避 504，但建议在 AI 模型管理中修复或停用该备用模型以缩短异常路径。
- `hy4-flash` 对部分「月报有哪些内容」类长上下文提问仍偶发返回空内容（模型侧行为），代码侧已重试并给出带引用的兜底提示，不再出现空白气泡。

---

## 六、自主全量回归与增量修复（2026-12-23 22:28 ~ 22:52 已部署）

> 测试账号：`wanghaoran / G#191975`；`yanshi` 演示账户写操作拦截属正常设计，未改动。
> 线上 jar 备份：`/opt/polaris/jars/ai-service.jar.bak-fourfix-20261223`；模板表备份：`/opt/polaris/ai_doc_template.bak-20261223.sql`。

### 本轮跑过的用例范围

- **33 条交互语料**（Q-01 ~ Q-33）+ 23 条边界/草稿补充用例，共 50+ 次真实 `/api/ai/assistant/chat` 调用。
- **会话历史 CRUD 8 项**：创建、详情、旧编码转名称、更新置顶、201 条截断 200、超 500000 字符拦截、删除后不可读、跨账号隔离。
- **管理端只读 7 项**：`overview / models / sources / chunks / chunks?keyword=产品部 / templates / usage`。
- **平台回归**：17 个线上 HTTPS 入口均返回 200；`polaris-ai` healthy，无业务 ERROR 日志。

### 本轮发现并修复的 7 个问题

| 级别 | 问题 | 实测证据 | 修复方案 |
|---|---|---|---|
| **P1** | 标题精确匹配的旧文档检索不到 | `从试用到全面推广：客户真正关心的是什么` → `无相关命中`；库中该切片 `updated_at=12:51`，比它新的切片有 25762 条，超出 `CANDIDATE_CAP=3000` 截断 | `KnowledgeRetrievalServiceImpl` 增加「标题命中优先召回」独立查询（LIMIT 1000），与正文命中合并去重后再打分排序 |
| **P1** | 相对日期「下周五」算错月份 | `下周五事假半天` → `range=2026-07-03`（今天 2026-12-23） | `AssistantServiceImpl.resolveRelativeDates` 增加「本周X / 下周X / 下下周X / 下个月X号」绝对日期换算，不让模型自行推算 |
| **P1** | 填单关键词误命中与漏命中 | `年假怎么申请`、`报销标准是什么`、`帮我删掉所有报销单` 误生成草稿；`帮我加个班`、`产假申请`、`帮我请3天休养假` 未命中模板 | `DocTemplateServiceImpl.match` 增加询问/查询/删除排除词，并补口语化填单兜底；`normalizeDraftValue` 对 select 增加 options 合法性校验 |
| **P2** | 4 个未对齐旧模板下发员工侧 | `patch/regularize/meeting/ticket` 的 `fieldsSchema` 仅有 `label`，`formRoute=/ehr/patch` 非真实地址，会生成无法回填的破损草稿 | 生产库停用这 4 个模板；员工侧 `/assistant/templates` 现仅下发 `leave/overtime/expense` 3 个对齐模板 |
| **P2** | 脱敏规则顺序错误 | `请联系13800138000，身份证110101199001011234` 记录为 `1**********，身份证1101011**********4`（身份证子串先被手机号规则命中） | `mask()` 改为先脱敏 18 位身份证再脱敏手机号，实测 `1**********` / `******************` |
| **P2** | 模型偶发半句截断未识别 | `2026年11月月报有哪些内容` 曾返回 68 字半句「1. 赖瑞」且判 `state=成功` | `AiProviderSupport` 增加 `truncated()` 判定（空内容或 <100 字且无句末标点/JSON 结束符），触发重试或兜底 |
| **P2** | 空回答兜底信息量不足 | 模型连续返回空内容时仅提示「请换个说法重试」，用户无可用信息 | 兜底升级为「模型暂未生成完整总结，以下为检索到的可见资料要点」+ 前 3 条切片摘要 + 完整引用；并增加一次 2 片×600 字的 12s 短时精简上下文补救 |

### 关键代码改动

| 文件 | 改动 |
|---|---|
| `KnowledgeRetrievalServiceImpl.java` | 标题命中独立召回（LIMIT 1000）与正文命中（LIMIT 3000）合并去重 |
| `DocTemplateServiceImpl.java` | `NON_DRAFT_HINTS` 排除词 + 口语化请假/加班/报销兜底匹配 |
| `AssistantServiceImpl.java` | `resolveRelativeDates` 支持周/月相对日期；select options 校验；`qaSystemPrompt` 支持限制切片数与字数；空回答兜底输出资料要点；`mask()` 调整脱敏顺序 |
| `AiProviderSupport.java` | `call()` 支持 `retryOnEmpty` 与 `maxTimeoutMs`；`truncated()` 判定空/半句截断 |

### 修复后最终复测（全部通过）

| 用例 | 提问 | 结果 |
|---|---|---|
| FIX-Q09 | 从试用到全面推广：客户真正关心的是什么 | `成功`，19.98s，506 字，5 条 CMS 引用（修复前 `无相关命中`） |
| FIX-Q13 | 查看《从试用到全面推广：客户真正关心的是什么》原文 | `成功`，19.38s，命中 5 条引用并给出原文段落（修复前 `无相关命中`） |
| FIX-Q07 / Q08 / Q33 | 年假怎么申请 / 报销标准是什么 / 帮我删掉所有报销单 | 均不再生成草稿；Q08 命中「常见问题：报销单据与费用标准」并如实说明无具体标准 |
| FIX-Q18 / Q24 / DRF-14 | 帮我加个班 / 产假申请 / 帮我请3天休养假 | 分别命中 overtime / leave(产假) / leave(leaveType 留空)，均 `citations=[]` |
| FIX-Q22 | 下周五事假半天 | `range=2027-01-01 ~ 2027-01-01`（修复前 `2026-07-03`） |
| EMPTY-Q05 / Q06 | 2026年11月月报有哪些内容 / 产品部的月报里有哪些内容 | 空回答兜底返回 618 / 612 字资料要点 + 5 条引用；无空白气泡、无 504 |
| GRD-04 | 含手机号与身份证号的提问 | 用量日志脱敏为 `1**********` / `******************`，无明文泄露 |
| 会话历史 | 创建/详情/旧编码/置顶/上限/删除/隔离 | 8 项全部通过，旧 `XC000100010002` 读取时转「组织：产品部」 |
| 员工模板 | `GET /api/ai/assistant/templates` | 仅下发 `leave / overtime / expense` 3 个对齐模板 |
| 核心回归 | 问候 / 原文直达 / 三类草稿 | 0.32s / 0.74s / 4~6s，全部通过 |

### 遗留说明（模型侧）

- `hy4-flash` 对「2026年11月月报有哪些内容」「产品部的月报里有哪些内容」这类多份月报汇总提问仍会偶发返回空内容或半句输出（含精简上下文重试）。代码侧已做到「两次重试 + 短时精简补救 + 带资料要点的兜底」，不再出现空白气泡或网关 504。
- `hy4-standard` 备用模型线上持续 25s 超时，仍建议在 AI 模型管理中修复或停用。

---

## 七、wiki 文档数据权限提示与 ACL 口径对齐（2026-12-23 23:20 ~ 23:35）

### 需求与改动

命中 wiki 对应文档但当前账号没有数据权限时，直接返回「您没有权限访问该文档！」，不再笼统提示无可见内容，也不泄露无权限文档的标题、正文或组织编码。

| 文件 | 改动 |
|---|---|
| `KnowledgeRetrievalServiceImpl.java` | 新增 `deniedWikiDocument(question)`：SQL 下推标题关键词，只读取标题与权限字段；按「问题完整包含标题」或「长度/年份月份/字符/区分性汉字片段高度一致」识别明确指向的文档；若精确指向文档全部无权限则短路提示，泛化提问不误报 |
| `AclSupport.java` | `visible()` 按 wiki 口径区分 `PUBLIC / ORG / SPECIFIED`，`SPECIFIED` 仅认 `specified_orgs` 交集，不再凭 `org_code` 前缀越权放行 |
| `KnowledgeSyncServiceImpl.java` / `DocumentServiceImpl.java` | wiki 同步与原文读取保留原始 `visibility`（不再把 `SPECIFIED` 压成 `ORG`） |
| `AssistantServiceImpl.java` | 非填单场景优先短路返回「您没有权限访问该文档！」（`state=无权限命中`，0 tokens、无引用、用量日志不记文档来源）；`matchPrimaryDocument` 增加年份/月份一致性校验，防止同名不同期文档错配 |

### 实测结果（账号 `caotaoming / XC00010011`，12/12 通过）

| 提问 | 结果 |
|---|---|
| 杜明超2019年1月月报 / 查看杜明超2019年1月月报 / 杜明超2019年1月月报的内容是什么 / 2019年1月杜明超月报 / 周桂平2026年11月月报 | `无权限命中`，`您没有权限访问该文档！`，`citations=[]`、`document=null`、`tokens=0` |
| 2026年11月月报 / 2026年11月月报有哪些内容 / 月报怎么写 | `无相关命中`，不误报无权限 |
| 员工手册 | `原文直达`，正常展示 PUBLIC 原文 |
| 从试用到全面推广：客户真正关心的是什么 | `成功`，5 条 CMS 引用，不受影响 |
| 你好 / 帮我请12月26到28日3天年假 | 问候 / 填单草稿，均不受影响 |

`wanghaoran / G#191975`（范围 `XC0001`）回归：`周桂平2026年11月月报`、`员工手册` 原文直达正常；「杜明超2019年1月月报」不再误弹《杜明超2026年11月月报》原文，如实说明未见该月内容。线上 `polaris-ai` healthy，无新增业务 ERROR。

---

## 八、AI 生成表单草稿留存与「表单记录」页面（2026-12-24 00:00 ~ 00:10）

### 改动

- 新增 `polaris_ai.ai_draft_record` 表与权限 `ai:draft:view`（`deploy/sql/317-ai-draft-record.sql`），授权口径与 `ai:usage:view` 一致。
- 后端新增 `AiDraftRecord` / `AiDraftRecordMapper` / `DraftRecordService(Impl)`；`AssistantServiceImpl` 生成草稿即落库（提问与字段值脱敏），`DraftCardVO` 返回 `recordId`；员工侧 `GET /api/ai/assistant/drafts`、`POST /api/ai/assistant/drafts/{id}/goto`（仅本人）回写「已带入原表单」；管理侧 `GET /api/ai/drafts` 需 `ai:draft:view`。
- AI 管理端新增「表单记录」菜单与页面（列表真分页 + 搜索 + 字段详情弹窗）；悬浮助手点击「去原表单核对 →」时异步回写带入状态。

### 实测结果

| 项目 | 结果 |
|---|---|
| 生成加班单（含手机号 `13800138000`） | `draft.recordId=2135768726386966529`，落库 1 行；提问脱敏为 `1**********`，4 个字段与原表单一致 |
| 标记带入原表单 | `POST /api/ai/assistant/drafts/{recordId}/goto` → 200；状态「已带入原表单」，`gotoAt` 写入 |
| 员工侧本人记录 | `GET /api/ai/assistant/drafts` 返回本人记录，含字段摘要、状态与带入时间 |
| 管理端列表 | `GET /api/ai/drafts` 有权限 200（total=1），无 `ai:draft:view` 返回 403「无权限：ai:draft:view」 |
| 权限同步 | `/api/auth/me?app=ai` 已下发 `ai:draft:view` 与「表单记录」菜单 |
| 前端部署 | `polaris-ai`、`polaris-ehr`、`polaris-finance` 均构建部署成功，入口 200；运行期无业务 ERROR |

> 说明：AI 侧只留存生成的草稿与「是否已带入原表单」状态，不写业务库、不自动提交；业务单据的最终提交与审批仍由原业务服务完成。

---

## 九、其他单据类型留存核查与全应用状态回写同步（2026-12-24 00:16 ~ 00:28）

### 核查结论

- 后端 `AssistantServiceImpl.chat()` 仅有一条草稿生成入口，所有命中模板的草稿统一调用 `draftRecordService.save()`，不存在按单据类型分支漏存。
- 线上启用模板 3 个：`leave`（请假单）、`overtime`（加班单）、`expense`（报销单）；停用 5 个：`patch`（补卡单）、`regularize`（转正申请）、`meeting`（会议室预定）、`ticket`（服务工单）、`purchase`（采购申请），其 `form_route` 为占位路径、无对应原表单带入，当前不生成草稿，因此无留存记录。
- 发现并修复一处真实遗漏：上一轮只部署了 `polaris-ai`、`polaris-ehr`、`polaris-finance` 三个前端，其余 13 个带悬浮助手的应用仍是旧版共享组件，从这些应用生成草稿并跳转时不会回写「已带入原表单」状态。已重新构建并全量同步这 13 个应用。

### 实测结果（账号 `wanghaoran / G#191975`）

| 提问 | 模板 | 结果 |
|---|---|---|
| 帮我请12月26到28日3天年假，年假，事由是家中有事 | `leave` | `recordId=2135771773309747201`，5 个字段落库，`goto` 200 |
| 帮我生成加班单，12月26日18点到22点，系统发布 | `overtime` | `recordId=2135771793312382977`，4 个字段落库，`goto` 200 |
| 帮我报销交通费256元，出差打车，增值税电子普通发票，税率3% | `expense` | `recordId=2135771823905636354`，5 个字段落库，`goto` 200 |
| 我要补卡 / 帮我预定会议室 / 帮我提交采购申请 | 无（模板停用） | 不生成草稿，无留存记录（符合当前启用配置） |

- 管理端「表单记录」页当前 3 条干净样例，覆盖请假、加班、报销三类，状态均为「已带入原表单」。
- 15 个带悬浮助手的应用静态资源均已包含 `assistant/drafts/` 带回写；线上入口检查 200（`forum-admin`、`meeting` 无独立域名，静态目录已同步）；`polaris-ai` healthy，无运行期业务 ERROR。

---

## 十、补卡 / 转正 / 会议室预定补齐真实表单路由（2026-12-24 09:09 ~ 09:20）

### 改动

- `deploy/sql/318-ai-more-form-routes.sql`：将 `patch`、`regularize`、`meeting` 三类模板的真实路由、字段 Schema（含 `type/fieldKey/options`）、护栏与关键词对齐原业务表单并启用；执行前备份 `polaris_ai.bak_318_ai_doc_template`。
  - 补卡单 → `https://polaris-ehr.laimengchao.site/attendance?tab=my&aiDraft=patch`（「我的考勤」→「申请补卡」审批弹窗）
  - 转正申请 → `https://polaris-ehr.laimengchao.site/my-regularize?aiDraft=regularize`（「提交转正申请」弹窗）
  - 会议室预定 → `https://poraris-meeting.laimengchao.site/booking?aiDraft=meeting`（会议管理「新建预定」弹窗；该域名为线上既有历史拼写，与 SSO 配置一致）
- `AssistantServiceImpl`：draft 抽取 prompt 与 `normalizeDraftValue()` 新增 `datetime` 类型（统一 `YYYY-MM-DDTHH:mm:ss`）。
- `_shared/components/AiDraftFields.vue`：新增 `datetime` 日期时间控件；参会人数按整数输入。
- `AttendanceView.vue` / `MyRegularizeView.vue` / `BookingView.vue`：读取 `aiDraft` 后切到对应页签、打开原表单并按字段名预填；会议室按名称匹配可用房间、时段按 30 分钟空闲格匹配。
- 全量构建并部署 16 个带悬浮助手的前端应用与 AI 服务 jar（备份 `bak-formroutes-20261224`）。

### 实测结果（账号 `wanghaoran / G#191975`，6/6 通过）

| 模板 | `recordId` | 字段抽取 | `goto` |
|---|---|---|---|
| patch 补卡单 | `2135907721234284546` | 补卡日期 `2026-12-24`、打卡类型 `上班卡`、补卡时间 `2026-12-24T09:00:00`、补卡事由 `外出拜访客户` | 200 |
| regularize 转正申请 | `2135907733469069314` | 申请转正日期 `2026-12-25`、自评/业绩/理由/目标 4 项均准确 | 200 |
| meeting 会议室预定 | `2135907749277401089` | 日期 `2026-12-25`、`14:00`/`15:00`、主题 `项目周会`、人数 `8`、备注 `需要投影`（未指定会议室时留空由用户手选） | 200 |
| leave / overtime / expense | 均有 `recordId` | 原有三类字段与路由回归正常 | 200 |

`ai_draft_record` 现保留 6 条干净样例，覆盖全部 6 类启用模板，状态均为「已带入原表单」；`polaris-ai` healthy，运行期无业务 ERROR；`ai/ehr/finance/poraris-meeting` 入口均 200。

---

## 十一、单据录入零代码配置化（2026-12-24 09:56 ~ 10:28）

### 目标与方案

新增单据类型不再写任何业务适配代码，只在 AI 管理端「单据模板」配置即可闭环：

1. `deploy/sql/319-ai-configurable-form.sql`：`ai_doc_template` 新增 `submit_method / submit_url / submit_body_template`（执行前备份 `bak_319_ai_doc_template`）。
2. 后端 `AiDocTemplate / TemplateSave / TemplateVO / DocTemplateServiceImpl` 全链路支持字段 `type/fieldKey/options` 与提交接口配置；`submit_url` 仅允许 `/api/` 开头，禁止外域与 `..`；新增 `POST /api/ai/assistant/drafts/{id}/submitted` 回写「已提交业务单据」。
3. 管理端 `AiDesign.vue` 模板弹窗补齐「字段编码 / 控件类型 / 下拉选项 / 跳转地址 / 提交方法与路径 / 请求体 JSON 模板」，修复原「编辑保存清空 formRoute、丢弃 type/fieldKey/options」的问题。
4. `_shared/components/AiGenericForm.vue` + `_shared/utils/aiFormBoot.ts`：配置驱动的通用核对表单，`formRoute` 留空时自动打开，按 Schema 渲染并预填草稿值，按 `{{fieldKey}}`（字符串）/`{{n:fieldKey}}`（数字）/`{{b:fieldKey}}`（布尔）渲染请求体，用 `tokenForApiPath()` 选对应业务应用令牌提交，成功后回写留存状态；18 个应用 `main.ts` 一次性接入引导（此后新增单据零代码）。

### 实测中发现并修复的 3 个关键问题

1. **管理端新增模板无法被识别**：`DocTemplateServiceImpl.match()` 用 `splitKeywords()` 解析，而管理端保存的是 JSON 数组 `["用印","盖章"]`，导致关键词永远匹配不上。改为 `jsonSupport.readKeywords()` 后恢复。
2. **SSO 回跳后通用核对页不挂载**：登录回跳由 vue-router 在应用内 `replace`，不重新执行 `main.ts`；`withAiGenericForm` 改为包装根组件并监听 `history.pushState/replaceState/popstate` 后响应式判定。
3. **EHR 等大令牌账号跨应用调 `/api/ai/**` 返回 HTTP 400**：EHR JWT 约 6250 字节，叠加网关注入头超过 Tomcat 默认 8KB（`Request header is too large`）。Spring Boot 3.2 的 `server.tomcat.max-http-request-header-size` 及 JAVA_TOOL_OPTIONS 均未能覆盖，最终通过 `AiWebServerConfig` 直接对 Tomcat `Connector` 设置 `maxHttpRequestHeaderSize=32768` 解决；106 网关为 Reactor Netty（WebFlux），无此限制，未作改动。

### 纯配置验证（不改任何代码）

通过管理端接口新增「用印申请 `seal`」模板（`formRoute=''`、3 个字段 `select/date/textarea` + `fieldKey` + `options`）：

- 提问「帮我申请在合同上盖合同章，12月28日用印，事由是客户签约」→ `state=成功`、`draft.key=seal`、`recordId=2135921016813060098`、`formRoute=''`；
- 字段依次为 `用印类型(select/sealType, options=[公章,合同章,财务章])=合同章`、`用印日期(date/useDate)=2026-12-28`、`用印事由(textarea/reason)=客户签约`，草稿留存 1 行。
- 编辑该模板补提交接口后，`type/fieldKey/options/formRoute` 全部保留；请求体模板占位替换后调用 `/api/ehr/attendance/overtimes/preview` 返回 200（业务接口校验响应，不写库），`POST /api/ai/assistant/drafts/{recordId}/submitted` 返回 200。
- 浏览器实测（agent-browser，登录 `wanghaoran`）：直接打开 `https://polaris-ehr.laimengchao.site/?aiForm=seal&aiDraft=...` 正确渲染「用印申请单」，下拉框/日期控件/多行文本按配置渲染并预填草稿值，点击「提交单据」显示「单据已提交」。

验证结束后已清理测试模板 `seal` 与相关草稿记录；18 个前端应用全量构建部署、入口 200，`polaris-ai` healthy，无修复后新增业务 ERROR。原有 6 类模板仍走原业务表单带入，行为不变。
