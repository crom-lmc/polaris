package com.laimengchao.sso.settings.module.approval.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

/** 审批条件表达式校验请求。vars 用 JSON 树承载动态变量，避免 Controller 收 Map。 */
@Data
public class ConditionValidateRequest {

    private String expr;
    private JsonNode vars;
}
