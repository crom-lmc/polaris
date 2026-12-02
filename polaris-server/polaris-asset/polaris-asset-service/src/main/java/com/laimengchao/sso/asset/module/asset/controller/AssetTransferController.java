package com.laimengchao.sso.asset.module.asset.controller;

import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;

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
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(service.list(keyword, status, current, size), AssetResponses.TransferResponse::from));
    }

    @PostMapping("/api/asset/transfers")
    @Permit(PermissionCodes.ASSET_TRANSFER_EDIT)
    public R<AssetResponses.TransferResponse> create(@RequestBody TransferSaveRequest request) {
        return R.ok(AssetResponses.TransferResponse.from(service.create(request)));
    }

    @PutMapping("/api/asset/transfers/{id}")
    @Permit(PermissionCodes.ASSET_TRANSFER_EDIT)
    public R<AssetResponses.TransferResponse> update(@PathVariable("id") String id, @RequestBody TransferSaveRequest request) {
        return R.ok(AssetResponses.TransferResponse.from(service.update(id, request)));
    }

    @DeleteMapping("/api/asset/transfers/{id}")
    @Permit(PermissionCodes.ASSET_TRANSFER_EDIT)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
