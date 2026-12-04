package com.laimengchao.sso.service.module.service.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.FaqSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceFaq;

/** 服务台 FAQ。 */
public interface ServiceFaqService {

    PageResult<ServiceFaq> list(String keyword, Integer featured, long current, long size);

    ServiceFaq create(FaqSaveRequest request);

    ServiceFaq update(String id, FaqSaveRequest request);

    /** 「有帮助」反馈：独立自增，避免前端用 PUT 全量覆盖导致并发互相冲掉。 */
    void help(String id);

    void delete(String id);
}
