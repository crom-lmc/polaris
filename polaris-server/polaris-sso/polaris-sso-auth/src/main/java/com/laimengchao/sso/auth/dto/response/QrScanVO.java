package com.laimengchao.sso.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

/** App 扫码后展示的确认信息。 */
@Data
@AllArgsConstructor
public class QrScanVO {

    /** 扫码目标：统一认证中心 */
    private String targetName;

    /** 发起登录的账号名（脱敏展示） */
    private String accountLabel;

    /** 二维码剩余有效期（秒） */
    private long expiresIn;
}
