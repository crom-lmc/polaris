package com.laimengchao.sso.ehr.module.leave.dto;

import com.laimengchao.sso.ehr.module.leave.entity.AnnualLeavePolicy;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 法定年假策略新增/编辑请求。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AnnualLeavePolicyRequest extends AnnualLeavePolicy {
}
