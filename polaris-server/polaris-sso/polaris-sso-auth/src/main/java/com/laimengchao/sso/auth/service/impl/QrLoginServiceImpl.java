package com.laimengchao.sso.auth.service.impl;

import com.laimengchao.sso.auth.config.AuthProperties;
import com.laimengchao.sso.auth.dto.AuthUser;
import com.laimengchao.sso.auth.dto.TokenResponse;
import com.laimengchao.sso.auth.dto.request.QrConfirmRequest;
import com.laimengchao.sso.auth.dto.response.QrPollVO;
import com.laimengchao.sso.auth.dto.response.QrScanVO;
import com.laimengchao.sso.auth.dto.response.QrSessionVO;
import com.laimengchao.sso.auth.service.AccountClient;
import com.laimengchao.sso.auth.service.QrLoginService;
import com.laimengchao.sso.auth.service.TokenService;
import com.laimengchao.sso.auth.service.qr.QrLoginState;
import com.laimengchao.sso.auth.service.qr.QrLoginStore;
import com.laimengchao.sso.auth.service.session.SessionService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.security.JwtClaims;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;

/** 扫码登录状态机的实现；所有令牌只在这里签发，状态只存在服务端存储。 */
@Service
@RequiredArgsConstructor
public class QrLoginServiceImpl implements QrLoginService {

    private static final String WAITING = "WAITING";
    private static final String SCANNED = "SCANNED";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String CANCELLED = "CANCELLED";
    private static final String EXPIRED = "EXPIRED";
    private static final String ACTION_CONFIRM = "CONFIRM";
    private static final String ACTION_CANCEL = "CANCEL";
    private static final String QR_PREFIX = "polaris://qrlogin?token=";

    private final QrLoginStore store;
    private final SessionService sessionService;
    private final TokenService tokenService;
    private final AccountClient accountClient;
    private final AuthProperties props;

    @Override
    public QrSessionVO create() {
        byte[] buf = new byte[32];
        new SecureRandom().nextBytes(buf);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
        long ttl = props.getQrLoginTtlSeconds();
        store.save(token, new QrLoginState(WAITING, null, null, null, null), ttl);
        return new QrSessionVO(token, QR_PREFIX + token, ttl);
    }

    @Override
    public QrScanVO scan(String token, Long accountId, String username) {
        QrLoginState state = requireAlive(token);
        if (!WAITING.equals(state.getStatus())
                && !(SCANNED.equals(state.getStatus()) && accountId.equals(state.getAccountId()))) {
            throw new BizException(ErrorCode.BIZ_ERROR, "二维码已被处理，请刷新后重试");
        }
        String label = mask(username);
        state.setStatus(SCANNED);
        state.setAccountId(accountId);
        state.setAccountLabel(label);
        state.setUsername(username == null ? "" : username);
        store.update(token, state);
        return new QrScanVO("北极星统一认证中心", label, store.remainingSeconds(token));
    }

    @Override
    public void confirm(String token, QrConfirmRequest req) {
        QrLoginState state = requireAlive(token);
        if (!SCANNED.equals(state.getStatus()) || !req.getAccountId().equals(state.getAccountId())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "二维码状态已变化，请重新扫码");
        }
        if (ACTION_CANCEL.equalsIgnoreCase(req.getAction())) {
            state.setStatus(CANCELLED);
            store.update(token, state);
            return;
        }
        if (!ACTION_CONFIRM.equalsIgnoreCase(req.getAction())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的操作");
        }
        // 会话先建好但不写 cookie：cookie 只能由 PC 浏览器自己的轮询响应写入
        state.setSid(sessionService.create(req.getAccountId()));
        state.setStatus(CONFIRMED);
        store.update(token, state);
    }

    @Override
    public QrPollVO poll(String token, HttpServletResponse response, String clientIp, String userAgent) {
        QrLoginState state = store.get(token);
        QrPollVO vo = new QrPollVO();
        if (state == null) {
            vo.setStatus(EXPIRED);
            return vo;
        }
        vo.setAccountLabel(state.getAccountLabel());
        vo.setStatus(state.getStatus());
        if (!CONFIRMED.equals(state.getStatus())) {
            return vo;
        }
        // 原子取删：并发轮询只有一个请求能拿到令牌，避免二维码被重放
        state = store.take(token);
        if (state == null) {
            vo.setStatus(EXPIRED);
            vo.setAccountLabel(null);
            vo.setTokens(null);
            return vo;
        }
        AuthUser user = accountClient.principal(state.getAccountId(), JwtClaims.PLATFORM_APP);
        user.setClientType(JwtClaims.CLIENT_TYPE_WEB);
        TokenResponse tokens = tokenService.issuePair(user, state.getSid());
        sessionService.attachCookie(response, state.getSid());
        accountClient.recordQrLogin(state.getAccountId(), clientIp, userAgent);
        vo.setStatus(CONFIRMED);
        vo.setTokens(tokens);
        return vo;
    }

    private QrLoginState requireAlive(String token) {
        if (token == null || token.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "二维码凭据不能为空");
        }
        QrLoginState state = store.get(token);
        if (state == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "二维码已过期，请刷新后重试");
        }
        return state;
    }

    /** 只展示部分用户名，避免 PC 屏幕把完整登录名暴露给旁观者 */
    private String mask(String username) {
        if (username == null || username.isBlank()) {
            return "已登录账号";
        }
        String raw = username.trim();
        if (raw.length() <= 2) {
            return raw.charAt(0) + "*";
        }
        return raw.substring(0, 2) + "***" + raw.charAt(raw.length() - 1);
    }
}
