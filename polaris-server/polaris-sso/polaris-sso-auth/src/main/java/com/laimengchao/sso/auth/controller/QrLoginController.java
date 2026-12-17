package com.laimengchao.sso.auth.controller;

import com.laimengchao.sso.auth.dto.request.QrConfirmRequest;
import com.laimengchao.sso.auth.dto.response.QrPollVO;
import com.laimengchao.sso.auth.dto.response.QrScanVO;
import com.laimengchao.sso.auth.dto.response.QrSessionVO;
import com.laimengchao.sso.auth.service.QrLoginService;
import com.laimengchao.sso.auth.service.TokenService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.JwtClaims;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 扫码登录入口。session/poll 匿名可用（网关白名单），confirm 必须带 App 根令牌。
 */
@RestController
@RequestMapping("/api/auth/qr")
@RequiredArgsConstructor
public class QrLoginController {

    private final QrLoginService qrLoginService;
    private final TokenService tokenService;

    /** PC 登录页创建二维码 */
    @PostMapping("/session")
    public R<QrSessionVO> create() {
        return R.ok(qrLoginService.create());
    }

    /** App 扫码后先标记已扫，PC 立即提示「待手机确认」 */
    @PostMapping("/scan")
    public R<QrScanVO> scan(@RequestParam String token,
                            @RequestHeader(value = "Authorization", required = false) String authorization) {
        Claims claims = appClaims(authorization);
        Long accountId = Long.valueOf(claims.getSubject());
        String username = claims.get(JwtClaims.USERNAME, String.class);
        return R.ok(qrLoginService.scan(token, accountId, username));
    }

    /** App 确认或取消；确认只改服务端状态，PC 轮询时才真正签发令牌并写 cookie */
    @PostMapping("/confirm")
    public R<Void> confirm(@Valid @RequestBody QrConfirmRequest req,
                           @RequestHeader(value = "Authorization", required = false) String authorization) {
        Claims claims = appClaims(authorization);
        req.setAccountId(Long.valueOf(claims.getSubject()));
        qrLoginService.confirm(req.getToken(), req);
        return R.ok();
    }

    /** PC 轮询状态；确认后本响应会下发 SSO_SID cookie 与令牌对 */
    @GetMapping("/poll")
    public R<QrPollVO> poll(@RequestParam String token,
                            HttpServletRequest request, HttpServletResponse response) {
        return R.ok(qrLoginService.poll(token, response, clientIp(request), request.getHeader("User-Agent")));
    }

    /** 只允许 App 根令牌确认，避免有人拿 Web 令牌在浏览器里替别人点确认 */
    private Claims appClaims(String authorization) {
        String token = authorization == null ? "" : authorization.trim();
        if (token.regionMatches(true, 0, "Bearer ", 0, 7)) {
            token = token.substring(7).trim();
        }
        if (token.isEmpty()) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "请先在 App 内登录");
        }
        Claims claims = tokenService.parseAccess(token);
        if (!JwtClaims.CLIENT_TYPE_APP.equals(claims.get(JwtClaims.CLIENT_TYPE, String.class))) {
            throw new BizException(ErrorCode.FORBIDDEN, "请使用北极星 App 扫码确认");
        }
        return claims;
    }

    private String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
