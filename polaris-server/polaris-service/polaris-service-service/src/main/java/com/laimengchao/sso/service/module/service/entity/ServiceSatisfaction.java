package com.laimengchao.sso.service.module.service.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 满意度评价（二期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("svc_satisfaction")
public class ServiceSatisfaction extends BaseEntity {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long ticketId;  // 工单ID，雪花ID下发字符串

    /** 工单号：前端列表展示用，由 Service 按 ticketId 反查填充，不落库。 */
    @TableField(exist = false)
    private String ticketNo;

    /** 处理坐席：前端评价明细展示用，由 Service 按 ticketId 反查填充，不落库。 */
    @TableField(exist = false)
    private String handlerName;

    private Integer score;  // 1-5

    private String comment;

    /** 满意度标签，英文逗号分隔（来源 settings 字典 service.satisfaction_tag）。 */
    private String tags;

    private String raterName;

    private String orgCode;
}
