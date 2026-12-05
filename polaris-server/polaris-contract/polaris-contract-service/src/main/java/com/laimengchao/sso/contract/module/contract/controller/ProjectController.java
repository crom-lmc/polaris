package com.laimengchao.sso.contract.module.contract.controller;

import com.laimengchao.sso.common.dto.CommonRequests.StatusChangeRequest;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.contract.module.contract.dto.ContractRequests;
import com.laimengchao.sso.contract.module.contract.service.ProjectService;
import com.laimengchao.sso.contract.security.Permit;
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


/** 项目档案：单号 PRJ-yyyyMMdd-XXXXXX，状态 DRAFT→ACTIVE→PAUSED→ACTIVE。 */
@RestController
@RequestMapping("/api/contract/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @GetMapping
    @Permit(PermissionCodes.CONTRACT_PROJECT_LIST)
    public R<?> page(@RequestParam(required = false) String code,
                     @RequestParam(required = false) String name,
                     @RequestParam(required = false) String type,
                     @RequestParam(required = false) String status,
                     @RequestParam(defaultValue = "1") int page,
                     @RequestParam(defaultValue = "20") int size) {
        return R.ok(projectService.page(code, name, type, status, page, size));
    }

    @GetMapping("/options")
    @Permit(PermissionCodes.CONTRACT_PROJECT_LIST)
    public R<?> options() {
        return R.ok(projectService.options());
    }

    /**
     * 合同表单项目选择器：分页 + 关键字下推，返回 records/total。
     * 旧 /options 全量端点保留不动（台账下拉与 internal Feign 仍在使用）。
     */
    @GetMapping("/options/page")
    @Permit(PermissionCodes.CONTRACT_PROJECT_LIST)
    public R<?> optionsPage(@RequestParam(required = false) String keyword,
                            @RequestParam(defaultValue = "1") int page,
                            @RequestParam(defaultValue = "20") int size) {
        return R.ok(projectService.optionsPage(keyword, page, size));
    }

    @GetMapping("/{id}")
    @Permit(PermissionCodes.CONTRACT_PROJECT_LIST)
    public R<?> detail(@PathVariable("id") Long id) {
        return R.ok(projectService.detail(id));
    }

    @PostMapping
    @Permit(PermissionCodes.CONTRACT_PROJECT_EDIT)
    public R<?> save(@RequestBody ContractRequests.ProjectSaveRequest req) {
        return R.ok(projectService.save(req));
    }

    @PutMapping("/{id}")
    @Permit(PermissionCodes.CONTRACT_PROJECT_EDIT)
    public R<Void> update(@PathVariable("id") Long id, @RequestBody ContractRequests.ProjectSaveRequest req) {
        projectService.update(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/status")
    @Permit(PermissionCodes.CONTRACT_PROJECT_EDIT)
    public R<Void> changeStatus(@PathVariable("id") Long id, @RequestBody StatusChangeRequest body) {
        projectService.changeStatus(id, body == null ? null : body.getStatus());
        return R.ok();
    }

    /** 提交项目审批：DRAFT→PENDING 并进审批中心，通过后由回调推进 ACTIVE */
    @PostMapping("/{id}/submit")
    @Permit(PermissionCodes.CONTRACT_PROJECT_EDIT)
    public R<Void> submit(@PathVariable("id") Long id) {
        projectService.submit(id);
        return R.ok();
    }

    /** 项目审批信息：按 bizType+bizId 反查审批实例 ID，详情由账号中心接口渲染 */
    @GetMapping("/{id}/approval")
    @Permit(PermissionCodes.CONTRACT_PROJECT_LIST)
    public R<?> approval(@PathVariable("id") Long id) {
        return R.ok(projectService.approvalInfo(id));
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.CONTRACT_PROJECT_EDIT)
    public R<Void> delete(@PathVariable("id") Long id) {
        projectService.delete(id);
        return R.ok();
    }
}
