package com.laimengchao.sso.common.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 跨应用通用请求对象：替代 Controller 中的 Map 入参。 */
public final class CommonRequests {

    private CommonRequests() {
    }

    @Data
    public static class SsoExchangeRequest {
        private String ticket;
        private String code;
        private String redirectUri;
    }

    @Data
    public static class StatusChangeRequest {
        private String status;
    }

    @Data
    public static class ToggleRequest {
        private Boolean enabled;
        private Boolean on;
        private String status;
    }

    @Data
    public static class KeyValueRequest {
        private String key;
        private String value;
        private String remark;
    }

    @Data
    public static class AppWhitelistRequest {
        private String appCode;
        private String value;
    }

    @Data
    public static class BizTypeRequest {
        private String bizType;
    }

    @Data
    public static class ArticleFlagRequest {
        private String flag;
        private Object on;
    }

    @Data
    public static class NameRequest {
        private String name;
    }

    @Data
    public static class NoteRequest {
        private String note;
    }

    @Data
    public static class ContentRequest {
        private String content;
    }

    @Data
    public static class RemarkRequest {
        private String remark;
    }

    @Data
    public static class ReasonRequest {
        private String reason;
    }

    @Data
    public static class WatermarkContentRequest {
        private String fileId;
        private String scene;
        private String username;
        private String userId;
        private String ip;
    }

    @Data
    public static class TypeCodesRequest {
        private List<String> typeCodes;
    }

    @Data
    public static class ApprovalRefRequest {
        private String bizType;
        private String bizId;
        private String bySubject;
        private String byEmployee;
        private String byOrg;
    }

    /** 批量审批单反查请求：JSON 仍为引用数组。 */
    public static class ApprovalRefBatchRequest extends ArrayList<ApprovalRefRequest> {
        private static final long serialVersionUID = 1L;
    }

    @Data
    public static class OAuthAuthorizeRequest {
        @JsonAlias("response_type")
        private String responseType;
        @JsonAlias("client_id")
        private String clientId;
        @JsonAlias("redirect_uri")
        private String redirectUri;
        private String scope;
        private String state;
        @JsonAlias("code_challenge")
        private String codeChallenge;
        @JsonAlias("code_challenge_method")
        private String codeChallengeMethod;
        /**
         * 客户端类型：web / app。App 的 OAuth 授权请求带 app，签发进令牌的 ct 声明；
         * 省略按 web 处理，兼容既有 Web 端。
         */
        @JsonAlias("client_type")
        private String clientType;
    }
}
