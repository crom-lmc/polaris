package com.laimengchao.sso.service.module.service.controller;

import com.laimengchao.sso.service.module.service.dto.ServiceResponses;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.SatisfactionSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceSatisfaction;
import com.laimengchao.sso.service.module.service.service.ServiceSatisfactionService;
import com.laimengchao.sso.service.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 服务台满意度评价接口。 */
@RestController
@RequiredArgsConstructor
public class ServiceSatisfactionController {

    private final ServiceSatisfactionService service;

    @GetMapping("/api/service/satisfactions")
    @Permit(PermissionCodes.SERVICE_SATISFACTION_LIST)
    public R<PageResult<ServiceResponses.SatisfactionResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(ServiceResponses.page(service.list(keyword, current, size), ServiceResponses.SatisfactionResponse::from));
    }

    @PostMapping("/api/service/satisfactions")
    @Permit(PermissionCodes.SERVICE_TICKET_CLOSE)
    public R<ServiceResponses.SatisfactionResponse> create(@RequestBody SatisfactionSaveRequest request) {
        return R.ok(ServiceResponses.SatisfactionResponse.from(service.create(request)));
    }
}
