package com.laimengchao.sso.openapi.module.app.controller;

import com.laimengchao.sso.client.api.AuthApi;
import com.laimengchao.sso.client.dto.TicketExchangeRequest;
import com.laimengchao.sso.client.exception.AuthOAuthException;
import com.laimengchao.sso.client.support.OAuthForm;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.dto.CommonRequests.SsoExchangeRequest;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 管理端单点登录换票：把一次性 ticket / OAuth2 授权码换成 openapi 作用域的用户令牌。
 * <p>
 * 与 settings 的 SsoExchangeController 同构；appSecret 只在本服务，前端只经手一次性票据。
 * 两个端点必须匿名可访问（已在网关白名单 /api/open/sso/**）。
 */
@Slf4j
@RestController
@RequestMapping("/api/open/sso")
@RequiredArgsConstructor
public class SsoExchangeController {

    private final AuthApi authApi;

    @Value("${sso.openapi.app-code:openapi}")
    private String appCode;

    @Value("${sso.openapi.app-secret:}")
    private String appSecret;

    /** ticket 换令牌。 */
    @PostMapping("/exchange")
    public R<Map<String, Object>> exchange(@RequestBody(required = false) SsoExchangeRequest body) {
        String ticket = body == null ? null : body.getTicket();
        if (ticket == null || ticket.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "ticket 不能为空");
        }
        requireSecret();
        try {
            com.laimengchao.sso.client.dto.R<Map<String, Object>> resp =
                    authApi.ticketExchange(ticketRequest(ticket));
            if (resp == null || !resp.ok()) {
                String msg = resp == null || resp.getMessage() == null ? "认证服务无响应" : resp.getMessage();
                throw new BizException(ErrorCode.BIZ_ERROR, msg);
            }
            return R.ok(resp.getData());
        } catch (BizException e) {
            throw e;
        } catch (FeignException e) {
            log.error("换取令牌失败", e);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "认证服务暂不可用，请稍后再试");
        }
    }

    /** OAuth2 授权码换令牌。 */
    @PostMapping("/oauth/exchange")
    public R<Map<String, Object>> oauthExchange(@RequestBody(required = false) SsoExchangeRequest body) {
        String code = body == null ? null : body.getCode();
        String redirectUri = body == null ? null : body.getRedirectUri();
        if (code == null || code.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "code 不能为空");
        }
        if (redirectUri == null || redirectUri.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "redirectUri 不能为空");
        }
        requireSecret();
        try {
            Map<String, Object> resp = authApi.oauthToken(oauthForm(code, redirectUri));
            if (resp == null || resp.containsKey("error")) {
                String msg = resp == null ? "认证服务无响应"
                        : String.valueOf(resp.getOrDefault("error_description", resp.get("error")));
                throw new BizException(ErrorCode.BIZ_ERROR, msg);
            }
            Map<String, Object> out = new LinkedHashMap<>();
            if (resp.containsKey("access_token")) out.put("accessToken", resp.get("access_token"));
            if (resp.containsKey("refresh_token")) out.put("refreshToken", resp.get("refresh_token"));
            if (resp.containsKey("token_type")) out.put("tokenType", resp.get("token_type"));
            if (resp.containsKey("expires_in")) out.put("expiresIn", resp.get("expires_in"));
            if (resp.containsKey("scope")) out.put("scope", resp.get("scope"));
            return R.ok(out);
        } catch (BizException e) {
            throw e;
        } catch (AuthOAuthException e) {
            throw new BizException(ErrorCode.BIZ_ERROR, e.displayMessage());
        } catch (FeignException e) {
            log.error("OAuth2 换码失败", e);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "认证服务暂不可用，请稍后再试");
        }
    }

    private TicketExchangeRequest ticketRequest(String ticket) {
        TicketExchangeRequest req = new TicketExchangeRequest();
        req.setTicket(ticket);
        req.setAppCode(appCode);
        req.setAppSecret(appSecret);
        return req;
    }

    private String oauthForm(String code, String redirectUri) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "authorization_code");
        form.put("code", code);
        form.put("client_id", appCode);
        form.put("client_secret", appSecret);
        form.put("redirect_uri", redirectUri);
        return OAuthForm.encode(form);
    }

    private void requireSecret() {
        if (appSecret == null || appSecret.isBlank()) {
            log.error("未配置 sso.openapi.app-secret，无法完成单点换票");
            throw new BizException(ErrorCode.SYSTEM_ERROR, "单点登录未配置应用密钥");
        }
    }
}
