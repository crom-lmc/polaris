package com.laimengchao.sso.asset.module.asset.controller;

import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.RepairSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetRepair;
import com.laimengchao.sso.asset.module.asset.service.AssetRepairService;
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

/** 资产维修接口。 */
@RestController
@RequiredArgsConstructor
public class AssetRepairController {

    private final AssetRepairService service;

    @GetMapping("/api/asset/repairs")
    @Permit(PermissionCodes.ASSET_REPAIR_LIST)
    public R<PageResult<AssetResponses.RepairResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(service.list(keyword, status, current, size), AssetResponses.RepairResponse::from));
    }

    @PostMapping("/api/asset/repairs")
    @Permit(PermissionCodes.ASSET_REPAIR_EDIT)
    public R<AssetResponses.RepairResponse> create(@RequestBody RepairSaveRequest request) {
        return R.ok(AssetResponses.RepairResponse.from(service.create(request)));
    }

    @PutMapping("/api/asset/repairs/{id}")
    @Permit(PermissionCodes.ASSET_REPAIR_EDIT)
    public R<AssetResponses.RepairResponse> update(@PathVariable("id") String id, @RequestBody RepairSaveRequest request) {
        return R.ok(AssetResponses.RepairResponse.from(service.update(id, request)));
    }

    @DeleteMapping("/api/asset/repairs/{id}")
    @Permit(PermissionCodes.ASSET_REPAIR_EDIT)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
