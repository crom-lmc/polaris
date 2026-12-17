package com.laimengchao.sso.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 账户身份快照（sso-account 的 /internal/accounts/authenticate 与 /{id}/principal 出参）。
 * 与 auth 侧的 AuthUser 字段一一对应。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AccountUser {

    private Long accountId;
    private String username;
    private String nickname;
    /** 头像：builtin:N（内置卡通）或公开直链 URL */
    private String avatarUrl;
    private boolean superAdmin;
    /** 权限码所属的应用编码；sso 表示平台自身 */
    private String appCode;
    /** 按钮级权限码（仅限 appCode 指定的应用域内） */
    private List<String> permissions;
    /** 当前应用内可见菜单（SSO 权限树的名称/排序/层级） */
    private List<MenuMeta> menus;
    /** 当前应用内可见权限点的 code→name 映射，供前端按钮/卡片/Tab 展示名称 */
    private Map<String, String> permissionNames;
    /** 可访问的应用编码，写入 JWT 的 apps claim */
    private List<String> apps;
}
