package com.laimengchao.sso.ai.module.ai.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.ai.module.ai.entity.AiDocTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 草稿自动补全：按模板的 lookup_config 从业务库只读数据回填模型无法确定、但可实时查询的字段。
 * 例如会议室预定时，用户只说「下午14点-16点、容纳8人」，据此选择容量足够且时段空闲的会议室并补齐日期。
 * 查询失败只记警告，不影响草稿生成；提交仍由原业务服务复核。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DraftLookupSupport {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final Pattern TABLE_SAFE = Pattern.compile("^[a-zA-Z0-9_]+\\.[a-zA-Z0-9_]+$");
    private static final Pattern CAPACITY_PATTERN = Pattern.compile("(\\d{1,3})\\s*人");

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public void apply(AiDocTemplate tpl, Map<String, Object> values, String question) {
        if (tpl == null || !StringUtils.hasText(tpl.getLookupConfig()) || values == null) return;
        try {
            JsonNode cfg = objectMapper.readTree(tpl.getLookupConfig());
            if ("MEETING_ROOM".equals(text(cfg, "type", ""))) {
                resolveMeetingRoom(cfg, values, question);
            }
        } catch (Exception e) {
            log.warn("草稿自动补全失败，保留模型原始抽取结果：tpl={} {}", tpl.getTplKey(), e.getMessage());
        }
    }

    private void resolveMeetingRoom(JsonNode cfg, Map<String, Object> values, String question) {
        String roomField = text(cfg, "roomField", "会议室");
        String dateField = text(cfg, "dateField", "日期");
        String capacityField = text(cfg, "capacityField", "参会人数");
        String startField = text(cfg, "startField", "开始时间");
        String endField = text(cfg, "endField", "结束时间");
        String roomTable = safeTable(cfg, "roomTable", "polaris_meetingroom.meeting_room");
        String bookingTable = safeTable(cfg, "bookingTable", "polaris_meetingroom.meeting_booking");
        int maxScanDays = Math.max(0, Math.min(14, cfg.path("maxScanDays").asInt(7)));

        LocalDate date = parseDate(str(values.get(dateField)));
        boolean explicitDate = date != null;
        if (!explicitDate) date = LocalDate.now();

        int capacity = parseInt(str(values.get(capacityField)));
        if (capacity <= 0 && question != null) {
            Matcher m = CAPACITY_PATTERN.matcher(question);
            if (m.find()) capacity = Integer.parseInt(m.group(1));
        }
        if (capacity <= 0) capacity = 1;

        LocalTime start = parseTime(str(values.get(startField)));
        LocalTime end = parseTime(str(values.get(endField)));
        if (start == null || end == null || !end.isAfter(start)) {
            start = null;
            end = null;
        }

        List<Map<String, Object>> rooms = jdbcTemplate.queryForList(
                "SELECT r.id, r.name, r.max_capacity, r.comfort_capacity, r.need_approval "
                        + "FROM " + roomTable + " r WHERE r.deleted = 0 AND r.status = '可用' "
                        + "AND r.max_capacity >= ? ORDER BY r.need_approval ASC, r.max_capacity ASC, r.id ASC",
                capacity);
        if (rooms.isEmpty()) return;

        for (int day = 0; day <= maxScanDays; day++) {
            LocalDate candidate = date.plusDays(day);
            if (day > 0 && explicitDate) break;
            LocalDateTime dayStart = candidate.atStartOfDay();
            LocalDateTime dayEnd = candidate.plusDays(1).atStartOfDay();
            List<Map<String, Object>> busy = jdbcTemplate.queryForList(
                    "SELECT room_id, start_time, end_time FROM " + bookingTable
                            + " WHERE deleted = 0 AND status IN ('PENDING','CHECKED_IN') "
                            + "AND start_time < ? AND end_time > ?",
                    java.sql.Timestamp.valueOf(dayEnd), java.sql.Timestamp.valueOf(dayStart));

            LocalDateTime slotStart = start == null ? null : candidate.atTime(start);
            LocalDateTime slotEnd = end == null ? null : candidate.atTime(end);
            if (slotStart != null && candidate.equals(LocalDate.now())
                    && !slotStart.isAfter(LocalDateTime.now().withSecond(0).withNano(0))) {
                continue;
            }

            for (Map<String, Object> room : rooms) {
                long roomId = ((Number) room.get("id")).longValue();
                if (slotStart != null && hasConflict(busy, roomId, slotStart, slotEnd)) continue;
                values.put(roomField, String.valueOf(room.get("name")));
                values.put(dateField, candidate.format(DATE_FMT));
                return;
            }
        }
    }

    private static boolean hasConflict(List<Map<String, Object>> busy, long roomId,
                                       LocalDateTime slotStart, LocalDateTime slotEnd) {
        for (Map<String, Object> b : busy) {
            Object rid = b.get("room_id");
            if (!(rid instanceof Number) || ((Number) rid).longValue() != roomId) continue;
            LocalDateTime bs = toLdt(b.get("start_time"));
            LocalDateTime be = toLdt(b.get("end_time"));
            if (bs != null && be != null && bs.isBefore(slotEnd) && be.isAfter(slotStart)) return true;
        }
        return false;
    }

    private static LocalDateTime toLdt(Object v) {
        if (v == null) return null;
        if (v instanceof java.sql.Timestamp ts) return ts.toLocalDateTime();
        if (v instanceof LocalDateTime ldt) return ldt;
        if (v instanceof java.util.Date d) return LocalDateTime.ofInstant(d.toInstant(), ZoneId.systemDefault());
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) return null;
        try {
            return LocalDateTime.parse(s.replace(' ', 'T'));
        } catch (Exception e) {
            return null;
        }
    }

    private static LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        String v = s.trim();
        try {
            return LocalDate.parse(v.substring(0, Math.min(10, v.length())));
        } catch (Exception ignored) {
            Matcher m = Pattern.compile("(\\d{1,2})月(\\d{1,2})[日号]?").matcher(v);
            if (m.find()) {
                try {
                    return LocalDate.of(LocalDate.now().getYear(), Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
                } catch (Exception ignored2) {
                    return null;
                }
            }
            return null;
        }
    }

    private static LocalTime parseTime(String s) {
        if (s == null || s.isBlank()) return null;
        String v = s.trim();
        Matcher m = Pattern.compile("^(\\d{1,2}):(\\d{2})$").matcher(v);
        if (m.matches()) {
            try {
                return LocalTime.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    private static String text(JsonNode cfg, String key, String fallback) {
        JsonNode n = cfg.get(key);
        return n != null && !n.isNull() && !n.asText().isBlank() ? n.asText().trim() : fallback;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static int parseInt(String s) {
        if (s == null || s.isBlank()) return 0;
        Matcher m = Pattern.compile("\\d+").matcher(s);
        return m.find() ? Integer.parseInt(m.group()) : 0;
    }

    private static String safeTable(JsonNode cfg, String key, String fallback) {
        String v = text(cfg, key, fallback);
        return TABLE_SAFE.matcher(v).matches() ? v : fallback;
    }
}
