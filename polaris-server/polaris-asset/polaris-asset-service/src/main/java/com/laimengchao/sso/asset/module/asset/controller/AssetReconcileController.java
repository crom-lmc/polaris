package com.laimengchao.sso.asset.module.asset.controller;

import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.ReconcileRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetReconcile;
import com.laimengchao.sso.asset.module.asset.service.AssetReconcileService;
import com.laimengchao.sso.asset.security.Permit;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 资产账实核对接口。 */
@RestController
@RequiredArgsConstructor
public class AssetReconcileController {

    private final AssetReconcileService service;

    @GetMapping("/api/asset/reconcile")
    @Permit(PermissionCodes.ASSET_RECONCILE_LIST)
    public R<PageResult<AssetResponses.ReconcileResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(service.list(keyword, current, size), AssetResponses.ReconcileResponse::from));
    }

    @PostMapping("/api/asset/reconcile")
    @Permit(PermissionCodes.ASSET_RECONCILE_EXPORT)
    public R<AssetResponses.ReconcileResponse> reconcile(@RequestBody ReconcileRequest request) {
        return R.ok(AssetResponses.ReconcileResponse.from(service.reconcile(request)));
    }
}
