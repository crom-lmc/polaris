package com.laimengchao.sso.service.module.service.controller;

import com.laimengchao.sso.service.module.service.dto.ServiceResponses;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.AssignmentRuleSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceAssignmentRule;
import com.laimengchao.sso.service.module.service.service.ServiceAssignmentRuleService;
import com.laimengchao.sso.service.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 服务台分派规则接口。 */
@RestController
@RequiredArgsConstructor
public class ServiceAssignmentRuleController {

    private final ServiceAssignmentRuleService service;

    @GetMapping("/api/service/assignment-rules")
    @Permit(PermissionCodes.SERVICE_RULE_LIST)
    public R<PageResult<ServiceResponses.AssignmentRuleResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(ServiceResponses.page(service.list(keyword, status, current, size), ServiceResponses.AssignmentRuleResponse::from));
    }

    @PostMapping("/api/service/assignment-rules")
    @Permit(PermissionCodes.SERVICE_RULE_EDIT)
    public R<ServiceResponses.AssignmentRuleResponse> create(@RequestBody AssignmentRuleSaveRequest request) {
        return R.ok(ServiceResponses.AssignmentRuleResponse.from(service.create(request)));
    }

    @PutMapping("/api/service/assignment-rules/{id}")
    @Permit(PermissionCodes.SERVICE_RULE_EDIT)
    public R<ServiceResponses.AssignmentRuleResponse> update(@PathVariable("id") String id,
                                           @RequestBody AssignmentRuleSaveRequest request) {
        return R.ok(ServiceResponses.AssignmentRuleResponse.from(service.update(id, request)));
    }

    @DeleteMapping("/api/service/assignment-rules/{id}")
    @Permit(PermissionCodes.SERVICE_RULE_EDIT)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
