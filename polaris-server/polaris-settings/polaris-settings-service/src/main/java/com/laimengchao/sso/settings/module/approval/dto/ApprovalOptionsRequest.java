package com.laimengchao.sso.settings.module.approval.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

/** 审批配置器统一选项查询入参。source 保留 valueSource 原始 JSON。 */
@Data
public class ApprovalOptionsRequest {

    private JsonNode source;
    private String keyword;
    private String values;
    private Integer limit;
}
