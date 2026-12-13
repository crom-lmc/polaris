package com.laimengchao.sso.finance.module.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 预算占用/释放幂等流水：biz_type + biz_no + op_type 唯一，防止跨服务重复回调重复扣减。 */
@Data
@TableName("fin_budget_operation")
public class FinBudgetOperation {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String bizType;

    private String bizNo;

    private String opType;

    private String dept;

    private Integer year;

    private BigDecimal amount;

    private LocalDateTime createdAt;
}
