package com.laimengchao.sso.client.dto;

import lombok.Data;

/** 扫码登录成功后的审计上报（账号 ID 用 String 防雪花 ID 精度丢失）。 */
@Data
public class LoginAuditRequest {

    private String accountId;
    private String loginType;
    private String clientIp;
    private String userAgent;
}
