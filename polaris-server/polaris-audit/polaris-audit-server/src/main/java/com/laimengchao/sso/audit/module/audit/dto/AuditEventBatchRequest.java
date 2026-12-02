package com.laimengchao.sso.audit.module.audit.dto;

import com.laimengchao.sso.audit.client.dto.AuditEventRequest;

import java.util.ArrayList;

/** 审计事件批量上报请求：JSON 仍为事件数组。 */
public class AuditEventBatchRequest extends ArrayList<AuditEventRequest> {
    private static final long serialVersionUID = 1L;
}
