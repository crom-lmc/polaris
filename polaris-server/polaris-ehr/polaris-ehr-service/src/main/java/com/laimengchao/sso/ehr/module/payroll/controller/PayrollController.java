package com.laimengchao.sso.ehr.module.payroll.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.ehr.module.payroll.dto.PayrollSaveRequest;
import com.laimengchao.sso.ehr.module.payroll.dto.SalaryArchiveRequest;
import com.laimengchao.sso.ehr.module.payroll.service.PayrollService;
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

/** 发薪管理：薪资档案 + 薪资核算单；员工自助接口强制按本人过滤（见 Service）。 */
@RestController
@RequestMapping("/api/ehr/payroll")
@RequiredArgsConstructor
public class PayrollController {

    private final PayrollService service;

    /* ---------- 薪资档案 ---------- */
    @GetMapping("/archives")
    @Permit({PermissionCodes.PAYROLL_MENU, PermissionCodes.PAYROLL_ARCHIVE_MANAGE})
    public R<R.Page<Map<String, Object>>> pageArchives(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return R.ok(service.pageArchives(keyword, page, Math.min(size, 200)));
    }

    @GetMapping("/archives/options")
    @Permit({PermissionCodes.PAYROLL_MENU, PermissionCodes.PAYROLL_CREATE, PermissionCodes.PAYROLL_EDIT})
    public R<java.util.List<Map<String, Object>>> listArchives() {
        return R.ok(service.listArchives());
    }

    @PostMapping("/archives")
    @Permit(PermissionCodes.PAYROLL_ARCHIVE_MANAGE)
    public R<Map<String, Object>> saveArchive(@Valid @RequestBody SalaryArchiveRequest req) {
        return R.ok(service.saveArchive(req));
    }

    @DeleteMapping("/archives/{id}")
    @Permit(PermissionCodes.PAYROLL_ARCHIVE_MANAGE)
    public R<Void> deleteArchive(@PathVariable Long id) {
        service.deleteArchive(id);
        return R.ok();
    }

    /* ---------- 薪资核算单 ---------- */
    @GetMapping
    @Permit(PermissionCodes.PAYROLL_MENU)
    public R<R.Page<Map<String, Object>>> page(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return R.ok(service.page(period, status, keyword, page, Math.min(size, 200)));
    }

    @GetMapping("/{id}")
    @Permit(PermissionCodes.PAYROLL_MENU)
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.ok(service.detail(id));
    }

    @PostMapping
    @Permit(PermissionCodes.PAYROLL_CREATE)
    public R<Map<String, Object>> save(@Valid @RequestBody PayrollSaveRequest req) {
        return R.ok(service.save(req));
    }

    @PostMapping("/{id}/submit")
    @Permit(PermissionCodes.PAYROLL_SUBMIT)
    public R<Map<String, Object>> submit(@PathVariable Long id) {
        return R.ok(service.submit(id));
    }

    @PostMapping("/{id}/withdraw")
    @Permit(PermissionCodes.PAYROLL_WITHDRAW)
    public R<Void> withdraw(@PathVariable Long id) {
        service.withdraw(id);
        return R.ok();
    }

    @PostMapping("/{id}/finance-retry")
    @Permit(PermissionCodes.PAYROLL_EDIT)
    public R<Void> financeRetry(@PathVariable Long id) {
        service.financeRetry(id);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.PAYROLL_DELETE)
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.ok();
    }

    /** 深链定位：按单号查 ID（审批待办/财务跳转用） */
    @GetMapping("/by-no")
    @Permit({PermissionCodes.PAYROLL_MENU, PermissionCodes.PAYROLL_SELF_MENU, PermissionCodes.PAYROLL_PAYMENT_MENU})
    public R<Map<String, Object>> byNo(@RequestParam String no) {
        Long id = service.findIdByNo(no);
        return R.ok(Map.of("id", id == null ? "" : String.valueOf(id)));
    }

    /* ---------- 员工自助：仅本人 ---------- */
    @GetMapping("/self")
    @Permit(PermissionCodes.PAYROLL_SELF_MENU)
    public R<R.Page<Map<String, Object>>> selfPage(
            @RequestParam(required = false) String period,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return R.ok(service.selfPage(period, page, Math.min(size, 200)));
    }

    @GetMapping("/self/{id}")
    @Permit(PermissionCodes.PAYROLL_SELF_MENU)
    public R<Map<String, Object>> selfDetail(@PathVariable Long id) {
        return R.ok(service.selfDetail(id));
    }
}
