-- 资产中心低值易耗品演示数据修正：120 条仅有 10 个重复名称/规格且 created_at 只有 2 个值，
-- 导致真分页时相邻页内容肉眼看起来完全一样（ID 实际已变化）。
-- 处理：给每条记录生成唯一名称（基础物品 × 12 个款式），并让 created_at 逐条唯一，
-- 使后端现有 orderByDesc(created_at) 排序稳定、每页内容可见差异。
-- 幂等：重复执行结果一致。执行前备份见 /backup/seed-rebuild-20261205/ast_consumable_before_pagination_fix_202612052227.sql。

UPDATE ast_consumable
SET name = CONCAT(
      CASE MOD(id - 7260000000000001, 10)
        WHEN 0 THEN 'A4纸'
        WHEN 1 THEN '硒鼓'
        WHEN 2 THEN '签字笔'
        WHEN 3 THEN '笔记本'
        WHEN 4 THEN '文件夹'
        WHEN 5 THEN '订书钉'
        WHEN 6 THEN 'USB闪存盘'
        WHEN 7 THEN '网线'
        WHEN 8 THEN '鼠标'
        WHEN 9 THEN '键盘'
      END,
      '（',
      CASE FLOOR((id - 7260000000000001) / 10)
        WHEN 0 THEN '标准装'
        WHEN 1 THEN '经济装'
        WHEN 2 THEN '加强装'
        WHEN 3 THEN '便携装'
        WHEN 4 THEN '商用装'
        WHEN 5 THEN '家用装'
        WHEN 6 THEN '升级款'
        WHEN 7 THEN '旗舰款'
        WHEN 8 THEN '轻享款'
        WHEN 9 THEN '长效款'
        WHEN 10 THEN '专业款'
        WHEN 11 THEN '精简款'
      END,
      '）'
    ),
    created_at = DATE_ADD('2026-12-05 19:45:53', INTERVAL (120 - (id - 7260000000000000)) SECOND)
WHERE id BETWEEN 7260000000000001 AND 7260000000000120;
