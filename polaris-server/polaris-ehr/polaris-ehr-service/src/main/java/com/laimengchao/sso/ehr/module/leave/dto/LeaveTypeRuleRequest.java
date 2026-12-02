package com.laimengchao.sso.ehr.module.leave.dto;

import com.laimengchao.sso.ehr.module.leave.entity.LeaveTypeRule;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 请假类型规则新增/编辑请求。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LeaveTypeRuleRequest extends LeaveTypeRule {
}
