package com.laimengchao.sso.ehr.module.attendance.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 考勤业务日服务：统一「某个时刻归属哪个考勤日」的口径。
 * <p>
 * 默认按自然日（0 点换日）；当埋点 {@code ehr.attendance.day-cutoff.hour} 配置了日切点（如 6），
 * 则 [当日 00:00, 日切点) 的打卡/流水归属「前一考勤日」，日切点及之后归属当日。
 * 例如日切点=6 时：2026-12-18 01:30 归属考勤日 2026-12-17，2026-12-18 06:00 归属 2026-12-18。
 * <p>
 * 所有需要「按时刻归日」的场景（打卡落库、日汇总捞流水、查询区间、补卡归日、模拟打卡）
 * MUST 走本服务，避免各处口径不一致导致「流水在 A 日、汇总算到 B 日」的错位。
 */
public interface AttendanceDayService {

    /** 当前生效的日切点时刻；未配置/非法时返回 null（表示按自然日 0 点换日） */
    LocalTime cutoff();

    /** 某时刻归属的考勤业务日 */
    LocalDate businessDate(LocalDateTime moment);

    /** 当前时刻的考勤业务日（服务器时间） */
    LocalDate currentBusinessDate();

    /** 某考勤业务日的流水区间左边界（含）。自然日口径为当日 00:00；有日切点为当日 cutoff */
    LocalDateTime dayStart(LocalDate businessDate);

    /** 某考勤业务日的流水区间右边界（不含）。自然日口径为次日 00:00；有日切点为次日 cutoff */
    LocalDateTime dayEnd(LocalDate businessDate);
}
