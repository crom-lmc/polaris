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

import java.util.List;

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
        PageResult<AssetDepreciation> page = service.list(keyword, current, size);
        if (page == null) return R.ok(null);
        List<AssetResponses.DepreciationResponse> rows = page.getRecords() == null ? List.of()
                : page.getRecords().stream().map(e -> {
                    AssetResponses.DepreciationResponse vo = AssetResponses.DepreciationResponse.from(e);
                    vo.setCanDelete(service.canDelete(e));
                    return vo;
                }).toList();
        return R.ok(PageResult.of(rows, page.getTotal(), page.getPage(), page.getSize()));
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

    /** 驳回态修改后原单重提 */
    @PostMapping("/api/asset/depreciations/{id}/resubmit")
    @Permit(PermissionCodes.ASSET_DEPRECIATION_EDIT)
    public R<AssetResponses.DepreciationResponse> resubmit(@PathVariable("id") String id, @RequestBody DepreciationSaveRequest request) {
        return R.ok(AssetResponses.DepreciationResponse.from(service.resubmit(id, request)));
    }

    /** 凭证生成失败后手动重试 */
    @PostMapping("/api/asset/depreciations/{id}/retry-finance")
    @Permit(PermissionCodes.ASSET_DEPRECIATION_FINANCE_RETRY)
    public R<AssetResponses.DepreciationResponse> retryFinance(@PathVariable("id") String id) {
        return R.ok(AssetResponses.DepreciationResponse.from(service.retryFinance(id)));
    }

    @DeleteMapping("/api/asset/depreciations/{id}")
    @Permit(PermissionCodes.ASSET_DEPRECIATION_DELETE)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
