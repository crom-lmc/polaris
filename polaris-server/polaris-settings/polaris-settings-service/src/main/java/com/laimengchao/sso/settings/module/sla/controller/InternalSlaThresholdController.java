package com.laimengchao.sso.settings.module.sla.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.settings.module.sla.entity.SlaThreshold;
import com.laimengchao.sso.settings.module.sla.service.SlaThresholdService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 跨服务读取 SLA 阈值（X-Internal-Token 准入，不经网关）。
 * 只返回启用行；调用方按 事项→分类→全局 解析，配置缺失时走自身内置兜底。
 */
@RestController
@RequestMapping("/internal/sla-thresholds")
public class InternalSlaThresholdController {

    private final SlaThresholdService service;

    public InternalSlaThresholdController(SlaThresholdService service) {
        this.service = service;
    }

    @GetMapping
    public R<List<SlaThreshold>> list() {
        return R.ok(service.internalEnabled());
    }
}
