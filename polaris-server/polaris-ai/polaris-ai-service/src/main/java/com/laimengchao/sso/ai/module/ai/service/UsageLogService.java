package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiUsageLog;

import java.math.BigDecimal;

/** 使用记录、限流与预算控制。 */
public interface UsageLogService {

    void record(AiUsageLog log);

    AiResponses.PageResult<AiResponses.UsageVO> page(String keyword, long page, long size);

    AiResponses.OverviewVO overview();

    boolean rateLimited(String accountId);

    boolean budgetExceeded();
}
