package com.laimengchao.sso.ehr.module.payroll.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.payroll.entity.SalaryMarket;
import com.laimengchao.sso.ehr.module.payroll.mapper.SalaryMarketMapper;
import com.laimengchao.sso.ehr.module.payroll.service.SalaryMarketService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 市场薪资基准实现。
 * <p>
 * 定薪口径：取「城市 + 岗位」P50 作为月固定收入中位数，按工龄系数修正后，
 * 按 基本 35% / 岗位 25% / 补贴 10% / 绩效 20% / 工龄 10% 拆到薪资档案五项。
 * 所有金额取整到百元；差额补基本工资，保证五项合计等于推荐总额。
 * 未命中基准时只提示、不填 0，避免把全员工资刷成零。
 */
@Service
@RequiredArgsConstructor
public class SalaryMarketServiceImpl implements SalaryMarketService {

    private static final String S_ACTIVE = "ACTIVE";
    private static final String NATIONWIDE = "全国";
    private static final String GENERIC = "*";
    private static final String SOURCE = "人社部2026Q3招聘薪酬 + 公开招聘平台统计（HR 可维护）";

    private static final BigDecimal R_BASE = new BigDecimal("0.35");
    private static final BigDecimal R_POSITION = new BigDecimal("0.25");
    private static final BigDecimal R_ALLOWANCE = new BigDecimal("0.10");
    private static final BigDecimal R_PERFORMANCE = new BigDecimal("0.20");
    private static final BigDecimal R_SENIORITY = new BigDecimal("0.10");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final SalaryMarketMapper marketMapper;

    @Override
    public Map<String, Object> preview(Employee emp) {
        Map<String, Object> vo = new LinkedHashMap<>();
        String city = emp.getSocialCity() == null || emp.getSocialCity().isBlank()
                ? NATIONWIDE : emp.getSocialCity().trim();
        String position = emp.getPosition() == null ? "" : emp.getPosition().trim();
        vo.put("city", city);
        vo.put("position", position);
        vo.put("employeeId", emp.getId() == null ? "" : String.valueOf(emp.getId()));

        SalaryMarket hit = resolve(groupCity(city), position);
        BigDecimal years = seniorityYears(emp);
        BigDecimal factor = seniorityFactor(years);
        vo.put("seniorityYears", years);
        vo.put("seniorityFactor", factor);

        if (hit == null || hit.getP50() == null || hit.getP50().compareTo(BigDecimal.ZERO) <= 0) {
            vo.put("matched", false);
            vo.put("tip", "未找到该城市/岗位的市场基准，请先在「市场薪资基准」维护配置后再填充");
            putAmounts(vo, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
            vo.put("total", BigDecimal.ZERO);
            vo.put("p25", BigDecimal.ZERO);
            vo.put("p50", BigDecimal.ZERO);
            vo.put("p75", BigDecimal.ZERO);
            vo.put("source", "");
            return vo;
        }

        BigDecimal p25 = nvl(hit.getP25()), p50 = nvl(hit.getP50()), p75 = nvl(hit.getP75());
        BigDecimal total = roundHundred(p50.multiply(factor));
        BigDecimal base = roundHundred(total.multiply(R_BASE));
        BigDecimal positionPay = roundHundred(total.multiply(R_POSITION));
        BigDecimal allowance = roundHundred(total.multiply(R_ALLOWANCE));
        BigDecimal performance = roundHundred(total.multiply(R_PERFORMANCE));
        BigDecimal seniority = roundHundred(total.multiply(R_SENIORITY));
        // 取整尾差补基本工资，避免五项合计与推荐总额不一致
        BigDecimal sum = base.add(positionPay).add(allowance).add(performance).add(seniority);
        base = base.add(total.subtract(sum));

        vo.put("matched", true);
        vo.put("benchmarkCity", hit.getCity());
        vo.put("benchmarkPosition", hit.getPositionKey());
        vo.put("p25", p25);
        vo.put("p50", p50);
        vo.put("p75", p75);
        vo.put("total", total);
        putAmounts(vo, base, positionPay, allowance, performance, seniority);
        vo.put("source", SOURCE);
        vo.put("tip", "参考 " + hit.getCity() + " / " + hit.getPositionKey()
                + " 月度中位数 " + p50.toPlainString() + " 元，按工龄 " + years.toPlainString()
                + " 年系数 " + factor.toPlainString() + " 修正；仅为定薪参考，请 HR 复核后保存");
        return vo;
    }

    /* ---------- 内部方法 ---------- */

    private SalaryMarket resolve(String city, String position) {
        String now = YearMonth.now().toString();
        List<SalaryMarket> all = marketMapper.selectList(new LambdaQueryWrapper<SalaryMarket>()
                .eq(SalaryMarket::getStatus, S_ACTIVE)
                .and(w -> w.isNull(SalaryMarket::getEffectiveFrom)
                        .or().le(SalaryMarket::getEffectiveFrom, now))
                .orderByDesc(SalaryMarket::getEffectiveFrom)
                .orderByDesc(SalaryMarket::getId));
        if (all.isEmpty()) return null;
        List<SalaryMarket> sorted = new ArrayList<>(all);
        // 生效期新的优先；同一生效期按下面的匹配层级选择
        Comparator<SalaryMarket> byFresh = Comparator.comparing(
                SalaryMarket::getEffectiveFrom, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(SalaryMarket::getId, Comparator.reverseOrder());
        sorted.sort(byFresh);

        for (SalaryMarket layer : List.of(
                first(sorted, c -> same(c.getCity(), city) && hitPosition(c, position)),
                first(sorted, c -> same(c.getCity(), NATIONWIDE) && hitPosition(c, position)),
                first(sorted, c -> same(c.getCity(), city) && GENERIC.equals(c.getPositionKey())),
                first(sorted, c -> same(c.getCity(), NATIONWIDE) && GENERIC.equals(c.getPositionKey())))) {
            if (layer != null) return layer;
        }
        return null;
    }

    private SalaryMarket first(List<SalaryMarket> rows, java.util.function.Predicate<SalaryMarket> p) {
        return rows.stream().filter(p).findFirst().orElse(null);
    }

    private boolean same(String a, String b) {
        return normCity(a).equals(normCity(b));
    }

    /** 兼容「北京」与「北京市」两种写法 */
    private String normCity(String s) {
        if (s == null) return "";
        String v = s.trim();
        return v.endsWith("市") || v.endsWith("省") ? v.substring(0, v.length() - 1) : v;
    }

    /** 城市归并为基准档位：京津冀→北京 / 长三角→上海 / 珠三角→深圳 / 新一线→成都，其余走全国 */
    private String groupCity(String city) {
        String c = normCity(city);
        if (c.isEmpty()) return NATIONWIDE;
        if (List.of("北京", "天津", "石家庄").contains(c)) return "北京";
        if (List.of("上海", "杭州", "南京", "苏州", "无锡", "宁波", "合肥").contains(c)) return "上海";
        if (List.of("深圳", "广州", "东莞", "佛山", "珠海", "中山").contains(c)) return "深圳";
        if (List.of("成都", "武汉", "西安", "重庆", "长沙", "郑州", "济南", "青岛").contains(c)) return "成都";
        return NATIONWIDE;
    }

    /** 岗位别名用逗号分隔；支持「员工岗位包含基准岗位」与「基准岗位包含员工岗位」双向包含 */
    private boolean hitPosition(SalaryMarket c, String position) {
        if (position.isEmpty()) return false;
        if (c.getPositionKey() != null && !c.getPositionKey().isBlank()
                && !GENERIC.equals(c.getPositionKey())) {
            String key = c.getPositionKey().trim();
            if (position.contains(key) || key.contains(position)) return true;
        }
        if (c.getPositionAlias() == null || c.getPositionAlias().isBlank()) return false;
        for (String alias : c.getPositionAlias().split("[,，]")) {
            String a = alias.trim();
            if (!a.isEmpty() && (position.contains(a) || a.contains(position))) return true;
        }
        return false;
    }

    private BigDecimal seniorityYears(Employee emp) {
        if (emp.getSeniorityYears() != null) return emp.getSeniorityYears().max(BigDecimal.ZERO);
        LocalDate from = emp.getFirstWorkDate() != null ? emp.getFirstWorkDate() : emp.getHireDate();
        if (from == null) return BigDecimal.ZERO;
        long days = java.time.temporal.ChronoUnit.DAYS.between(from, LocalDate.now());
        return BigDecimal.valueOf(Math.max(0, days) / 365.0).setScale(1, RoundingMode.HALF_UP);
    }

    /** 工龄系数：<1 年 0.90 / 1-3 年 1.00 / 3-5 年 1.10 / 5-10 年 1.20 / 10 年以上 1.30 */
    private BigDecimal seniorityFactor(BigDecimal years) {
        double y = years == null ? 0 : years.doubleValue();
        if (y < 1) return new BigDecimal("0.90");
        if (y < 3) return BigDecimal.ONE;
        if (y < 5) return new BigDecimal("1.10");
        if (y < 10) return new BigDecimal("1.20");
        return new BigDecimal("1.30");
    }

    private BigDecimal roundHundred(BigDecimal v) {
        return v.divide(HUNDRED, 0, RoundingMode.HALF_UP).multiply(HUNDRED);
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private void putAmounts(Map<String, Object> vo, BigDecimal base, BigDecimal position,
                            BigDecimal allowance, BigDecimal performance, BigDecimal seniority) {
        vo.put("baseSalary", base);
        vo.put("positionSalary", position);
        vo.put("allowance", allowance);
        vo.put("performanceSalary", performance);
        vo.put("senioritySalary", seniority);
    }
}
