package com.laimengchao.sso.ehr.module.payroll.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.ehr.module.payroll.dto.SocialConfigRequest;
import com.laimengchao.sso.ehr.module.payroll.service.SocialConfigService;
import com.laimengchao.sso.ehr.security.Permit;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 社保配置：城市必填、部门可选；社保扣款与个税累计计算的数据源。 */
@RestController
@RequestMapping("/api/ehr/payroll/social-configs")
@RequiredArgsConstructor
public class SocialConfigController {

    private final SocialConfigService service;

    @GetMapping
    @Permit({PermissionCodes.PAYROLL_MENU, PermissionCodes.PAYROLL_SOCIAL_MANAGE})
    public R<R.Page<Map<String, Object>>> page(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return R.ok(service.page(city, status, keyword, page, Math.min(size, 200)));
    }

    /** 按员工参保城市+部门预览命中配置与自动扣款，核算单展示用 */
    @GetMapping("/by-employee/{employeeId}")
    @Permit({PermissionCodes.PAYROLL_MENU, PermissionCodes.PAYROLL_CREATE, PermissionCodes.PAYROLL_EDIT})
    public R<Map<String, Object>> byEmployee(@PathVariable Long employeeId) {
        var c = service.resolve(employeeId);
        if (c == null) return R.ok(Map.of("matched", false, "social", 0, "detail", ""));
        return R.ok(Map.of("matched", true, "city", c.getCity(), "orgCode", c.getOrgCode() == null ? "" : c.getOrgCode(),
                "base", c.getBase(), "social", service.socialAmount(c), "detail", service.socialDetail(c),
                "bases", Map.of(
                        "pension", socialBase(c, c.getPensionBase()), "medical", socialBase(c, c.getMedicalBase()),
                        "unemployment", socialBase(c, c.getUnemploymentBase()), "injury", socialBase(c, c.getInjuryBase()),
                        "maternity", socialBase(c, c.getMaternityBase()), "housing", socialBase(c, c.getHousingBase()))));
    }

    private static java.math.BigDecimal socialBase(
            com.laimengchao.sso.ehr.module.payroll.entity.SocialConfig c, java.math.BigDecimal specific) {
        return specific != null ? specific : (c.getBase() == null ? java.math.BigDecimal.ZERO : c.getBase());
    }

    @PostMapping
    @Permit(PermissionCodes.PAYROLL_SOCIAL_MANAGE)
    public R<Map<String, Object>> save(@Valid @RequestBody SocialConfigRequest req) {
        return R.ok(service.save(req));
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.PAYROLL_SOCIAL_MANAGE)
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.ok();
    }

    /** 启用/停用配置（城市基础配置用此停用，不允许删除） */
    @PutMapping("/{id}/status")
    @Permit(PermissionCodes.PAYROLL_SOCIAL_MANAGE)
    public R<Map<String, Object>> updateStatus(@PathVariable Long id, @RequestParam String status) {
        return R.ok(service.updateStatus(id, status));
    }
}
