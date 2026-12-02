package com.laimengchao.sso.account.dto.request;

import lombok.Data;

import java.util.List;

/** 审批中心批量通过/驳回请求。 */
@Data
public class ApprovalBatchRequest {

    private List<Object> taskIds;

    private Boolean pass;

    private String note;
}
