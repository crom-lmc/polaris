package com.laimengchao.sso.auth.service;

import com.laimengchao.sso.auth.dto.request.QrConfirmRequest;
import com.laimengchao.sso.auth.dto.response.QrPollVO;
import com.laimengchao.sso.auth.dto.response.QrScanVO;
import com.laimengchao.sso.auth.dto.response.QrSessionVO;
import jakarta.servlet.http.HttpServletResponse;

/**
 * PC 扫码登录状态机：PC 建码 → App 扫码 → App 确认 → PC 轮询换取令牌。
 * 所有状态都存在服务端，浏览器与 App 之间只传递一次性高熵 token。
 */
public interface QrLoginService {

    /** PC 登录页创建二维码会话 */
    QrSessionVO create();

    /** App 扫码：标记已扫，返回待确认信息 */
    QrScanVO scan(String token, Long accountId, String username);

    /** App 确认或取消 */
    void confirm(String token, QrConfirmRequest req);

    /** PC 轮询：未确认返回状态，确认后写会话 cookie 并下发令牌 */
    QrPollVO poll(String token, HttpServletResponse response, String clientIp, String userAgent);
}
