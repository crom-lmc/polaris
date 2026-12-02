package com.laimengchao.sso.service.module.service.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.SatisfactionSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceSatisfaction;

/** 服务台满意度评价。 */
public interface ServiceSatisfactionService {

    PageResult<ServiceSatisfaction> list(String keyword, long current, long size);

    ServiceSatisfaction create(SatisfactionSaveRequest request);
}
