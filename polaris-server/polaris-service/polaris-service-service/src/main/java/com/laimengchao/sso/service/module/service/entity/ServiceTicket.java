package com.laimengchao.sso.service.module.service.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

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
    private LocalDateTime expectDate;

    /** SLA 展示文本（阈值 + 响应状态），由列表/详情按配置阈值实时派生，不落库。 */
    @TableField(exist = false)
    private String slaText;

    /** SLA 是否已超时，供列表标红；不落库。 */
    @TableField(exist = false)
    private boolean slaOverdue;

    /**
     * 本工单的发起人评价摘要：列表/详情按 ticketId 反查填充，不落库。
     * 坐席没有 satisfaction:list 权限，必须靠工单接口带出自己在手工单的评价，
     * 才能在处理记录对话末尾展示；只返回本工单自己的一条，不暴露全量评价。
     */
    @TableField(exist = false)
    private ServiceSatisfaction rating;
}
