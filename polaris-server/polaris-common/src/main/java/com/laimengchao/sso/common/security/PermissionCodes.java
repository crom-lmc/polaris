package com.laimengchao.sso.common.security;

/**
 * 全局唯一的权限码常量。
 *
 * <p>**必须与统一账号中心 sso_permission 表里的 code 完全一致**。
 * 前端路由 meta.perm、菜单显隐、后端 @Permit 三处都读这里的同一份字符串。
 * 新增 / 改名 / 删除权限码时，先改这里 → 再改 data.sql 种子 → 最后在 DB 执行。
 *
 * <p>按 app_code 分组，每组上方注释标明归属应用。
 * 常量命名风格：{GROUP}_{ACTION}，全大写 + 下划线。
 */
public final class PermissionCodes {

    private PermissionCodes() {
    }

    /* ============================================================
     * 应用编码（sso_application.code）
     * ============================================================ */
    /** 平台自身（账号/角色/权限/应用管理） */
    public static final String APP_SSO = "sso";
    public static final String APP_EHR = "ehr";
    public static final String APP_JOB = "job";
    public static final String APP_SETTINGS = "settings";
    public static final String APP_CMS = "cms";
    /** 北极星空（社区论坛前台） */
    public static final String APP_FORUM = "forum";
    /** 北极星核（社区论坛管理端） */
    public static final String APP_FORUM_ADMIN = "forum-admin";

    /* ============================================================
     * SSO 账号中心（app_code = sso）
     * ============================================================ */
    /* 菜单 */
    public static final String SSO_MENU_DASHBOARD = "dashboard";
    public static final String SSO_MENU_ACCOUNT = "account";
    public static final String SSO_MENU_ROLE = "role";
    public static final String SSO_MENU_PERMISSION = "permission";
    public static final String SSO_MENU_APP = "app";
    public static final String SSO_MENU_NOTICE = "notice";
    public static final String SSO_MENU_MESSAGES = "messages";

    /* 账户按钮 */
    public static final String ACCOUNT_LIST = "account:list";
    public static final String ACCOUNT_CREATE = "account:create";
    public static final String ACCOUNT_EDIT = "account:edit";
    public static final String ACCOUNT_DELETE = "account:delete";
    public static final String ACCOUNT_ENABLE = "account:enable";
    public static final String ACCOUNT_DISABLE = "account:disable";
    public static final String ACCOUNT_UNLOCK = "account:unlock";
    public static final String ACCOUNT_RESET_PWD = "account:resetPassword";
    public static final String ACCOUNT_APP_ASSIGN = "account:app:assign";

    /* 角色按钮 */
    public static final String ROLE_LIST = "role:list";
    public static final String ROLE_CREATE = "role:create";
    public static final String ROLE_EDIT = "role:edit";
    public static final String ROLE_DELETE = "role:delete";
    public static final String ROLE_ASSIGN = "role:assign";

    /* 权限点按钮 */
    public static final String PERMISSION_LIST = "permission:list";
    public static final String PERMISSION_CREATE = "permission:create";
    public static final String PERMISSION_EDIT = "permission:edit";
    public static final String PERMISSION_DELETE = "permission:delete";

    /* 应用注册按钮 */
    public static final String APP_LIST = "app:list";
    public static final String APP_CREATE = "app:create";
    public static final String APP_EDIT = "app:edit";
    public static final String APP_DELETE = "app:delete";
    public static final String APP_SECRET_RESET = "app:secret:reset";

    /* 通知中心（账号中心展示人力中心发布的内部通知） */
    public static final String NOTICE_VIEW = "notice:view";
    public static final String NOTICE_SEARCH = "notice:search";
    public static final String NOTICE_RESET = "notice:reset";

    /* 待办提醒（账号中心员工自助） */
    public static final String MESSAGES_TODO = "messages:todo";
    public static final String MESSAGES_MESSAGE = "messages:message";
    public static final String MESSAGES_SEARCH = "messages:search";
    public static final String MESSAGES_RESET = "messages:reset";
    public static final String MESSAGES_MARK_ALL_READ = "messages:mark-all-read";

    /* ============================================================
     * EHR 人力中心（app_code = ehr）
     * ============================================================ */
    /* 菜单 */
    public static final String ORG_MENU = "org";
    public static final String EMPLOYEE_MENU = "employee";
    public static final String LEAVE_MENU = "leave";
    public static final String APPROVAL_MENU = "approval";
    public static final String ANNOUNCEMENT_MENU = "announcement";
    public static final String LEDGER_MENU = "ledger";

    /* 组织架构 */
    public static final String ORG_VIEW = "org:view";
    public static final String ORG_MANAGE = "org:manage";

    /* 人员 */
    public static final String EMPLOYEE_VIEW = "employee:view";
    public static final String EMPLOYEE_CREATE = "employee:create";
    public static final String EMPLOYEE_EDIT = "employee:edit";
    public static final String EMPLOYEE_DELETE = "employee:delete";
    public static final String EMPLOYEE_ACCOUNT = "employee:account";
    public static final String EMPLOYEE_RESIGN = "employee:resign";
    public static final String EMPLOYEE_IMPORT = "employee:import";
    public static final String EMPLOYEE_EXPORT = "employee:export";

    /* 招聘：页签 */
    public static final String RECRUIT_MENU = "recruit";
    public static final String RECRUIT_BOARD = "recruit:board";
    public static final String RECRUIT_OFFERS = "recruit:offers";
    public static final String RECRUIT_JOBS = "recruit:jobs";
    public static final String RECRUIT_INTERVIEWS = "recruit:interviews";
    /* 招聘：候选人看板按钮 */
    public static final String RECRUIT_BOARD_CANDIDATE_CREATE = "recruit:board:candidate:create";
    public static final String RECRUIT_BOARD_CANDIDATE_EDIT = "recruit:board:candidate:edit";
    public static final String RECRUIT_BOARD_CANDIDATE_ELIMINATE = "recruit:board:candidate:eliminate";
    public static final String RECRUIT_BOARD_CANDIDATE_RESTORE = "recruit:board:candidate:restore";
    public static final String RECRUIT_BOARD_INTERVIEW_SCHEDULE = "recruit:board:interview:schedule";
    public static final String RECRUIT_BOARD_INTERVIEW_CANCEL = "recruit:board:interview:cancel";
    public static final String RECRUIT_BOARD_COMMUNICATION_ADD = "recruit:board:communication:add";
    public static final String RECRUIT_BOARD_OFFER_CREATE = "recruit:board:offer:create";
    public static final String RECRUIT_BOARD_RESUME_DOWNLOAD = "recruit:board:resume:download";
    /* 招聘：Offer 按钮 */
    public static final String RECRUIT_OFFERS_CREATE = "recruit:offers:create";
    public static final String RECRUIT_OFFERS_CANCEL = "recruit:offers:cancel";
    public static final String RECRUIT_OFFERS_CONFIRM = "recruit:offers:confirm";
    public static final String RECRUIT_OFFERS_DECLINE = "recruit:offers:decline";
    public static final String RECRUIT_OFFERS_ONBOARD = "recruit:offers:onboard";
    /* 招聘：职位按钮 */
    public static final String RECRUIT_JOBS_CREATE = "recruit:jobs:create";
    public static final String RECRUIT_JOBS_UPDATE = "recruit:jobs:update";
    public static final String RECRUIT_JOBS_PUBLISH = "recruit:jobs:publish";
    public static final String RECRUIT_JOBS_CLOSE = "recruit:jobs:close";
    public static final String RECRUIT_JOBS_DELETE = "recruit:jobs:delete";
    /* 招聘：我的面试按钮 */
    public static final String RECRUIT_INTERVIEWS_FEEDBACK = "recruit:interviews:feedback";
    /* 招聘：操作列与刷新（前端名称配置化） */
    public static final String RECRUIT_REFRESH = "recruit:refresh";
    public static final String RECRUIT_BOARD_CANDIDATE_VIEW = "recruit:board:candidate:view";
    public static final String RECRUIT_BOARD_CANDIDATE_DETAIL = "recruit:board:candidate:detail";
    public static final String RECRUIT_BOARD_APPROVAL_DETAIL = "recruit:board:approval-detail";
    public static final String RECRUIT_OFFERS_APPROVAL_DETAIL = "recruit:offers:approval-detail";

    /* 请假：页签 */
    public static final String LEAVE_MINE = "leave:mine";
    public static final String LEAVE_ALL = "leave:all";
    public static final String LEAVE_TEAM = "leave:team";
    /* 请假：我的请假按钮 */
    public static final String LEAVE_MINE_APPLY = "leave:mine:apply";
    public static final String LEAVE_MINE_CANCEL = "leave:mine:cancel";
    public static final String LEAVE_MINE_EARLY_RETURN = "leave:mine:early-return";
    public static final String LEAVE_MINE_WAIVE_CARRYOVER = "leave:mine:waive-carryover";
    public static final String LEAVE_QUOTA_VIEW = "leave:quota:view";
    public static final String LEAVE_QUOTA_ADJUST = "leave:quota:adjust";
    public static final String LEAVE_QUOTA_MANAGE = "leave:quota:manage";
    public static final String LEAVE_RULE_MANAGE = "leave:rule:manage";

    /* 合同 */
    public static final String CONTRACT_VIEW = "contract:view";
    public static final String CONTRACT_MANAGE = "contract:manage";

    /* 人力台账：页签 */
    public static final String LEDGER_CONTRACT = "ledger:contract";
    public static final String LEDGER_MOVEMENT = "ledger:movement";
    public static final String LEDGER_ATTENDANCE = "ledger:attendance";
    public static final String LEDGER_WORKFORCE = "ledger:workforce";
    public static final String LEDGER_REGULARIZATION = "ledger:regularization";
    public static final String LEDGER_RECRUITMENT = "ledger:recruitment";
    public static final String LEDGER_LEAVES = "ledger:leaves";
    public static final String LEDGER_OVERTIMES = "ledger:overtimes";

    /* 考勤：页签及数据视图 */
    public static final String ATTENDANCE_MENU = "attendance";
    public static final String ATTENDANCE_OVERTIME = "attendance:overtime";
    public static final String ATTENDANCE_OVERTIME_MINE = "attendance:overtime:mine";
    public static final String ATTENDANCE_OVERTIME_TEAM = "attendance:overtime:team";
    public static final String ATTENDANCE_OVERTIME_ALL = "attendance:overtime:all";
    public static final String ATTENDANCE_MONTHLY = "attendance:monthly";
    public static final String ATTENDANCE_MY = "attendance:my";
    public static final String ATTENDANCE_DAILY = "attendance:daily";
    public static final String ATTENDANCE_PUNCHES = "attendance:punches";
    /** 打卡记录 - 我的（只看本人，员工自助角色） */
    public static final String ATTENDANCE_PUNCHES_MINE = "attendance:punches:mine";
    /** 打卡记录 - 全部（沿用原打卡记录权限） */
    public static final String ATTENDANCE_PUNCHES_ALL = "attendance:punches:all";
    public static final String ATTENDANCE_CORRECTIONS = "attendance:corrections";
    public static final String ATTENDANCE_RULES = "attendance:rules";
    public static final String ATTENDANCE_CALENDAR = "attendance:calendar";
    public static final String ATTENDANCE_ANNUAL = "attendance:annual";
    /** 考勤：打卡地点配置 */
    public static final String ATTENDANCE_LOCATIONS = "attendance:locations";
    public static final String ATTENDANCE_LOCATIONS_SAVE = "attendance:locations:save";
    public static final String ATTENDANCE_LOCATIONS_DELETE = "attendance:locations:delete";
    /* 考勤：加班按钮 */
    public static final String ATTENDANCE_OVERTIME_PREVIEW = "attendance:overtime:preview";
    public static final String ATTENDANCE_OVERTIME_SUBMIT = "attendance:overtime:submit";
    public static final String ATTENDANCE_OVERTIME_CANCEL = "attendance:overtime:cancel";
    /* 考勤：员工考勤汇总按钮 */
    public static final String ATTENDANCE_MONTH_CONFIRM = "attendance:monthly:confirm";
    public static final String ATTENDANCE_MONTH_UNLOCK = "attendance:monthly:unlock";
    public static final String ATTENDANCE_MONTH_EXPORT = "attendance:monthly:export";
    /* 考勤：我的考勤按钮 */
    public static final String ATTENDANCE_MY_CORRECTION_APPLY = "attendance:my:correction:apply";
    public static final String ATTENDANCE_MY_CORRECTION_CANCEL = "attendance:my:correction:cancel";
    /** 员工本人确认上个月度考勤（待办深链入口，无需「员工考勤汇总」管理权限） */
    public static final String ATTENDANCE_MY_MONTH_CONFIRM = "attendance:my:month-confirm";
    /* 考勤：日结果、打卡、补卡审批按钮 */
    public static final String ATTENDANCE_PUNCHES_CREATE = "attendance:punches:create";
    public static final String ATTENDANCE_CORRECTIONS_APPROVE = "attendance:corrections:approve";
    public static final String ATTENDANCE_CORRECTIONS_REJECT = "attendance:corrections:reject";
    /* 考勤：规则按钮 */
    public static final String ATTENDANCE_RULES_CREATE = "attendance:rules:create";
    public static final String ATTENDANCE_RULES_UPDATE = "attendance:rules:update";
    public static final String ATTENDANCE_RULES_DELETE = "attendance:rules:delete";
    public static final String ATTENDANCE_RULES_TOGGLE = "attendance:rules:toggle";
    /* 考勤：工作日历按钮 */
    public static final String ATTENDANCE_CALENDAR_SAVE = "attendance:calendar:save";
    public static final String ATTENDANCE_CALENDAR_IMPORT = "attendance:calendar:import";
    public static final String ATTENDANCE_CALENDAR_APPLY_NEXT_YEAR = "attendance:calendar:apply-next-year";
    /* 考勤：年假策略按钮 */
    public static final String ATTENDANCE_ANNUAL_UPDATE = "attendance:annual:update";
    public static final String ATTENDANCE_ANNUAL_ENABLE = "attendance:annual:enable";
    public static final String ATTENDANCE_ANNUAL_RECALCULATE = "attendance:annual:recalculate";
    /* 考勤：操作列与刷新查询（前端名称配置化） */
    public static final String ATTENDANCE_OVERTIME_REFRESH = "attendance:overtime:refresh";
    public static final String ATTENDANCE_OVERTIME_VIEW = "attendance:overtime:view";
    public static final String ATTENDANCE_OVERTIME_APPROVAL_DETAIL = "attendance:overtime:approval-detail";
    public static final String ATTENDANCE_MONTHLY_REFRESH = "attendance:monthly:refresh";
    public static final String ATTENDANCE_MY_REFRESH = "attendance:my:refresh";
    public static final String ATTENDANCE_DAILY_QUERY = "attendance:daily:query";
    public static final String ATTENDANCE_PUNCHES_QUERY = "attendance:punches:query";
    public static final String ATTENDANCE_CORRECTIONS_QUERY = "attendance:corrections:query";
    public static final String ATTENDANCE_CORRECTIONS_VIEW = "attendance:corrections:view";
    public static final String ATTENDANCE_CORRECTIONS_APPROVAL_DETAIL = "attendance:corrections:approval-detail";
    public static final String ATTENDANCE_RULES_REFRESH = "attendance:rules:refresh";
    public static final String ATTENDANCE_CALENDAR_REFRESH = "attendance:calendar:refresh";
    public static final String ATTENDANCE_ANNUAL_REFRESH = "attendance:annual:refresh";

    /* 人员数据范围 */
    public static final String EMPLOYEE_DATA_ALL = "employee:data:all";
    public static final String EMPLOYEE_DATA_ORG_TREE = "employee:data:org_tree";
    public static final String EMPLOYEE_DATA_ORG = "employee:data:org";
    public static final String EMPLOYEE_SENSITIVE_VIEW = "employee:sensitive:view";

    /* 审批运营 */
    public static final String APPROVAL_OPS = "approval:ops";

    /* 离职/转正自助 */
    public static final String RESIGN_APPLY = "resign:apply";
    public static final String RESIGN_VIEW_ALL = "resign:view-all";
    public static final String REGULARIZE_APPLY = "regularize:apply";
    public static final String REGULARIZE_VIEW_ALL = "regularize:view-all";

    /* 审批中心：页签 */
    public static final String APPROVAL_TODO = "approval:todo";
    public static final String APPROVAL_APPROVED = "approval:approved";
    public static final String APPROVAL_STARTED = "approval:started";
    public static final String APPROVAL_CC = "approval:cc";
    public static final String APPROVAL_DELEGATED = "approval:delegated";
    public static final String APPROVAL_HANDOVER = "approval:handover";
    public static final String APPROVAL_RESIGN = "resign";
    /* 审批中心：按钮 */
    public static final String APPROVAL_TODO_APPROVE = "approval:todo:approve";
    public static final String APPROVAL_TODO_REJECT = "approval:todo:reject";
    public static final String APPROVAL_TODO_TRANSFER = "approval:todo:transfer";
    public static final String APPROVAL_TODO_ADD_SIGN = "approval:todo:add-sign";
    public static final String APPROVAL_STARTED_WITHDRAW = "approval:started:withdraw";
    public static final String APPROVAL_HANDOVER_CONFIRM = "approval:handover:confirm";
    public static final String APPROVAL_RESIGN_APPLY = "resign:apply";
    public static final String APPROVAL_RESIGN_CANCEL = "resign:apply:withdraw";
    public static final String APPROVAL_RESIGN_VIEW_ALL = "resign:view-all";

    /* 通知管理（人力中心） */
    public static final String ANNOUNCEMENT_MANAGE = "announcement:manage";

    /* ============================================================
     * JOB 调度中心（app_code = job）
     * ============================================================ */
    public static final String JOB_MENU = "job";
    public static final String JOB_VIEW = "job:view";
    public static final String JOB_MANAGE = "job:manage";
    public static final String JOB_ALARM_CREATE = "job:alarm:create";
    public static final String JOB_ALARM_EDIT = "job:alarm:edit";
    public static final String JOB_ALARM_DELETE = "job:alarm:delete";
    public static final String JOB_RUN = "job:run";
    public static final String LOG_VIEW = "log:view";

    /* ============================================================
     * SETTINGS 配置中心（app_code = settings）
     * ============================================================ */
    /* 菜单 */
    public static final String DICT_MENU = "dict";
    public static final String BIZ_MENU = "biz";
    /* APPROVAL_MENU 已在 EHR 组定义 */
    public static final String SECURITY_MENU = "security";
    public static final String NOTICE_MENU = "notice";
    public static final String CODE_MENU = "code";
    public static final String EMBED_MENU = "embed";
    public static final String SLA_MENU = "sla";
    public static final String SLA_VIEW = "sla:view";
    public static final String SLA_MANAGE = "sla:manage";

    /* 埋点 */
    public static final String EMBED_VIEW = "embed:view";
    public static final String EMBED_MANAGE = "embed:manage";

    /* 单号规则 */
    public static final String CODE_VIEW = "code:view";
    public static final String CODE_MANAGE = "code:manage";

    /* App 版本更新（菜单 + 管理按钮 + 上线按钮） */
    public static final String APP_VERSION_VIEW = "settings:appversion:view";
    public static final String APP_VERSION_MANAGE = "settings:appversion:manage";
    public static final String APP_VERSION_LAUNCH = "settings:appversion:launch";

    /* 消息配置（NOTICE_VIEW 已在 SSO 组定义，值相同） */
    public static final String NOTICE_MANAGE = "notice:manage";

    /* 安全配置 */
    public static final String SECURITY_VIEW = "security:view";
    public static final String SECURITY_MANAGE = "security:manage";

    /* 审批模板（配置中心独立权限，不属于 EHR 审批中心页签） */
    public static final String APPROVAL_VIEW = "approval:view";
    public static final String APPROVAL_MANAGE = "approval:manage";

    /* 审批转签配置（菜单 + 管理按钮） */
    public static final String APPROVAL_DELEGATE_VIEW = "approval:delegate:view";
    public static final String APPROVAL_DELEGATE_MANAGE = "approval:delegate:manage";

    /* 常用审批意见配置（菜单 + 管理按钮） */
    public static final String APPROVAL_OPINION_VIEW = "approval:opinion:view";
    public static final String APPROVAL_OPINION_MANAGE = "approval:opinion:manage";

    /* 字典 */
    public static final String DICT_VIEW = "dict:view";
    public static final String DICT_TYPE_MANAGE = "dict:type:manage";
    public static final String DICT_ITEM_MANAGE = "dict:item:manage";

    /* 业务主数据 */
    public static final String BIZ_VIEW = "biz:view";
    public static final String BIZ_MANAGE = "biz:manage";

    /* ============================================================
     * CMS 内容中心（app_code = cms）
     * ============================================================ */
    public static final String DASHBOARD_VIEW = "dashboard:view";

    /* 文章 */
    public static final String ARTICLE_CREATE = "article:create";
    public static final String ARTICLE_EDIT = "article:edit";
    public static final String ARTICLE_PUBLISH = "article:view:publish";
    public static final String ARTICLE_DELETE = "article:delete";
    public static final String ARTICLE_VIEW = "article:view";
    public static final String ARTICLE_AUDIT = "article:audit";
    public static final String ARTICLE_PIN = "article:view:pin";
    public static final String ARTICLE_ROLLBACK = "article:rollback";
    public static final String ARTICLE_VERSION = "article:version";

    /* 分类 */
    public static final String CATEGORY_VIEW = "category:view";
    public static final String CATEGORY_MANAGE = "category:manage";

    /* 标签 */
    public static final String TAG_VIEW = "tag:view";
    public static final String TAG_MANAGE = "tag:manage";

    /* 媒体库 */
    public static final String MEDIA_DELETE = "media:delete";
    public static final String MEDIA_UPLOAD = "media:upload";
    public static final String MEDIA_VIEW = "media:view";

    /* Banner */
    public static final String BANNER_VIEW = "banner:view";
    public static final String BANNER_MANAGE = "banner:manage";

    /* 友情链接 */
    public static final String LINK_VIEW = "link:view";
    public static final String LINK_MANAGE = "link:manage";

    /* 门户布局 */
    public static final String PORTAL_VIEW = "portal:view";
    public static final String PORTAL_CONFIG = "portal:config";

    /* 演示预约 */
    public static final String DEMO_BOOKING_VIEW = "demo:booking:view";
    public static final String DEMO_BOOKING_MANAGE = "demo:booking:manage";

    /* ============================================================
     * FORUM 社区论坛（双应用域：forum 前台 / forum-admin 管理端）
     * ============================================================ */
    /* ---------- 管理端 forum-admin（北极星核）：菜单 ---------- */
    /** 论坛管理总开关，同时作为权限树根节点与「论坛管理员」角色标识 */
    public static final String FORUM_MENU_ADMIN = "forum:admin";
    /** 社区概览：管理端首页看板，三个运营角色都可见 */
    public static final String FORUM_OVERVIEW_MANAGE = "forum:overview";
    public static final String FORUM_CONTENT_MANAGE = "forum:content";
    public static final String FORUM_COMMENT_MANAGE = "forum:comment";
    public static final String FORUM_REPORT_MANAGE = "forum:report";
    public static final String FORUM_TAXONOMY_MANAGE = "forum:taxonomy";
    public static final String FORUM_SITE_MANAGE = "forum:site";
    public static final String FORUM_SENSITIVE_MANAGE = "forum:sensitive";
    public static final String FORUM_EXCHANGE_MANAGE = "forum:exchange";
    public static final String FORUM_GIFT_MANAGE = "forum:gift";
    public static final String FORUM_BADGE_MANAGE = "forum:badge";
    public static final String FORUM_LEVEL_MANAGE = "forum:level";
    public static final String FORUM_LOTTERY_MANAGE = "forum:lottery";

    /* 管理端：社区概览按钮 */
    public static final String FORUM_OVERVIEW_VIEW = "forum:overview:view";

    /* 管理端：内容管理按钮 */
    public static final String FORUM_CONTENT_VIEW = "forum:content:view";
    public static final String FORUM_CONTENT_PIN = "forum:content:pin";
    public static final String FORUM_CONTENT_RECOMMEND = "forum:content:recommend";
    public static final String FORUM_CONTENT_SOLVE = "forum:content:solve";
    public static final String FORUM_CONTENT_DELETE = "forum:content:delete";

    /* 管理端：评论管理按钮 */
    public static final String FORUM_COMMENT_VIEW = "forum:comment:view";
    public static final String FORUM_COMMENT_DELETE = "forum:comment:delete";

    /* 管理端：举报管理按钮 */
    public static final String FORUM_REPORT_VIEW = "forum:report:view";
    public static final String FORUM_REPORT_PROCESS = "forum:report:process";

    /* 管理端：板块与标签按钮 */
    public static final String FORUM_TAXONOMY_VIEW = "forum:taxonomy:view";
    public static final String FORUM_TAXONOMY_BOARD_MANAGE = "forum:taxonomy:board:manage";
    public static final String FORUM_TAXONOMY_TAG_MANAGE = "forum:taxonomy:tag:manage";

    /* 管理端：站点管理按钮 */
    public static final String FORUM_SITE_VIEW = "forum:site:view";
    public static final String FORUM_SITE_EDIT = "forum:site:edit";
    public static final String FORUM_SITE_LINK_MANAGE = "forum:site:link:manage";
    public static final String FORUM_SITE_LINK_DELETE = "forum:site:link:manage:delete";
    public static final String FORUM_SITE_BANNER_DELETE = "forum:site:edit:delete-banner";

    /* 管理端：敏感词管理按钮 */
    public static final String FORUM_SENSITIVE_VIEW = "forum:sensitive:view";
    public static final String FORUM_SENSITIVE_ADD = "forum:sensitive:add";
    public static final String FORUM_SENSITIVE_TOGGLE = "forum:sensitive:toggle";
    public static final String FORUM_SENSITIVE_DELETE = "forum:sensitive:delete";

    /* 管理端：礼品发放按钮 */
    public static final String FORUM_EXCHANGE_VIEW = "forum:exchange:view";
    public static final String FORUM_EXCHANGE_SHIP = "forum:exchange:ship";
    public static final String FORUM_EXCHANGE_ISSUE = "forum:exchange:issue";

    /* 管理端：礼品管理按钮 */
    public static final String FORUM_GIFT_VIEW = "forum:gift:view";
    public static final String FORUM_GIFT_EDIT = "forum:gift:edit";

    /* 管理端：勋章管理按钮 */
    public static final String FORUM_BADGE_VIEW = "forum:badge:view";
    public static final String FORUM_BADGE_CREATE = "forum:badge:create";
    public static final String FORUM_BADGE_EDIT = "forum:badge:edit";
    public static final String FORUM_BADGE_PUBLISH = "forum:badge:publish";
    public static final String FORUM_BADGE_OFFLINE = "forum:badge:offline";

    /* 管理端：等级晋升路线按钮 */
    public static final String FORUM_LEVEL_VIEW = "forum:level:view";
    public static final String FORUM_LEVEL_CREATE = "forum:level:create";
    public static final String FORUM_LEVEL_EDIT = "forum:level:edit";
    public static final String FORUM_LEVEL_DELETE = "forum:level:delete";

    /* 管理端：抽奖配置按钮 */
    public static final String FORUM_LOTTERY_CONFIG_VIEW = "forum:lottery:config:view";
    public static final String FORUM_LOTTERY_CONFIG_EDIT = "forum:lottery:config:edit";

    /* ---------- 前台 forum（北极星空）：只控制需要登录才能操作的按钮 ---------- */
    /** 前台操作权限的分组节点（权限管理里平铺展示，前台没有对应路由） */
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

    /* ============================================================
     * 接口开放平台（app_code = openapi）
     * ============================================================ */
    public static final String APP_OPENAPI = "openapi";

    /* 管理端菜单 */
    public static final String OPENAPI_MENU_DASHBOARD = "openapi:dashboard";
    public static final String OPENAPI_MENU_ENDPOINT = "openapi:endpoint";
    public static final String OPENAPI_MENU_APP = "openapi:app";
    public static final String OPENAPI_MENU_CHANNEL = "openapi:channel";
    public static final String OPENAPI_MENU_LOG = "openapi:log";
    public static final String OPENAPI_MENU_STAT = "openapi:stat";
    public static final String OPENAPI_MENU_SETTING = "openapi:setting";

    /* 管理端按钮（与 sso-account PermissionConstants 同值，供 openapi 服务 @Permit 使用） */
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

    /* 开放 API 调用权限码（注册在 openapi 域，授权给第三方应用） */
    public static final String INBOUND_MASTER_LIST = "inbound:master:list";
    public static final String INBOUND_DICT_LIST = "inbound:dict:list";
    public static final String INBOUND_EMPLOYEE_LIST = "inbound:employee:list";
    public static final String INBOUND_ORG_TREE = "inbound:org:tree";
    public static final String OUTBOUND_EMAIL_INVOKE = "outbound:email:invoke";
    /* 文件服务对外开放 API 调用权限码（注册在 openapi 域，授权给第三方应用） */
    public static final String INBOUND_FILE_UPLOAD = "inbound:file:upload";
    public static final String INBOUND_FILE_META = "inbound:file:meta";
    public static final String INBOUND_FILE_DOWNLOAD = "inbound:file:download";
    public static final String INBOUND_FILE_DELETE = "inbound:file:delete";

    /* ============================================================
     * 统一文件服务（app_code = file）
     * ============================================================ */
    public static final String APP_FILE = "file";

    /* 管理端菜单 */
    public static final String FILE_MENU_OVERVIEW = "file:overview";
    public static final String FILE_MENU_FILES = "file:files";
    public static final String FILE_MENU_POLICY = "file:policy";

    /* 管理端按钮 */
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
    /* 附件设置（水印 + 其他附件设置）菜单与按钮 */
    public static final String FILE_MENU_ATTACHMENT_SETTING = "file:attachment-setting";
    public static final String FILE_WATERMARK_VIEW = "file:watermark:view";
    public static final String FILE_WATERMARK_EDIT = "file:watermark:edit";
    public static final String FILE_WATERMARK_EDIT_WATERMARK = "file:watermark:edit:watermark";
    public static final String FILE_WATERMARK_EDIT_SAVE = "file:watermark:edit:save";
    public static final String FILE_WATERMARK_EDIT_EDIT = "file:watermark:edit:edit";
    public static final String FILE_WATERMARK_EDIT_DELETE = "file:watermark:edit:delete";

    /* ============================================================
     * 统一审计中心（app_code = audit）
     * ============================================================ */
    public static final String APP_AUDIT = "audit";

    /* 管理端菜单 */
    public static final String AUDIT_MENU_OVERVIEW = "audit:overview";
    public static final String AUDIT_MENU_EVENTS = "audit:events";
    public static final String AUDIT_MENU_LOGIN = "audit:login";
    public static final String AUDIT_MENU_SYSTEM_LOG = "audit:system-log";
    public static final String AUDIT_MENU_SETTING = "audit:setting";

    /* 管理端按钮 */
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

    /* ============================================================
     * 会议室管理（app_code = meeting）
     * ============================================================ */
    /** 会议室管理权限域：与 sso_application.code / sso_permission.app_code 一致 */
    public static final String APP_MEETING = "meeting";

    /* 菜单（页面级，前端路由 meta.perm） */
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

    /* 按钮级（前端 hasPerm + 服务端 @Permit） */
    public static final String MEETING_BOOKING_CREATE = "meeting:booking:create";
    public static final String MEETING_BOOKING_MY_DETAIL = "meeting:booking:my-detail";
    public static final String MEETING_BOOKING_EDIT = "meeting:booking:edit";
    public static final String MEETING_BOOKING_CHECKIN = "meeting:booking:checkin";
    public static final String MEETING_BOOKING_EXTEND = "meeting:booking:extend";
    public static final String MEETING_BOOKING_CANCEL = "meeting:booking:cancel";
    public static final String MEETING_BOOKING_RELEASE = "meeting:booking:release";

    /* 统计与审计菜单（爽约记录全员可见，全部爽约/使用率仅会议室管理员） */
    public static final String MEETING_NOSHOW_VIEW = "meeting:noshow:view";
    public static final String MEETING_NOSHOW_ALL = "meeting:noshow:all";
    public static final String MEETING_USAGE_VIEW = "meeting:usage:view";

    /* ============================================================
     * 财务域（app_code = finance，北极星账）
     * ============================================================ */
    public static final String APP_FINANCE = "finance";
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

    /* ============================================================
     * 合同域（app_code = contract，北极星契）
     * ============================================================ */
    public static final String APP_CONTRACT = "contract";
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
    /** 采购合同草稿删除：独立按钮码，不复用新增/编辑权限 */
    public static final String CONTRACT_LEDGER_EDIT_DELETE = "contract:ledger:edit:delete";
    /** 销售合同草稿删除：独立按钮码，不复用新增/编辑权限 */
    public static final String CONTRACT_SALES_LEDGER_DELETE = "contract:ledger:sales:delete";
    public static final String CONTRACT_ITEM_EDIT = "contract:item:edit";
    public static final String CONTRACT_SIGN_EDIT = "contract:sign:edit";
    public static final String CONTRACT_PAYMENT_LIST = "contract:payment:list";
    /** 收付款计划父菜单下的两个二级菜单；业务接口 @Permit 仍用父码 contract:payment:list */
    public static final String CONTRACT_PAYMENT_PURCHASE_LIST = "contract:payment:purchase:list";
    public static final String CONTRACT_PAYMENT_SALES_LIST = "contract:payment:sales:list";
    public static final String CONTRACT_PAYMENT_EDIT = "contract:payment:edit";
    /** 付款计划待申请删除：独立按钮码，不复用发起申请权限 */
    public static final String CONTRACT_PAYMENT_PURCHASE_DELETE = "contract:payment:purchase:list:delete";
    /** 收款计划待申请删除：独立按钮码，不复用发起申请权限 */
    public static final String CONTRACT_PAYMENT_SALES_DELETE = "contract:payment:sales:list:delete";
    public static final String CONTRACT_PARTNER_BANK_VIEW = "contract:partner:bank:view";
    /** 合同附件：各类单据各自独立按钮权限，不复用新增/编辑权限 */
    public static final String CONTRACT_PLAN_ATTACHMENT_UPLOAD = "contract:plan:attachment:upload";
    public static final String CONTRACT_LEDGER_ATTACHMENT_UPLOAD = "contract:ledger:attachment:upload";
    public static final String CONTRACT_ITEM_ATTACHMENT_UPLOAD = "contract:item:attachment:upload";
    public static final String CONTRACT_PAYMENT_ATTACHMENT_UPLOAD = "contract:payment:attachment:upload";
    /** 合同概览（财务同款，菜单权限码） */
    public static final String CONTRACT_OVERVIEW_VIEW = "contract:overview:view";
    /** 供应商黑名单：菜单 + 独立按钮码，不复用往来单位编辑权限 */
    public static final String CONTRACT_BLACKLIST_LIST = "contract:blacklist:list";
    public static final String CONTRACT_BLACKLIST_EDIT = "contract:blacklist:edit";
    public static final String CONTRACT_BLACKLIST_SUBMIT = "contract:blacklist:submit";
    public static final String CONTRACT_BLACKLIST_RELEASE = "contract:blacklist:release";

    /* ============================================================
     * 知识库域（app_code = wiki，北极星知）
     * ============================================================ */
    public static final String APP_WIKI = "wiki";

    /* 菜单 */
    public static final String WIKI_OVERVIEW_VIEW = "wiki:overview:view";
    public static final String WIKI_BROWSE_LIST = "wiki:browse:list";
    public static final String WIKI_ARTICLE_LIST = "wiki:article:list";
    public static final String WIKI_TEMPLATE_LIST = "wiki:template:list";
    public static final String WIKI_TOPIC_LIST = "wiki:topic:list";
    public static final String WIKI_FAVORITE_LIST = "wiki:favorite:list";
    public static final String WIKI_STATS_LIST = "wiki:stats:list";

    /* 按钮 */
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

    /* ============================================================
     * 服务台域（app_code = service，北极星驿）
     * ============================================================ */
    public static final String APP_SERVICE = "service";

    /* 一期菜单 */
    public static final String SERVICE_DASHBOARD_VIEW = "service:dashboard:view";
    public static final String SERVICE_CATALOG_LIST = "service:catalog:list";
    public static final String SERVICE_SUBMIT_CREATE = "service:catalog:list:submit-ticket";
    public static final String SERVICE_TICKET_LIST = "service:ticket:list";
    public static final String SERVICE_DETAIL_LIST = "service:detail:list";
    public static final String SERVICE_POOL_LIST = "service:pool:list";
    public static final String SERVICE_HANDLE_LIST = "service:handle:list";
    public static final String SERVICE_STATS_LIST = "service:stats:list";
    /* 二期 / 三期菜单 */
    public static final String SERVICE_RULE_LIST = "service:rule:list";
    public static final String SERVICE_SCHEDULE_LIST = "service:schedule:list";
    public static final String SERVICE_SATISFACTION_LIST = "service:satisfaction:list";
    public static final String SERVICE_FAQ_LIST = "service:faq:list";
    public static final String SERVICE_TODO_LIST = "service:todo:list";

    /* 按钮 */
    public static final String SERVICE_TICKET_CREATE = "service:ticket:list:create-ticket";
    public static final String SERVICE_TICKET_EDIT = "service:ticket:edit";
    public static final String SERVICE_TICKET_SUBMIT = "service:ticket:submit";
    public static final String SERVICE_TICKET_DELETE = "service:ticket:delete";
    public static final String SERVICE_TICKET_CLAIM = "service:pool:list:claim";
    public static final String SERVICE_TICKET_RESOLVE = "service:ticket:resolve";
    public static final String SERVICE_TICKET_CLOSE = "service:ticket:close";
    /** 申请人催办：与坐席认领/处理权限解耦，避免因缺少坐席码导致催办必 403。 */
    public static final String SERVICE_TICKET_URGE = "service:ticket:urge";
    public static final String SERVICE_CATALOG_EDIT = "service:catalog:edit";
    public static final String SERVICE_RULE_EDIT = "service:rule:edit";
    public static final String SERVICE_SCHEDULE_EDIT = "service:schedule:edit";
    public static final String SERVICE_FAQ_EDIT = "service:faq:edit";
    public static final String SERVICE_STATS_EXPORT = "service:stats:export";

    /* ============================================================
     * 资产中心域（app_code = asset，北极星仓）
     * ============================================================ */
    public static final String APP_ASSET = "asset";

    /* 一期菜单 */
    public static final String ASSET_DASHBOARD_VIEW = "asset:dashboard:view";
    public static final String ASSET_CARD_LIST = "asset:card:list";
    public static final String ASSET_INBOUND_LIST = "asset:inbound:list";
    public static final String ASSET_USE_LIST = "asset:use:list";
    public static final String ASSET_CONSUMABLE_LIST = "asset:consumable:list";
    /* 二期 / 三期菜单 */
    public static final String ASSET_TRANSFER_LIST = "asset:transfer:list";
    public static final String ASSET_CHECK_LIST = "asset:check:list";
    public static final String ASSET_DEPRECIATION_LIST = "asset:depreciation:list";
    public static final String ASSET_DISPOSE_LIST = "asset:dispose:list";
    public static final String ASSET_RECONCILE_LIST = "asset:reconcile:list";

    /* 按钮 */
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
    public static final String ASSET_DISPOSE_VIEW = "asset:dispose:list:view";
    public static final String ASSET_DISPOSE_DELETE = "asset:dispose:delete";
    public static final String ASSET_DISPOSE_FINANCE_RETRY = "asset:dispose:finance-retry";
    public static final String ASSET_DISPOSE_WRITEOFF_VOUCHER = "asset:dispose:list:writeoff-voucher";
    public static final String ASSET_DISPOSE_APPROVAL_DETAIL = "asset:dispose:list:approval-detail";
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

    /* ============================================================
     * HR-财务发薪（app_code = ehr / finance）
     * 与 sso_permission 表 code 一致（241 SQL 播种），前端 meta.perm、后端 @Permit 共用
     * ============================================================ */
    public static final String PAYROLL_MENU = "payroll";
    public static final String PAYROLL_SELF_MENU = "payroll:self";
    public static final String PAYROLL_CREATE = "payroll:create";
    public static final String PAYROLL_EDIT = "payroll:edit";
    public static final String PAYROLL_SUBMIT = "payroll:submit";
    public static final String PAYROLL_DELETE = "payroll:delete";
    public static final String PAYROLL_WITHDRAW = "payroll:withdraw";
    public static final String PAYROLL_APPROVAL_DETAIL = "payroll:approval-detail";
    public static final String PAYROLL_ARCHIVE_MANAGE = "payroll:archive:manage";
    /** 查看薪资档案五项收入明文（后端留 PLAIN 审计） */
    public static final String PAYROLL_SALARY_VIEW = "payroll:salary:view";
    /** 薪资异动：奖金/奖项/上月多发少发调整 */
    public static final String PAYROLL_CHANGE_MANAGE = "payroll:change:manage";
    /** 社保基数/比例配置（城市必填、部门可选） */
    public static final String PAYROLL_SOCIAL_MANAGE = "payroll:social:manage";
    /** 员工自助：确认本人薪资 */
    public static final String PAYROLL_SELF_CONFIRM = "payroll:self:confirm";
    /** 财务应用：发薪付款（finance 应用统一 finance: 前缀） */
    public static final String PAYROLL_PAYMENT_MENU = "finance:payroll:payment";
    public static final String PAYROLL_PAYMENT_MARK = "finance:payroll:payment:mark";

    /* ============================================================
     * AI 助手（app_code = ai）：全部按权限控制，不区分员工侧与管理端
     * ============================================================ */
    public static final String APP_AI = "ai";
    public static final String AI_OVERVIEW_VIEW = "ai:overview:view";
    public static final String AI_MODEL_VIEW = "ai:model:view";
    public static final String AI_MODEL_EDIT = "ai:model:edit";
    public static final String AI_SOURCE_VIEW = "ai:source:view";
    public static final String AI_SOURCE_EDIT = "ai:source:edit";
    public static final String AI_TEMPLATE_VIEW = "ai:template:view";
    public static final String AI_TEMPLATE_EDIT = "ai:template:edit";
    public static final String AI_USAGE_VIEW = "ai:usage:view";
    public static final String AI_DRAFT_VIEW = "ai:draft:view";
}
