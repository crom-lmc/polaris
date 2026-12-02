package com.laimengchao.sso.service.module.service.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.DutySaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceDuty;

/** 服务台值班排班。 */
public interface ServiceDutyService {

    PageResult<ServiceDuty> list(String keyword, long current, long size);

    ServiceDuty create(DutySaveRequest request);

    ServiceDuty update(String id, DutySaveRequest request);

    void delete(String id);
}
