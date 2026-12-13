package com.laimengchao.sso.ehr.module.attendance.support;

/**
 * 月度考勤确认待办的统一口径。
 * <p>
 * 每人每月一条待办：bizId = 员工ID + "|" + 月份，做到按人按月精确置读，
 * 既不误清他人待办，也不跨月串扰。发待办与置读必须共用这里的规则。
 */
public final class AttendanceConfirmCodes {

    /** 待办业务类型（独立命名空间，避免与审批模板 bizType 混淆） */
    public static final String BIZ_TYPE = "ehr.attendance.month-confirm";
    /** 消息规则编码，须先在系统配置 cfg_notice_rule 登记 */
    public static final String RULE_CODE = "ehr.attendance.month-confirm";

    private AttendanceConfirmCodes() {
    }

    /** 每人每月唯一的业务 ID */
    public static String bizId(Long employeeId, String month) {
        return employeeId + "|" + month;
    }
}
