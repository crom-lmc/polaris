package com.laimengchao.sso.settings.module.notice.push.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 推送设备绑定：用户 accountId 与 uni-push clientId 的关联。
 * 同一用户可绑多台设备；解绑走 status=0 或逻辑删除，不物理删。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_push_device")
public class PushDevice extends BaseEntity {

    private Long accountId;
    /** uni-push / 个推 cid */
    private String clientId;
    /** android / ios */
    private String platform;
    private String deviceId;
    /** 1 启用 0 解绑 */
    private Integer status;
    private LocalDateTime lastSeenAt;
}
