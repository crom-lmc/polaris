package com.laimengchao.sso.audit.module.audit.dto;

import com.laimengchao.sso.common.logging.SystemLogEvent;

import java.util.ArrayList;

/** 系统日志批量上报请求：JSON 仍为日志事件数组。 */
public class SystemLogEventBatchRequest extends ArrayList<SystemLogEvent> {
    private static final long serialVersionUID = 1L;
}
