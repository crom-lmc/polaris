package com.laimengchao.sso.wiki.common.impl;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.settings.client.api.CodeRuleApi;
import com.laimengchao.sso.wiki.common.BizNoService;
import com.laimengchao.sso.wiki.common.WikiErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 单号规则键与 settings 迁移 131 一致；取号为空直接 fail-closed。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BizNoServiceImpl implements BizNoService {

    public static final String TABLE_ARTICLE = "wiki_article";
    public static final String TABLE_TOPIC = "wiki_topic";

    private final CodeRuleApi codeRuleApi;

    @Override
    public String next(String tableName) {
        var res = codeRuleApi.next(tableName);
        String no = res == null || res.getData() == null ? "" : res.getData().trim();
        if (no.isEmpty()) {
            log.warn("取知识库单号失败：未配置单号规则或返回为空，tableName={}", tableName);
            throw new BizException(WikiErrorCode.BIZ_NO_EMPTY);
        }
        return no;
    }
}
