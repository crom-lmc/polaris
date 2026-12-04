package com.laimengchao.sso.service.module.service.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** FAQ 知识（三期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("svc_faq")
public class ServiceFaq extends BaseEntity {

    private String question;

    private String answer;

    private String itemCode;

    private Integer helpCount;

    /** 1=常见问题（默认展示），0=长尾问题（仅搜索可见）。 */
    private Integer featured;

    private Integer enabled;

    private String orgCode;
}
