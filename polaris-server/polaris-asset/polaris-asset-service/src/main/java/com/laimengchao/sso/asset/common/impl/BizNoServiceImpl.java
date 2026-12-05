package com.laimengchao.sso.asset.common.impl;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.settings.client.api.CodeRuleApi;
import com.laimengchao.sso.asset.common.BizNoService;
import com.laimengchao.sso.asset.common.AssetErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 单号规则键与 settings 迁移 141 一致；取号为空直接 fail-closed。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BizNoServiceImpl implements BizNoService {

    public static final String TABLE_ARTICLE = "ast_asset_card";
    public static final String TABLE_TOPIC = "ast_inbound";
    public static final String TABLE_USE = "ast_use";
    public static final String TABLE_CONSUMABLE_OUT = "ast_consumable_out";
    public static final String TABLE_CONSUMABLE_RESTOCK = "ast_consumable_restock";
    public static final String TABLE_TRANSFER = "ast_transfer";
    public static final String TABLE_CHECK = "ast_check";
    public static final String TABLE_DEPRECIATION = "ast_depreciation";
    public static final String TABLE_DISPOSE = "ast_dispose";
    public static final String TABLE_RECONCILE = "ast_reconcile";

    private final CodeRuleApi codeRuleApi;

    @Override
    public String next(String tableName) {
        var res = codeRuleApi.next(tableName);
        String no = res == null || res.getData() == null ? "" : res.getData().trim();
        if (no.isEmpty()) {
            log.warn("取资产中心单号失败：未配置单号规则或返回为空，tableName={}", tableName);
            throw new BizException(AssetErrorCode.BIZ_NO_EMPTY);
        }
        return no;
    }
}
