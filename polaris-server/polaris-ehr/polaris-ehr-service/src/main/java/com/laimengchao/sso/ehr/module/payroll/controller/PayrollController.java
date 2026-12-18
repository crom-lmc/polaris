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

import java.util.List;
import java.util.Map;

/** 薪资管理：薪资档案 + 薪资核算单 + 社保配置；员工自助接口强制按本人过滤（见 Service）。 */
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

    /** 入职/人员编辑回填薪资组成：HR 有 employee:edit 即可读，不必额外开薪资档案菜单 */
    @GetMapping("/archives/by-employee/{employeeId}")
    @Permit({PermissionCodes.EMPLOYEE_EDIT, PermissionCodes.PAYROLL_ARCHIVE_MANAGE})
    public R<Map<String, Object>> archiveByEmployee(@PathVariable Long employeeId) {
        return R.ok(service.archiveByEmployee(employeeId));
    }

    /** 查看薪资档案五项收入明文：需敏感字段权限或薪资查看权限，后端留 PLAIN 审计 */
    @GetMapping("/archives/{id}/sensitive")
    @Permit({PermissionCodes.PAYROLL_SALARY_VIEW, PermissionCodes.EMPLOYEE_SENSITIVE_VIEW})
    public R<Map<String, Object>> sensitiveArchive(@PathVariable Long id) {
        return R.ok(service.sensitiveArchive(id));
    }

    /** 新增薪资档案时从员工银行卡档案带出工资卡，可修改 */
    @GetMapping("/archives/bank-of-employee/{employeeId}")
    @Permit({PermissionCodes.EMPLOYEE_EDIT, PermissionCodes.PAYROLL_ARCHIVE_MANAGE})
    public R<Map<String, Object>> employeeBankForArchive(@PathVariable Long employeeId) {
        return R.ok(service.employeeBankForArchive(employeeId));
    }

    @PostMapping("/archives")
    @Permit(PermissionCodes.PAYROLL_ARCHIVE_MANAGE)
    public R<Map<String, Object>> saveArchive(@Valid @RequestBody SalaryArchiveRequest req) {
        return R.ok(service.saveArchive(req));
    }

    /** 发起薪资档案变更：写入待生效快照并走审批，通过后覆盖原档案 */
    @PostMapping("/archives/{id}/change")
    @Permit(PermissionCodes.PAYROLL_ARCHIVE_MANAGE)
    public R<Map<String, Object>> changeArchive(@PathVariable Long id, @Valid @RequestBody SalaryArchiveRequest req) {
        return R.ok(service.changeArchive(id, req));
    }

    /** 提交薪资档案审批：部门主管 → HR 负责人两级 */
    @PostMapping("/archives/{id}/submit")
    @Permit(PermissionCodes.PAYROLL_SUBMIT)
    public R<Map<String, Object>> submitArchive(@PathVariable Long id) {
        return R.ok(service.submitArchive(id));
    }

    @PostMapping("/archives/{id}/withdraw")
    @Permit(PermissionCodes.PAYROLL_WITHDRAW)
    public R<Void> withdrawArchive(@PathVariable Long id) {
        service.withdrawArchive(id);
        return R.ok();
    }

    /** 反查薪资档案审批实例号（不限状态），供「查看审批」 */
    @GetMapping("/archives/{id}/approval-instance")
    @Permit({PermissionCodes.PAYROLL_MENU, PermissionCodes.PAYROLL_ARCHIVE_MANAGE})
    public R<String> archiveApprovalInstance(@PathVariable Long id) {
        return R.ok(service.archiveApprovalInstance(id));
    }

    /* ---------- 薪资核算单 ---------- */
    /** 新建核算单时按月度考勤预填明细草稿（只读不落库）：五项固定工资+考勤快照+缺勤扣款 */
    @GetMapping("/attendance-draft")
    @Permit(PermissionCodes.PAYROLL_CREATE)
    public R<Map<String, Object>> attendanceDraft(@RequestParam String period) {
        return R.ok(service.attendanceDraft(period));
    }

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

    /** 已生成核算单的月份：薪资异动归属月份选择器禁用这些月份 */
    @GetMapping("/used-periods")
    @Permit(PermissionCodes.PAYROLL_MENU)
    public R<List<String>> usedPeriods() {
        return R.ok(service.usedPeriods());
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
            @RequestParam(required = false) String year,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return R.ok(service.selfPage(period, year, keyword, page, Math.min(size, 200)));
    }

    /** 员工可见工资条年份（倒序），App 年份选择器数据源 */
    @GetMapping("/self/years")
    @Permit(PermissionCodes.PAYROLL_SELF_MENU)
    public R<List<String>> selfYears() {
        return R.ok(service.selfYears());
    }

    @GetMapping("/self/{id}")
    @Permit(PermissionCodes.PAYROLL_SELF_MENU)
    public R<Map<String, Object>> selfDetail(@PathVariable Long id) {
        return R.ok(service.selfDetail(id));
    }

    /** 员工确认本人薪资：仅本人明细可确认，确认后关闭对应待办 */
    @PostMapping("/self/{id}/confirm")
    @Permit(PermissionCodes.PAYROLL_SELF_CONFIRM)
    public R<Map<String, Object>> selfConfirm(@PathVariable Long id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        String remark = body == null || body.get("remark") == null ? "" : String.valueOf(body.get("remark"));
        return R.ok(service.selfConfirm(id, remark));
    }
}
