package com.laimengchao.sso.ehr.module.payroll.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.ehr.module.payroll.dto.SalaryChangeRequest;
import com.laimengchao.sso.ehr.module.payroll.service.SalaryChangeService;
import com.laimengchao.sso.ehr.security.Permit;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 薪资异动：HR 录入奖金/奖项/上月多发少发，按核算月份并入薪资单。 */
@RestController
@RequestMapping("/api/ehr/payroll/changes")
@RequiredArgsConstructor
public class SalaryChangeController {

    private final SalaryChangeService service;

    @GetMapping
    @Permit({PermissionCodes.PAYROLL_MENU, PermissionCodes.PAYROLL_CHANGE_MANAGE})
    public R<R.Page<Map<String, Object>>> page(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return R.ok(service.page(period, status, keyword, page, Math.min(size, 200)));
    }

    /** 核算单「带入薪资异动」用：仅 ACTIVE */
    @GetMapping("/active")
    @Permit({PermissionCodes.PAYROLL_MENU, PermissionCodes.PAYROLL_CREATE, PermissionCodes.PAYROLL_EDIT})
    public R<java.util.List<Map<String, Object>>> active(@RequestParam(required = false) String period) {
        return R.ok(service.listActive(period));
    }

    @PostMapping
    @Permit(PermissionCodes.PAYROLL_CHANGE_MANAGE)
    public R<Map<String, Object>> save(@Valid @RequestBody SalaryChangeRequest req) {
        return R.ok(service.save(req));
    }

    /** 提交审批：草稿/驳回 → 审批中（异动人主管 → HR → 财务中心） */
    @PostMapping("/{id}/submit")
    @Permit(PermissionCodes.PAYROLL_CHANGE_MANAGE)
    public R<Map<String, Object>> submit(@PathVariable Long id) {
        return R.ok(service.submit(id));
    }

    /** 撤回审批：审批中 → 驳回 */
    @PostMapping("/{id}/withdraw")
    @Permit(PermissionCodes.PAYROLL_CHANGE_MANAGE)
    public R<Void> withdraw(@PathVariable Long id) {
        service.withdraw(id);
        return R.ok();
    }

    /** 查看审批：按需反查实例号（不限状态），再打开统一审批详情抽屉 */
    @GetMapping("/{id}/approval-instance")
    @Permit({PermissionCodes.PAYROLL_MENU, PermissionCodes.PAYROLL_CHANGE_MANAGE,
            PermissionCodes.PAYROLL_APPROVAL_DETAIL})
    public R<String> approvalInstance(@PathVariable Long id) {
        return R.ok(service.approvalInstanceId(id));
    }

    @PostMapping("/{id}/void")
    @Permit(PermissionCodes.PAYROLL_CHANGE_MANAGE)
    public R<Void> voidChange(@PathVariable Long id) {
        service.voidChange(id);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.PAYROLL_CHANGE_MANAGE)
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.ok();
    }
}
