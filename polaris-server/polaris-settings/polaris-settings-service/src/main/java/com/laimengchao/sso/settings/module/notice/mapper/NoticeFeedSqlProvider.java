package com.laimengchao.sso.settings.module.notice.mapper;

import com.laimengchao.sso.settings.module.notice.dto.NoticeFeedQuery;
import org.apache.ibatis.annotations.Param;

/**
 * 消息中心统一 feed 动态 SQL。
 *
 * <p>待办（kind=1）双源合并：站内待办 notice_message(kind=1) 与审批「待我审批」
 * 在 SQL 层 UNION ALL，同一审批单只保留一条（站内优先，站内没有才用审批单合成），
 * 四个筛选 + 分页 + total 全部下推到数据库，前端不再本地 slice/filter。</p>
 */
public class NoticeFeedSqlProvider {

    public String countFeed(@Param("q") NoticeFeedQuery q) {
        return "SELECT COUNT(*) FROM (" + unionBody(q) + ") feed WHERE 1=1" + filters(q);
    }

    public String pageFeed(@Param("q") NoticeFeedQuery q) {
        return "SELECT feed.* FROM (" + unionBody(q) + ") feed WHERE 1=1" + filters(q)
                + " ORDER BY feed.createdAt DESC, feed.id DESC"
                + " LIMIT " + q.offset() + ", " + q.getSize();
    }

    /** 统一列结构：站内待办/消息 + 审批合成项。合成项 id 取负数避免与雪花主键冲突。 */
    private String unionBody(NoticeFeedQuery q) {
        int kind = q.getKind() == null ? 1 : q.getKind();
        StringBuilder sb = new StringBuilder();
        if (kind == 1) {
            sb.append(noticePart(1)).append(" UNION ALL ").append(approvalPart());
        } else {
            sb.append(noticePart(2));
        }
        return sb.toString();
    }

    /** notice_message 部分。有 biz_id 的按 (biz_type,biz_id) 取最新一条，避免同一审批单多条。 */
    private String noticePart(int kind) {
        return "SELECT n.id AS id, n.kind AS kind, n.title AS title, n.content AS content,"
                + " n.biz_type AS bizType, n.biz_id AS bizId, n.biz_no AS bizNo,"
                + " n.applicant_name AS applicantName, n.link AS link, n.module AS module,"
                + " n.module AS todoType,"
                + " COALESCE(tpl.app_code, r.app_code, '') AS groupApp,"
                + " COALESCE(tpl.biz_name, r.name, n.module, '') AS groupName,"
                + " n.read_at AS readAt, n.created_at AS createdAt"
                + " FROM notice_message n"
                + " LEFT JOIN cfg_approval_template tpl ON tpl.biz_type = n.biz_type AND tpl.deleted = 0"
                + " LEFT JOIN cfg_notice_rule r ON r.code = n.rule_code AND r.deleted = 0"
                + " WHERE n.account_id = #{q.accountId} AND n.kind = " + kind + " AND n.deleted = 0"
                + " AND (n.biz_id IS NULL OR n.biz_id = '' OR n.id = ("
                + "   SELECT MAX(n2.id) FROM notice_message n2"
                + "   WHERE n2.account_id = n.account_id AND n2.kind = " + kind + " AND n2.deleted = 0"
                + "     AND n2.biz_id = n.biz_id AND n2.biz_type = n.biz_type))";
    }

    /** 审批「待我审批」合成项：只补站内没有对应待办的审批单，同一单每人只留一条。 */
    private String approvalPart() {
        return "SELECT -i.id AS id, 1 AS kind, i.title AS title, '' AS content,"
                + " i.biz_type AS bizType, CAST(i.id AS CHAR) AS bizId, i.biz_no AS bizNo,"
                + " i.applicant_name AS applicantName, '/approvals' AS link, '审批中心' AS module,"
                + " '审批中心' AS todoType,"
                + " COALESCE(tpl.app_code, '') AS groupApp, COALESCE(tpl.biz_name, '') AS groupName,"
                + " CAST(NULL AS DATETIME) AS readAt, i.created_at AS createdAt"
                + " FROM appr_instance i"
                + " JOIN appr_task t ON t.instance_id = i.id AND t.deleted = 0"
                + " LEFT JOIN cfg_approval_template tpl ON tpl.biz_type = i.biz_type AND tpl.deleted = 0"
                + " WHERE t.approver_id = #{q.accountId} AND t.status = 0 AND t.task_kind = 'APPROVE'"
                + "   AND i.deleted = 0 AND i.status <> 3"
                + "   AND NOT EXISTS (SELECT 1 FROM notice_message n3"
                + "        WHERE n3.account_id = #{q.accountId} AND n3.kind = 1 AND n3.deleted = 0"
                + "          AND (n3.biz_id = CAST(i.id AS CHAR)"
                + "               OR (i.biz_id IS NOT NULL AND i.biz_id <> '' AND n3.biz_id = i.biz_id)))"
                + "   AND NOT EXISTS (SELECT 1 FROM appr_task t2"
                + "        WHERE t2.instance_id = i.id AND t2.approver_id = #{q.accountId}"
                + "          AND t2.status = 0 AND t2.task_kind = 'APPROVE' AND t2.deleted = 0"
                + "          AND t2.id < t.id)";
    }

    /** 四列筛选：主题 / 业务编码 / 发起人 / 应用。应用兼容前端 bizType 前缀兜底。 */
    private String filters(NoticeFeedQuery q) {
        StringBuilder sb = new StringBuilder();
        if (has(q.getSubject())) {
            sb.append(" AND (feed.title LIKE CONCAT('%', #{q.subject}, '%')"
                    + " OR feed.content LIKE CONCAT('%', #{q.subject}, '%'))");
        }
        if (has(q.getBizNo())) {
            sb.append(" AND feed.bizNo LIKE CONCAT('%', #{q.bizNo}, '%')");
        }
        if (has(q.getApplicant())) {
            sb.append(" AND feed.applicantName LIKE CONCAT('%', #{q.applicant}, '%')");
        }
        if (has(q.getApp())) {
            if ("__general__".equals(q.getApp())) {
                sb.append(" AND (feed.groupApp IS NULL OR feed.groupApp = '')");
            } else {
                sb.append(" AND (feed.groupApp = #{q.app}"
                        + " OR ((feed.groupApp IS NULL OR feed.groupApp = '')"
                        + "      AND SUBSTRING_INDEX(feed.bizType, '.', 1) = #{q.app}))");
            }
        }
        return sb.toString();
    }

    private static boolean has(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
