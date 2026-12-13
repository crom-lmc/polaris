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

import java.util.List;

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
        PageResult<AssetDispose> page = service.list(keyword, status, current, size);
        if (page == null) return R.ok(null);
        List<AssetResponses.DisposeResponse> rows = page.getRecords() == null ? List.of()
                : page.getRecords().stream().map(e -> {
                    AssetResponses.DisposeResponse vo = AssetResponses.DisposeResponse.from(e);
                    vo.setCanDelete(service.canDelete(e));
                    return vo;
                }).toList();
        return R.ok(PageResult.of(rows, page.getTotal(), page.getPage(), page.getSize()));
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

    /** 驳回态修改后原单重提 */
    @PostMapping("/api/asset/disposes/{id}/resubmit")
    @Permit(PermissionCodes.ASSET_DISPOSE_EDIT)
    public R<AssetResponses.DisposeResponse> resubmit(@PathVariable("id") String id, @RequestBody DisposeSaveRequest request) {
        return R.ok(AssetResponses.DisposeResponse.from(service.resubmit(id, request)));
    }

    /** 财务处理失败后手动重试 */
    @PostMapping("/api/asset/disposes/{id}/retry-finance")
    @Permit(PermissionCodes.ASSET_DISPOSE_FINANCE_RETRY)
    public R<AssetResponses.DisposeResponse> retryFinance(@PathVariable("id") String id) {
        return R.ok(AssetResponses.DisposeResponse.from(service.retryFinance(id)));
    }

    @DeleteMapping("/api/asset/disposes/{id}")
    @Permit(PermissionCodes.ASSET_DISPOSE_DELETE)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
