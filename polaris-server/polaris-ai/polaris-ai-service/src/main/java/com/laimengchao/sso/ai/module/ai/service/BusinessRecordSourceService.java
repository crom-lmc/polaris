package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;

import java.util.List;

/** 配置化的业务单据检索源管理。 */
public interface BusinessRecordSourceService {

    List<AiResponses.RecordSourceVO> list();

    AiResponses.RecordSourceVO save(AiRequests.RecordSourceSave req);

    AiResponses.RecordSourceVO update(Long id, AiRequests.RecordSourceSave req);

    void delete(Long id);

    void toggle(Long id, boolean enabled);
}
