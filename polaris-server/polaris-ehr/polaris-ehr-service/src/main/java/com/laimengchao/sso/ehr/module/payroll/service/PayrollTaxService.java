package com.laimengchao.sso.ehr.module.payroll.service;

import java.math.BigDecimal;

/** 居民个人工资薪金所得累计预扣预缴个税（不考虑专项附加扣除及其他申报抵扣）。 */
public interface PayrollTaxService {

    /**
     * 计算本期应预扣个税。
     *
     * @param employeeId       员工ID
     * @param period           核算月份 yyyy-MM
     * @param gross            本期应发（含社保前收入）
     * @param social           本期个人社保/公积金扣款
     * @param excludePayrollId 当前核算单ID（避免把本单已存草稿重复计入累计）
     */
    BigDecimal calculate(Long employeeId, String period, BigDecimal gross,
                         BigDecimal social, Long excludePayrollId);
}
