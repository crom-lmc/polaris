package com.laimengchao.sso.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * PC 登录页申请的二维码会话。
 * qrValue 为 App 可识别的 deep link，token 为一次性的轮询凭据（高熵随机串）。
 */
@Data
@AllArgsConstructor
public class QrSessionVO {

    private String token;
    private String qrValue;
    /** 二维码有效期（秒） */
    private long expiresIn;
}
