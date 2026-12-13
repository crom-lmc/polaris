package com.laimengchao.sso.settings.module.notice.dto;

import lombok.Data;

/** 消息中心 feed 真分页查询条件：四个筛选 + 页签 + 分页。 */
@Data
public class NoticeFeedQuery {

    /** 1 待办（站内待办 + 审批待我审批合并）/ 2 消息 */
    private Integer kind;
    private String subject;
    private String app;
    private String bizNo;
    private String applicant;
    private long current = 1;
    private long size = 10;
    private Long accountId;

    public long offset() {
        return Math.max(0, (Math.max(1, current) - 1) * Math.max(1, size));
    }
}
