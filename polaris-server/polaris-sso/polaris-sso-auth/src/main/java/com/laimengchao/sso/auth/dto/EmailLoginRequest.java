package com.laimengchao.sso.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 邮箱验证码登录。 */
@Data
public class EmailLoginRequest {

    @NotBlank(message = "邮箱不能为空")
    @Email(message = "邮箱格式不正确")
    private String email;

    @NotBlank(message = "验证码不能为空")
    private String code;

    /**
     * 客户端类型：web / app。省略按 web 处理，保证既有 Web 端零改动。
     * App 自有登录页传 app，签发进 JWT 的 ct 声明供审计区分来源。
     */
    private String clientType;
}
