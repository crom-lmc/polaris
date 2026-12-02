package com.laimengchao.sso.asset.module.asset.controller;

import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.DisposeSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetDispose;
import com.laimengchao.sso.asset.module.asset.service.AssetDisposeService;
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

/** 资产报废处置接口。 */
@RestController
@RequiredArgsConstructor
public class AssetDisposeController {

    private final AssetDisposeService service;

    @GetMapping("/api/asset/disposes")
    @Permit(PermissionCodes.ASSET_DISPOSE_LIST)
    public R<PageResult<AssetResponses.DisposeResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(service.list(keyword, status, current, size), AssetResponses.DisposeResponse::from));
    }

    @PostMapping("/api/asset/disposes")
    @Permit(PermissionCodes.ASSET_DISPOSE_EDIT)
    public R<AssetResponses.DisposeResponse> create(@RequestBody DisposeSaveRequest request) {
        return R.ok(AssetResponses.DisposeResponse.from(service.create(request)));
    }

    @PutMapping("/api/asset/disposes/{id}")
    @Permit(PermissionCodes.ASSET_DISPOSE_EDIT)
    public R<AssetResponses.DisposeResponse> update(@PathVariable("id") String id, @RequestBody DisposeSaveRequest request) {
        return R.ok(AssetResponses.DisposeResponse.from(service.update(id, request)));
    }

    @DeleteMapping("/api/asset/disposes/{id}")
    @Permit(PermissionCodes.ASSET_DISPOSE_EDIT)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
