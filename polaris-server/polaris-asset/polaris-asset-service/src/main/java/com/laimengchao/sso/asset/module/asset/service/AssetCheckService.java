package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.CheckSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCheck;
import com.laimengchao.sso.common.PageResult;

/** 资产盘点。 */
public interface AssetCheckService {

    PageResult<AssetCheck> list(String keyword, long current, long size);

    AssetCheck create(CheckSaveRequest request);

    AssetCheck update(String id, CheckSaveRequest request);

    void delete(String id);

    /** 后端统一计算的删除权限：草稿/编辑中/驳回 + 制单人 */
    boolean canDelete(AssetCheck e);

    /** 驳回态修改后原单重提 */
    AssetCheck resubmit(String id, CheckSaveRequest request);

    /** 业务处理失败后手动重试 */
    AssetCheck retryFinance(String id);

    /** 审批中心终审回调 */
    void handleApprovalResult(String bizId, boolean pass, Integer result);
}
