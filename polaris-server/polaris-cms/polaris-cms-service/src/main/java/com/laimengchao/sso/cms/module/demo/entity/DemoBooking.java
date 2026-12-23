package com.laimengchao.sso.cms.module.demo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 推广平台演示预约 */
@Data
@TableName("cms_demo_booking")
public class DemoBooking {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 单位名称 */
    private String company;

    /** 联系人与方式 */
    private String contact;

    /** 关注场景：all/hr/finance/mobile/openapi/custom */
    private String topic;

    /** 补充说明 */
    private String note;

    /** 来源：landing */
    private String source;

    /** 0待联系 1已联系 2已关闭 */
    private Integer status;

    /** 所属组织编码（数据权限冗余字段） */
    private String orgCode;

    @TableLogic
    private Integer deleted;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
