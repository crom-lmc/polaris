package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.DepreciationSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetDepreciation;
import com.laimengchao.sso.common.PageResult;

/** 资产折旧明细。 */
public interface AssetDepreciationService {

    PageResult<AssetDepreciation> list(String keyword, long current, long size);

    AssetDepreciation create(DepreciationSaveRequest request);

    AssetDepreciation update(String id, DepreciationSaveRequest request);

    void delete(String id);

    /** 后端统一计算的删除权限：草稿/编辑中/驳回 + 制单人 */
    boolean canDelete(AssetDepreciation e);

    /** 驳回态修改后原单重提 */
    AssetDepreciation resubmit(String id, DepreciationSaveRequest request);

    /** 凭证生成失败后手动重试 */
    AssetDepreciation retryFinance(String id);

    /** 审批中心终审回调 */
    void handleApprovalResult(String bizId, boolean pass, Integer result);
}
