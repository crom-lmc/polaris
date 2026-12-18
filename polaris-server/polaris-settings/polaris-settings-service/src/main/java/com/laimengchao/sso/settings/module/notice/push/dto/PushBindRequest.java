package com.laimengchao.sso.settings.module.notice.push.dto;

import lombok.Data;

/** App 上报设备 clientId 的入参；accountId 一律取当前登录身份，前端传的不作数。 */
@Data
public class PushBindRequest {
    /** uni.getPushClientId() 返回的 cid */
    private String clientId;
    /** android / ios */
    private String platform;
    /** 设备标识，可选，用于多端去重 */
    private String deviceId;
}
