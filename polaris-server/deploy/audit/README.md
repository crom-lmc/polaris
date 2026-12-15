# 审批值域翻译体检工具

审批详情里 `dataType=DICT/ENTITY` 的业务点，必须在 `cfg_biz_scene.form_schema` 配 `valueSource`，
后端 `ApprovalContextServiceImpl.decorateDisplayValues` 才会把编码翻译成中文。漏配、字典被删、
或指向不存在的字典类型，都会让审批单直接显示 `PROJECT` / `1` / `ACTIVE` 之类的编码。

本工具只读扫描线上全量场景，一次性揪出所有「会显示编码」的风险点，替代靠用户截图被动发现。

## 用法

```bash
cd deploy/audit

# 在线体检（需能 ssh polaris_106，容器 root 密码从容器环境变量读取，不回显）
python value_source_audit.py

# JSON 输出（供 CI / 机器人消费）
python value_source_audit.py --json

# 离线复核（从本地 TSV 读取，便于归档对比）
python value_source_audit.py --offline --dir ./dump
```

## 体检项

| 级别 | 含义 | 处理 |
|------|------|------|
| A 高危 | 页面直接展示该字段，但业务点缺 `valueSource` | 补 `valueSource`，或页面改展示已翻译的 `xxxName` 字段 |
| B 高危 | `valueSource` 指向的字典类型不存在 / 无字典项 | 补建字典（参考 `deploy/sql/290-dept-leader-orgtype-dict.sql`） |
| C 高危 | `valueSource` 实体配置（appCode/table/valueField/labelField）不全 | 补全实体绑定 |
| D 提示 | DICT/ENTITY 未配 `valueSource`，但页面未直接展示 | 确认业务方提交时是否已翻译成中文名；出现编码再补配 |

工具不写库。补配请人工确认口径后编写 SQL，保持幂等（固定 ID 段 + 先备份）。
