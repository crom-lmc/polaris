package com.laimengchao.sso.meeting.internal;

import com.laimengchao.sso.common.entity.EntityMetaController;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 会议室库的「业务实体」元数据 + 取数端点——审批配置给 meeting 场景绑表时用。
 * <p>
 * 实现复用 common 的 {@link EntityMetaController}，读当前 DataSource 的 information_schema，
 * 暴露的是 polaris_meetingroom 库的表（meeting_booking / meeting_room …）。
 * 准入由本服务 {@code /internal/**} 的 X-Internal-Token 拦截器负责。
 */
@RestController
@RequestMapping("/internal/entity")
public class InternalEntityController extends EntityMetaController {

    public InternalEntityController(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate);
    }
}
