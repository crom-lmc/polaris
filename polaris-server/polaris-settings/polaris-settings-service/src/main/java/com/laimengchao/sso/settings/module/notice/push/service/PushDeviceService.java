package com.laimengchao.sso.settings.module.notice.push.service;

import com.laimengchao.sso.settings.module.notice.push.dto.PushBindRequest;

import java.util.List;

/** 推送设备绑定：上报/解绑/按账号取有效 clientId。 */
public interface PushDeviceService {

    /** 上报绑定：同 cid 已存在则更新归属与状态；返回是否成功。 */
    boolean bind(Long accountId, PushBindRequest req);

    /** 解绑当前账号的所有设备（登出时调用）。 */
    int unbindAll(Long accountId);

    /** 按 clientId 精确解绑（换账号登录时解绑旧 cid）。 */
    int unbindByClientId(String clientId);

    /** 取该账号所有启用中的 clientId，供推送覆盖多端。 */
    List<String> activeClientIds(Long accountId);
}
