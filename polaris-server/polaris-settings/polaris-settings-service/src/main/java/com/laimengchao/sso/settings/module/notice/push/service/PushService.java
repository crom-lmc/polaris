package com.laimengchao.sso.settings.module.notice.push.service;

/**
 * 系统通知推送网关：按 accountId 查绑定设备，向 uni-push 在线通道发送通知栏消息。
 * 失败只记日志、不影响站内通知主流程（所有调用点必须异步）。
 */
public interface PushService {

    /**
     * 向指定用户推一条系统通知。
     *
     * @param accountId 接收人
     * @param title     通知标题
     * @param content   通知正文
     * @param payload   点击透传数据（JSON 字符串，含 bizType/bizId/targetUrl）
     */
    void pushToAccount(Long accountId, String title, String content, String payload);
}
