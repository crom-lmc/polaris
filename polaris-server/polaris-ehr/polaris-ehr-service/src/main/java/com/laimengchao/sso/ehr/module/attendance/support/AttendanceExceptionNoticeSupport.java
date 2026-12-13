package com.laimengchao.sso.ehr.module.attendance.support;

import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceDaily;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

/**
 * 考勤异常站内消息的统一口径。
 * <p>
 * 与前一日考勤异常提醒共用异常状态定义，但这里是消息中心 kind=2 的「消息」，
 * 点击查看即置读；不复用待办的 bizHandled，也不影响待办只在业务办结后置读的规则。
 */
public final class AttendanceExceptionNoticeSupport {

    /** 消息业务类型：独立命名空间，避免与审批模板 bizType 混淆 */
    public static final String BIZ_TYPE = "ehr.attendance.exception";
    /** 消息规则编码，须先在 settings.cfg_notice_rule 登记 */
    public static final String RULE_CODE = "ehr.attendance.exception-notice";
    /** 消息列表「模块」列展示值 */
    public static final String MODULE = "人事中心";

    /** 迟到 / 早退 / 迟到早退 / 缺卡 / 旷工，与 EHR 内部提醒口径一致 */
    public static final Set<String> EXCEPTION_STATUSES =
            Set.of("LATE", "EARLY", "LATE_EARLY", "MISSING_PUNCH", "ABSENT");

    private static final Map<String, String> STATUS_NAMES = Map.of(
            "LATE", "迟到",
            "EARLY", "早退",
            "LATE_EARLY", "迟到早退",
            "ABSENT", "旷工",
            "MISSING_PUNCH", "缺卡");

    private AttendanceExceptionNoticeSupport() {
    }

    /** 每人每天一条消息：bizId = 员工ID + "|" + 日期，便于后续按人按日精确处理。 */
    public static String bizId(Long employeeId, LocalDate date) {
        return employeeId + "|" + date;
    }

    /** 消息深链：员工自助「我的打卡记录」页签，直接定位异常当天。 */
    public static String link(String webBaseUrl, LocalDate date) {
        String base = webBaseUrl == null ? "" : webBaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/attendance?tab=punches-mine&date=" + date;
    }

    /** 异常明细文案：状态 + 迟到/早退分钟 + 缺卡方向。 */
    public static String detail(AttendanceDaily row) {
        if (row == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder("考勤异常：")
                .append(STATUS_NAMES.getOrDefault(row.getStatus(), String.valueOf(row.getStatus())));
        if (nvl(row.getLateMinutes()) > 0) {
            sb.append("，迟到 ").append(row.getLateMinutes()).append(" 分钟");
        }
        if (nvl(row.getEarlyMinutes()) > 0) {
            sb.append("，早退 ").append(row.getEarlyMinutes()).append(" 分钟");
        }
        if ("MISSING_PUNCH".equals(row.getStatus())) {
            if (row.getFirstIn() == null && row.getLastOut() == null) {
                sb.append("，上下班均未打卡");
            } else if (row.getFirstIn() == null) {
                sb.append("，上班缺卡");
            } else if (row.getLastOut() == null) {
                sb.append("，下班缺卡");
            }
        }
        return sb.toString();
    }

    private static int nvl(Integer v) {
        return v == null ? 0 : v;
    }
}
