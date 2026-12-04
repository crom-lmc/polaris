package com.laimengchao.sso.service.module.service.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.service.module.service.entity.ServiceSatisfaction;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface ServiceSatisfactionMapper extends BaseMapper<ServiceSatisfaction> {

    /** 评分汇总：条数/均分/五星/差评/已评工单数，一次聚合。 */
    @Select("""
            SELECT COUNT(*) AS cnt,
                   COALESCE(ROUND(AVG(score), 2), 0) AS avg_score,
                   SUM(CASE WHEN score = 5 THEN 1 ELSE 0 END) AS five,
                   SUM(CASE WHEN score <= 2 THEN 1 ELSE 0 END) AS bad,
                   COUNT(DISTINCT ticket_id) AS rated_tickets
            FROM svc_satisfaction WHERE deleted = 0 AND (${scopeSql})
            """)
    Map<String, Object> overviewSummary(@Param("scopeSql") String scopeSql);

    /** 评分分布 5→1。 */
    @Select("""
            SELECT score AS star, COUNT(*) AS c
            FROM svc_satisfaction WHERE deleted = 0 AND (${scopeSql})
            GROUP BY score
            """)
    List<Map<String, Object>> scoreDist(@Param("scopeSql") String scopeSql);

    /** 各服务大类平均分：评价关联工单取 category。 */
    @Select("""
            SELECT t.category AS grp, ROUND(AVG(s.score), 1) AS avg
            FROM svc_satisfaction s JOIN svc_ticket t ON t.id = s.ticket_id AND t.deleted = 0
            WHERE s.deleted = 0 AND (${ticketScope})
            GROUP BY t.category
            """)
    List<Map<String, Object>> groupScore(@Param("ticketScope") String ticketScope);
}
