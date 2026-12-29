package com.laimengchao.sso.ai.module.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiModelConfig;
import com.laimengchao.sso.ai.module.ai.entity.AiSourceConfig;
import com.laimengchao.sso.ai.module.ai.entity.AiSyncLog;
import com.laimengchao.sso.ai.module.ai.entity.AiUsageLog;
import com.laimengchao.sso.ai.module.ai.mapper.AiSourceConfigMapper;
import com.laimengchao.sso.ai.module.ai.mapper.AiSyncLogMapper;
import com.laimengchao.sso.ai.module.ai.mapper.AiUsageLogMapper;
import com.laimengchao.sso.ai.module.ai.service.ModelConfigService;
import com.laimengchao.sso.ai.module.ai.service.UsageLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/** 使用记录实现：真分页 + 关键词下推 SQL；限流与预算按真实日志统计。 */
@Service
@RequiredArgsConstructor
public class UsageLogServiceImpl implements UsageLogService {

    private static final int RATE_PER_MINUTE = 20;
    private static final int RATE_PER_DAY = 200;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final AiUsageLogMapper usageMapper;
    private final AiSourceConfigMapper sourceMapper;
    private final AiSyncLogMapper syncLogMapper;
    private final ModelConfigService modelConfigService;

    @Value("${ai.monthly-budget:50}")
    private BigDecimal monthlyBudget;

    @Value("${ai.enabled:true}")
    private boolean aiEnabled;

    @Override
    public void record(AiUsageLog log) {
        usageMapper.insert(log);
    }

    @Override
    public AiResponses.PageResult<AiResponses.UsageVO> page(String keyword, long page, long size) {
        Page<AiUsageLog> p = new Page<>(Math.max(1, page), Math.min(200, Math.max(1, size)));
        LambdaQueryWrapper<AiUsageLog> w = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            w.and(q -> q.like(AiUsageLog::getUsername, kw)
                    .or().like(AiUsageLog::getQuestion, kw)
                    .or().like(AiUsageLog::getState, kw)
                    .or().like(AiUsageLog::getModelKey, kw));
        }
        w.orderByDesc(AiUsageLog::getCreatedAt);
        Page<AiUsageLog> result = usageMapper.selectPage(p, w);
        List<AiResponses.UsageVO> rows = result.getRecords().stream().map(u ->
                AiResponses.UsageVO.builder()
                        .id(u.getId() == null ? null : String.valueOf(u.getId()))
                        .account(u.getUsername())
                        .org(u.getOrgCode())
                        .model(u.getModelKey())
                        .question(u.getQuestion())
                        .sources(u.getSources())
                        .tokens((u.getInputTokens() == null ? 0 : u.getInputTokens())
                                + (u.getOutputTokens() == null ? 0 : u.getOutputTokens()))
                        .cost(u.getCost())
                        .state(u.getState())
                        .time(u.getCreatedAt() == null ? "" : u.getCreatedAt().format(TIME_FMT))
                        .build()).collect(Collectors.toList());
        return AiResponses.PageResult.<AiResponses.UsageVO>builder()
                .records(rows).total(result.getTotal()).page(result.getCurrent()).size(result.getSize()).build();
    }

    @Override
    public AiResponses.OverviewVO overview() {
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        List<AiSourceConfig> sources = sourceMapper.selectList(null);
        List<AiModelConfig> models = modelConfigService.listAll();
        int totalChunks = sources.stream().mapToInt(s -> s.getChunkCount() == null ? 0 : s.getChunkCount()).sum();
        int sourcesEnabled = (int) sources.stream().filter(s -> Boolean.TRUE.equals(s.getEnabled())).count();
        LocalDateTime lastSync = sources.stream().map(AiSourceConfig::getLastSyncAt)
                .filter(java.util.Objects::nonNull).max(LocalDateTime::compareTo).orElse(null);

        List<AiUsageLog> monthLogs = usageMapper.selectList(new LambdaQueryWrapper<AiUsageLog>()
                .ge(AiUsageLog::getCreatedAt, monthStart));
        int noPermission = (int) monthLogs.stream().filter(u -> "无权限命中".equals(u.getState())).count();
        BigDecimal cost = monthLogs.stream().map(u -> u.getCost() == null ? BigDecimal.ZERO : u.getCost())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int syncFailed = Math.toIntExact(syncLogMapper.selectCount(new LambdaQueryWrapper<AiSyncLog>()
                .eq(AiSyncLog::getStatus, "FAILED")
                .ge(AiSyncLog::getStartedAt, monthStart)));
        return AiResponses.OverviewVO.builder()
                .totalChunks(totalChunks)
                .sourcesEnabled(sourcesEnabled)
                .sourcesTotal(sources.size())
                .monthQuestions(monthLogs.size())
                .noPermissionCount(noPermission)
                .monthCost(cost.setScale(2, java.math.RoundingMode.HALF_UP))
                .syncFailed(syncFailed)
                .lastSyncAt(lastSync == null ? "" : lastSync.format(DateTimeFormatter.ofPattern("MM-dd HH:mm")))
                .modelEnabled((int) models.stream().filter(m -> Boolean.TRUE.equals(m.getEnabled())).count())
                .modelTotal(models.size())
                .models(modelConfigService.list())
                .aiEnabled(aiEnabled)
                .build();
    }

    @Override
    public boolean rateLimited(String accountId) {
        if (accountId == null || accountId.isBlank()) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        long lastMinute = usageMapper.selectCount(new LambdaQueryWrapper<AiUsageLog>()
                .eq(AiUsageLog::getAccountId, accountId)
                .ge(AiUsageLog::getCreatedAt, now.minusMinutes(1)));
        if (lastMinute >= RATE_PER_MINUTE) {
            return true;
        }
        long today = usageMapper.selectCount(new LambdaQueryWrapper<AiUsageLog>()
                .eq(AiUsageLog::getAccountId, accountId)
                .ge(AiUsageLog::getCreatedAt, LocalDateTime.of(LocalDate.now(), LocalTime.MIN)));
        return today >= RATE_PER_DAY;
    }

    @Override
    public boolean budgetExceeded() {
        if (monthlyBudget == null || monthlyBudget.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        List<AiUsageLog> logs = usageMapper.selectList(new LambdaQueryWrapper<AiUsageLog>()
                .ge(AiUsageLog::getCreatedAt, monthStart)
                .select(AiUsageLog::getCost));
        BigDecimal total = logs.stream().map(u -> u.getCost() == null ? BigDecimal.ZERO : u.getCost())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return total.compareTo(monthlyBudget) >= 0;
    }
}
