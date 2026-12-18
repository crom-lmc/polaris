package com.laimengchao.sso.ehr.module.attendance.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.laimengchao.sso.ehr.integration.EmbedPointReader;
import com.laimengchao.sso.ehr.module.attendance.service.AttendanceDayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 考勤业务日服务实现。日切点来自埋点 ehr.attendance.day-cutoff.hour：
 * - 裸数字（如 6，可视化「数值配置」保存格式）或对象 {"hour":6} 均可识别；
 * - 0-23 合法；未配置 / 非法 / 0 一律按自然日（0 点换日）处理，保证配置中心故障时业务不异常。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceDayServiceImpl implements AttendanceDayService {

    /** 配置中心埋点：考勤日切点小时（0-23，0=自然日） */
    public static final String EMBED_DAY_CUTOFF_HOUR = "ehr.attendance.day-cutoff.hour";

    private final EmbedPointReader embedPointReader;

    @Override
    public LocalTime cutoff() {
        int hour = -1;
        JsonNode root = embedPointReader.root(EMBED_DAY_CUTOFF_HOUR);
        if (root != null) {
            if (root.isNumber()) {
                hour = root.asInt(-1);
            } else if (root.has("hour")) {
                hour = root.path("hour").asInt(-1);
            }
        }
        // 0 表示自然日（等价于不设日切点），非法值回退自然日
        return hour > 0 && hour < 24 ? LocalTime.of(hour, 0) : null;
    }

    @Override
    public LocalDate businessDate(LocalDateTime moment) {
        if (moment == null) {
            return LocalDate.now();
        }
        LocalTime cut = cutoff();
        if (cut == null || !moment.toLocalTime().isBefore(cut)) {
            return moment.toLocalDate();
        }
        return moment.toLocalDate().minusDays(1);
    }

    @Override
    public LocalDate currentBusinessDate() {
        return businessDate(LocalDateTime.now());
    }

    @Override
    public LocalDateTime dayStart(LocalDate businessDate) {
        LocalTime cut = cutoff();
        return cut == null ? businessDate.atStartOfDay() : businessDate.atTime(cut);
    }

    @Override
    public LocalDateTime dayEnd(LocalDate businessDate) {
        LocalTime cut = cutoff();
        return cut == null ? businessDate.plusDays(1).atStartOfDay() : businessDate.plusDays(1).atTime(cut);
    }
}
