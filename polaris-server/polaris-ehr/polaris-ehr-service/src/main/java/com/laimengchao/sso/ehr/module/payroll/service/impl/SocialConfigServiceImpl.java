package com.laimengchao.sso.ehr.module.payroll.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.ehr.module.payroll.dto.SocialConfigRequest;
import com.laimengchao.sso.ehr.module.payroll.entity.SocialConfig;
import com.laimengchao.sso.ehr.module.payroll.mapper.SocialConfigMapper;
import com.laimengchao.sso.ehr.module.payroll.service.SocialConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 社保配置实现。城市必填；部门可选，匹配时精确部门优先、城市通用兜底。 */
@Service
@RequiredArgsConstructor
public class SocialConfigServiceImpl implements SocialConfigService {

    private static final String S_ACTIVE = "ACTIVE";

    private final SocialConfigMapper mapper;
    private final EmployeeMapper employeeMapper;

    @Override
    public R.Page<Map<String, Object>> page(String city, String status, String keyword, int page, int size) {
        LambdaQueryWrapper<SocialConfig> w = new LambdaQueryWrapper<>();
        if (city != null && !city.isBlank()) w.like(SocialConfig::getCity, city.trim());
        if (status != null && !status.isBlank()) w.eq(SocialConfig::getStatus, status.trim());
        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.trim();
            w.and(x -> x.like(SocialConfig::getCity, k).or().like(SocialConfig::getOrgCode, k)
                    .or().like(SocialConfig::getOrgName, k));
        }
        w.orderByAsc(SocialConfig::getCity).orderByDesc(SocialConfig::getId);
        Page<SocialConfig> ip = mapper.selectPage(new Page<>(page, size), w);
        List<Map<String, Object>> rows = ip.getRecords().stream().map(this::vo).collect(Collectors.toList());
        return R.Page.of(rows, ip.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> save(SocialConfigRequest req) {
        String city = req.getCity() == null ? "" : req.getCity().trim();
        if (city.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "参保城市必填");
        BigDecimal base = req.getBase();
        if (base == null || base.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "社保基数必须大于等于 0");
        }
        SocialConfig c = req.getId() == null ? null : mapper.selectById(req.getId());
        // 城市基础配置（org_code 为空的城市通用配置）不允许编辑，保证兜底口径不被改动
        if (c != null && (c.getOrgCode() == null || c.getOrgCode().isBlank())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "城市基础配置不允许编辑，如需调整请新增部门级配置");
        }
        boolean create = c == null;
        if (create) c = new SocialConfig();
        c.setCity(city);
        String orgCode = req.getOrgCode() == null ? "" : req.getOrgCode().trim();
        // 全市通用必须落 NULL，才能与 isNull 匹配（空串会导致城市通用配置永远命中不了）
        c.setOrgCode(orgCode.isEmpty() ? null : orgCode);
        c.setOrgName(nvl(req.getOrgName()));
        c.setBase(base);
        c.setPensionRate(nvl(req.getPensionRate()));
        c.setMedicalRate(nvl(req.getMedicalRate()));
        c.setUnemploymentRate(nvl(req.getUnemploymentRate()));
        c.setInjuryRate(nvl(req.getInjuryRate()));
        c.setMaternityRate(nvl(req.getMaternityRate()));
        c.setHousingRate(nvl(req.getHousingRate()));
        c.setStatus(req.getStatus() == null || req.getStatus().isBlank() ? S_ACTIVE : req.getStatus().trim());
        c.setRemark(nvl(req.getRemark()));
        if (create) mapper.insert(c); else mapper.updateById(c);
        return vo(c);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SocialConfig c = mapper.selectById(id);
        if (c == null) throw new BizException(ErrorCode.NOT_FOUND, "社保配置不存在");
        // 城市基础配置（org_code 为空的城市通用配置）为内置兜底，不允许删除/编辑/停用；部门级配置可操作
        if (c.getOrgCode() == null || c.getOrgCode().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "城市基础配置不允许删除");
        }
        mapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateStatus(Long id, String status) {
        SocialConfig c = mapper.selectById(id);
        if (c == null) throw new BizException(ErrorCode.NOT_FOUND, "社保配置不存在");
        // 城市基础配置（org_code 为空）不允许停用，始终保持启用作为兜底
        if (c.getOrgCode() == null || c.getOrgCode().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "城市基础配置不允许停用");
        }
        String s = status == null ? "" : status.trim().toUpperCase();
        if (!S_ACTIVE.equals(s) && !"INACTIVE".equals(s)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态只能是 ACTIVE 或 INACTIVE");
        }
        c.setStatus(s);
        mapper.updateById(c);
        return vo(c);
    }

    @Override
    public SocialConfig resolve(Long employeeId) {
        Employee emp = employeeMapper.selectById(employeeId);
        if (emp == null) return null;
        return resolve(emp.getSocialCity(), emp.getOrgCode());
    }

    @Override
    public SocialConfig resolve(String city, String orgCode) {
        if (city == null || city.isBlank()) return null;
        // 部门精确匹配优先
        if (orgCode != null && !orgCode.isBlank()) {
            List<SocialConfig> byDept = mapper.selectList(new LambdaQueryWrapper<SocialConfig>()
                    .eq(SocialConfig::getStatus, S_ACTIVE)
                    .eq(SocialConfig::getCity, city.trim())
                    .eq(SocialConfig::getOrgCode, orgCode.trim())
                    .orderByDesc(SocialConfig::getId));
            if (!byDept.isEmpty()) return byDept.get(0);
        }
        // 城市通用配置兜底（org_code 为空）
        List<SocialConfig> byCity = mapper.selectList(new LambdaQueryWrapper<SocialConfig>()
                .eq(SocialConfig::getStatus, S_ACTIVE)
                .eq(SocialConfig::getCity, city.trim())
                .isNull(SocialConfig::getOrgCode)
                .orderByDesc(SocialConfig::getId));
        return byCity.isEmpty() ? null : byCity.get(0);
    }

    @Override
    public BigDecimal socialAmount(SocialConfig c) {
        if (c == null) return BigDecimal.ZERO;
        BigDecimal base = c.getBase() == null ? BigDecimal.ZERO : c.getBase();
        return base.multiply(nvl(c.getPensionRate())
                .add(nvl(c.getMedicalRate()))
                .add(nvl(c.getUnemploymentRate()))
                .add(nvl(c.getInjuryRate()))
                .add(nvl(c.getMaternityRate()))
                .add(nvl(c.getHousingRate())))
                .setScale(2, java.math.RoundingMode.HALF_UP);
    }

    @Override
    public String socialDetail(SocialConfig c) {
        if (c == null) return "";
        BigDecimal base = c.getBase() == null ? BigDecimal.ZERO : c.getBase();
        StringBuilder sb = new StringBuilder();
        appendPart(sb, "养老", base, c.getPensionRate());
        appendPart(sb, "医疗", base, c.getMedicalRate());
        appendPart(sb, "失业", base, c.getUnemploymentRate());
        appendPart(sb, "工伤", base, c.getInjuryRate());
        appendPart(sb, "生育", base, c.getMaternityRate());
        appendPart(sb, "公积金", base, c.getHousingRate());
        return sb.toString();
    }

    private static void appendPart(StringBuilder sb, String name, BigDecimal base, BigDecimal rate) {
        BigDecimal v = base.multiply(nvl(rate)).setScale(2, java.math.RoundingMode.HALF_UP);
        if (v.compareTo(BigDecimal.ZERO) == 0) return;
        if (sb.length() > 0) sb.append("+");
        sb.append(name).append(v.toPlainString());
    }

    private Map<String, Object> vo(SocialConfig c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(c.getId()));
        m.put("city", c.getCity());
        m.put("orgCode", c.getOrgCode());
        m.put("orgName", c.getOrgName());
        m.put("base", c.getBase());
        m.put("pensionRate", c.getPensionRate());
        m.put("medicalRate", c.getMedicalRate());
        m.put("unemploymentRate", c.getUnemploymentRate());
        m.put("injuryRate", c.getInjuryRate());
        m.put("maternityRate", c.getMaternityRate());
        m.put("housingRate", c.getHousingRate());
        m.put("totalRate", nvl(c.getPensionRate()).add(nvl(c.getMedicalRate()))
                .add(nvl(c.getUnemploymentRate())).add(nvl(c.getInjuryRate()))
                .add(nvl(c.getMaternityRate())).add(nvl(c.getHousingRate())));
        m.put("socialAmount", socialAmount(c));
        m.put("socialDetail", socialDetail(c));
        m.put("status", c.getStatus());
        m.put("remark", c.getRemark());
        return m;
    }

    private static BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
