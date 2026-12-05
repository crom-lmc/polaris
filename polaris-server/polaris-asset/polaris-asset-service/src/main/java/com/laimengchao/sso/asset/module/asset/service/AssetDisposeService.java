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

    /** 审批中心终审回调：通过则处置单置 DONE 并把卡片置 DISPOSED，驳回则置 REJECTED；幂等。 */
    void handleApprovalResult(String bizId, boolean pass, Integer result);
}
