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
}
