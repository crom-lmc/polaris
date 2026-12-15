package com.laimengchao.sso.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 静默换票请求：App 一次登录后，凭当前令牌换取指定业务应用作用域的令牌。
 * <p>
 * 属于认证域的令牌作用域交换，不是任何业务接口的 App 复制版；目标应用的权限码
 * 由服务端按账号真实授权重新拉取，客户端只能指定目标应用编码，无法越权。
 */
@Data
public class ScopeExchangeRequest {

    /** 目标业务应用编码，如 ehr / settings / service / notification */
    @NotBlank(message = "目标应用编码不能为空")
    private String targetApp;
}
