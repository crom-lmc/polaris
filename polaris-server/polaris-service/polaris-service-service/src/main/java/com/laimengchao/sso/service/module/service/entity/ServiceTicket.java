package com.laimengchao.sso.service.module.service.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/** 服务工单：服务台唯一业务主表，资产/采购只存事项 kind 与来源单号，不建资产台账。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("svc_ticket")
public class ServiceTicket extends BaseEntity {

    private String no;
    private String title;
    private String category;
    private String itemCode;
    private String itemName;
    private String kind;
    private String urgency;
    private String description;
    /** 附件 file_id（逗号分隔），本体由统一文件服务托管。 */
    private String fileIds;
    private String applicantId;
    private String applicantName;
    private String deptName;
    private String orgCode;
    private String handlerName;
    private String status;
    private String sourceNo;
    private LocalDate expectDate;
}
