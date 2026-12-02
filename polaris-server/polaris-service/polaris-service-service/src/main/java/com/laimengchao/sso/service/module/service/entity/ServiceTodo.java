package com.laimengchao.sso.service.module.service.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 统一待办（三期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("svc_todo")
public class ServiceTodo extends BaseEntity {

    private String no;

    private String title;

    private String source;  // service/asset/contract/finance

    private String sourceNo;

    private String status;  // WAITING/DONE

    private String orgCode;
}
