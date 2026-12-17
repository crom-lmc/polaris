package com.laimengchao.sso.account.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** auth 上报扫码登录审计；accountId 用 String 防雪花 ID 精度丢失。 */
@Data
public class InternalLoginAuditRequest {

    @NotBlank(message = "accountId 不能为空")
    private String accountId;
    private String loginType;
    private String clientIp;
    private String userAgent;
}
