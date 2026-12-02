package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.RepairSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetRepair;
import com.laimengchao.sso.common.PageResult;

/** 资产维修。 */
public interface AssetRepairService {

    PageResult<AssetRepair> list(String keyword, String status, long current, long size);

    AssetRepair create(RepairSaveRequest request);

    AssetRepair update(String id, RepairSaveRequest request);

    void delete(String id);
}
