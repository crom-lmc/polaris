package com.laimengchao.sso.asset.module.asset.controller;

import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.DepreciationSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetDepreciation;
import com.laimengchao.sso.asset.module.asset.service.AssetDepreciationService;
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

/** 资产折旧明细接口。 */
@RestController
@RequiredArgsConstructor
public class AssetDepreciationController {

    private final AssetDepreciationService service;

    @GetMapping("/api/asset/depreciations")
    @Permit(PermissionCodes.ASSET_DEPRECIATION_LIST)
    public R<PageResult<AssetResponses.DepreciationResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(service.list(keyword, current, size), AssetResponses.DepreciationResponse::from));
    }

    @PostMapping("/api/asset/depreciations")
    @Permit(PermissionCodes.ASSET_DEPRECIATION_EDIT)
    public R<AssetResponses.DepreciationResponse> create(@RequestBody DepreciationSaveRequest request) {
        return R.ok(AssetResponses.DepreciationResponse.from(service.create(request)));
    }

    @PutMapping("/api/asset/depreciations/{id}")
    @Permit(PermissionCodes.ASSET_DEPRECIATION_EDIT)
    public R<AssetResponses.DepreciationResponse> update(@PathVariable("id") String id, @RequestBody DepreciationSaveRequest request) {
        return R.ok(AssetResponses.DepreciationResponse.from(service.update(id, request)));
    }

    @DeleteMapping("/api/asset/depreciations/{id}")
    @Permit(PermissionCodes.ASSET_DEPRECIATION_EDIT)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
