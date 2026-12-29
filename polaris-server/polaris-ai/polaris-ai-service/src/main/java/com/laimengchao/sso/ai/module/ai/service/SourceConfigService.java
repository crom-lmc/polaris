package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiSourceConfig;

import java.time.LocalDateTime;
import java.util.List;

/** 知识源配置与同步水位维护。 */
public interface SourceConfigService {

    List<AiSourceConfig> listAll();

    List<AiResponses.SourceVO> list();

    AiResponses.PageResult<AiResponses.SourceVO> page(String keyword, long page, long size);

    AiSourceConfig require(String sourceKey);

    AiResponses.SourceVO toggle(String sourceKey, boolean enabled);

    void updateStats(String sourceKey, int chunkCount, LocalDateTime syncTime, String cursor);

    /** 按同步结果与启停开关回写知识源展示状态，使管理端能直接看到同步失败。 */
    void markSyncResult(String sourceKey, boolean success);
}
