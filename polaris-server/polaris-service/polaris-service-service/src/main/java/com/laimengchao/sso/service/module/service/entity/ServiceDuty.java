package com.laimengchao.sso.service.module.service.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDate;

/** 值班排班（二期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("svc_duty")
public class ServiceDuty extends BaseEntity {

    private LocalDate dutyDate;

    private String handlerName;

    private String backupName;

    private String teamName;

    private String orgCode;
}
