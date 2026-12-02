package com.laimengchao.sso.service.module.wiki.controller;

import com.laimengchao.sso.client.api.AuthApi;
import com.laimengchao.sso.client.exception.AuthOAuthException;
import com.laimengchao.sso.client.support.OAuthForm;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.dto.CommonRequests.SsoExchangeRequest;
import com.laimengchao.sso.service.module.service.dto.ServiceResponses;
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

/** 服务台管理端单点登录换票：appSecret 只在服务侧，前端只经手一次性授权码。 */
@Slf4j
@RestController
@RequestMapping("/api/service/sso")
@RequiredArgsConstructor
public class SsoExchangeController {

    private final AuthApi authApi;

    @Value("${sso.service.app-code:wiki}")
    private String appCode;

    @Value("${sso.service.app-secret:}")
    private String appSecret;

    @PostMapping("/oauth/exchange")
    public R<ServiceResponses.SsoExchangeResponse> oauthExchange(@RequestBody(required = false) SsoExchangeRequest body) {
        String code = body == null ? null : body.getCode();
        String redirectUri = body == null ? null : body.getRedirectUri();
        if (code == null || code.isBlank() || redirectUri == null || redirectUri.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "code 与 redirectUri 不能为空");
        }
        if (appSecret == null || appSecret.isBlank()) {
            log.error("未配置 sso.service.app-secret，无法完成单点换票");
            throw new BizException(ErrorCode.SYSTEM_ERROR, "单点登录未配置应用密钥");
        }
        try {
            Map<String, String> form = new LinkedHashMap<>();
            form.put("grant_type", "authorization_code");
            form.put("code", code);
            form.put("client_id", appCode);
            form.put("client_secret", appSecret);
            form.put("redirect_uri", redirectUri);
            Map<String, Object> resp = authApi.oauthToken(OAuthForm.encode(form));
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
            return R.ok(ServiceResponses.SsoExchangeResponse.of(out));
        } catch (BizException e) {
            throw e;
        } catch (AuthOAuthException e) {
            throw new BizException(ErrorCode.BIZ_ERROR, e.displayMessage());
        } catch (FeignException e) {
            log.error("OAuth2 换码失败", e);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "认证服务暂不可用，请稍后再试");
        }
    }
}
