package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferBatchRequest;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetTransfer;
import com.laimengchao.sso.common.PageResult;

import java.util.List;

/** 资产调拨。 */
public interface AssetTransferService {

    PageResult<AssetTransfer> list(String keyword, String status, long current, long size);

    /** scope：out=我调出的、in=待我接收/我接收的、mine=与我相关；空值沿用 PC 可见范围。 */
    PageResult<AssetTransfer> list(String keyword, String status, long current, long size, String scope);

    AssetTransfer create(TransferSaveRequest request);

    /** 选原保管人后勾选其名下多张资产，一个事务批量生成多张待接收调拨单。 */
    List<AssetTransfer> batchCreate(TransferBatchRequest request);

    AssetTransfer update(String id, TransferSaveRequest request);

    /** 接收人本人确认调拨：确认后才变更资产卡片归属。 */
    AssetTransfer confirm(String id);

    /** 调拨人本人撤回：仅待接收可调，撤回后单据置 CANCELLED，资产仍在原保管人名下（WAITING 未改卡片）。 */
    AssetTransfer withdraw(String id);

    void delete(String id);
}
