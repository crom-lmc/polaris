package com.laimengchao.sso.service.module.service.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.AssignmentRuleSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceAssignmentRule;

import java.util.List;

/** 服务台分派规则。 */
public interface ServiceAssignmentRuleService {

    PageResult<ServiceAssignmentRule> list(String keyword, String status, long current, long size);

    ServiceAssignmentRule create(AssignmentRuleSaveRequest request);

    ServiceAssignmentRule update(String id, AssignmentRuleSaveRequest request);

    void delete(String id);

    /** 按事项类型与申请人部门匹配启用规则，返回指定处理人；无规则返回空串。 */
    String resolveHandler(String itemCode, String category, String deptName);

    /**
     * 自动派单候选：按事项/分类/部门匹配全部启用规则，返回每个候选处理人及其规则优先级。
     * <p>
     * 与 {@link #resolveHandler} 的区别：该方法用于工单进入待受理时的系统自动派单，
     * 组织归属按「规则 org_code 是工单 org_code 的前缀」判断，不依赖登录上下文，
     * 因此审批回调（无 AccountContext）场景同样可用；不去重、不排序，由调用方结合当前负载择一人。
     *
     * @param ticketOrgCode 工单所属组织编码，用于匹配规则的组织归属；为空时只接受未配置组织的规则
     */
    List<Candidate> resolveCandidates(String itemCode, String category, String deptName, String ticketOrgCode);

    /** 自动派单候选：处理人姓名 + 命中规则的优先级（数值越大越优先）。 */
    record Candidate(String handlerName, int priority) {
    }
}
