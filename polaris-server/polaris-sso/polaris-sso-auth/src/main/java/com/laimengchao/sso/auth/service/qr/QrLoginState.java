package com.laimengchao.sso.auth.service.qr;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 二维码会话的服务端状态，存 Redis（或内存兜底），前端拿不到。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class QrLoginState {

    private String status;
    private Long accountId;
    /** 确认登录时创建的中心会话 ID，PC 轮询时写 cookie 并签发令牌 */
    private String sid;
    /** 扫码账号的展示名 */
    private String accountLabel;
    /** 扫码账号的登录名，审计用精确主体，不依赖前端传值 */
    private String username;
}
