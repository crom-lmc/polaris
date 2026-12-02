package com.laimengchao.sso.service.module.service.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.FaqSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceFaq;

/** 服务台 FAQ。 */
public interface ServiceFaqService {

    PageResult<ServiceFaq> list(String keyword, long current, long size);

    ServiceFaq create(FaqSaveRequest request);

    ServiceFaq update(String id, FaqSaveRequest request);

    void delete(String id);
}
