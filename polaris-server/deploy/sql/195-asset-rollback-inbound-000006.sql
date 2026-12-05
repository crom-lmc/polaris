-- 撤销入库单 RK-20261205-000006（验收单 JD-20261205-900001）及其生成的 10 张资产卡片
-- 背景：2026-12-05 15:31 用户入库时连续两次撞唯一键（卡号 000007/000008 已被占用），第三次成功生成 RK-000006。
-- 保留前两次失败无脏数据（@Transactional 已整体回滚）；本脚本把第三次成功的数据退回，便于重新走入库。
-- 幂等：重复执行不产生额外影响；逻辑删除（deleted=1）可追溯到记录，且释放 (asset_no, deleted) 唯一键占用。
-- 执行前核对：这 10 张卡未被领用/维修/调拨/报废/折旧引用。

-- 1) 逻辑删除 10 张卡片 ZC-20261205-000009 ~ 000018
UPDATE polaris_asset.ast_asset_card
SET deleted = 1
WHERE asset_no BETWEEN 'ZC-20261205-000009' AND 'ZC-20261205-000018'
  AND source_no = 'RK-20261205-000006'
  AND deleted = 0;

-- 2) 逻辑删除入库单 RK-20261205-000006
UPDATE polaris_asset.ast_inbound
SET deleted = 1
WHERE no = 'RK-20261205-000006'
  AND deleted = 0;

-- 3) 回退卡片编码序号到 8（下次入库从 000009 重新取号）
-- 仅当当前序号等于 18（第三次成功后留下的值）时才回退，避免误改后续已推进的序号。
UPDATE settings.cfg_code_rule
SET last_no = 8
WHERE table_name = 'ast_asset_card'
  AND last_no = 18;

-- 校验（执行后应：卡片 8 张、入库单 3 张、CARD last_no=8）
-- SELECT COUNT(*) FROM polaris_asset.ast_asset_card WHERE deleted=0;   -- 期望 8
-- SELECT COUNT(*) FROM polaris_asset.ast_inbound WHERE deleted=0;      -- 期望 3
-- SELECT last_no FROM settings.cfg_code_rule WHERE table_name='ast_asset_card';  -- 期望 8
