package com.laimengchao.sso.account.constant;

import com.laimengchao.sso.common.enums.PermissionType;

/**
 * 按钮级权限码常量 + 内置权限清单（供 BootstrapInitializer 初始化）。
 *
 * <p>约定：权限码 = 资源:操作。前端拿到当前账户的权限码集合后，按码控制按钮显隐。
 * 例如拥有 account:create 才渲染「新建账户」按钮，否则该按钮隐藏且后端接口返回 403。
 *
 * <p>目前权限控制聚焦 sso-account 模块；后续接入网关/认证模块时，按相同约定扩展即可。
 */
public final class PermissionConstants {

    /**
     * 平台自身的应用编码。内置权限码、{@code @Permit} 注解、管理台页面全部归属 {@code sso}；
     * 业务应用（博客、钓鱼后台…）用自己的 {@code sso_application.code} 作为 appCode。
     */
    public static final String PLATFORM_APP = "sso";

    /** 菜单（页面级）：与前端左侧菜单一一对应 */
    /** 概览（默认首页，登录即可见，不做权限显隐，仅作为权限目录节点） */
    public static final String MENU_DASHBOARD = "dashboard";
    public static final String MENU_MY_APPS = "my-apps";
    public static final String MENU_ACCOUNT = "account";
    public static final String MENU_ROLE = "role";
    public static final String MENU_PERMISSION = "permission";
    public static final String MENU_APP = "app";
    /** 通知中心（统一账号中心展示人力中心发布的内部通知，员工基本功能） */
    public static final String MENU_NOTICE = "notice";
    /** 待办提醒（员工基本功能：待办 + 消息） */
    public static final String MENU_MESSAGES = "messages";

    /** 账户模块按钮级权限 */
    public static final String ACCOUNT_LIST = "account:list";
    public static final String ACCOUNT_CREATE = "account:create";
    public static final String ACCOUNT_EDIT = "account:edit";
    public static final String ACCOUNT_DELETE = "account:delete";
    public static final String ACCOUNT_ENABLE = "account:enable";
    public static final String ACCOUNT_DISABLE = "account:disable";
    public static final String ACCOUNT_UNLOCK = "account:unlock";
    public static final String ACCOUNT_RESET_PWD = "account:resetPassword";

    /** 角色模块按钮级权限 */
    public static final String ROLE_LIST = "role:list";
    public static final String ROLE_CREATE = "role:create";
    public static final String ROLE_EDIT = "role:edit";
    public static final String ROLE_DELETE = "role:delete";
    public static final String ROLE_ASSIGN = "role:assign";

    /** 权限模块（权限点本身的维护） */
    public static final String PERMISSION_LIST = "permission:list";
    public static final String PERMISSION_CREATE = "permission:create";
    public static final String PERMISSION_EDIT = "permission:edit";
    public static final String PERMISSION_DELETE = "permission:delete";

    /** 应用注册模块（SSO 保护的下游系统） */
    public static final String APP_LIST = "app:list";
    public static final String APP_CREATE = "app:create";
    public static final String APP_EDIT = "app:edit";
    public static final String APP_DELETE = "app:delete";
    /** 停用 / 启用应用：状态变更单独拆码，与内容编辑解耦 */
    public static final String APP_EDIT_TOGGLE = "app:edit:toggle";
    /** 重置应用密钥：属高危操作，单独拆一个码，避免有编辑权的人随手换掉密钥 */
    public static final String APP_SECRET_RESET = "app:secret:reset";
    /** 给账号分配可访问应用 */
    public static final String ACCOUNT_APP_ASSIGN = "account:app:assign";

    /* ---------- 业务应用 ehr（人力中心）的内置权限 ---------- */

    /** 业务应用编码（sso_application.code） */
    public static final String EHR_APP = "ehr";
    public static final String EHR_MENU_ANNOUNCEMENT = "announcement";
    public static final String EHR_ANNOUNCEMENT_MANAGE = "announcement:manage";
    /** 离职/转正自助页「全部」页签：HR 与部门负责人查看记录，仍受组织数据范围限制 */
    public static final String EHR_RESIGN_VIEW_ALL = "resign:view-all";
    public static final String EHR_REGULARIZE_VIEW_ALL = "regularize:view-all";
    /** 考勤：操作列与刷新查询（前端名称配置化） */
    public static final String EHR_ATTENDANCE_OVERTIME_MINE = "attendance:overtime:mine";
    public static final String EHR_ATTENDANCE_OVERTIME_TEAM = "attendance:overtime:team";
    public static final String EHR_ATTENDANCE_OVERTIME_ALL = "attendance:overtime:all";
    public static final String EHR_ATTENDANCE_OVERTIME_REFRESH = "attendance:overtime:refresh";
    public static final String EHR_ATTENDANCE_OVERTIME_VIEW = "attendance:overtime:view";
    public static final String EHR_ATTENDANCE_OVERTIME_APPROVAL_DETAIL = "attendance:overtime:approval-detail";
    public static final String EHR_ATTENDANCE_MONTHLY_REFRESH = "attendance:monthly:refresh";
    public static final String EHR_ATTENDANCE_MY_REFRESH = "attendance:my:refresh";
    public static final String EHR_ATTENDANCE_DAILY_QUERY = "attendance:daily:query";
    public static final String EHR_ATTENDANCE_PUNCHES_QUERY = "attendance:punches:query";
    public static final String EHR_ATTENDANCE_CORRECTIONS_QUERY = "attendance:corrections:query";
    public static final String EHR_ATTENDANCE_CORRECTIONS_VIEW = "attendance:corrections:view";
    public static final String EHR_ATTENDANCE_CORRECTIONS_APPROVAL_DETAIL = "attendance:corrections:approval-detail";
    public static final String EHR_ATTENDANCE_RULES_REFRESH = "attendance:rules:refresh";
    public static final String EHR_ATTENDANCE_CALENDAR_REFRESH = "attendance:calendar:refresh";
    public static final String EHR_ATTENDANCE_ANNUAL_REFRESH = "attendance:annual:refresh";
    /** 招聘：操作列与刷新（前端名称配置化） */
    public static final String EHR_RECRUIT_REFRESH = "recruit:refresh";
    public static final String EHR_RECRUIT_BOARD_CANDIDATE_VIEW = "recruit:board:candidate:view";
    public static final String EHR_RECRUIT_BOARD_CANDIDATE_DETAIL = "recruit:board:candidate:detail";
    public static final String EHR_RECRUIT_BOARD_APPROVAL_DETAIL = "recruit:board:approval-detail";
    public static final String EHR_RECRUIT_OFFERS_APPROVAL_DETAIL = "recruit:offers:approval-detail";
    /** 审批运营：时效统计、积压看板、催办、导出（HR / 超管） */
    public static final String APPROVAL_OPS = "approval:ops";

    /** 通知中心按钮级权限 */
    public static final String NOTICE_VIEW = "notice:view";
    public static final String NOTICE_SEARCH = "notice:search";
    public static final String NOTICE_RESET = "notice:reset";

    /** 待办提醒：页签与按钮级权限（员工自助） */
    public static final String MESSAGES_TODO = "messages:todo";
    public static final String MESSAGES_MESSAGE = "messages:message";
    public static final String MESSAGES_SEARCH = "messages:search";
    public static final String MESSAGES_RESET = "messages:reset";
    public static final String MESSAGES_MARK_ALL_READ = "messages:mark-all-read";

    /** 内置权限定义（菜单 + 按钮）。parentCode 为 null 表示顶级菜单。 */
    public record PermDef(String name, String code, PermissionType type, String parentCode, int sort) {
    }

    public static final java.util.List<PermDef> BUILTIN = java.util.List.of(
            // —— 菜单 ——
            new PermDef("概览", MENU_DASHBOARD, PermissionType.MENU, null, 0),
            new PermDef("我的应用", MENU_MY_APPS, PermissionType.MENU, null, 1),
            new PermDef("账户管理", MENU_ACCOUNT, PermissionType.MENU, null, 1),
            new PermDef("角色管理", MENU_ROLE, PermissionType.MENU, null, 2),
            new PermDef("权限管理", MENU_PERMISSION, PermissionType.MENU, null, 3),
            new PermDef("应用管理", MENU_APP, PermissionType.MENU, null, 4),
            new PermDef("待办提醒", MENU_MESSAGES, PermissionType.MENU, null, 7),
            new PermDef("通知中心", MENU_NOTICE, PermissionType.MENU, null, 6),
            // —— 通知中心按钮 ——
            new PermDef("查看通知", NOTICE_VIEW, PermissionType.BUTTON, MENU_NOTICE, 1),
            new PermDef("搜索", NOTICE_SEARCH, PermissionType.BUTTON, MENU_NOTICE, 2),
            new PermDef("重置", NOTICE_RESET, PermissionType.BUTTON, MENU_NOTICE, 3),
            // —— 待办提醒（员工自助，页面路由 messages） ——
            new PermDef("待办", MESSAGES_TODO, PermissionType.TAB, MENU_MESSAGES, 0),
            new PermDef("消息", MESSAGES_MESSAGE, PermissionType.TAB, MENU_MESSAGES, 1),
            new PermDef("搜索", MESSAGES_SEARCH, PermissionType.BUTTON, MENU_MESSAGES, 2),
            new PermDef("重置", MESSAGES_RESET, PermissionType.BUTTON, MENU_MESSAGES, 3),
            new PermDef("全部已读", MESSAGES_MARK_ALL_READ, PermissionType.BUTTON, MENU_MESSAGES, 4),
            // —— 账户按钮 ——
            new PermDef("查询账户", ACCOUNT_LIST, PermissionType.BUTTON, MENU_ACCOUNT, 1),
            new PermDef("新建账户", ACCOUNT_CREATE, PermissionType.BUTTON, MENU_ACCOUNT, 2),
            new PermDef("编辑账户", ACCOUNT_EDIT, PermissionType.BUTTON, MENU_ACCOUNT, 3),
            new PermDef("启用账户", ACCOUNT_ENABLE, PermissionType.BUTTON, MENU_ACCOUNT, 5),
            new PermDef("禁用账户", ACCOUNT_DISABLE, PermissionType.BUTTON, MENU_ACCOUNT, 6),
            new PermDef("解锁账户", ACCOUNT_UNLOCK, PermissionType.BUTTON, MENU_ACCOUNT, 7),
            new PermDef("重置密码", ACCOUNT_RESET_PWD, PermissionType.BUTTON, MENU_ACCOUNT, 8),
            new PermDef("分配应用", ACCOUNT_APP_ASSIGN, PermissionType.BUTTON, MENU_ACCOUNT, 10),
            // —— 角色按钮 ——
            new PermDef("查询角色", ROLE_LIST, PermissionType.BUTTON, MENU_ROLE, 1),
            new PermDef("新建角色", ROLE_CREATE, PermissionType.BUTTON, MENU_ROLE, 2),
            new PermDef("编辑角色", ROLE_EDIT, PermissionType.BUTTON, MENU_ROLE, 3),
            new PermDef("删除角色", ROLE_DELETE, PermissionType.BUTTON, MENU_ROLE, 4),
            new PermDef("分配权限", ROLE_ASSIGN, PermissionType.BUTTON, MENU_ROLE, 5),
            // —— 权限按钮 ——
            new PermDef("查看权限", PERMISSION_LIST, PermissionType.BUTTON, MENU_PERMISSION, 1),
            new PermDef("新建权限", PERMISSION_CREATE, PermissionType.BUTTON, MENU_PERMISSION, 2),
            new PermDef("编辑权限", PERMISSION_EDIT, PermissionType.BUTTON, MENU_PERMISSION, 3),
            new PermDef("删除权限", PERMISSION_DELETE, PermissionType.BUTTON, MENU_PERMISSION, 4),
            // —— 应用按钮 ——
            new PermDef("查询应用", APP_LIST, PermissionType.BUTTON, MENU_APP, 1),
            new PermDef("新建应用", APP_CREATE, PermissionType.BUTTON, MENU_APP, 2),
            new PermDef("编辑应用", APP_EDIT, PermissionType.BUTTON, MENU_APP, 3),
            new PermDef("删除应用", APP_DELETE, PermissionType.BUTTON, MENU_APP, 4),
            new PermDef("重置应用密钥", APP_SECRET_RESET, PermissionType.BUTTON, MENU_APP, 5),
            new PermDef("停用 / 启用应用", APP_EDIT_TOGGLE, PermissionType.BUTTON, MENU_APP, 6)
    );

    private PermissionConstants() {
    }

    /**
     * 业务应用 ehr（人力中心）的内置权限。
     * <p>
     * 与 {@link #BUILTIN} 分开是因为 sso_permission 按 app_code 隔离：
     * 这些码只对 ehr 应用有意义，不能混进平台自身的权限清单。
     */
    public static final java.util.List<PermDef> EHR_BUILTIN = java.util.List.of(
            new PermDef("通知管理", EHR_MENU_ANNOUNCEMENT, PermissionType.MENU, null, 6),
            new PermDef("维护通知", EHR_ANNOUNCEMENT_MANAGE, PermissionType.BUTTON, EHR_MENU_ANNOUNCEMENT, 1),
            new PermDef("查看全部离职申请", EHR_RESIGN_VIEW_ALL, PermissionType.BUTTON, "resign", 2),
            new PermDef("查看全部转正申请", EHR_REGULARIZE_VIEW_ALL, PermissionType.BUTTON, "regularize", 2),
            new PermDef("我的加班", EHR_ATTENDANCE_OVERTIME_MINE, PermissionType.TAB, "attendance:overtime", 0),
            new PermDef("团队加班", EHR_ATTENDANCE_OVERTIME_TEAM, PermissionType.TAB, "attendance:overtime", 1),
            new PermDef("全部加班", EHR_ATTENDANCE_OVERTIME_ALL, PermissionType.TAB, "attendance:overtime", 2),
            new PermDef("刷新加班", EHR_ATTENDANCE_OVERTIME_REFRESH, PermissionType.BUTTON, "attendance", 30),
            new PermDef("查看加班", EHR_ATTENDANCE_OVERTIME_VIEW, PermissionType.BUTTON, "attendance", 31),
            new PermDef("加班审批详情", EHR_ATTENDANCE_OVERTIME_APPROVAL_DETAIL, PermissionType.BUTTON, "attendance", 32),
            new PermDef("刷新月度考勤", EHR_ATTENDANCE_MONTHLY_REFRESH, PermissionType.BUTTON, "attendance", 33),
            new PermDef("刷新我的考勤", EHR_ATTENDANCE_MY_REFRESH, PermissionType.BUTTON, "attendance", 34),
            new PermDef("查询日结果", EHR_ATTENDANCE_DAILY_QUERY, PermissionType.BUTTON, "attendance", 35),
            new PermDef("查询打卡记录", EHR_ATTENDANCE_PUNCHES_QUERY, PermissionType.BUTTON, "attendance", 36),
            new PermDef("查询补卡审批", EHR_ATTENDANCE_CORRECTIONS_QUERY, PermissionType.BUTTON, "attendance", 37),
            new PermDef("查看补卡", EHR_ATTENDANCE_CORRECTIONS_VIEW, PermissionType.BUTTON, "attendance", 38),
            new PermDef("补卡审批详情", EHR_ATTENDANCE_CORRECTIONS_APPROVAL_DETAIL, PermissionType.BUTTON, "attendance", 39),
            new PermDef("刷新考勤规则", EHR_ATTENDANCE_RULES_REFRESH, PermissionType.BUTTON, "attendance", 40),
            new PermDef("刷新工作日历", EHR_ATTENDANCE_CALENDAR_REFRESH, PermissionType.BUTTON, "attendance", 41),
            new PermDef("刷新年假策略", EHR_ATTENDANCE_ANNUAL_REFRESH, PermissionType.BUTTON, "attendance", 42),
            new PermDef("刷新招聘", EHR_RECRUIT_REFRESH, PermissionType.BUTTON, "recruit", 24),
            new PermDef("查看候选人", EHR_RECRUIT_BOARD_CANDIDATE_VIEW, PermissionType.BUTTON, "recruit", 25),
            new PermDef("候选人详情", EHR_RECRUIT_BOARD_CANDIDATE_DETAIL, PermissionType.BUTTON, "recruit", 26),
            new PermDef("看板审批详情", EHR_RECRUIT_BOARD_APPROVAL_DETAIL, PermissionType.BUTTON, "recruit", 27),
            new PermDef("Offer 审批详情", EHR_RECRUIT_OFFERS_APPROVAL_DETAIL, PermissionType.BUTTON, "recruit", 28)
    );

    /* ---------- 业务应用 openapi（接口开放平台）的内置权限 ---------- */

    /** 开放平台的权限域：开放 API 的调用权限码全部注册在该 app_code 下 */
    public static final String OPENAPI_APP = "openapi";
    /* —— 管理端菜单（平台管理员在统一登录中心给运营人员分配） —— */
    public static final String OPENAPI_MENU_DASHBOARD = "openapi:dashboard";
    public static final String OPENAPI_MENU_ENDPOINT = "openapi:endpoint";
    public static final String OPENAPI_MENU_APP = "openapi:app";
    public static final String OPENAPI_MENU_CHANNEL = "openapi:channel";
    public static final String OPENAPI_MENU_LOG = "openapi:log";
    public static final String OPENAPI_MENU_STAT = "openapi:stat";
    public static final String OPENAPI_MENU_SETTING = "openapi:setting";
    /* —— 管理端按钮 —— */
    public static final String OPENAPI_ENDPOINT_LIST = "openapi:endpoint:list";
    public static final String OPENAPI_ENDPOINT_CREATE = "openapi:endpoint:create";
    public static final String OPENAPI_ENDPOINT_EDIT = "openapi:endpoint:edit";
    public static final String OPENAPI_ENDPOINT_TOGGLE = "openapi:endpoint:toggle";
    public static final String OPENAPI_ENDPOINT_DELETE = "openapi:endpoint:delete";
    public static final String OPENAPI_APP_LIST = "openapi:app:list";
    public static final String OPENAPI_APP_CREATE = "openapi:app:create";
    public static final String OPENAPI_APP_EDIT = "openapi:app:edit";
    public static final String OPENAPI_APP_DELETE = "openapi:app:delete";
    public static final String OPENAPI_APP_AUTH = "openapi:app:auth";
    public static final String OPENAPI_APP_SECRET_RESET = "openapi:app:secret:reset";
    public static final String OPENAPI_APP_TOGGLE = "openapi:app:toggle";
    public static final String OPENAPI_CHANNEL_LIST = "openapi:channel:list";
    public static final String OPENAPI_CHANNEL_CREATE = "openapi:channel:create";
    public static final String OPENAPI_CHANNEL_EDIT = "openapi:channel:edit";
    public static final String OPENAPI_CHANNEL_CREDENTIAL = "openapi:channel:credential";
    public static final String OPENAPI_CHANNEL_DELETE = "openapi:channel:delete";
    public static final String OPENAPI_LOG_LIST = "openapi:log:list";
    public static final String OPENAPI_LOG_DETAIL = "openapi:log:detail";
    public static final String OPENAPI_LOG_EXPORT = "openapi:log:export";
    public static final String OPENAPI_STAT_VIEW = "openapi:stat:view";
    public static final String OPENAPI_SETTING_EDIT = "openapi:setting:edit";
    public static final String OPENAPI_SETTING_REFRESH = "openapi:setting:refresh";
    /* —— 开放 API 调用权限（授权给第三方应用，无菜单，parentCode=null） —— */
    public static final String INBOUND_MASTER_LIST = "inbound:master:list";
    public static final String INBOUND_DICT_LIST = "inbound:dict:list";
    public static final String INBOUND_EMPLOYEE_LIST = "inbound:employee:list";
    public static final String INBOUND_ORG_TREE = "inbound:org:tree";
    public static final String OUTBOUND_EMAIL_INVOKE = "outbound:email:invoke";
    /** 文件服务对外开放 API 调用权限（注册在 openapi 域，授权给第三方应用） */
    public static final String INBOUND_FILE_UPLOAD = "inbound:file:upload";
    public static final String INBOUND_FILE_META = "inbound:file:meta";
    public static final String INBOUND_FILE_DOWNLOAD = "inbound:file:download";
    public static final String INBOUND_FILE_DELETE = "inbound:file:delete";

    /** 开放平台内置权限清单（管理端 + 四类进 + 一等出），幂等播种到 sso_permission(app_code='openapi') */
    public static final java.util.List<PermDef> OPENAPI_BUILTIN = java.util.List.of(
            new PermDef("接口开放平台-概览", OPENAPI_MENU_DASHBOARD, PermissionType.MENU, null, 1),
            new PermDef("API 管理", OPENAPI_MENU_ENDPOINT, PermissionType.MENU, null, 2),
            new PermDef("对接应用", OPENAPI_MENU_APP, PermissionType.MENU, null, 3),
            new PermDef("出站渠道", OPENAPI_MENU_CHANNEL, PermissionType.MENU, null, 4),
            new PermDef("调用日志", OPENAPI_MENU_LOG, PermissionType.MENU, null, 5),
            new PermDef("统计报表", OPENAPI_MENU_STAT, PermissionType.MENU, null, 6),
            new PermDef("平台设置", OPENAPI_MENU_SETTING, PermissionType.MENU, null, 7),
            new PermDef("查看开放 API", OPENAPI_ENDPOINT_LIST, PermissionType.BUTTON, OPENAPI_MENU_ENDPOINT, 1),
            new PermDef("新建开放 API", OPENAPI_ENDPOINT_CREATE, PermissionType.BUTTON, OPENAPI_MENU_ENDPOINT, 2),
            new PermDef("编辑开放 API", OPENAPI_ENDPOINT_EDIT, PermissionType.BUTTON, OPENAPI_MENU_ENDPOINT, 3),
            new PermDef("启停开放 API", OPENAPI_ENDPOINT_TOGGLE, PermissionType.BUTTON, OPENAPI_MENU_ENDPOINT, 4),
            new PermDef("删除开放 API", OPENAPI_ENDPOINT_DELETE, PermissionType.BUTTON, OPENAPI_MENU_ENDPOINT, 5),
            new PermDef("查看对接应用", OPENAPI_APP_LIST, PermissionType.BUTTON, OPENAPI_MENU_APP, 1),
            new PermDef("新增对接应用", OPENAPI_APP_CREATE, PermissionType.BUTTON, OPENAPI_MENU_APP, 2),
            new PermDef("编辑对接应用", OPENAPI_APP_EDIT, PermissionType.BUTTON, OPENAPI_MENU_APP, 3),
            new PermDef("删除对接应用", OPENAPI_APP_DELETE, PermissionType.BUTTON, OPENAPI_MENU_APP, 4),
            new PermDef("配置接口授权", OPENAPI_APP_AUTH, PermissionType.BUTTON, OPENAPI_MENU_APP, 5),
            new PermDef("重置应用密钥", OPENAPI_APP_SECRET_RESET, PermissionType.BUTTON, OPENAPI_MENU_APP, 6),
            new PermDef("启停应用", OPENAPI_APP_TOGGLE, PermissionType.BUTTON, OPENAPI_MENU_APP, 7),
            new PermDef("查看出站渠道", OPENAPI_CHANNEL_LIST, PermissionType.BUTTON, OPENAPI_MENU_CHANNEL, 1),
            new PermDef("新建渠道", OPENAPI_CHANNEL_CREATE, PermissionType.BUTTON, OPENAPI_MENU_CHANNEL, 2),
            new PermDef("编辑渠道", OPENAPI_CHANNEL_EDIT, PermissionType.BUTTON, OPENAPI_MENU_CHANNEL, 3),
            new PermDef("维护渠道凭证", OPENAPI_CHANNEL_CREDENTIAL, PermissionType.BUTTON, OPENAPI_MENU_CHANNEL, 4),
            new PermDef("删除渠道", OPENAPI_CHANNEL_DELETE, PermissionType.BUTTON, OPENAPI_MENU_CHANNEL, 5),
            new PermDef("查询调用日志", OPENAPI_LOG_LIST, PermissionType.BUTTON, OPENAPI_MENU_LOG, 1),
            new PermDef("查看报文详情", OPENAPI_LOG_DETAIL, PermissionType.BUTTON, OPENAPI_MENU_LOG, 2),
            new PermDef("导出日志", OPENAPI_LOG_EXPORT, PermissionType.BUTTON, OPENAPI_MENU_LOG, 3),
            new PermDef("查看统计报表", OPENAPI_STAT_VIEW, PermissionType.BUTTON, OPENAPI_MENU_STAT, 1),
            new PermDef("修改平台设置", OPENAPI_SETTING_EDIT, PermissionType.BUTTON, OPENAPI_MENU_SETTING, 1),
            new PermDef("刷新1", OPENAPI_SETTING_REFRESH, PermissionType.BUTTON, OPENAPI_MENU_SETTING, 0)
            // 开放 API 调用权限（inbound:* / outbound:*）不进入用户 RBAC：
            // 由开放平台应用凭证 + api_client_app_permission 授权，不放进 sso_permission。
    );

    /* ---------- 业务应用 file（统一文件服务）的内置权限 ---------- */

    /** 文件服务的权限域 */
    public static final String FILE_APP = "file";
    /* —— 管理端菜单 —— */
    public static final String FILE_MENU_OVERVIEW = "file:overview";
    public static final String FILE_MENU_FILES = "file:files";
    public static final String FILE_MENU_POLICY = "file:policy";
    /* —— 管理端按钮 —— */
    public static final String FILE_OVERVIEW_VIEW = "file:overview";
    public static final String FILE_LIST = "file:files";
    public static final String FILE_UPLOAD = "file:upload";
    public static final String FILE_DOWNLOAD = "file:download";
    public static final String FILE_DELETE = "file:delete";
    public static final String FILE_FILES_PREVIEW = "file:files:preview";
    public static final String FILE_DOWNLOAD_SHARE = "file:download:share";
    public static final String FILE_DOWNLOAD_WITHDRAW = "file:download:withdraw";
    public static final String FILE_DOWNLOAD_COPY_LINK = "file:download:copy-link";
    public static final String FILE_DOWNLOAD_OPEN = "file:download:open";
    public static final String FILE_DELETE_RESTORE = "file:delete:restore";
    public static final String FILE_DELETE_PURGE = "file:delete:purge";
    public static final String FILE_POLICY_EDIT_EDIT = "file:policy:edit:edit";
    public static final String FILE_POLICY_LIST = "file:policy:list";
    public static final String FILE_POLICY_EDIT = "file:policy:edit";
    /* —— 附件设置（水印 + 其他附件设置）—— */
    public static final String FILE_MENU_ATTACHMENT_SETTING = "file:attachment-setting";
    public static final String FILE_WATERMARK_VIEW = "file:watermark:view";
    public static final String FILE_WATERMARK_EDIT = "file:watermark:edit";
    public static final String FILE_WATERMARK_EDIT_WATERMARK = "file:watermark:edit:watermark";
    public static final String FILE_WATERMARK_EDIT_SAVE = "file:watermark:edit:save";
    public static final String FILE_WATERMARK_EDIT_EDIT = "file:watermark:edit:edit";
    public static final String FILE_WATERMARK_EDIT_DELETE = "file:watermark:edit:delete";

    public static final java.util.List<PermDef> FILE_BUILTIN = java.util.List.of(
            new PermDef("统一文件服务-概览", FILE_MENU_OVERVIEW, PermissionType.MENU, null, 1),
            new PermDef("文件管理", FILE_MENU_FILES, PermissionType.MENU, null, 2),
            new PermDef("存储策略", FILE_MENU_POLICY, PermissionType.MENU, null, 3),
            new PermDef("附件设置", FILE_MENU_ATTACHMENT_SETTING, PermissionType.MENU, null, 4),
            new PermDef("查看概览", FILE_OVERVIEW_VIEW, PermissionType.BUTTON, FILE_MENU_OVERVIEW, 1),
            new PermDef("查看文件列表", FILE_LIST, PermissionType.BUTTON, FILE_MENU_FILES, 1),
            new PermDef("上传文件", FILE_UPLOAD, PermissionType.BUTTON, FILE_MENU_FILES, 2),
            new PermDef("下载文件", FILE_DOWNLOAD, PermissionType.BUTTON, FILE_MENU_FILES, 3),
            new PermDef("删除文件", FILE_DELETE, PermissionType.BUTTON, FILE_MENU_FILES, 4),
            new PermDef("查看存储策略", FILE_POLICY_LIST, PermissionType.BUTTON, FILE_MENU_POLICY, 1),
            new PermDef("编辑存储策略", FILE_POLICY_EDIT, PermissionType.BUTTON, FILE_MENU_POLICY, 2),
            new PermDef("查看附件设置", FILE_WATERMARK_VIEW, PermissionType.BUTTON, FILE_MENU_ATTACHMENT_SETTING, 1),
            new PermDef("编辑附件设置", FILE_WATERMARK_EDIT, PermissionType.BUTTON, FILE_MENU_ATTACHMENT_SETTING, 2)
    );

    /* ---------- 业务应用 audit（统一审计中心）的内置权限 ---------- */

    public static final String AUDIT_APP = "audit";
    /* —— 管理端菜单 —— */
    public static final String AUDIT_MENU_OVERVIEW = "audit:overview";
    public static final String AUDIT_MENU_EVENTS = "audit:events";
    public static final String AUDIT_MENU_LOGIN = "audit:login";
    public static final String AUDIT_MENU_SYSTEM_LOG = "audit:system-log";
    public static final String AUDIT_MENU_SETTING = "audit:setting";
    /* —— 管理端按钮 —— */
    public static final String AUDIT_OVERVIEW_VIEW = "audit:overview:view";
    public static final String AUDIT_EVENTS_LIST = "audit:events:list";
    public static final String AUDIT_EVENTS_EXPORT = "audit:events:export";
    public static final String AUDIT_LOGIN_LIST = "audit:login:list";
    public static final String AUDIT_SYSTEM_LOG_LIST = "audit:system-log:list";
    public static final String AUDIT_SETTING_VIEW = "audit:setting:view";
    public static final String AUDIT_SETTING_EDIT = "audit:setting:edit";
    /* 全局设置页分区可见性（编辑统一由 AUDIT_SETTING_EDIT 控制） */
    public static final String AUDIT_SETTING_COLLECT = "audit:setting:collect";
    public static final String AUDIT_SETTING_IGNORE = "audit:setting:ignore";
    public static final String AUDIT_SETTING_RETENTION = "audit:setting:retention";
    public static final String AUDIT_SETTING_PRIVACY = "audit:setting:privacy";
    public static final String AUDIT_SETTING_EXPORT = "audit:setting:export";

    public static final java.util.List<PermDef> AUDIT_BUILTIN = java.util.List.of(
            new PermDef("统一审计中心-概览", AUDIT_MENU_OVERVIEW, PermissionType.MENU, null, 1),
            new PermDef("审计事件", AUDIT_MENU_EVENTS, PermissionType.MENU, null, 2),
            new PermDef("登录审计", AUDIT_MENU_LOGIN, PermissionType.MENU, null, 3),
            new PermDef("系统日志", AUDIT_MENU_SYSTEM_LOG, PermissionType.MENU, null, 4),
            new PermDef("全局设置", AUDIT_MENU_SETTING, PermissionType.MENU, null, 5),
            new PermDef("查看概览", AUDIT_OVERVIEW_VIEW, PermissionType.BUTTON, AUDIT_MENU_OVERVIEW, 1),
            new PermDef("查询审计事件", AUDIT_EVENTS_LIST, PermissionType.BUTTON, AUDIT_MENU_EVENTS, 1),
            new PermDef("导出审计事件", AUDIT_EVENTS_EXPORT, PermissionType.BUTTON, AUDIT_MENU_EVENTS, 2),
            new PermDef("查询登录审计", AUDIT_LOGIN_LIST, PermissionType.BUTTON, AUDIT_MENU_LOGIN, 1),
            new PermDef("查询系统日志", AUDIT_SYSTEM_LOG_LIST, PermissionType.BUTTON, AUDIT_MENU_SYSTEM_LOG, 1),
            new PermDef("查看全局设置", AUDIT_SETTING_VIEW, PermissionType.BUTTON, AUDIT_MENU_SETTING, 1),
            new PermDef("编辑全局设置", AUDIT_SETTING_EDIT, PermissionType.BUTTON, AUDIT_MENU_SETTING, 2),
            new PermDef("设置-采集策略", AUDIT_SETTING_COLLECT, PermissionType.BUTTON, AUDIT_MENU_SETTING, 3),
            new PermDef("设置-忽略规则", AUDIT_SETTING_IGNORE, PermissionType.BUTTON, AUDIT_MENU_SETTING, 4),
            new PermDef("设置-留存与清理", AUDIT_SETTING_RETENTION, PermissionType.BUTTON, AUDIT_MENU_SETTING, 5),
            new PermDef("设置-脱敏与隐私", AUDIT_SETTING_PRIVACY, PermissionType.BUTTON, AUDIT_MENU_SETTING, 6),
            new PermDef("设置-导出与合规", AUDIT_SETTING_EXPORT, PermissionType.BUTTON, AUDIT_MENU_SETTING, 7)
    );

    /* ---------- 业务应用 meeting（会议室管理）的内置权限 ---------- */

    /** 会议室管理的权限域（sso_application.code / sso_permission.app_code） */
    public static final String MEETING_APP = "meeting";
    /* —— 菜单（页面级：概览 / 位置维护 / 会议室维护 / 会议室预定 / 我的预定） —— */
    public static final String MEETING_OVERVIEW_VIEW = "meeting:overview:view";
    public static final String MEETING_ROOM_LIST = "meeting:room:list";
    public static final String MEETING_ROOM_ROOMS = "meeting:room:rooms";
    public static final String MEETING_ROOM_EDIT = "meeting:room:edit";
    public static final String MEETING_ROOM_LOCATION_REFRESH = "meeting:room:location-refresh";
    public static final String MEETING_ROOM_LOCATION_FLOOR_CREATE = "meeting:room:location-floor-create";
    public static final String MEETING_ROOM_LOCATION_EDIT = "meeting:room:location-edit";
    public static final String MEETING_ROOM_LOCATION_TOGGLE = "meeting:room:location-toggle";
    public static final String MEETING_ROOM_LOCATION_DELETE = "meeting:room:location-delete";
    public static final String MEETING_ROOM_CREATE = "meeting:room:create";
    public static final String MEETING_ROOM_ROOMS_REFRESH = "meeting:room:rooms-refresh";
    public static final String MEETING_ROOM_ROOMS_EDIT = "meeting:room:rooms-edit";
    public static final String MEETING_ROOM_ROOMS_MAINTAIN = "meeting:room:rooms-maintain";
    public static final String MEETING_ROOM_ROOMS_DISABLE = "meeting:room:rooms-disable";
    public static final String MEETING_ROOM_ROOMS_RESTORE = "meeting:room:rooms-restore";
    public static final String MEETING_ROOM_ROOMS_DELETE = "meeting:room:rooms-delete";
    public static final String MEETING_BOOKING_VIEW = "meeting:booking:view";
    public static final String MEETING_BOOKING_LIST = "meeting:booking:list";
    /* —— 按钮级 —— */
    public static final String MEETING_BOOKING_CREATE = "meeting:booking:create";
    public static final String MEETING_BOOKING_MY_DETAIL = "meeting:booking:my-detail";
    public static final String MEETING_BOOKING_EDIT = "meeting:booking:edit";
    public static final String MEETING_BOOKING_CHECKIN = "meeting:booking:checkin";
    public static final String MEETING_BOOKING_EXTEND = "meeting:booking:extend";
    public static final String MEETING_BOOKING_CANCEL = "meeting:booking:cancel";
    public static final String MEETING_BOOKING_RELEASE = "meeting:booking:release";
    /* —— 统计：爽约记录（全员）/ 全部爽约与使用率（仅会议室管理员） —— */
    public static final String MEETING_NOSHOW_VIEW = "meeting:noshow:view";
    public static final String MEETING_NOSHOW_ALL = "meeting:noshow:all";
    public static final String MEETING_USAGE_VIEW = "meeting:usage:view";

    /**
     * 会议室管理内置权限：6 个菜单 + 7 个按钮。
     * <p>位置维护与会议室维护共用 room:list 父级；预定页按钮挂 booking:view；
     * 我的预定页按钮挂 booking:list；查看全部爽约挂 noshow:view。超管全量授权由 initSuperAdmin 覆盖。
     */
    public static final java.util.List<PermDef> MEETING_BUILTIN = java.util.List.of(
            new PermDef("概览", MEETING_OVERVIEW_VIEW, PermissionType.MENU, null, 1),
            new PermDef("位置与会议室维护", MEETING_ROOM_LIST, PermissionType.MENU, null, 2),
            new PermDef("会议室预定", MEETING_BOOKING_VIEW, PermissionType.MENU, null, 3),
            new PermDef("我的预定", MEETING_BOOKING_LIST, PermissionType.MENU, null, 4),
            new PermDef("爽约记录", MEETING_NOSHOW_VIEW, PermissionType.MENU, null, 5),
            new PermDef("会议室使用率", MEETING_USAGE_VIEW, PermissionType.MENU, null, 6),
            new PermDef("会议室维护", MEETING_ROOM_ROOMS, PermissionType.MENU, null, 7),
            new PermDef("维护位置与会议室", MEETING_ROOM_EDIT, PermissionType.BUTTON, MEETING_ROOM_LIST, 1),
            new PermDef("刷新位置维护", MEETING_ROOM_LOCATION_REFRESH, PermissionType.BUTTON, MEETING_ROOM_LIST, 2),
            new PermDef("新增楼层", MEETING_ROOM_LOCATION_FLOOR_CREATE, PermissionType.BUTTON, MEETING_ROOM_LIST, 3),
            new PermDef("编辑位置", MEETING_ROOM_LOCATION_EDIT, PermissionType.BUTTON, MEETING_ROOM_LIST, 4),
            new PermDef("停用/恢复位置", MEETING_ROOM_LOCATION_TOGGLE, PermissionType.BUTTON, MEETING_ROOM_LIST, 5),
            new PermDef("删除位置", MEETING_ROOM_LOCATION_DELETE, PermissionType.BUTTON, MEETING_ROOM_LIST, 6),
            new PermDef("新增会议室", MEETING_ROOM_CREATE, PermissionType.BUTTON, MEETING_ROOM_ROOMS, 0),
            new PermDef("刷新会议室维护", MEETING_ROOM_ROOMS_REFRESH, PermissionType.BUTTON, MEETING_ROOM_ROOMS, 1),
            new PermDef("编辑会议室", MEETING_ROOM_ROOMS_EDIT, PermissionType.BUTTON, MEETING_ROOM_ROOMS, 2),
            new PermDef("维护会议室", MEETING_ROOM_ROOMS_MAINTAIN, PermissionType.BUTTON, MEETING_ROOM_ROOMS, 3),
            new PermDef("停用会议室", MEETING_ROOM_ROOMS_DISABLE, PermissionType.BUTTON, MEETING_ROOM_ROOMS, 4),
            new PermDef("恢复可用会议室", MEETING_ROOM_ROOMS_RESTORE, PermissionType.BUTTON, MEETING_ROOM_ROOMS, 5),
            new PermDef("删除会议室", MEETING_ROOM_ROOMS_DELETE, PermissionType.BUTTON, MEETING_ROOM_ROOMS, 6),
            new PermDef("新建/修改预定", MEETING_BOOKING_CREATE, PermissionType.BUTTON, MEETING_BOOKING_VIEW, 1),
            new PermDef("详情", MEETING_BOOKING_MY_DETAIL, PermissionType.BUTTON, MEETING_BOOKING_LIST, 2),
            new PermDef("修改预定", MEETING_BOOKING_EDIT, PermissionType.BUTTON, MEETING_BOOKING_LIST, 3),
            new PermDef("签到", MEETING_BOOKING_CHECKIN, PermissionType.BUTTON, MEETING_BOOKING_LIST, 1),
            new PermDef("延时", MEETING_BOOKING_EXTEND, PermissionType.BUTTON, MEETING_BOOKING_LIST, 2),
            new PermDef("取消预定", MEETING_BOOKING_CANCEL, PermissionType.BUTTON, MEETING_BOOKING_LIST, 3),
            new PermDef("释放会议室", MEETING_BOOKING_RELEASE, PermissionType.BUTTON, MEETING_BOOKING_LIST, 4),
            new PermDef("查看全部爽约", MEETING_NOSHOW_ALL, PermissionType.BUTTON, MEETING_NOSHOW_VIEW, 1)
    );

    /**
     * 默认角色授权：全员基础预定 + 我的爽约；会议室管理员额外拿到维护与使用统计。
     * 与 deploy/sql/20-meeting-admin-stats.sql 保持一致，只增不减。
     */
    public static final java.util.List<String> MEETING_SELF_ROLE_CODES = java.util.List.of("EMPLOYEE_SELF");
    public static final String[] MEETING_SELF_PERMISSIONS = {
            MEETING_OVERVIEW_VIEW, MEETING_BOOKING_VIEW, MEETING_BOOKING_LIST,
            MEETING_BOOKING_CREATE, MEETING_BOOKING_CHECKIN, MEETING_BOOKING_CANCEL,
            MEETING_NOSHOW_VIEW
    };
    public static final java.util.List<String> MEETING_ADMIN_ROLE_CODES = java.util.List.of("MEETING_ADMIN");
    public static final String[] MEETING_ADMIN_PERMISSIONS = {
            MEETING_NOSHOW_ALL, MEETING_USAGE_VIEW
    };
    public static final java.util.List<String> MEETING_USER_ROLE_CODES = java.util.List.of("MEETING_USER");
    public static final String[] MEETING_USER_PERMISSIONS = { MEETING_NOSHOW_VIEW };

    /* ---------- 业务应用 finance（北极星账）的内置权限 ---------- */

    public static final String FINANCE_APP = "finance";
    public static final String FINANCE_OVERVIEW_VIEW = "finance:overview:view";
    public static final String FINANCE_VOUCHER_LIST = "finance:voucher:list";
    public static final String FINANCE_VOUCHER_EDIT = "finance:voucher:edit";
    public static final String FINANCE_EXPENSE_LIST = "finance:expense:list";
    public static final String FINANCE_EXPENSE_CREATE = "finance:expense:create";
    public static final String FINANCE_EXPENSE_AUDIT = "finance:expense:audit";
    public static final String FINANCE_BUDGET_VIEW = "finance:budget:view";
    public static final String FINANCE_BUDGET_EDIT = "finance:budget:edit";
    public static final String FINANCE_AR_AP_LIST = "finance:ar-ap:list";
    public static final String FINANCE_AR_AP_WRITE = "finance:ar-ap:write";
    public static final String FINANCE_REPORT_VIEW = "finance:report:view";
    public static final String FINANCE_MASTER_LIST = "finance:master:list";
    public static final String FINANCE_ACCOUNT_SUBJECT_LIST = "finance:account-subject:list";
    public static final String FINANCE_ACCOUNT_SUBJECT_EDIT = "finance:account-subject:edit";
    public static final String FINANCE_BUDGET_SUBJECT_LIST = "finance:budget-subject:list";
    public static final String FINANCE_BUDGET_SUBJECT_EDIT = "finance:budget-subject:edit";
    public static final String FINANCE_SALARY_VIEW = "finance:salary:view";
    public static final String FINANCE_BANK_VIEW = "finance:bank:view";

    public static final java.util.List<PermDef> FINANCE_BUILTIN = java.util.List.of(
            new PermDef("财务概览", FINANCE_OVERVIEW_VIEW, PermissionType.MENU, null, 1),
            new PermDef("凭证管理", FINANCE_VOUCHER_LIST, PermissionType.MENU, null, 2),
            new PermDef("费用报销", FINANCE_EXPENSE_LIST, PermissionType.MENU, null, 3),
            new PermDef("预算管理", FINANCE_BUDGET_VIEW, PermissionType.MENU, null, 4),
            new PermDef("应收应付", FINANCE_AR_AP_LIST, PermissionType.MENU, null, 5),
            new PermDef("财务报表", FINANCE_REPORT_VIEW, PermissionType.MENU, null, 6),
            new PermDef("主数据维护", FINANCE_MASTER_LIST, PermissionType.MENU, null, 7),
            new PermDef("会计科目", FINANCE_ACCOUNT_SUBJECT_LIST, PermissionType.MENU, FINANCE_MASTER_LIST, 1),
            new PermDef("预算科目", FINANCE_BUDGET_SUBJECT_LIST, PermissionType.MENU, FINANCE_MASTER_LIST, 2),
            new PermDef("新增/编辑凭证", FINANCE_VOUCHER_EDIT, PermissionType.BUTTON, FINANCE_VOUCHER_LIST, 1),
            new PermDef("发起报销", FINANCE_EXPENSE_CREATE, PermissionType.BUTTON, FINANCE_EXPENSE_LIST, 1),
            new PermDef("报销审批", FINANCE_EXPENSE_AUDIT, PermissionType.BUTTON, FINANCE_EXPENSE_LIST, 2),
            new PermDef("维护预算", FINANCE_BUDGET_EDIT, PermissionType.BUTTON, FINANCE_BUDGET_VIEW, 1),
            new PermDef("应收应付核销", FINANCE_AR_AP_WRITE, PermissionType.BUTTON, FINANCE_AR_AP_LIST, 1),
            new PermDef("维护会计科目", FINANCE_ACCOUNT_SUBJECT_EDIT, PermissionType.BUTTON, FINANCE_ACCOUNT_SUBJECT_LIST, 1),
            new PermDef("维护预算科目", FINANCE_BUDGET_SUBJECT_EDIT, PermissionType.BUTTON, FINANCE_BUDGET_SUBJECT_LIST, 1),
            new PermDef("查看薪资明文", FINANCE_SALARY_VIEW, PermissionType.BUTTON, FINANCE_OVERVIEW_VIEW, 1),
            new PermDef("查看银行账号", FINANCE_BANK_VIEW, PermissionType.BUTTON, FINANCE_AR_AP_LIST, 2)
    );

    /* ---------- 业务应用 contract（北极星契）的内置权限 ---------- */

    public static final String CONTRACT_APP = "contract";
    public static final String CONTRACT_PLAN_LIST = "contract:plan:list";
    public static final String CONTRACT_PLAN_EDIT = "contract:plan:edit";
    /** 采购计划草稿删除：独立按钮码，不复用新增/编辑权限 */
    public static final String CONTRACT_PLAN_LIST_DELETE = "contract:plan:list:delete";
    public static final String CONTRACT_PARTNER_LIST = "contract:partner:list";
    public static final String CONTRACT_PARTNER_EDIT = "contract:partner:edit";
    public static final String CONTRACT_MATERIAL_LIST = "contract:material:list";
    public static final String CONTRACT_MATERIAL_MAINTAIN_LIST = "contract:material-maintain:list";
    public static final String CONTRACT_MATERIAL_EDIT = "contract:material:edit";
    public static final String CONTRACT_MATERIAL_CATEGORY_ADD = "contract:material:category:add";
    public static final String CONTRACT_MATERIAL_CATEGORY_EDIT = "contract:material:category:edit";
    public static final String CONTRACT_MATERIAL_CATEGORY_STATUS = "contract:material:category:status";
    public static final String CONTRACT_MATERIAL_ADD = "contract:material:add";
    public static final String CONTRACT_PROJECT_LIST = "contract:project:list";
    public static final String CONTRACT_PROJECT_EDIT = "contract:project:edit";
    public static final String CONTRACT_LEDGER_LIST = "contract:ledger:list";
    public static final String CONTRACT_PURCHASE_LEDGER_LIST = "contract:ledger:purchase:list";
    public static final String CONTRACT_SALES_LEDGER_LIST = "contract:ledger:sales:list";
    public static final String CONTRACT_LEDGER_EDIT = "contract:ledger:edit";
    public static final String CONTRACT_LEDGER_EDIT_DELETE = "contract:ledger:edit:delete";
    public static final String CONTRACT_SALES_LEDGER_DELETE = "contract:ledger:sales:delete";
    public static final String CONTRACT_ITEM_EDIT = "contract:item:edit";
    public static final String CONTRACT_SIGN_EDIT = "contract:sign:edit";
    public static final String CONTRACT_PAYMENT_LIST = "contract:payment:list";
    public static final String CONTRACT_PAYMENT_PURCHASE_LIST = "contract:payment:purchase:list";
    public static final String CONTRACT_PAYMENT_SALES_LIST = "contract:payment:sales:list";
    public static final String CONTRACT_PAYMENT_EDIT = "contract:payment:edit";
    public static final String CONTRACT_PAYMENT_PURCHASE_DELETE = "contract:payment:purchase:list:delete";
    public static final String CONTRACT_PAYMENT_SALES_DELETE = "contract:payment:sales:list:delete";
    public static final String CONTRACT_PARTNER_BANK_VIEW = "contract:partner:bank:view";
    public static final String CONTRACT_PLAN_ATTACHMENT_UPLOAD = "contract:plan:attachment:upload";
    public static final String CONTRACT_LEDGER_ATTACHMENT_UPLOAD = "contract:ledger:attachment:upload";
    public static final String CONTRACT_ITEM_ATTACHMENT_UPLOAD = "contract:item:attachment:upload";
    public static final String CONTRACT_PAYMENT_ATTACHMENT_UPLOAD = "contract:payment:attachment:upload";
    public static final String CONTRACT_OVERVIEW_VIEW = "contract:overview:view";
    public static final String CONTRACT_BLACKLIST_LIST = "contract:blacklist:list";
    public static final String CONTRACT_BLACKLIST_EDIT = "contract:blacklist:edit";
    public static final String CONTRACT_BLACKLIST_SUBMIT = "contract:blacklist:submit";
    public static final String CONTRACT_BLACKLIST_RELEASE = "contract:blacklist:release";

    public static final java.util.List<PermDef> CONTRACT_BUILTIN = java.util.List.of(
            new PermDef("合同概览", CONTRACT_OVERVIEW_VIEW, PermissionType.MENU, null, 0),
            new PermDef("采购计划", CONTRACT_PLAN_LIST, PermissionType.MENU, null, 1),
            new PermDef("往来单位维护", CONTRACT_PARTNER_LIST, PermissionType.MENU, null, 2),
            new PermDef("物料库", CONTRACT_MATERIAL_LIST, PermissionType.MENU, null, 3),
            new PermDef("物料维护", CONTRACT_MATERIAL_MAINTAIN_LIST, PermissionType.MENU, null, 4),
            new PermDef("项目维护", CONTRACT_PROJECT_LIST, PermissionType.MENU, null, 5),
            new PermDef("合同台账", CONTRACT_LEDGER_LIST, PermissionType.MENU, null, 6),
            new PermDef("采购合同", CONTRACT_PURCHASE_LEDGER_LIST, PermissionType.MENU, CONTRACT_LEDGER_LIST, 1),
            new PermDef("销售合同", CONTRACT_SALES_LEDGER_LIST, PermissionType.MENU, CONTRACT_LEDGER_LIST, 2),
            new PermDef("收付款计划", CONTRACT_PAYMENT_LIST, PermissionType.MENU, null, 7),
            new PermDef("付款计划", CONTRACT_PAYMENT_PURCHASE_LIST, PermissionType.MENU, CONTRACT_PAYMENT_LIST, 1),
            new PermDef("收款计划", CONTRACT_PAYMENT_SALES_LIST, PermissionType.MENU, CONTRACT_PAYMENT_LIST, 2),
            new PermDef("供应商黑名单", CONTRACT_BLACKLIST_LIST, PermissionType.MENU, null, 8),
            new PermDef("新增/审批采购计划", CONTRACT_PLAN_EDIT, PermissionType.BUTTON, CONTRACT_PLAN_LIST, 1),
            new PermDef("维护往来单位", CONTRACT_PARTNER_EDIT, PermissionType.BUTTON, CONTRACT_PARTNER_LIST, 1),
            new PermDef("维护物料", CONTRACT_MATERIAL_EDIT, PermissionType.BUTTON, CONTRACT_MATERIAL_MAINTAIN_LIST, 1),
            new PermDef("新增分类", CONTRACT_MATERIAL_CATEGORY_ADD, PermissionType.BUTTON, CONTRACT_MATERIAL_LIST, 1),
            new PermDef("编辑删除分类", CONTRACT_MATERIAL_CATEGORY_EDIT, PermissionType.BUTTON, CONTRACT_MATERIAL_LIST, 2),
            new PermDef("停用启用分类", CONTRACT_MATERIAL_CATEGORY_STATUS, PermissionType.BUTTON, CONTRACT_MATERIAL_LIST, 3),
            new PermDef("新增物料", CONTRACT_MATERIAL_ADD, PermissionType.BUTTON, CONTRACT_MATERIAL_MAINTAIN_LIST, 2),
            new PermDef("维护项目", CONTRACT_PROJECT_EDIT, PermissionType.BUTTON, CONTRACT_PROJECT_LIST, 1),
            new PermDef("新增/编辑合同", CONTRACT_LEDGER_EDIT, PermissionType.BUTTON, CONTRACT_LEDGER_LIST, 1),
            new PermDef("采购合同草稿删除", CONTRACT_LEDGER_EDIT_DELETE, PermissionType.BUTTON, CONTRACT_PURCHASE_LEDGER_LIST, 10),
            new PermDef("销售合同草稿删除", CONTRACT_SALES_LEDGER_DELETE, PermissionType.BUTTON, CONTRACT_SALES_LEDGER_LIST, 10),
            new PermDef("维护合同清单", CONTRACT_ITEM_EDIT, PermissionType.BUTTON, CONTRACT_LEDGER_LIST, 2),
            new PermDef("到货签收", CONTRACT_SIGN_EDIT, PermissionType.BUTTON, CONTRACT_LEDGER_LIST, 5),
            new PermDef("发起付款", CONTRACT_PAYMENT_EDIT, PermissionType.BUTTON, CONTRACT_PAYMENT_LIST, 1),
            new PermDef("付款计划待申请删除", CONTRACT_PAYMENT_PURCHASE_DELETE, PermissionType.BUTTON, CONTRACT_PAYMENT_PURCHASE_LIST, 10),
            new PermDef("收款计划待申请删除", CONTRACT_PAYMENT_SALES_DELETE, PermissionType.BUTTON, CONTRACT_PAYMENT_SALES_LIST, 10),
            new PermDef("查看往来单位银行账号", CONTRACT_PARTNER_BANK_VIEW, PermissionType.BUTTON, CONTRACT_PARTNER_LIST, 2),
            new PermDef("上传采购计划附件", CONTRACT_PLAN_ATTACHMENT_UPLOAD, PermissionType.BUTTON, CONTRACT_PLAN_LIST, 2),
            new PermDef("删除采购计划草稿", CONTRACT_PLAN_LIST_DELETE, PermissionType.BUTTON, CONTRACT_PLAN_LIST, 10),
            new PermDef("上传合同附件", CONTRACT_LEDGER_ATTACHMENT_UPLOAD, PermissionType.BUTTON, CONTRACT_LEDGER_LIST, 3),
            new PermDef("上传验收凭证", CONTRACT_ITEM_ATTACHMENT_UPLOAD, PermissionType.BUTTON, CONTRACT_LEDGER_LIST, 4),
            new PermDef("上传付款凭证", CONTRACT_PAYMENT_ATTACHMENT_UPLOAD, PermissionType.BUTTON, CONTRACT_PAYMENT_LIST, 2),
            new PermDef("维护黑名单", CONTRACT_BLACKLIST_EDIT, PermissionType.BUTTON, CONTRACT_BLACKLIST_LIST, 1),
            new PermDef("提交黑名单审批", CONTRACT_BLACKLIST_SUBMIT, PermissionType.BUTTON, CONTRACT_BLACKLIST_LIST, 2),
            new PermDef("移出黑名单", CONTRACT_BLACKLIST_RELEASE, PermissionType.BUTTON, CONTRACT_BLACKLIST_LIST, 3)
    );

    /* ---------- 业务应用 wiki（北极星知）的内置权限 ---------- */

    public static final String WIKI_APP = "wiki";
    public static final String WIKI_OVERVIEW_VIEW = "wiki:overview:view";
    public static final String WIKI_BROWSE_LIST = "wiki:browse:list";
    public static final String WIKI_ARTICLE_LIST = "wiki:article:list";
    public static final String WIKI_TEMPLATE_LIST = "wiki:template:list";
    public static final String WIKI_TOPIC_LIST = "wiki:topic:list";
    public static final String WIKI_FAVORITE_LIST = "wiki:favorite:list";
    public static final String WIKI_STATS_LIST = "wiki:stats:list";
    public static final String WIKI_BROWSE_DOWNLOAD = "wiki:browse:download";
    public static final String WIKI_ARTICLE_CREATE = "wiki:article:create";
    public static final String WIKI_ARTICLE_EDIT = "wiki:article:edit";
    public static final String WIKI_ARTICLE_SUBMIT = "wiki:article:submit";
    public static final String WIKI_ARTICLE_DELETE = "wiki:article:delete";
    public static final String WIKI_ARTICLE_ATTACHMENT_UPLOAD = "wiki:article:attachment:upload";
    public static final String WIKI_DIR_EDIT = "wiki:article:list:kb-manage";
    public static final String WIKI_TEMPLATE_EDIT = "wiki:template:edit";
    public static final String WIKI_TOPIC_EDIT = "wiki:topic:edit";
    public static final String WIKI_FAVORITE_EDIT = "wiki:favorite:edit";
    public static final String WIKI_AUDIT_EXPORT = "wiki:audit:export";

    /**
     * 知识库内置权限：7 个菜单 + 11 个按钮。菜单与前端路由一一对应，
     * 按钮挂所属菜单；接口 @Permit 使用同一字符串。
     */
    public static final java.util.List<PermDef> WIKI_BUILTIN = java.util.List.of(
            new PermDef("知识工作台", WIKI_OVERVIEW_VIEW, PermissionType.MENU, null, 0),
            new PermDef("知识浏览", WIKI_BROWSE_LIST, PermissionType.MENU, null, 1),
            new PermDef("知识管理", WIKI_ARTICLE_LIST, PermissionType.MENU, null, 2),
            new PermDef("知识模板", WIKI_TEMPLATE_LIST, PermissionType.MENU, null, 3),
            new PermDef("专题专辑", WIKI_TOPIC_LIST, PermissionType.MENU, null, 4),
            new PermDef("我的收藏", WIKI_FAVORITE_LIST, PermissionType.MENU, null, 5),
            new PermDef("统计报表", WIKI_STATS_LIST, PermissionType.MENU, null, 6),
            new PermDef("下载附件", WIKI_BROWSE_DOWNLOAD, PermissionType.BUTTON, WIKI_BROWSE_LIST, 1),
            new PermDef("新建知识", WIKI_ARTICLE_CREATE, PermissionType.BUTTON, WIKI_ARTICLE_LIST, 1),
            new PermDef("编辑知识", WIKI_ARTICLE_EDIT, PermissionType.BUTTON, WIKI_ARTICLE_LIST, 2),
            new PermDef("提交审批", WIKI_ARTICLE_SUBMIT, PermissionType.BUTTON, WIKI_ARTICLE_LIST, 3),
            new PermDef("删除知识", WIKI_ARTICLE_DELETE, PermissionType.BUTTON, WIKI_ARTICLE_LIST, 4),
            new PermDef("上传知识附件", WIKI_ARTICLE_ATTACHMENT_UPLOAD, PermissionType.BUTTON, WIKI_ARTICLE_LIST, 5),
            new PermDef("维护公开目录", WIKI_DIR_EDIT, PermissionType.BUTTON, WIKI_ARTICLE_LIST, 6),
            new PermDef("维护知识模板", WIKI_TEMPLATE_EDIT, PermissionType.BUTTON, WIKI_TEMPLATE_LIST, 1),
            new PermDef("维护专题", WIKI_TOPIC_EDIT, PermissionType.BUTTON, WIKI_TOPIC_LIST, 1),
            new PermDef("收藏/点赞", WIKI_FAVORITE_EDIT, PermissionType.BUTTON, WIKI_FAVORITE_LIST, 1),
            new PermDef("导出审计日志", WIKI_AUDIT_EXPORT, PermissionType.BUTTON, WIKI_STATS_LIST, 1)
    );

    /* ---------- 业务应用 service（北极星驿·服务台）的内置权限 ---------- */
    public static final String SERVICE_APP = "service";
    public static final String SERVICE_DASHBOARD_VIEW = "service:dashboard:view";
    public static final String SERVICE_CATALOG_LIST = "service:catalog:list";
    public static final String SERVICE_SUBMIT_CREATE = "service:catalog:list:submit-ticket";
    public static final String SERVICE_TICKET_LIST = "service:ticket:list";
    public static final String SERVICE_DETAIL_LIST = "service:detail:list";
    public static final String SERVICE_POOL_LIST = "service:pool:list";
    public static final String SERVICE_HANDLE_LIST = "service:handle:list";
    public static final String SERVICE_STATS_LIST = "service:stats:list";
    public static final String SERVICE_RULE_LIST = "service:rule:list";
    public static final String SERVICE_SCHEDULE_LIST = "service:schedule:list";
    public static final String SERVICE_SATISFACTION_LIST = "service:satisfaction:list";
    public static final String SERVICE_FAQ_LIST = "service:faq:list";
    public static final String SERVICE_TODO_LIST = "service:todo:list";
    public static final String SERVICE_TICKET_CREATE = "service:ticket:list:create-ticket";
    public static final String SERVICE_TICKET_EDIT = "service:ticket:edit";
    public static final String SERVICE_TICKET_SUBMIT = "service:ticket:submit";
    public static final String SERVICE_TICKET_DELETE = "service:ticket:delete";
    public static final String SERVICE_TICKET_CLAIM = "service:pool:list:claim";
    public static final String SERVICE_TICKET_RESOLVE = "service:ticket:resolve";
    public static final String SERVICE_TICKET_CLOSE = "service:ticket:close";
    public static final String SERVICE_TICKET_URGE = "service:ticket:urge";
    public static final String SERVICE_CATALOG_EDIT = "service:catalog:edit";
    public static final String SERVICE_RULE_EDIT = "service:rule:edit";
    public static final String SERVICE_SCHEDULE_EDIT = "service:schedule:edit";
    public static final String SERVICE_FAQ_EDIT = "service:faq:edit";
    public static final String SERVICE_STATS_EXPORT = "service:stats:export";

    public static final java.util.List<PermDef> SERVICE_BUILTIN = java.util.List.of(
            new PermDef("工作台", SERVICE_DASHBOARD_VIEW, PermissionType.MENU, null, 0),
            new PermDef("服务目录", SERVICE_CATALOG_LIST, PermissionType.MENU, null, 1),
            new PermDef("提交工单", SERVICE_SUBMIT_CREATE, PermissionType.MENU, null, 2),
            new PermDef("我的工单", SERVICE_TICKET_LIST, PermissionType.MENU, null, 3),
            new PermDef("工单详情", SERVICE_DETAIL_LIST, PermissionType.MENU, null, 4),
            new PermDef("工单池", SERVICE_POOL_LIST, PermissionType.MENU, null, 5),
            new PermDef("接单处理", SERVICE_HANDLE_LIST, PermissionType.MENU, null, 6),
            new PermDef("基础统计", SERVICE_STATS_LIST, PermissionType.MENU, null, 7),
            new PermDef("分派规则", SERVICE_RULE_LIST, PermissionType.MENU, null, 8),
            new PermDef("值班配置", SERVICE_SCHEDULE_LIST, PermissionType.MENU, null, 9),
            new PermDef("满意度评价", SERVICE_SATISFACTION_LIST, PermissionType.MENU, null, 10),
            new PermDef("FAQ 知识", SERVICE_FAQ_LIST, PermissionType.MENU, null, 11),
            new PermDef("统一待办", SERVICE_TODO_LIST, PermissionType.MENU, null, 12),
            new PermDef("新建工单", SERVICE_TICKET_CREATE, PermissionType.BUTTON, SERVICE_SUBMIT_CREATE, 1),
            new PermDef("编辑工单", SERVICE_TICKET_EDIT, PermissionType.BUTTON, SERVICE_TICKET_LIST, 1),
            new PermDef("提交审批", SERVICE_TICKET_SUBMIT, PermissionType.BUTTON, SERVICE_TICKET_LIST, 2),
            new PermDef("删除工单", SERVICE_TICKET_DELETE, PermissionType.BUTTON, SERVICE_TICKET_LIST, 3),
            new PermDef("认领工单", SERVICE_TICKET_CLAIM, PermissionType.BUTTON, SERVICE_POOL_LIST, 1),
            new PermDef("处理完成", SERVICE_TICKET_RESOLVE, PermissionType.BUTTON, SERVICE_HANDLE_LIST, 1),
            new PermDef("关闭工单", SERVICE_TICKET_CLOSE, PermissionType.BUTTON, SERVICE_TICKET_LIST, 4),
            new PermDef("催办工单", SERVICE_TICKET_URGE, PermissionType.BUTTON, SERVICE_TICKET_LIST, 5),
            new PermDef("维护服务目录", SERVICE_CATALOG_EDIT, PermissionType.BUTTON, SERVICE_CATALOG_LIST, 1),
            new PermDef("维护分派规则", SERVICE_RULE_EDIT, PermissionType.BUTTON, SERVICE_RULE_LIST, 1),
            new PermDef("维护值班", SERVICE_SCHEDULE_EDIT, PermissionType.BUTTON, SERVICE_SCHEDULE_LIST, 1),
            new PermDef("维护 FAQ", SERVICE_FAQ_EDIT, PermissionType.BUTTON, SERVICE_FAQ_LIST, 1),
            new PermDef("导出统计", SERVICE_STATS_EXPORT, PermissionType.BUTTON, SERVICE_STATS_LIST, 1)
    );

    /* ---------- 业务应用 asset（北极星仓·资产中心）的内置权限 ---------- */
    public static final String ASSET_APP = "asset";
    public static final String ASSET_DASHBOARD_VIEW = "asset:dashboard:view";
    public static final String ASSET_CARD_LIST = "asset:card:list";
    public static final String ASSET_INBOUND_LIST = "asset:inbound:list";
    public static final String ASSET_USE_LIST = "asset:use:list";
    public static final String ASSET_CONSUMABLE_LIST = "asset:consumable:list";
    public static final String ASSET_TRANSFER_LIST = "asset:transfer:list";
    public static final String ASSET_CHECK_LIST = "asset:check:list";
    public static final String ASSET_DEPRECIATION_LIST = "asset:depreciation:list";
    public static final String ASSET_DISPOSE_LIST = "asset:dispose:list";
    public static final String ASSET_RECONCILE_LIST = "asset:reconcile:list";
    public static final String ASSET_CARD_EDIT = "asset:card:list:asset";
    public static final String ASSET_INBOUND_EDIT = "asset:inbound:edit";
    public static final String ASSET_USE_EDIT = "asset:use:edit";
    public static final String ASSET_CONSUMABLE_EDIT = "asset:consumable:edit";
    public static final String ASSET_TRANSFER_EDIT = "asset:transfer:edit";
    /** 调拨人本人撤回待接收的调拨单（PC/App 共用） */
    public static final String ASSET_TRANSFER_WITHDRAW = "asset:transfer:withdraw";
    public static final String ASSET_CHECK_EDIT = "asset:check:edit";
    public static final String ASSET_DEPRECIATION_EDIT = "asset:depreciation:edit";
    public static final String ASSET_DISPOSE_EDIT = "asset:dispose:edit";
    /** 报废闭环新增按钮权限码 */
    public static final String ASSET_DISPOSE_VIEW = "asset:dispose:list:view";
    public static final String ASSET_DISPOSE_DELETE = "asset:dispose:delete";
    public static final String ASSET_DISPOSE_FINANCE_RETRY = "asset:dispose:finance-retry";
    public static final String ASSET_DISPOSE_WRITEOFF_VOUCHER = "asset:dispose:list:writeoff-voucher";
    public static final String ASSET_DISPOSE_APPROVAL_DETAIL = "asset:dispose:list:approval-detail";
    /** 盘点/折旧闭环新增按钮权限码 */
    public static final String ASSET_CHECK_VIEW = "asset:check:list:view";
    public static final String ASSET_CHECK_DELETE = "asset:check:delete";
    public static final String ASSET_CHECK_FINANCE_RETRY = "asset:check:finance-retry";
    public static final String ASSET_CHECK_APPROVAL_DETAIL = "asset:check:list:approval-detail";
    public static final String ASSET_CHECK_WITHDRAW = "asset:check:withdraw";
    public static final String ASSET_DEPRECIATION_VIEW = "asset:depreciation:list:view";
    public static final String ASSET_DEPRECIATION_DELETE = "asset:depreciation:delete";
    public static final String ASSET_DEPRECIATION_FINANCE_RETRY = "asset:depreciation:finance-retry";
    public static final String ASSET_DEPRECIATION_APPROVAL_DETAIL = "asset:depreciation:list:approval-detail";
    public static final String ASSET_DEPRECIATION_WITHDRAW = "asset:depreciation:withdraw";
    public static final String ASSET_RECONCILE_EXPORT = "asset:reconcile:export";

    public static final java.util.List<PermDef> ASSET_BUILTIN = java.util.List.of(
            new PermDef("资产概览", ASSET_DASHBOARD_VIEW, PermissionType.MENU, null, 0),
            new PermDef("资产管理", ASSET_CARD_LIST, PermissionType.MENU, null, 1),
            new PermDef("入库管理", ASSET_INBOUND_LIST, PermissionType.MENU, null, 2),
            new PermDef("领用归还", ASSET_USE_LIST, PermissionType.MENU, null, 3),
            new PermDef("低值易耗品", ASSET_CONSUMABLE_LIST, PermissionType.MENU, null, 4),
            new PermDef("调拨管理", ASSET_TRANSFER_LIST, PermissionType.MENU, null, 5),
            new PermDef("盘点管理", ASSET_CHECK_LIST, PermissionType.MENU, null, 7),
            new PermDef("折旧管理", ASSET_DEPRECIATION_LIST, PermissionType.MENU, null, 8),
            new PermDef("报废处置", ASSET_DISPOSE_LIST, PermissionType.MENU, null, 9),
            new PermDef("账实核对", ASSET_RECONCILE_LIST, PermissionType.MENU, null, 10),
            new PermDef("维护资产卡片", ASSET_CARD_EDIT, PermissionType.BUTTON, ASSET_CARD_LIST, 1),
            new PermDef("维护入库单", ASSET_INBOUND_EDIT, PermissionType.BUTTON, ASSET_INBOUND_LIST, 1),
            new PermDef("维护领用单", ASSET_USE_EDIT, PermissionType.BUTTON, ASSET_USE_LIST, 1),
            new PermDef("维护低值易耗品", ASSET_CONSUMABLE_EDIT, PermissionType.BUTTON, ASSET_CONSUMABLE_LIST, 1),
            new PermDef("维护调拨单", ASSET_TRANSFER_EDIT, PermissionType.BUTTON, ASSET_TRANSFER_LIST, 1),
            new PermDef("撤回调拨单", ASSET_TRANSFER_WITHDRAW, PermissionType.BUTTON, ASSET_TRANSFER_LIST, 2),
            new PermDef("维护盘点单", ASSET_CHECK_EDIT, PermissionType.BUTTON, ASSET_CHECK_LIST, 1),
            new PermDef("维护折旧单", ASSET_DEPRECIATION_EDIT, PermissionType.BUTTON, ASSET_DEPRECIATION_LIST, 1),
            new PermDef("维护报废单", ASSET_DISPOSE_EDIT, PermissionType.BUTTON, ASSET_DISPOSE_LIST, 1),
            new PermDef("查看报废单", ASSET_DISPOSE_VIEW, PermissionType.BUTTON, ASSET_DISPOSE_LIST, 2),
            new PermDef("删除报废单", ASSET_DISPOSE_DELETE, PermissionType.BUTTON, ASSET_DISPOSE_LIST, 3),
            new PermDef("重试财务处理", ASSET_DISPOSE_FINANCE_RETRY, PermissionType.BUTTON, ASSET_DISPOSE_LIST, 4),
            new PermDef("查看核销凭证", ASSET_DISPOSE_WRITEOFF_VOUCHER, PermissionType.BUTTON, ASSET_DISPOSE_LIST, 5),
            new PermDef("查看报废审批", ASSET_DISPOSE_APPROVAL_DETAIL, PermissionType.BUTTON, ASSET_DISPOSE_LIST, 6),
            new PermDef("查看盘点单", ASSET_CHECK_VIEW, PermissionType.BUTTON, ASSET_CHECK_LIST, 3),
            new PermDef("删除盘点单", ASSET_CHECK_DELETE, PermissionType.BUTTON, ASSET_CHECK_LIST, 4),
            new PermDef("重试盘点处理", ASSET_CHECK_FINANCE_RETRY, PermissionType.BUTTON, ASSET_CHECK_LIST, 5),
            new PermDef("查看盘点审批", ASSET_CHECK_APPROVAL_DETAIL, PermissionType.BUTTON, ASSET_CHECK_LIST, 6),
            new PermDef("撤回盘点审批", ASSET_CHECK_WITHDRAW, PermissionType.BUTTON, ASSET_CHECK_LIST, 7),
            new PermDef("查看折旧单", ASSET_DEPRECIATION_VIEW, PermissionType.BUTTON, ASSET_DEPRECIATION_LIST, 3),
            new PermDef("删除折旧单", ASSET_DEPRECIATION_DELETE, PermissionType.BUTTON, ASSET_DEPRECIATION_LIST, 4),
            new PermDef("重试折旧凭证", ASSET_DEPRECIATION_FINANCE_RETRY, PermissionType.BUTTON, ASSET_DEPRECIATION_LIST, 5),
            new PermDef("查看折旧审批", ASSET_DEPRECIATION_APPROVAL_DETAIL, PermissionType.BUTTON, ASSET_DEPRECIATION_LIST, 6),
            new PermDef("撤回折旧审批", ASSET_DEPRECIATION_WITHDRAW, PermissionType.BUTTON, ASSET_DEPRECIATION_LIST, 7),
            new PermDef("导到账实核对", ASSET_RECONCILE_EXPORT, PermissionType.BUTTON, ASSET_RECONCILE_LIST, 1)
    );

    /* ---------- 业务应用 forum（社区论坛）的内置权限 ---------- */

    public static final String FORUM_APP = "forum";
    public static final String FORUM_ADMIN_APP = "forum-admin";
    /** 论坛管理总开关（forum-admin 应用域），保留给管理端权限树做分组与「论坛管理员」角色标识 */
    public static final String FORUM_MENU_ADMIN = "forum:admin";
    /* —— 业务菜单（与论坛管理端侧栏一一对应） —— */
    public static final String FORUM_CONTENT_MANAGE = "forum:content";
    public static final String FORUM_COMMENT_MANAGE = "forum:comment";
    public static final String FORUM_REPORT_MANAGE = "forum:report";
    public static final String FORUM_TAXONOMY_MANAGE = "forum:taxonomy";
    public static final String FORUM_SITE_MANAGE = "forum:site";
    public static final String FORUM_SENSITIVE_MANAGE = "forum:sensitive";
    public static final String FORUM_EXCHANGE_MANAGE = "forum:exchange";
    public static final String FORUM_BADGE_MANAGE = "forum:badge";
    public static final String FORUM_LOTTERY_MANAGE = "forum:lottery";
    /* —— 内容管理按钮 —— */
    public static final String FORUM_CONTENT_VIEW = "forum:content:view";
    public static final String FORUM_CONTENT_PIN = "forum:content:pin";
    public static final String FORUM_CONTENT_RECOMMEND = "forum:content:recommend";
    public static final String FORUM_CONTENT_SOLVE = "forum:content:solve";
    public static final String FORUM_CONTENT_DELETE = "forum:content:delete";
    /* —— 评论管理按钮 —— */
    public static final String FORUM_COMMENT_VIEW = "forum:comment:view";
    public static final String FORUM_COMMENT_DELETE = "forum:comment:delete";
    /* —— 举报管理按钮 —— */
    public static final String FORUM_REPORT_VIEW = "forum:report:view";
    public static final String FORUM_REPORT_PROCESS = "forum:report:process";
    /* —— 板块与标签按钮 —— */
    public static final String FORUM_TAXONOMY_VIEW = "forum:taxonomy:view";
    public static final String FORUM_TAXONOMY_BOARD_MANAGE = "forum:taxonomy:board:manage";
    public static final String FORUM_TAXONOMY_TAG_MANAGE = "forum:taxonomy:tag:manage";
    /* —— 站点管理按钮 —— */
    public static final String FORUM_SITE_VIEW = "forum:site:view";
    public static final String FORUM_SITE_EDIT = "forum:site:edit";
    public static final String FORUM_SITE_LINK_MANAGE = "forum:site:link:manage";
    public static final String FORUM_SITE_LINK_DELETE = "forum:site:link:manage:delete";
    public static final String FORUM_SITE_BANNER_DELETE = "forum:site:edit:delete-banner";
    /* —— 敏感词管理按钮 —— */
    public static final String FORUM_SENSITIVE_VIEW = "forum:sensitive:view";
    public static final String FORUM_SENSITIVE_ADD = "forum:sensitive:add";
    public static final String FORUM_SENSITIVE_TOGGLE = "forum:sensitive:toggle";
    public static final String FORUM_SENSITIVE_DELETE = "forum:sensitive:delete";
    /* —— 礼品发放按钮 —— */
    public static final String FORUM_EXCHANGE_VIEW = "forum:exchange:view";
    public static final String FORUM_EXCHANGE_SHIP = "forum:exchange:ship";
    public static final String FORUM_EXCHANGE_ISSUE = "forum:exchange:issue";
    /* —— 勋章管理按钮 —— */
    public static final String FORUM_BADGE_VIEW = "forum:badge:view";
    public static final String FORUM_BADGE_CREATE = "forum:badge:create";
    public static final String FORUM_BADGE_EDIT = "forum:badge:edit";
    public static final String FORUM_BADGE_PUBLISH = "forum:badge:publish";
    public static final String FORUM_BADGE_OFFLINE = "forum:badge:offline";
    /* —— 抽奖配置按钮 —— */
    public static final String FORUM_LOTTERY_CONFIG_VIEW = "forum:lottery:config:view";
    public static final String FORUM_LOTTERY_CONFIG_EDIT = "forum:lottery:config:edit";

    /**
     * 论坛管理端（forum-admin / 北极星核）的内置权限：8 个业务菜单 + 27 个按钮。
     * 后台控制器 {@code @Permit} 直接引用这些码，删掉会让接口永久 403。
     */
    public static final java.util.List<PermDef> FORUM_ADMIN_BUILTIN = java.util.List.of(
            // —— 总开关与业务菜单 ——
            new PermDef("论坛管理", FORUM_MENU_ADMIN, PermissionType.MENU, null, 0),
            new PermDef("内容管理", FORUM_CONTENT_MANAGE, PermissionType.MENU, null, 1),
            new PermDef("评论管理", FORUM_COMMENT_MANAGE, PermissionType.MENU, null, 2),
            new PermDef("举报管理", FORUM_REPORT_MANAGE, PermissionType.MENU, null, 3),
            new PermDef("板块与标签", FORUM_TAXONOMY_MANAGE, PermissionType.MENU, null, 4),
            new PermDef("站点管理", FORUM_SITE_MANAGE, PermissionType.MENU, null, 5),
            new PermDef("敏感词管理", FORUM_SENSITIVE_MANAGE, PermissionType.MENU, null, 6),
            new PermDef("礼品发放", FORUM_EXCHANGE_MANAGE, PermissionType.MENU, null, 7),
            new PermDef("勋章管理", FORUM_BADGE_MANAGE, PermissionType.MENU, null, 8),
            new PermDef("抽奖配置", FORUM_LOTTERY_MANAGE, PermissionType.MENU, null, 9),
            // —— 内容管理按钮 ——
            new PermDef("查看内容", FORUM_CONTENT_VIEW, PermissionType.BUTTON, FORUM_CONTENT_MANAGE, 1),
            new PermDef("置顶/取消置顶", FORUM_CONTENT_PIN, PermissionType.BUTTON, FORUM_CONTENT_MANAGE, 2),
            new PermDef("推荐/取消推荐", FORUM_CONTENT_RECOMMEND, PermissionType.BUTTON, FORUM_CONTENT_MANAGE, 3),
            new PermDef("标记解决", FORUM_CONTENT_SOLVE, PermissionType.BUTTON, FORUM_CONTENT_MANAGE, 4),
            new PermDef("删除/恢复内容", FORUM_CONTENT_DELETE, PermissionType.BUTTON, FORUM_CONTENT_MANAGE, 5),
            // —— 评论管理按钮 ——
            new PermDef("查看评论", FORUM_COMMENT_VIEW, PermissionType.BUTTON, FORUM_COMMENT_MANAGE, 1),
            new PermDef("删除/恢复评论", FORUM_COMMENT_DELETE, PermissionType.BUTTON, FORUM_COMMENT_MANAGE, 2),
            // —— 举报管理按钮 ——
            new PermDef("查看举报", FORUM_REPORT_VIEW, PermissionType.BUTTON, FORUM_REPORT_MANAGE, 1),
            new PermDef("处理举报", FORUM_REPORT_PROCESS, PermissionType.BUTTON, FORUM_REPORT_MANAGE, 2),
            // —— 板块与标签按钮 ——
            new PermDef("查看板块与标签", FORUM_TAXONOMY_VIEW, PermissionType.BUTTON, FORUM_TAXONOMY_MANAGE, 1),
            new PermDef("板块增删改启停", FORUM_TAXONOMY_BOARD_MANAGE, PermissionType.BUTTON, FORUM_TAXONOMY_MANAGE, 2),
            new PermDef("标签增删改排序启停", FORUM_TAXONOMY_TAG_MANAGE, PermissionType.BUTTON, FORUM_TAXONOMY_MANAGE, 3),
            // —— 站点管理按钮 ——
            new PermDef("查看站点信息", FORUM_SITE_VIEW, PermissionType.BUTTON, FORUM_SITE_MANAGE, 1),
            new PermDef("保存站点信息", FORUM_SITE_EDIT, PermissionType.BUTTON, FORUM_SITE_MANAGE, 2),
            new PermDef("友链增删改启停", FORUM_SITE_LINK_MANAGE, PermissionType.BUTTON, FORUM_SITE_MANAGE, 3),
            new PermDef("删除友链", FORUM_SITE_LINK_DELETE, PermissionType.BUTTON, FORUM_SITE_MANAGE, 6),
            new PermDef("删除轮播图", FORUM_SITE_BANNER_DELETE, PermissionType.BUTTON, FORUM_SITE_MANAGE, 7),
            // —— 敏感词管理按钮 ——
            new PermDef("查看敏感词", FORUM_SENSITIVE_VIEW, PermissionType.BUTTON, FORUM_SENSITIVE_MANAGE, 1),
            new PermDef("新增敏感词", FORUM_SENSITIVE_ADD, PermissionType.BUTTON, FORUM_SENSITIVE_MANAGE, 2),
            new PermDef("启用/停用敏感词", FORUM_SENSITIVE_TOGGLE, PermissionType.BUTTON, FORUM_SENSITIVE_MANAGE, 3),
            new PermDef("删除敏感词", FORUM_SENSITIVE_DELETE, PermissionType.BUTTON, FORUM_SENSITIVE_MANAGE, 4),
            // —— 礼品发放按钮 ——
            new PermDef("查看兑换记录", FORUM_EXCHANGE_VIEW, PermissionType.BUTTON, FORUM_EXCHANGE_MANAGE, 1),
            new PermDef("登记物流", FORUM_EXCHANGE_SHIP, PermissionType.BUTTON, FORUM_EXCHANGE_MANAGE, 2),
            new PermDef("确认签收", FORUM_EXCHANGE_ISSUE, PermissionType.BUTTON, FORUM_EXCHANGE_MANAGE, 3),
            // —— 勋章管理按钮 ——
            new PermDef("查看勋章", FORUM_BADGE_VIEW, PermissionType.BUTTON, FORUM_BADGE_MANAGE, 1),
            new PermDef("新建勋章", FORUM_BADGE_CREATE, PermissionType.BUTTON, FORUM_BADGE_MANAGE, 2),
            new PermDef("编辑勋章草稿", FORUM_BADGE_EDIT, PermissionType.BUTTON, FORUM_BADGE_MANAGE, 3),
            new PermDef("发布勋章", FORUM_BADGE_PUBLISH, PermissionType.BUTTON, FORUM_BADGE_MANAGE, 4),
            new PermDef("下线勋章", FORUM_BADGE_OFFLINE, PermissionType.BUTTON, FORUM_BADGE_MANAGE, 5),
            // —— 抽奖配置按钮 ——
            new PermDef("查看抽奖配置", FORUM_LOTTERY_CONFIG_VIEW, PermissionType.BUTTON, FORUM_LOTTERY_MANAGE, 1),
            new PermDef("维护抽奖配置", FORUM_LOTTERY_CONFIG_EDIT, PermissionType.BUTTON, FORUM_LOTTERY_MANAGE, 2)
    );

    /**
     * 社区论坛（forum / 北极星空）前台的写操作常量。
     *
     * <p>权限清单未给 forum 应用建任何权限码：前台不进入用户 RBAC，
     * 只要求登录且令牌作用域为 forum（见 forum 的 PermissionAspect）。
     * 这些常量仅保留给 {@code @Permit} 注解表达语义，不再播种到 sso_permission，
     * 也不再授予 {@link #FORUM_MEMBER_ROLE_CODE} 角色。
     */
    public static final String FORUM_MENU_OPS = "forum:ops";
    public static final String FORUM_POST_CREATE = "forum:post:create";
    public static final String FORUM_COMMENT_CREATE = "forum:comment:create";
    public static final String FORUM_LIKE = "forum:like";
    public static final String FORUM_FAVORITE = "forum:favorite";
    public static final String FORUM_FOLLOW = "forum:follow";
    public static final String FORUM_REPORT_CREATE = "forum:report:create";
    public static final String FORUM_VOTE = "forum:vote";
    public static final String FORUM_DRAFT = "forum:draft";
    public static final String FORUM_ATTACHMENT_UPLOAD = "forum:attachment:upload";
    public static final String FORUM_PROFILE_EDIT = "forum:profile:edit";
    public static final String FORUM_CHECKIN = "forum:checkin";
    public static final String FORUM_LOTTERY_DRAW = "forum:lottery:draw";
    public static final String FORUM_GIFT_REDEEM = "forum:gift:redeem";

    // FORUM_MEMBER_BUILTIN / FORUM_MEMBER_PERMISSIONS 已移除：
    // forum 前台不建权限点、不授权限码，避免旧码回到角色授权树。

    /** 论坛用户：拥有论坛访问权的账号默认绑定该角色，只含前台写操作权限 */
    public static final String FORUM_MEMBER_ROLE_CODE = "FORUM_MEMBER";

    public static final String FORUM_ADMIN_ROLE_CODE = "FORUM_ADMIN";
    /** 首次创建论坛管理员角色时，默认授权的来源角色 */
    public static final java.util.List<String> FORUM_ADMIN_SOURCE_ROLE_CODES = java.util.List.of(
            "CONTENT_OPS", "CMS_OPS_MANAGER");

    /* ---------- 论坛职能角色（运营中心按职能分工） ---------- */
    /** 论坛内容运营：内容管理 + 评论管理 + 敏感词管理 */
    public static final String FORUM_CONTENT_OPS_ROLE = "FORUM_CONTENT_OPS";
    /** 论坛社区管理：举报管理 + 板块与标签 + 站点管理 */
    public static final String FORUM_COMMUNITY_OPS_ROLE = "FORUM_COMMUNITY_OPS";
    /** 论坛活动运营：礼品发放 + 勋章管理 */
    public static final String FORUM_ACTIVITY_OPS_ROLE = "FORUM_ACTIVITY_OPS";

    /** 论坛职能角色 -> 名称与拥有的菜单/按钮权限码（初始化与手工核对共用） */
    public record ForumRoleDef(String code, String name, String remark, java.util.List<String> permissions) {
    }

    public static final java.util.List<ForumRoleDef> FORUM_OPERATION_ROLES = java.util.List.of(
            new ForumRoleDef(FORUM_CONTENT_OPS_ROLE, "论坛内容运营", "运营中心-内容运营：内容、评论与敏感词管理",
                    java.util.List.of(FORUM_CONTENT_MANAGE, FORUM_COMMENT_MANAGE, FORUM_SENSITIVE_MANAGE,
                            FORUM_CONTENT_VIEW, FORUM_CONTENT_PIN, FORUM_CONTENT_RECOMMEND, FORUM_CONTENT_SOLVE, FORUM_CONTENT_DELETE,
                            FORUM_COMMENT_VIEW, FORUM_COMMENT_DELETE,
                            FORUM_SENSITIVE_VIEW, FORUM_SENSITIVE_ADD, FORUM_SENSITIVE_TOGGLE, FORUM_SENSITIVE_DELETE)),
            new ForumRoleDef(FORUM_COMMUNITY_OPS_ROLE, "论坛社区管理", "运营中心-社区管理：举报、板块标签与站点管理",
                    java.util.List.of(FORUM_REPORT_MANAGE, FORUM_TAXONOMY_MANAGE, FORUM_SITE_MANAGE,
                            FORUM_REPORT_VIEW, FORUM_REPORT_PROCESS,
                            FORUM_TAXONOMY_VIEW, FORUM_TAXONOMY_BOARD_MANAGE, FORUM_TAXONOMY_TAG_MANAGE,
                            FORUM_SITE_VIEW, FORUM_SITE_EDIT, FORUM_SITE_LINK_MANAGE,
                            FORUM_SITE_LINK_DELETE, FORUM_SITE_BANNER_DELETE)),
            new ForumRoleDef(FORUM_ACTIVITY_OPS_ROLE, "论坛活动运营", "运营中心-活动运营：礼品发放、勋章与抽奖配置",
                    java.util.List.of(FORUM_EXCHANGE_MANAGE, FORUM_BADGE_MANAGE, FORUM_LOTTERY_MANAGE,
                            FORUM_EXCHANGE_VIEW, FORUM_EXCHANGE_SHIP, FORUM_EXCHANGE_ISSUE,
                            FORUM_BADGE_VIEW, FORUM_BADGE_CREATE, FORUM_BADGE_EDIT, FORUM_BADGE_PUBLISH, FORUM_BADGE_OFFLINE,
                            FORUM_LOTTERY_CONFIG_VIEW, FORUM_LOTTERY_CONFIG_EDIT))
    );

    /** 运营中心部门组织码 -> 该部门默认绑定的论坛职能角色（按部门职责分配） */
    public static final java.util.Map<String, java.util.List<String>> FORUM_ROLE_ORG_BINDINGS =
            java.util.Map.of(
                    "XC00010008", java.util.List.of(FORUM_CONTENT_OPS_ROLE, FORUM_COMMUNITY_OPS_ROLE, FORUM_ACTIVITY_OPS_ROLE),
                    "XC000100080001", java.util.List.of(FORUM_COMMUNITY_OPS_ROLE),
                    "XC000100080002", java.util.List.of(FORUM_COMMUNITY_OPS_ROLE, FORUM_ACTIVITY_OPS_ROLE),
                    "XC000100080003", java.util.List.of(FORUM_CONTENT_OPS_ROLE),
                    "XC000100080004", java.util.List.of(FORUM_ACTIVITY_OPS_ROLE)
            );

    /** 组织码为空的运营中心新员工 -> 论坛职能角色（按员工实际所属部门分配） */
    public static final java.util.Map<Long, java.util.List<String>> FORUM_ROLE_ACCOUNT_BINDINGS =
            java.util.Map.of(
                    2700000000000040061L, java.util.List.of(FORUM_COMMUNITY_OPS_ROLE),                       // 宁文韬-运营管理部
                    2700000000000040062L, java.util.List.of(FORUM_COMMUNITY_OPS_ROLE, FORUM_ACTIVITY_OPS_ROLE), // 蒲安琪-用户运营部
                    2700000000000040063L, java.util.List.of(FORUM_CONTENT_OPS_ROLE)                          // 赖瑞雪-内容运营部
            );

    /** 通知中心默认授权角色：员工自助 */
    public static final java.util.List<String> NOTICE_ROLE_CODES = java.util.List.of("EMPLOYEE_SELF");

    /** 通知维护默认授权角色：人力与运营相关（角色不存在则安全跳过） */
    public static final java.util.List<String> ANNOUNCEMENT_MANAGE_ROLE_CODES = java.util.List.of(
            "HR_SPECIALIST", "HR_RECRUITER", "HR_COMP_BENEFIT", "HR_ER",
            "CONTENT_OPS", "CMS_OPS_MANAGER", "OPS_READONLY");

    /** 内置权限码集合（code -> true），用于「内置权限不可删」的判定。 */
    private static final java.util.Set<String> BUILTIN_CODES =
            BUILTIN.stream().map(PermDef::code).collect(java.util.stream.Collectors.toUnmodifiableSet());

    /**
     * 是否内置权限码。
     *
     * <p>内置码被 {@code @Permit} 直接引用，删掉会让对应接口永久 403 且无法从界面恢复，
     * 因此禁止删除（可以改名，但不能删）。
     */
    public static boolean isBuiltin(String code) {
        return code != null && BUILTIN_CODES.contains(code);
    }

    /**
     * 是否内置权限码（带应用维度）。
     *
     * <p>业务应用完全可以定义与内置码同名的权限（如博客也有 {@code account:list}），
     * 那不是内置码，可以自由删除。只有 appCode 为 {@code sso} 时才看内置清单。
     */
    public static boolean isBuiltin(String appCode, String code) {
        return PLATFORM_APP.equals(appCode) && isBuiltin(code);
    }
}
