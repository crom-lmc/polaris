package com.laimengchao.sso.service.module.service.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.AssignmentRuleSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceAssignmentRule;

/** 服务台分派规则。 */
public interface ServiceAssignmentRuleService {

    PageResult<ServiceAssignmentRule> list(String keyword, String status, long current, long size);

    ServiceAssignmentRule create(AssignmentRuleSaveRequest request);

    ServiceAssignmentRule update(String id, AssignmentRuleSaveRequest request);

    void delete(String id);

    /** 按事项类型与申请人部门匹配启用规则，返回指定处理人；无规则返回空串。 */
    String resolveHandler(String itemCode, String category, String deptName);
}
