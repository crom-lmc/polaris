package com.laimengchao.sso.settings.module.approval.service;

import com.laimengchao.sso.settings.module.approval.dto.ApprovalActionRequest;
import com.laimengchao.sso.settings.module.approval.entity.ApprDelegate;
import java.util.List;

public interface ApprovalMoveService {

    void transfer(Long taskId, ApprovalActionRequest req);

    void addSign(Long taskId, ApprovalActionRequest req);

    void cc(Long instanceId, List<Long> accountIds, ApprovalActionRequest req);

    List<ApprDelegate> delegates(Long ownerId);

    /** 管理端：全部委托配置（含停用），按创建时间倒序。 */
    List<ApprDelegate> allDelegates();

    /** 管理端：按 ID 删除委托配置。 */
    void deleteDelegate(Long id);

    /**
     * 登记委托（部门负责人请假期间代审，或管理端配转签）。
     * <p>
     * 有 id 按 id 更新；无 id 按 ownerId + remark 幂等。
     * 启用状态下按「owner + 业务维度」校验时间段不重叠，避免派单命中多笔。
     */
    ApprDelegate upsertDelegate(ApprDelegate d);

}
