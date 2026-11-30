package com.laimengchao.sso.cms.security;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;

import java.util.List;


public interface DataScopeService {

    String currentScopeCode();

    String scopeCodeOf(Long accountId);

    /** 当前账号数据范围根组织编码列表（已去空；空列表表示未配置，调用方必须 fail-closed） */
    List<String> currentScopeRoots();

    /** 把数据范围拼进任意业务单据的 LambdaQueryWrapper；空范围写 __NO_ACCESS__ 返回空集 */
    <T> void applyOrgScope(LambdaQueryWrapper<T> wrapper, SFunction<T, String> orgCodeFn);

    boolean canAccessOrg(String orgCode);

    void assertCanAccessOrg(String orgCode);
}
