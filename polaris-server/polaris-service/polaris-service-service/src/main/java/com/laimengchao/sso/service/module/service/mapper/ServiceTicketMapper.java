package com.laimengchao.sso.service.module.service.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.service.module.service.entity.ServiceTicket;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface ServiceTicketMapper extends BaseMapper<ServiceTicket> {

    /**
     * 基础计数一次聚合返回，替代把全量工单读进 Java 再 stream 计数。
     * scopeSql 由 scopeCode 拼成 org_code LIKE 'xxx%' 的 OR 串；空范围固定 org_code = '__NO_ACCESS__'（fail-closed）。
     */
    @Select("""
            SELECT COUNT(*) AS total,
                   SUM(CASE WHEN status = 'WAITING' THEN 1 ELSE 0 END) AS waiting,
                   SUM(CASE WHEN status = 'PROCESSING' THEN 1 ELSE 0 END) AS processing,
                   SUM(CASE WHEN status IN ('RESOLVED','CLOSED','REJECTED','CANCELLED') THEN 1 ELSE 0 END) AS resolved,
                   SUM(CASE WHEN applicant_id = #{accountId} THEN 1 ELSE 0 END) AS mine
            FROM svc_ticket
            WHERE deleted = 0 AND (${scopeSql})
            """)
    Map<String, Object> dashboardBase(@Param("accountId") String accountId, @Param("scopeSql") String scopeSql);

    /**
     * 质量指标一次 JOIN 聚合：先按工单归并出首次响应/首次解决，再在 SQL 层汇总。
     * slaCase 是 CASE item_code WHEN 'IT-04' THEN 4 ... ELSE CASE category ... END END 小时数表达式，
     * 由 settings 阈值在 Java 侧拼装（只含数字与转义后的编码），无配置时 ELSE 0 表示无阈值不出数。
     */
    @Select("""
            SELECT COUNT(x.responded_at) AS response_sample,
                   COALESCE(ROUND(AVG(TIMESTAMPDIFF(MINUTE, x.created_at, x.responded_at)), 1), 0) AS avg_response_minutes,
                   COUNT(x.resolved_at) AS resolve_sample,
                   COALESCE(ROUND(AVG(TIMESTAMPDIFF(HOUR, x.created_at, x.resolved_at)), 1), 0) AS avg_resolve_hours,
                   SUM(CASE WHEN x.resolved_at IS NOT NULL AND x.reopened = 0 THEN 1 ELSE 0 END) AS first_solve,
                   SUM(CASE WHEN x.responded_at IS NOT NULL AND (${slaCase}) > 0 THEN 1 ELSE 0 END) AS sla_sample,
                   SUM(CASE WHEN x.responded_at IS NOT NULL AND (${slaCase}) > 0
                             AND TIMESTAMPDIFF(MINUTE, x.created_at, x.responded_at) <= (${slaCase}) * 60
                            THEN 1 ELSE 0 END) AS sla_met,
                   SUM(CASE WHEN x.sla_month = 1 AND x.responded_at IS NOT NULL AND (${slaCase}) > 0 THEN 1 ELSE 0 END) AS sla_month_sample,
                   SUM(CASE WHEN x.sla_month = 1 AND x.responded_at IS NOT NULL AND (${slaCase}) > 0
                             AND TIMESTAMPDIFF(MINUTE, x.created_at, x.responded_at) <= (${slaCase}) * 60
                            THEN 1 ELSE 0 END) AS sla_month_met
            FROM (
                SELECT t.id, t.item_code, t.category, t.created_at,
                       CASE WHEN t.created_at >= #{monthStart} AND t.created_at < #{monthEnd}
                            THEN 1 ELSE 0 END AS sla_month,
                       MIN(CASE WHEN l.action IN ('ASSIGN','AUTO_ASSIGN','CLAIM','NOTE')
                                 AND NOT (l.action = 'NOTE' AND l.operator_name = t.applicant_name)
                                THEN l.created_at END) AS responded_at,
                       MIN(CASE WHEN l.action = 'RESOLVE' THEN l.created_at END) AS resolved_at,
                       MAX(CASE WHEN l.action IN ('URGE','REOPEN','TRANSFER','REASSIGN')
                                THEN 1 ELSE 0 END) AS reopened
                FROM svc_ticket t
                LEFT JOIN svc_ticket_log l ON l.ticket_id = t.id AND l.deleted = 0
                WHERE t.deleted = 0 AND (${scopeSql})
                GROUP BY t.id
            ) x
            """)
    Map<String, Object> dashboardQuality(@Param("scopeSql") String scopeSql,
                                         @Param("slaCase") String slaCase,
                                         @Param("monthStart") String monthStart,
                                         @Param("monthEnd") String monthEnd);

    /** 状态分布 + 今日新增，一次扫描聚合。 */
    @Select("""
            SELECT COUNT(*) AS total,
                   SUM(CASE WHEN status = 'WAITING' THEN 1 ELSE 0 END) AS waiting,
                   SUM(CASE WHEN status = 'PROCESSING' THEN 1 ELSE 0 END) AS processing,
                   SUM(CASE WHEN status = 'RESOLVED' THEN 1 ELSE 0 END) AS pending,
                   SUM(CASE WHEN status = 'CLOSED' THEN 1 ELSE 0 END) AS done,
                   SUM(CASE WHEN status IN ('REJECTED','CANCELLED') THEN 1 ELSE 0 END) AS closed,
                   SUM(CASE WHEN created_at >= CURDATE() THEN 1 ELSE 0 END) AS today
            FROM svc_ticket WHERE deleted = 0 AND (${scopeSql})
            """)
    Map<String, Object> overviewStatus(@Param("scopeSql") String scopeSql);

    /** 最近 N 天每日工单量（含 0 天由 Java 补齐）。 */
    @Select("""
            SELECT DATE_FORMAT(created_at, '%Y-%m-%d') AS d, COUNT(*) AS c
            FROM svc_ticket
            WHERE deleted = 0 AND (${scopeSql}) AND created_at >= #{since}
            GROUP BY DATE_FORMAT(created_at, '%Y-%m-%d')
            """)
    List<Map<String, Object>> overviewDaily(@Param("scopeSql") String scopeSql, @Param("since") String since);

    /** 热门服务事项全量（按工单数倒序，卡片展示 Top5、弹窗展示全部）。 */
    @Select("""
            SELECT item_name AS name, COUNT(*) AS c
            FROM svc_ticket
            WHERE deleted = 0 AND (${scopeSql}) AND item_name IS NOT NULL AND item_name <> ''
            GROUP BY item_name ORDER BY c DESC
            """)
    List<Map<String, Object>> overviewItems(@Param("scopeSql") String scopeSql);

    /** 坐席工作量全量：总量 + 在处理量，按总量倒序（卡片展示 Top5、弹窗展示全部）。 */
    @Select("""
            SELECT handler_name AS name, COUNT(*) AS c,
                   SUM(CASE WHEN status = 'PROCESSING' THEN 1 ELSE 0 END) AS active
            FROM svc_ticket
            WHERE deleted = 0 AND (${scopeSql}) AND handler_name IS NOT NULL AND handler_name <> ''
            GROUP BY handler_name ORDER BY c DESC
            """)
    List<Map<String, Object>> overviewHandlers(@Param("scopeSql") String scopeSql);

    /** SLA 超时数：首次响应耗时超过阈值（事项→分类→全局），口径与 dashboard 一致。 */
    @Select("""
            SELECT COUNT(*) AS overdue
            FROM (
                SELECT t.id, t.item_code, t.category, t.created_at,
                       MIN(CASE WHEN l.action IN ('ASSIGN','AUTO_ASSIGN','CLAIM','NOTE')
                                 AND NOT (l.action = 'NOTE' AND l.operator_name = t.applicant_name)
                                THEN l.created_at END) AS responded_at
                FROM svc_ticket t
                LEFT JOIN svc_ticket_log l ON l.ticket_id = t.id AND l.deleted = 0
                WHERE t.deleted = 0 AND (${scopeSql})
                GROUP BY t.id
            ) x
            WHERE x.responded_at IS NOT NULL
              AND TIMESTAMPDIFF(MINUTE, x.created_at, x.responded_at) > (${slaCase}) * 60
            """)
    Map<String, Object> overviewOverdue(@Param("scopeSql") String scopeSql, @Param("slaCase") String slaCase);

    /** 当前账号相关计数：我发起的（各状态）+ 我接单在处理的。 */
    @Select("""
            SELECT SUM(CASE WHEN applicant_id = #{accountId} THEN 1 ELSE 0 END) AS mine_all,
                   SUM(CASE WHEN applicant_id = #{accountId} AND status = 'PROCESSING' THEN 1 ELSE 0 END) AS mine_progress,
                   SUM(CASE WHEN applicant_id = #{accountId} AND status = 'RESOLVED' THEN 1 ELSE 0 END) AS mine_pending,
                   SUM(CASE WHEN applicant_id = #{accountId} AND status IN ('RESOLVED','CLOSED','REJECTED','CANCELLED') THEN 1 ELSE 0 END) AS mine_done,
                   SUM(CASE WHEN handler_name = #{displayName} AND status = 'PROCESSING' THEN 1 ELSE 0 END) AS my_handle
            FROM svc_ticket WHERE deleted = 0 AND (${scopeSql})
            """)
    Map<String, Object> overviewMine(@Param("scopeSql") String scopeSql,
                                     @Param("accountId") String accountId,
                                     @Param("displayName") String displayName);
}
