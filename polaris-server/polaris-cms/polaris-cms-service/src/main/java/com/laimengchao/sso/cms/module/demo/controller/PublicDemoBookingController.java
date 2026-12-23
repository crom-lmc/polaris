package com.laimengchao.sso.cms.module.demo.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.cms.module.demo.dto.DemoBookingRequest;
import com.laimengchao.sso.cms.module.demo.service.DemoBookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 推广平台公开预约入口（免登录，网关白名单 /api/cms/public/**） */
@RestController
@RequestMapping("/api/cms/public")
@RequiredArgsConstructor
public class PublicDemoBookingController {

    private final DemoBookingService demoBookingService;

    @PostMapping("/demo-bookings")
    public R<Void> submit(@Valid @RequestBody DemoBookingRequest request) {
        demoBookingService.submit(request);
        return R.ok();
    }
}
