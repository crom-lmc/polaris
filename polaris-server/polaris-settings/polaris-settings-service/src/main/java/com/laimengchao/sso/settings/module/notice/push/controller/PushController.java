package com.laimengchao.sso.settings.module.notice.push.controller;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.SecurityUtils;
import com.laimengchao.sso.settings.module.notice.push.dto.PushBindRequest;
import com.laimengchao.sso.settings.module.notice.push.service.PushDeviceService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * App 设备绑定：登录后上报 clientId，登出时解绑。
 * accountId 一律取当前登录身份，前端传什么都不作数。
 */
@RestController
@RequestMapping("/api/settings/push")
public class PushController {

    private final PushDeviceService deviceService;

    public PushController(PushDeviceService deviceService) {
        this.deviceService = deviceService;
    }

    /** 上报 clientId（uni.getPushClientId 的返回值）。 */
    @PostMapping("/bind")
    public R<Boolean> bind(@RequestBody PushBindRequest body) {
        return R.ok(deviceService.bind(currentAccountId(), body));
    }

    /** 登出解绑：清掉当前账号全部设备绑定。 */
    @PostMapping("/unbind")
    public R<Integer> unbind() {
        return R.ok(deviceService.unbindAll(currentAccountId()));
    }

    private Long currentAccountId() {
        return SecurityUtils.currentUser()
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED))
                .getAccountId();
    }
}
