package com.laimengchao.sso.service.module.service.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests;
import com.laimengchao.sso.service.module.service.dto.ServiceResponses;
import com.laimengchao.sso.service.module.service.entity.ServiceTicket;

import java.util.List;

/** 服务台一期：服务目录只读、工单提交/我的工单/工单池/接单处理与基础统计。 */
public interface ServiceTicketService {

    /** 分类与服务事项均来自 settings 字典，不在服务台本地维护。 */
    ServiceResponses.CatalogResponse catalog(String category);

    PageResult<ServiceTicket> list(String view, String keyword, String status, String statuses,
                                   String category, String urgency, long current, long size);

    /** 概览聚合统计（全量 SQL 聚合 + 短缓存），供真分页页面统计卡片使用。 */
    ServiceResponses.OverviewResponse overview();

    ServiceTicket detail(String id);

    /** 取工单附件 file_ids（逗号分隔）供签名预览，受数据权限约束；无附件返回空串。 */
    String attachmentFileIds(String id);

    ServiceTicket create(ServiceRequests.TicketSaveRequest req);

    ServiceTicket update(String id, ServiceRequests.TicketSaveRequest req);

    void submit(String id);

    void claim(String id, ServiceRequests.TicketActionRequest req);

    void resolve(String id, ServiceRequests.TicketActionRequest req);

    void close(String id, ServiceRequests.TicketActionRequest req);

    /** 打回：申请人对「待确认」工单不满意，退回处理中由坐席继续处理。 */
    void reopen(String id, ServiceRequests.TicketActionRequest req);

    /** 批量派单：工单池勾选后统一指派处理人。 */
    void batchAssign(ServiceRequests.BatchAssignRequest req);

    /** 转派：处理中工单改派给其他坐席。 */
    void reassign(String id, ServiceRequests.TicketActionRequest req);

    /** 追加处理记录：申请人/接单人均可发言，只写流转日志，不改变工单状态。 */
    void note(String id, ServiceRequests.TicketNoteRequest req);

    /** 工单处理记录列表：申请人与接单人均可查看，含系统流转留痕。 */
    List<ServiceResponses.TicketLogResponse> logs(String id);

    /** 催单：通知当前处理人/服务组，并记录催办日志。 */
    void urge(String id, ServiceRequests.TicketNoteRequest req);

    void delete(String id);

    ServiceResponses.DashboardResponse dashboard();

    /** 审批中心终审回调：通过→待接单，驳回/撤回/终止→草稿（仅 PENDING 更新，幂等）。 */
    void handleApprovalResult(String bizId, boolean pass, Integer result);

    /** 审批信息反查：未发起返回 null。 */
    ServiceResponses.ApprovalInfoResponse approvalInfo(String id);
}
