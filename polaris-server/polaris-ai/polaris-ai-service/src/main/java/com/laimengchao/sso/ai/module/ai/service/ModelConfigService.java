package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiModelConfig;

import java.util.List;

/** 模型注册、路由与连通性测试。 */
public interface ModelConfigService {

    List<AiModelConfig> listAll();

    List<AiResponses.ModelVO> list();

    AiResponses.PageResult<AiResponses.ModelVO> page(String keyword, long page, long size);

    AiResponses.ModelVO save(AiRequests.ModelSave req);

    AiResponses.ModelVO update(Long id, AiRequests.ModelSave req);

    void delete(Long id);

    AiResponses.ModelVO test(String modelKey);

    List<AiModelConfig> failoverChain(String requestedKey, String scene);
}
