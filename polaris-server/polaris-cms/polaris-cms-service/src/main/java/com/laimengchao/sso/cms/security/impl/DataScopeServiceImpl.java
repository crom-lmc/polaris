package com.laimengchao.sso.cms.security.impl;

import com.laimengchao.sso.cms.security.DataScopeService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.security.DataScope;
import com.laimengchao.sso.common.security.ScopeCodeCache;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

/**
 * CMS 模块的数据权限服务。实现 common 的 {@link DataScope} 接口。
 */
@Service
@RequiredArgsConstructor
public class DataScopeServiceImpl implements DataScopeService, DataScope {

    /** 空数据范围兜底值：与平台其它模块一致，保证 LIKE/IN 查询返回空集而不是全量 */
    private static final String NO_ACCESS = "__NO_ACCESS__";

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
    public List<String> currentScopeRoots() {
        String scopeCode = currentScopeCode();
        if (scopeCode == null || scopeCode.isBlank()) {
            return List.of();
        }
        return Arrays.stream(scopeCode.split(","))
                .map(String::trim)
                .filter(root -> !root.isEmpty())
                .toList();
    }

    /**
     * 把数据范围拼进任意业务单据的 LambdaQueryWrapper。
     * 空 scopeCode（未配置）→ WHERE org_code = '__NO_ACCESS__'（安全兜底空集）。
     */
    public <T> void applyOrgScope(LambdaQueryWrapper<T> wrapper, SFunction<T, String> orgCodeFn) {
        List<String> roots = currentScopeRoots();
        if (roots.isEmpty()) {
            wrapper.eq(orgCodeFn, NO_ACCESS);
            return;
        }
        if (roots.size() == 1) {
            wrapper.likeRight(orgCodeFn, roots.get(0));
            return;
        }
        wrapper.and(w -> {
            for (int i = 0; i < roots.size(); i++) {
                if (i == 0) w.likeRight(orgCodeFn, roots.get(i));
                else w.or().likeRight(orgCodeFn, roots.get(i));
            }
        });
    }

    public boolean canAccessOrg(String orgCode) {
        return DataScope.super.canAccessOrg(orgCode);
    }

    public void assertCanAccessOrg(String orgCode) {
        if (!canAccessOrg(orgCode)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权操作该组织节点");
        }
    }
}
