package com.laimengchao.sso.ai.security.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.laimengchao.sso.ai.security.DataScopeService;
import com.laimengchao.sso.common.security.DataScope;
import com.laimengchao.sso.common.security.ScopeCodeCache;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 统一用 {@code org_code LIKE 'scopeCode%'} 过滤；空范围写 {@code __NO_ACCESS__}（fail-closed）。 */
@Service
@RequiredArgsConstructor
public class DataScopeServiceImpl implements DataScopeService, DataScope {

    private final ScopeCodeCache scopeCodeCache;

    @Override
    public String currentScopeCode() {
        Long accountId = AccountContext.getAccountId();
        return accountId == null ? null : scopeCodeCache.get(accountId);
    }

    @Override
    public String scopeCodeOf(Long accountId) {
        return scopeCodeCache.get(accountId);
    }

    @Override
    public <T> void applyOrgScope(LambdaQueryWrapper<T> wrapper, SFunction<T, String> orgCodeFn) {
        applyOrgScope(wrapper, orgCodeFn, currentScopeCode());
    }

    @Override
    public <T> void applyOrgScope(LambdaQueryWrapper<T> wrapper, SFunction<T, String> orgCodeFn, String scopeCode) {
        if (scopeCode == null || scopeCode.isBlank()) {
            wrapper.eq(orgCodeFn, "__NO_ACCESS__");
            return;
        }
        String[] roots = scopeCode.split(",");
        if (roots.length == 1) {
            wrapper.likeRight(orgCodeFn, roots[0].trim());
            return;
        }
        wrapper.and(w -> {
            boolean first = true;
            for (String raw : roots) {
                String root = raw == null ? "" : raw.trim();
                if (root.isEmpty()) {
                    continue;
                }
                if (first) {
                    w.likeRight(orgCodeFn, root);
                    first = false;
                } else {
                    w.or().likeRight(orgCodeFn, root);
                }
            }
            if (first) {
                w.eq(orgCodeFn, "__NO_ACCESS__");
            }
        });
    }

    @Override
    public boolean canAccessOrg(String orgCode) {
        return DataScope.super.canAccessOrg(orgCode);
    }
}
