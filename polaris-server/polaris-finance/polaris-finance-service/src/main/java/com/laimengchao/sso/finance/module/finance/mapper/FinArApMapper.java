package com.laimengchao.sso.finance.module.finance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.finance.module.finance.entity.FinArAp;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 应收应付单 Mapper。 */
public interface FinArApMapper extends BaseMapper<FinArAp> {

    /**
     * 应收应付统计卡：按当前筛选条件在 SQL 侧一次聚合，避免前端拉 500 条 VO 再内存统计。
     * 组织范围为空时返回空集口径，与 DataScopeService 的 fail-closed 保持一致。
     */
    @Select("""
<script>
SELECT
  COALESCE(SUM(CASE WHEN type = 'AR' AND status IN ('APPROVED','POSTED')
      THEN COALESCE(amount,0) - COALESCE(written_off_amount,0) ELSE 0 END), 0) AS ar_balance,
  COALESCE(SUM(CASE WHEN type = 'AP' AND status IN ('APPROVED','POSTED')
      THEN COALESCE(amount,0) - COALESCE(written_off_amount,0) ELSE 0 END), 0) AS ap_balance,
  COALESCE(SUM(CASE WHEN type = 'AR' AND status IN ('APPROVED','POSTED')
      AND DATEDIFF(CURDATE(), date) > 30
      THEN COALESCE(amount,0) - COALESCE(written_off_amount,0) ELSE 0 END), 0) AS overdue,
  COALESCE(SUM(CASE WHEN type = 'AR' AND status IN ('APPROVED','POSTED') THEN 1 ELSE 0 END), 0) AS ar_count,
  COALESCE(SUM(CASE WHEN type = 'AP' AND status IN ('APPROVED','POSTED') THEN 1 ELSE 0 END), 0) AS ap_count
FROM fin_ar_ap
WHERE deleted = 0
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
<if test="type != null and type != ''">AND type = #{type}</if>
<if test="status != null and status != ''">AND status = #{status}</if>
<if test="contractNo != null and contractNo != ''">AND contract_no = #{contractNo}</if>
<if test="from != null">AND date &gt;= #{from}</if>
<if test="to != null">AND date &lt;= #{to}</if>
<if test="ageMin != null or ageMax != null">
  AND date &lt;= CURDATE()
  AND amount &gt; COALESCE(written_off_amount, 0)
  AND status NOT IN ('PAID')
</if>
<if test="ageMin != null">AND DATEDIFF(CURDATE(), date) &gt;= #{ageMin}</if>
<if test="ageMax != null and ageMax &lt; 2147483647">AND DATEDIFF(CURDATE(), date) &lt;= #{ageMax}</if>
<if test="keyword != null and keyword != ''">
  AND (no LIKE CONCAT('%', #{keyword}, '%')
       OR party LIKE CONCAT('%', #{keyword}, '%')
       OR summary LIKE CONCAT('%', #{keyword}, '%')
       OR contract_no LIKE CONCAT('%', #{keyword}, '%'))
</if>
</script>
""")
    Map<String, Object> stats(@Param("orgRoots") List<String> orgRoots,
                              @Param("type") String type,
                              @Param("status") String status,
                              @Param("keyword") String keyword,
                              @Param("contractNo") String contractNo,
                              @Param("from") LocalDate from,
                              @Param("to") LocalDate to,
                              @Param("ageMin") Integer ageMin,
                              @Param("ageMax") Integer ageMax);
}
