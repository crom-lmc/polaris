package com.laimengchao.sso.contract.internal;

import com.laimengchao.sso.common.entity.EntityMetaController;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 合同库的「业务实体」元数据 + 取数端点——审批配置的数据绑定在合同侧的挂载点。
 * <p>
 * 实现复用 common 的 {@link EntityMetaController}：它读当前 DataSource 的 information_schema，
 * 因而这里天然只暴露 polaris_contract 库的表。准入由 common 的 X-Internal-Token 拦截器统一把关。
 */
@RestController
@RequestMapping("/internal/entity")
public class InternalEntityController extends EntityMetaController {

    public InternalEntityController(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate);
    }
}
