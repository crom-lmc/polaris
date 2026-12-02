package com.laimengchao.sso.service.module.service.controller;

import com.laimengchao.sso.service.module.service.dto.ServiceResponses;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.TodoSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceTodo;
import com.laimengchao.sso.service.module.service.service.ServiceTodoService;
import com.laimengchao.sso.service.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 服务台统一待办接口。 */
@RestController
@RequiredArgsConstructor
public class ServiceTodoController {

    private final ServiceTodoService service;

    @GetMapping("/api/service/todos")
    @Permit(PermissionCodes.SERVICE_TODO_LIST)
    public R<PageResult<ServiceResponses.TodoResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(ServiceResponses.page(service.list(keyword, status, current, size), ServiceResponses.TodoResponse::from));
    }

    @PostMapping("/api/service/todos")
    @Permit(PermissionCodes.SERVICE_TODO_LIST)
    public R<ServiceResponses.TodoResponse> create(@RequestBody TodoSaveRequest request) {
        return R.ok(ServiceResponses.TodoResponse.from(service.create(request)));
    }
}
