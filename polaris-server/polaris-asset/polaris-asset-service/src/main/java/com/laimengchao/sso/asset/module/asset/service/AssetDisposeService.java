package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.DisposeSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetDispose;
import com.laimengchao.sso.common.PageResult;

/** 资产报废处置。 */
public interface AssetDisposeService {

    PageResult<AssetDispose> list(String keyword, String status, long current, long size);

    AssetDispose create(DisposeSaveRequest request);

    AssetDispose update(String id, DisposeSaveRequest request);

    void delete(String id);

    /**
     * 后端统一计算的删除权限：状态 ∈ {草稿 DRAFT, 编辑中 EDITING, 驳回 REJECTED} 且是制单人。
     * 驳回态按审批实例 applicant_id 精确判定；前端只认此结果。
     */
    boolean canDelete(AssetDispose e);

    /** 驳回态修改后原单重提：重新发起审批，状态回到 APPROVING。 */
    AssetDispose resubmit(String id, DisposeSaveRequest request);

    /** 财务处理失败后的手动重试：把单据重新置为待财务处理。 */
    AssetDispose retryFinance(String id);

    /** 审批中心终审回调：通过则进入财务处理中（FINANCE_PROCESSING），驳回则置 REJECTED；幂等。 */
    void handleApprovalResult(String bizId, boolean pass, Integer result);
}
