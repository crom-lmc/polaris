package com.laimengchao.sso.ai.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;

/** AI 服务数据范围服务：按 org_code 前缀隔离，空范围 fail-closed。 */
public interface DataScopeService {

    String currentScopeCode();

    String scopeCodeOf(Long accountId);

    <T> void applyOrgScope(LambdaQueryWrapper<T> wrapper, SFunction<T, String> orgCodeFn);

    <T> void applyOrgScope(LambdaQueryWrapper<T> wrapper, SFunction<T, String> orgCodeFn, String scopeCode);

    boolean canAccessOrg(String orgCode);
}
