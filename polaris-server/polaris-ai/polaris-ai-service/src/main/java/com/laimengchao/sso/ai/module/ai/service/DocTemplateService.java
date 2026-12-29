package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiDocTemplate;

import java.util.List;
import java.util.Optional;

/** 可配置单据模板：关键词识别、启停与 CRUD。 */
public interface DocTemplateService {

    List<AiResponses.TemplateVO> list();

    AiResponses.PageResult<AiResponses.TemplateVO> page(String keyword, String app, long page, long size);

    List<AiDocTemplate> listAll();

    AiResponses.TemplateVO save(AiRequests.TemplateSave req);

    AiResponses.TemplateVO update(Long id, AiRequests.TemplateSave req);

    void toggle(String tplKey, boolean enabled);

    void delete(Long id);

    Optional<AiDocTemplate> match(String question);
}
