package com.laimengchao.sso.asset.module.asset.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.BaseEntity;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Function;

/** 资产中心二/三期通用仓储助手：分页、按 ID 读取、逻辑删除与组织兜底。 */
@Component
@RequiredArgsConstructor
public class AssetExtensionSupport {

    private final DataScopeService dataScopeService;

    public <T> PageResult<T> doList(BaseMapper<T> mapper, LambdaQueryWrapper<T> wrapper,
                                    long current, long size) {
        Page<T> page = mapper.selectPage(Page.of(Math.max(1, current), Math.max(1, size)), wrapper);
        return PageResult.of(List.copyOf(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    public <T extends BaseEntity> T require(BaseMapper<T> mapper, String id) {
        Long key;
        try {
            key = Long.valueOf(id);
        } catch (Exception e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "ID 不合法");
        }
        T row = mapper.selectById(key);
        if (row == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "记录不存在或已删除");
        }
        return row;
    }

    public <T extends BaseEntity> void softDelete(BaseMapper<T> mapper, String id,
                                                  Function<T, String> orgOf) {
        T row = require(mapper, id);
        dataScopeService.assertCanAccessOrg(orgOf.apply(row));
        mapper.deleteById(row.getId());
    }

    public String resolveOrg(String incoming) {
        if (incoming != null && !incoming.isBlank()) {
            return incoming;
        }
        String root = scopeRoot();
        if ("__NO_ACCESS__".equals(root)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "归属组织不能为空");
        }
        return root;
    }

    public String keepOrg(String incoming, String origin) {
        return incoming == null || incoming.isBlank() ? origin : incoming;
    }

    public String scopeRoot() {
        String scope = dataScopeService.currentScopeCode();
        return scope == null || scope.isBlank() ? "__NO_ACCESS__" : scope.split(",")[0].trim();
    }
}
