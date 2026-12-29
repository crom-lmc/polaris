package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiResponses;

/** 知识同步调度：定时/手动触发四类知识源增量切片与权限打标。 */
public interface KnowledgeSyncService {

    void sync(String sourceKey, String triggerType);

    void syncAll(String triggerType);

    AiResponses.PageResult<AiResponses.ChunkVO> chunks(String keyword, long page, long size);
}
