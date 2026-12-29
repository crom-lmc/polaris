package com.laimengchao.sso.ai.module.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.ai.common.AiErrorCode;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiSourceConfig;
import com.laimengchao.sso.ai.module.ai.mapper.AiSourceConfigMapper;
import com.laimengchao.sso.ai.module.ai.service.SourceConfigService;
import com.laimengchao.sso.common.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** 知识源配置实现。 */
@Service
@RequiredArgsConstructor
public class SourceConfigServiceImpl implements SourceConfigService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AiSourceConfigMapper sourceMapper;

    @Override
    public List<AiSourceConfig> listAll() {
        return sourceMapper.selectList(new LambdaQueryWrapper<AiSourceConfig>()
                .orderByAsc(AiSourceConfig::getId));
    }

    @Override
    public List<AiResponses.SourceVO> list() {
        List<AiResponses.SourceVO> out = new ArrayList<>();
        for (AiSourceConfig s : listAll()) {
            out.add(toVO(s));
        }
        return out;
    }

    @Override
    public AiResponses.PageResult<AiResponses.SourceVO> page(String keyword, long page, long size) {
        Page<AiSourceConfig> p = new Page<>(Math.max(1, page), Math.min(200, Math.max(1, size)));
        LambdaQueryWrapper<AiSourceConfig> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.and(q -> q.like(AiSourceConfig::getName, kw).or().like(AiSourceConfig::getOrigin, kw)
                    .or().like(AiSourceConfig::getNote, kw));
        }
        w.orderByAsc(AiSourceConfig::getId);
        Page<AiSourceConfig> result = sourceMapper.selectPage(p, w);
        return AiResponses.PageResult.<AiResponses.SourceVO>builder()
                .records(result.getRecords().stream().map(this::toVO).toList())
                .total(result.getTotal()).page(result.getCurrent()).size(result.getSize()).build();
    }

    @Override
    public AiSourceConfig require(String sourceKey) {
        AiSourceConfig s = sourceMapper.selectOne(new LambdaQueryWrapper<AiSourceConfig>()
                .eq(AiSourceConfig::getSourceKey, sourceKey));
        if (s == null) {
            throw new BizException(AiErrorCode.SOURCE_NOT_FOUND);
        }
        return s;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponses.SourceVO toggle(String sourceKey, boolean enabled) {
        AiSourceConfig s = require(sourceKey);
        s.setEnabled(enabled);
        s.setState(stateOf(s.getSourceKey(), enabled, true));
        sourceMapper.updateById(s);
        return toVO(s);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStats(String sourceKey, int chunkCount, LocalDateTime syncTime, String cursor) {
        AiSourceConfig s = require(sourceKey);
        s.setChunkCount(chunkCount);
        s.setLastSyncAt(syncTime);
        if (cursor != null) {
            s.setLastCursor(cursor);
        }
        sourceMapper.updateById(s);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markSyncResult(String sourceKey, boolean success) {
        AiSourceConfig s = require(sourceKey);
        s.setState(stateOf(s.getSourceKey(), Boolean.TRUE.equals(s.getEnabled()), success));
        sourceMapper.updateById(s);
    }

    /** 状态收敛：停用优先，其次同步异常，正常时保留业务库摘要「只读」语义。 */
    private static String stateOf(String sourceKey, boolean enabled, boolean success) {
        if (!enabled) {
            return "已停用";
        }
        if (!success) {
            return "同步异常";
        }
        return "summary".equals(sourceKey) ? "只读" : "已启用";
    }

    private AiResponses.SourceVO toVO(AiSourceConfig s) {
        return AiResponses.SourceVO.builder()
                .id(s.getId() == null ? null : String.valueOf(s.getId()))
                .sourceKey(s.getSourceKey())
                .name(s.getName())
                .origin(s.getOrigin())
                .freq(s.getFreq())
                .cron(s.getCron())
                .chunkCount(s.getChunkCount())
                .lastSyncAt(s.getLastSyncAt() == null ? null : s.getLastSyncAt().format(TIME_FMT))
                .enabled(s.getEnabled())
                .state(s.getState())
                .note(s.getNote())
                .build();
    }
}
