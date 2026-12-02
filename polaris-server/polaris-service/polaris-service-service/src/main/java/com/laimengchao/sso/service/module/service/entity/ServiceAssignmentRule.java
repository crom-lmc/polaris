package com.laimengchao.sso.service.module.service.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 分派规则（二期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("svc_assignment_rule")
public class ServiceAssignmentRule extends BaseEntity {

    private String name;

    private String itemCode;  // 存量单事项编码，兼容旧规则

    private String itemCodes; // 负责事项编码，逗号分隔；空表示全部事项

    private String deptNames; // 负责部门名称，逗号分隔；空表示全部部门

    private Integer priority;

    private String handlerName;

    private String handlerOrg;

    private Integer enabled;

    private String orgCode;
}
