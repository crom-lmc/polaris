package com.laimengchao.sso.finance.module.finance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.finance.module.finance.entity.FinVoucher;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 会计凭证 Mapper。 */
public interface FinVoucherMapper extends BaseMapper<FinVoucher> {

    /**
     * 月度收支聚合：按 date 所在月份 + 来源类型汇总金额，供概览趋势图使用。
     * 只统计已过账凭证（POSTED），避免草稿/待审核数据混入；组织范围为空时返回空集口径。
     */
    @Select("""
<script>
SELECT DATE_FORMAT(date, '%Y-%m') AS ym,
       COALESCE(SUM(CASE WHEN source_type = 'AR' THEN COALESCE(amount,0) ELSE 0 END), 0) AS income,
       COALESCE(SUM(CASE WHEN source_type &lt;&gt; 'AR' THEN COALESCE(amount,0) ELSE 0 END), 0) AS expense
FROM fin_voucher
WHERE deleted = 0 AND status = 'POSTED'
  AND date &gt;= #{from} AND date &lt;= #{to}
<choose>
  <when test="orgRoots != null and orgRoots.size() > 0">
    AND (
    <foreach collection="orgRoots" item="root" separator=" OR ">
      org_code LIKE CONCAT(#{root}, '%')
    </foreach>
    )
  </when>
  <otherwise>AND org_code = '__NO_ACCESS__'</otherwise>
</choose>
GROUP BY DATE_FORMAT(date, '%Y-%m')
ORDER BY ym
</script>
""")
    List<Map<String, Object>> monthly(@Param("orgRoots") List<String> orgRoots,
                                      @Param("from") LocalDate from,
                                      @Param("to") LocalDate to);
}
