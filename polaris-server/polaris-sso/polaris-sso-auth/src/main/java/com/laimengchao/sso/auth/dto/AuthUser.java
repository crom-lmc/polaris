package com.laimengchao.sso.auth.dto;

import com.laimengchao.sso.common.security.MenuMeta;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 账户身份快照。字段名与 sso-account 内部接口返回的 JSON 一一对应，
 * 两服务通过这个契约解耦（auth 不依赖 account 的实体/DTO 类）。
 */
@Data
public class AuthUser {

    private Long accountId;
    private String username;
    private String nickname;
    /** 头像：builtin:N（内置卡通）或公开直链 URL，供全端统一展示 */
    private String avatarUrl;
    private boolean superAdmin;
    /** 权限码所属的应用编码；sso 表示平台自身 */
    private String appCode;
    /** 按钮级权限码（仅限 appCode 指定的应用域内） */
    private List<String> permissions;
    /** 当前应用内可见菜单（SSO 权限树的名称/排序/层级），前端侧栏据此渲染 */
    private List<MenuMeta> menus;
    /** 当前应用内可见权限点的 code→name 映射，前端按钮/卡片/Tab 据此展示名称 */
    private Map<String, String> permissionNames;
    /** 可访问的应用编码（超管为全部启用应用），写入 JWT 的 apps claim */
    private List<String> apps;
    /**
     * 客户端类型（web/app），签发时写入 JWT 的 ct 声明。
     * 由登录入口设置：Web 端走 web，移动 App 的 OAuth 授权走 app；为空时签发端按 web 兜底。
     */
    private String clientType;
}
