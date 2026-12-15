package com.laimengchao.sso.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    /**
     * 目标应用编码（可选）。缺省 {@code sso}，即平台管理台自身的权限域。
     *
     * <p>业务应用若自建登录页、直接调本接口，应填自己的应用编码，
     * 这样签发的令牌里 {@code perms} 只会包含该应用的按钮码，不会夹带平台权限。
     */
    private String appCode;

    /**
     * 客户端类型：web / app。省略按 web 处理，保证既有 Web 端零改动。
     * 该值由服务端签发进 JWT 的 ct 声明，客户端无法在后续业务请求里篡改。
     */
    private String clientType;
}
