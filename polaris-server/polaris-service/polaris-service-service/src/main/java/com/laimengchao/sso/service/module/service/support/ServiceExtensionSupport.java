package com.laimengchao.sso.service.module.service.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BaseEntity;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Function;

/** 服务台二/三期通用仓储助手：分页、按 ID 读取、逻辑删除与组织兜底。 */
@Component
@RequiredArgsConstructor
public class ServiceExtensionSupport {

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

    /** 前端表单不带 orgCode 时，按当前数据范围根兜底；仍为空则拒绝，避免落空串后列表查不到。 */
    public String resolveOrg(String incoming) {
        if (incoming != null && !incoming.isBlank()) {
            return incoming;
        }
        String scope = dataScopeService.currentScopeCode();
        String root = scope == null || scope.isBlank() ? "" : scope.split(",")[0].trim();
        if (root.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "归属组织不能为空");
        }
        return root;
    }

    public String keepOrg(String incoming, String origin) {
        return incoming == null || incoming.isBlank() ? origin : incoming;
    }
}
