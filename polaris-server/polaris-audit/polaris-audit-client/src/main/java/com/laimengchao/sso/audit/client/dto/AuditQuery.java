package com.laimengchao.sso.audit.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 审计事件查询（服务间）：请求与分页结果，形状对齐管理端 API。 */
public final class AuditQuery {

    private AuditQuery() {}

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Request {
        private Integer page = 1;
        private Integer size = 10;
        private String app;
        private String eventCategory;
        private String action;
        private String operator;
        private String result;
        private String startDate;
        private String endDate;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ResultResponse {
        private List<Event> records = new ArrayList<>();
        private long total;
        private long page;
        private long size;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Event {
        private String id;
        private String app;
        private String eventCategory;
        private String action;
        private String requestPath;
        private String operatorName;
        private String targetType;
        private String targetId;
        private String detail;
        private String result;
        private String createdAt;
    }
}
