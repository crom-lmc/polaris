package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiResponses;

/** 按知识切片定位并读取源系统原文（保留原排版），仍按当前账号 ACL 硬过滤。 */
public interface DocumentService {

    AiResponses.DocumentVO findOriginal(String sourceKey, String sourceId);
}
