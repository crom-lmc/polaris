package com.laimengchao.sso.settings.module.notice.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.settings.module.notice.dto.NoticeFeedQuery;
import com.laimengchao.sso.settings.module.notice.dto.NoticeSendRequest;
import com.laimengchao.sso.settings.module.notice.entity.NoticeRule;
import com.laimengchao.sso.settings.module.notice.vo.NoticeFeedVO;
import com.laimengchao.sso.settings.module.notice.vo.NoticeMessageVO;
import com.laimengchao.sso.settings.module.notice.vo.NoticeRuleVO;

import java.util.List;
import java.util.Map;

public interface NoticeService {

    /**
     * 按事件编码发送。规则停用或不存在且调用方未给兜底内容时返回 false，不产生任何数据。
     * <p>
     * 不加 @Transactional：调用方（审批引擎）在自己事务里调用，这里若抛异常被外层 catch，
     * 事务已标记 rollback-only，会把审批主流程一起回滚。单条 insert + 已兜底的邮件足够安全。
     */
    boolean send(NoticeSendRequest req);

    /**
     * 异步发送（专供 SLA 批量扫描等定时场景）：在 noticeAsyncExecutor 线程池执行 send，
     * 避免定时任务线程被逐条站内信/邮件阻塞。调用方需从外部 bean 调用本方法才会走代理生效。
     * 同步业务（审批引擎主流程）仍走 {@link #send(NoticeSendRequest)}，行为不变。
     */
    void sendAsync(NoticeSendRequest req);

    /**
     * 群发：同一条业务待办发给多个账号（如「HR 部门全员」）。
     * 逐条落库，返回成功条数；单条失败不影响其它人。
     */
    int sendBatch(NoticeSendRequest req);

    List<NoticeRuleVO> listRules(String keyword);

    NoticeRuleVO createRule(NoticeRule req);

    NoticeRuleVO updateRule(Long id, NoticeRule req);

    void deleteRule(Long id);

    List<NoticeMessageVO> myMessages(Long accountId, Integer kind, Boolean unreadOnly, Integer limit);

    /**
     * 我的消息服务端真分页：current/size/total 全由后端给出，不受 myMessages 的 limit 上限截断。
     * ruleCode 可选，用于只看某一类待办（如 service.ticket.assigned）。
     */
    PageResult<NoticeMessageVO> myMessagePage(Long accountId, Integer kind, Boolean unreadOnly,
                                               String ruleCode, String keyword, long current, long size);

    /**
     * 消息中心统一 feed 真分页：待办(kind=1)为站内待办 + 审批待我审批双源合并去重；
     * 消息(kind=2)为站内消息。四列筛选下推 SQL，total 准确、不受 limit 上限截断。
     * 附件按本页 notice 主键回填（合成审批项 id 为负数，无附件）。
     */
    PageResult<NoticeFeedVO> feedPage(Long accountId, NoticeFeedQuery q);

    /** 我的待办真实计数：全部/待处理/已完成/今日生成，按 ruleCode 过滤，供页签与卡片显示。 */
    Map<String, Long> myMessageStats(Long accountId, String ruleCode);

    /** 审批单办结后，把该单下的待办消息一并置为已读，前端待办自然消失 */
    int markBizHandled(String bizType, String bizId);

    /**
     * 单个审批任务被处理后，只把该审批人自己在这张单上的待办置为已读。
     * 多级审批时其他节点的审批人仍在等，不能用全单置读把它们提前清掉。
     */
    int markBizHandled(String bizType, String bizId, Long accountId);

    /**
     * 业务单据删除后，移除该单下全部未处理待办（kind=1）。
     * 走 MyBatis-Plus 逻辑删除，消息中心列表/统计立即不再出现。
     */
    int deleteBizTodos(String bizType, String bizId);

    long unreadCount(Long accountId, Integer kind);

    int markRead(Long accountId, List<Long> ids);

    int markAllRead(Long accountId);

    /** 取规则上配置的指定接收人（账号 ID 列表 + 组织节点 ID 列表），供业务方自行展开部门。 */
    Map<String, List<Long>> ruleReceivers(String code);
}
