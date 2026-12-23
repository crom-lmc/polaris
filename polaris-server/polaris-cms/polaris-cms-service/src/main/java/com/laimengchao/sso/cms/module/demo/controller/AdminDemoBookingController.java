package com.laimengchao.sso.cms.module.demo.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.cms.module.demo.entity.DemoBooking;
import com.laimengchao.sso.cms.module.demo.service.DemoBookingService;
import com.laimengchao.sso.cms.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 演示预约管理：CMS 管理端查看与跟进（独立菜单与按钮权限） */
@RestController
@RequestMapping("/api/cms/demo-bookings")
@RequiredArgsConstructor
public class AdminDemoBookingController {

    private final DemoBookingService demoBookingService;

    @GetMapping("/page")
    @Permit(PermissionCodes.DEMO_BOOKING_VIEW)
    public R<R.Page<DemoBooking>> page(@RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) Integer status,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "10") int size) {
        return R.ok(demoBookingService.page(keyword, status, page, size));
    }

    @PatchMapping("/{id}/status")
    @Permit(PermissionCodes.DEMO_BOOKING_MANAGE)
    public R<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        demoBookingService.updateStatus(id, status);
        return R.ok();
    }
}
