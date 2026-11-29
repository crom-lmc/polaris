package com.laimengchao.sso.openapi.internal;

import com.laimengchao.sso.common.entity.EntityMetaController;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 开放平台库的「业务实体」元数据 + 取数端点——审批配置给 openapi 场景绑表时用。
 * <p>
 * 实现复用 common 的 {@link EntityMetaController}，读当前 DataSource 的 information_schema，
 * 暴露的是 polaris_openapi 库的表（openapi_app / api_key …）。
 * 准入由本服务 {@code /internal/**} 的 X-Internal-Token 拦截器负责。
 */
@RestController
@RequestMapping("/internal/entity")
public class InternalEntityController extends EntityMetaController {

    public InternalEntityController(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate);
    }
}
