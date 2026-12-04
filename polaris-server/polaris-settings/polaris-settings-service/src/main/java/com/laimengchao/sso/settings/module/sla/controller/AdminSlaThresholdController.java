package com.laimengchao.sso.settings.module.sla.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.settings.module.sla.dto.SlaThresholdRequest;
import com.laimengchao.sso.settings.module.sla.service.SlaThresholdService;
import com.laimengchao.sso.settings.module.sla.vo.SlaThresholdVO;
import com.laimengchao.sso.settings.security.Permit;
import lombok.Data;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 管理端 SLA 阈值配置（settings-web 使用）：查看 sla:view，增删改 sla:manage。 */
@RestController
@RequestMapping("/api/settings/sla/thresholds")
public class AdminSlaThresholdController {

    private final SlaThresholdService service;

    public AdminSlaThresholdController(SlaThresholdService service) {
        this.service = service;
    }

    @GetMapping
    @Permit(PermissionCodes.SLA_VIEW)
    public R<List<SlaThresholdVO>> list(@RequestParam(required = false) String keyword) {
        return R.ok(service.list(keyword));
    }

    @PostMapping
    @Permit(PermissionCodes.SLA_MANAGE)
    public R<SlaThresholdVO> create(@RequestBody SlaThresholdRequest body) {
        return R.ok(service.create(body));
    }

    @PatchMapping("/{id}")
    @Permit(PermissionCodes.SLA_MANAGE)
    public R<SlaThresholdVO> update(@PathVariable Long id, @RequestBody SlaThresholdRequest body) {
        return R.ok(service.update(id, body));
    }

    @PatchMapping("/{id}/enabled")
    @Permit(PermissionCodes.SLA_MANAGE)
    public R<SlaThresholdVO> updateEnabled(@PathVariable Long id, @RequestBody EnabledBody body) {
        return R.ok(service.updateEnabled(id, body.getEnabled()));
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.SLA_MANAGE)
    public R<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return R.ok();
    }

    @Data
    public static class EnabledBody {
        private Integer enabled;
    }
}
