package com.laimengchao.sso.settings.client.api;

import com.laimengchao.sso.settings.client.config.SettingsFeignConfig;
import com.laimengchao.sso.settings.client.dto.R;
import com.laimengchao.sso.settings.client.dto.SlaThresholdResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/**
 * SLA 阈值内部接口：业务服务读取配置中心维护的 事项/分类/全局 三级阈值。
 * <p>
 * 走 {@code /internal/sla-thresholds}（不经网关），凭 X-Internal-Token 准入。
 * 只返回启用行；调用方自行按 事项→分类→全局 解析并兜底。
 */
@FeignClient(
        name = "settings",
        contextId = "settings-sla-threshold",
        url = "${settings.client.base-url:http://127.0.0.1:9007}",
        configuration = SettingsFeignConfig.class)
public interface SlaThresholdApi {

    @GetMapping("/internal/sla-thresholds")
    R<List<SlaThresholdResponse>> list();
}
