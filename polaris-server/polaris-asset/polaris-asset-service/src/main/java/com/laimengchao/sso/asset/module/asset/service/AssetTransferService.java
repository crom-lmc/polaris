package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferBatchRequest;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetTransfer;
import com.laimengchao.sso.common.PageResult;

import java.util.List;

/** 资产调拨。 */
public interface AssetTransferService {

    PageResult<AssetTransfer> list(String keyword, String status, long current, long size);

    AssetTransfer create(TransferSaveRequest request);

    /** 选原保管人后勾选其名下多张资产，一个事务批量生成多张待接收调拨单。 */
    List<AssetTransfer> batchCreate(TransferBatchRequest request);

    AssetTransfer update(String id, TransferSaveRequest request);

    /** 接收人本人确认调拨：确认后才变更资产卡片归属。 */
    AssetTransfer confirm(String id);

    void delete(String id);
}
