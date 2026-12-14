package com.laimengchao.sso.ehr.module.payroll.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.ehr.module.payroll.entity.Payroll;
import com.laimengchao.sso.ehr.module.payroll.entity.PayrollItem;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollItemMapper;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollMapper;
import com.laimengchao.sso.ehr.module.payroll.service.PayrollTaxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 累计预扣预缴法（居民个人工资薪金）：
 * <pre>
 * 累计应纳税所得额 = 累计收入 - 累计减除费用(5000×月数) - 累计专项扣除(个人社保/公积金)
 *                  - 累计专项附加扣除(0) - 累计其他扣除(0)
 * 累计应预扣税额   = 累计应纳税所得额 × 预扣率 - 速算扣除数
 * 本期应预扣税额   = 累计应预扣税额 - 累计已预扣税额
 * </pre>
 * 累计数据取自同年、本月前、已进入财务/发放环节的薪资单明细，当前草稿单排除在外。
 * 月数取核算月份的序号（1–12），即默认从当年 1 月起逐月累计，不按入职月折算。
 */
@Service
@RequiredArgsConstructor
public class PayrollTaxServiceImpl implements PayrollTaxService {

    private static final BigDecimal MONTHLY_BASIC_DEDUCT = BigDecimal.valueOf(5000);
    /** 预扣率表：上限（含）、预扣率、速算扣除数 */
    private static final Object[][] BRACKETS = {
            {36000,     "0.03", 0},
            {144000,    "0.10", 2520},
            {300000,    "0.20", 16920},
            {420000,    "0.25", 31920},
            {660000,    "0.30", 52920},
            {960000,    "0.35", 85920},
            {Integer.MAX_VALUE, "0.45", 181920}
    };
    private static final Set<String> COUNTED_STATUS = Set.of(
            "FINANCE_PROCESSING", "FINANCE_FAILED", "PAID");

    private final PayrollMapper payrollMapper;
    private final PayrollItemMapper itemMapper;

    @Override
    public BigDecimal calculate(Long employeeId, String period, BigDecimal gross,
                                 BigDecimal social, Long excludePayrollId) {
        if (employeeId == null || period == null || period.length() < 7) return BigDecimal.ZERO;
        int month;
        try {
            month = Integer.parseInt(period.substring(5, 7));
            Integer.parseInt(period.substring(0, 4));
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
        if (month < 1 || month > 12) return BigDecimal.ZERO;

        String year = period.substring(0, 4);
        List<Payroll> previous = payrollMapper.selectList(new LambdaQueryWrapper<Payroll>()
                .likeRight(Payroll::getPeriod, year)
                .lt(Payroll::getPeriod, period)
                .in(Payroll::getStatus, COUNTED_STATUS)
                .ne(excludePayrollId != null, Payroll::getId, excludePayrollId));
        BigDecimal cumGross = BigDecimal.ZERO, cumSocial = BigDecimal.ZERO, cumTax = BigDecimal.ZERO;
        if (!previous.isEmpty()) {
            List<Long> ids = previous.stream().map(Payroll::getId).collect(Collectors.toList());
            for (PayrollItem item : itemMapper.selectList(new LambdaQueryWrapper<PayrollItem>()
                    .in(PayrollItem::getPayrollId, ids)
                    .eq(PayrollItem::getEmployeeId, employeeId))) {
                // 考勤缺勤扣款属于工资薪金所得部分的扣减，累计收入按扣减后口径统计
                cumGross = cumGross.add(nvl(item.getGross()).subtract(nvl(item.getAttendanceDeduct())));
                cumSocial = cumSocial.add(nvl(item.getSocial()));
                cumTax = cumTax.add(nvl(item.getTax()));
            }
        }

        BigDecimal currentGross = nvl(gross), currentSocial = nvl(social);
        BigDecimal totalIncome = cumGross.add(currentGross);
        BigDecimal totalSocial = cumSocial.add(currentSocial);
        BigDecimal basicDeduct = MONTHLY_BASIC_DEDUCT.multiply(BigDecimal.valueOf(month));
        BigDecimal taxable = totalIncome.subtract(basicDeduct).add(totalSocial.negate());
        if (taxable.compareTo(BigDecimal.ZERO) <= 0) return BigDecimal.ZERO;

        BigDecimal rate = null, quickDeduct = BigDecimal.ZERO;
        for (Object[] bracket : BRACKETS) {
            if (taxable.compareTo(BigDecimal.valueOf((Integer) bracket[0])) <= 0) {
                rate = new BigDecimal((String) bracket[1]);
                quickDeduct = BigDecimal.valueOf((Integer) bracket[2]);
                break;
            }
        }
        if (rate == null) return BigDecimal.ZERO;
        BigDecimal totalDue = taxable.multiply(rate).subtract(quickDeduct);
        if (totalDue.compareTo(BigDecimal.ZERO) < 0) totalDue = BigDecimal.ZERO;
        BigDecimal current = totalDue.subtract(cumTax).setScale(2, RoundingMode.HALF_UP);
        return current.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : current;
    }

    private static BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
