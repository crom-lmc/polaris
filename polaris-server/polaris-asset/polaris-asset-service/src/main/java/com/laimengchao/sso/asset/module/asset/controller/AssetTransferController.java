package com.laimengchao.sso.asset.module.asset.controller;

import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferBatchRequest;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetTransfer;
import com.laimengchao.sso.asset.module.asset.service.AssetTransferService;
import com.laimengchao.sso.asset.security.Permit;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 资产调拨接口。 */
@RestController
@RequiredArgsConstructor
public class AssetTransferController {

    private final AssetTransferService service;

    @GetMapping("/api/asset/transfers")
    @Permit(PermissionCodes.ASSET_TRANSFER_LIST)
    public R<PageResult<AssetResponses.TransferResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size,
            @RequestParam(value = "scope", required = false) String scope) {
        return R.ok(AssetResponses.page(service.list(keyword, status, current, size, scope), AssetResponses.TransferResponse::from));
    }

    @PostMapping("/api/asset/transfers")
    @Permit(PermissionCodes.ASSET_TRANSFER_EDIT)
    public R<AssetResponses.TransferResponse> create(@RequestBody TransferSaveRequest request) {
        return R.ok(AssetResponses.TransferResponse.from(service.create(request)));
    }

    /** 选原保管人后按多张资产批量建调拨单（一个事务）。 */
    @PostMapping("/api/asset/transfers/batch")
    @Permit(PermissionCodes.ASSET_TRANSFER_EDIT)
    public R<java.util.List<AssetResponses.TransferResponse>> batchCreate(@RequestBody TransferBatchRequest request) {
        return R.ok(service.batchCreate(request).stream().map(AssetResponses.TransferResponse::from).toList());
    }

    @PutMapping("/api/asset/transfers/{id}")
    @Permit(PermissionCodes.ASSET_TRANSFER_EDIT)
    public R<AssetResponses.TransferResponse> update(@PathVariable("id") String id, @RequestBody TransferSaveRequest request) {
        return R.ok(AssetResponses.TransferResponse.from(service.update(id, request)));
    }

    /** 接收人本人确认调拨：确认后才变更资产卡片归属。 */
    @PostMapping("/api/asset/transfers/{id}/confirm")
    @Permit(PermissionCodes.ASSET_TRANSFER_EDIT)
    public R<AssetResponses.TransferResponse> confirm(@PathVariable("id") String id) {
        return R.ok(AssetResponses.TransferResponse.from(service.confirm(id)));
    }

    /** 调拨人本人撤回：仅待接收可调，撤回后单据 CANCELLED，资产恢复原保管人。 */
    @PostMapping("/api/asset/transfers/{id}/withdraw")
    @Permit(PermissionCodes.ASSET_TRANSFER_WITHDRAW)
    public R<AssetResponses.TransferResponse> withdraw(@PathVariable("id") String id) {
        return R.ok(AssetResponses.TransferResponse.from(service.withdraw(id)));
    }

    @DeleteMapping("/api/asset/transfers/{id}")
    @Permit(PermissionCodes.ASSET_TRANSFER_EDIT)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
