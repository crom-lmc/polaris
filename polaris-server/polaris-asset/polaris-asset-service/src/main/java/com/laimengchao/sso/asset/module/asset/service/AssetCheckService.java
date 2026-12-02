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
}
