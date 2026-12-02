package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetTransfer;
import com.laimengchao.sso.common.PageResult;

/** 资产调拨。 */
public interface AssetTransferService {

    PageResult<AssetTransfer> list(String keyword, String status, long current, long size);

    AssetTransfer create(TransferSaveRequest request);

    AssetTransfer update(String id, TransferSaveRequest request);

    void delete(String id);
}
