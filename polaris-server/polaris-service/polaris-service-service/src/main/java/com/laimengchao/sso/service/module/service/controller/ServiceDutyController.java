package com.laimengchao.sso.service.module.service.controller;

import com.laimengchao.sso.service.module.service.dto.ServiceResponses;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.DutySaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceDuty;
import com.laimengchao.sso.service.module.service.service.ServiceDutyService;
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

/** 服务台值班排班接口。 */
@RestController
@RequiredArgsConstructor
public class ServiceDutyController {

    private final ServiceDutyService service;

    @GetMapping("/api/service/duties")
    @Permit(PermissionCodes.SERVICE_SCHEDULE_LIST)
    public R<PageResult<ServiceResponses.DutyResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(ServiceResponses.page(service.list(keyword, current, size), ServiceResponses.DutyResponse::from));
    }

    @PostMapping("/api/service/duties")
    @Permit(PermissionCodes.SERVICE_SCHEDULE_EDIT)
    public R<ServiceResponses.DutyResponse> create(@RequestBody DutySaveRequest request) {
        return R.ok(ServiceResponses.DutyResponse.from(service.create(request)));
    }

    @PutMapping("/api/service/duties/{id}")
    @Permit(PermissionCodes.SERVICE_SCHEDULE_EDIT)
    public R<ServiceResponses.DutyResponse> update(@PathVariable("id") String id, @RequestBody DutySaveRequest request) {
        return R.ok(ServiceResponses.DutyResponse.from(service.update(id, request)));
    }

    @DeleteMapping("/api/service/duties/{id}")
    @Permit(PermissionCodes.SERVICE_SCHEDULE_EDIT)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
