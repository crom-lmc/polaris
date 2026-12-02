package com.laimengchao.sso.service.module.service.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 工单流转日志：接单、处理、关闭、转办等动作留痕。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("svc_ticket_log")
public class ServiceTicketLog extends BaseEntity {

    private Long ticketId;
    private String action;
    private String operatorName;
    private String note;
    private String orgCode;
}
