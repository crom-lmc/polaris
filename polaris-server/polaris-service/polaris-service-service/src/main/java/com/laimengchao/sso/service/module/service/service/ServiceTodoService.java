package com.laimengchao.sso.service.module.service.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.TodoSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceTodo;

/** 服务台统一待办。 */
public interface ServiceTodoService {

    PageResult<ServiceTodo> list(String keyword, String status, long current, long size);

    ServiceTodo create(TodoSaveRequest request);
}
