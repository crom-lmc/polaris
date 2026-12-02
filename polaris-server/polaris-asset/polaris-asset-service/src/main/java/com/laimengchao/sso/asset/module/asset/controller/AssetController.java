package com.laimengchao.sso.asset.module.asset.controller;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests;
import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;
import com.laimengchao.sso.asset.module.asset.service.AssetService;
import com.laimengchao.sso.asset.security.Permit;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 资产中心一期接口：卡片、入库、领用归还、低值易耗品与概览。 */
@RestController
@RequestMapping("/api/asset")
@RequiredArgsConstructor
public class AssetController {

    private final AssetService assetService;

    @GetMapping("/dashboard")
    @Permit(PermissionCodes.ASSET_DASHBOARD_VIEW)
    public R<AssetResponses.DashboardResponse> dashboard() {
        return R.ok(assetService.dashboard());
    }

    @GetMapping("/cards")
    @Permit(PermissionCodes.ASSET_CARD_LIST)
    public R<PageResult<AssetResponses.CardResponse>> cards(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(assetService.listCards(keyword, status, category, current, size),
                AssetResponses.CardResponse::from));
    }

    @GetMapping("/cards/{id}")
    @Permit(PermissionCodes.ASSET_CARD_LIST)
    public R<AssetResponses.CardResponse> card(@PathVariable("id") String id) {
        return R.ok(AssetResponses.CardResponse.from(assetService.detailCard(id)));
    }

    @PostMapping("/cards")
    @Permit(PermissionCodes.ASSET_CARD_EDIT)
    public R<AssetResponses.CardResponse> createCard(@RequestBody AssetRequests.CardSaveRequest req) {
        return R.ok(AssetResponses.CardResponse.from(assetService.createCard(req)));
    }

    @PutMapping("/cards/{id}")
    @Permit(PermissionCodes.ASSET_CARD_EDIT)
    public R<AssetResponses.CardResponse> updateCard(@PathVariable("id") String id, @RequestBody AssetRequests.CardSaveRequest req) {
        return R.ok(AssetResponses.CardResponse.from(assetService.updateCard(id, req)));
    }

    @GetMapping("/inbounds")
    @Permit(PermissionCodes.ASSET_INBOUND_LIST)
    public R<PageResult<AssetResponses.InboundResponse>> inbounds(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(assetService.listInbounds(keyword, status, current, size),
                AssetResponses.InboundResponse::from));
    }

    @PostMapping("/inbounds")
    @Permit(PermissionCodes.ASSET_INBOUND_EDIT)
    public R<AssetResponses.InboundResponse> createInbound(@RequestBody AssetRequests.InboundSaveRequest req) {
        return R.ok(AssetResponses.InboundResponse.from(assetService.createInbound(req)));
    }

    /** 入库单新建弹窗：合同验收单候选（合同域提供合同号、供应商、物料规格单位）。 */
    @GetMapping("/inbound-acceptances")
    @Permit(PermissionCodes.ASSET_INBOUND_LIST)
    public R<List<AssetResponses.AcceptanceOptionResponse>> inboundAcceptances() {
        return R.ok(assetService.acceptanceOptions());
    }

    @GetMapping("/uses")
    @Permit(PermissionCodes.ASSET_USE_LIST)
    public R<PageResult<AssetResponses.UseResponse>> uses(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(assetService.listUses(keyword, status, current, size),
                AssetResponses.UseResponse::from));
    }

    @PostMapping("/uses")
    @Permit(PermissionCodes.ASSET_USE_EDIT)
    public R<AssetResponses.UseResponse> createUse(@RequestBody AssetRequests.UseSaveRequest req) {
        return R.ok(AssetResponses.UseResponse.from(assetService.createUse(req)));
    }

    @PostMapping("/uses/{id}/return")
    @Permit(PermissionCodes.ASSET_USE_EDIT)
    public R<Void> returnUse(@PathVariable("id") String id) {
        assetService.returnUse(id);
        return R.ok();
    }

    @GetMapping("/consumables")
    @Permit(PermissionCodes.ASSET_CONSUMABLE_LIST)
    public R<PageResult<AssetResponses.ConsumableResponse>> consumables(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(assetService.listConsumables(keyword, current, size),
                AssetResponses.ConsumableResponse::from));
    }

    @PostMapping("/consumables")
    @Permit(PermissionCodes.ASSET_CONSUMABLE_EDIT)
    public R<AssetResponses.ConsumableResponse> createConsumable(@RequestBody AssetRequests.ConsumableSaveRequest req) {
        return R.ok(AssetResponses.ConsumableResponse.from(assetService.createConsumable(req)));
    }

    @GetMapping("/consumable-outs")
    @Permit(PermissionCodes.ASSET_CONSUMABLE_LIST)
    public R<PageResult<AssetResponses.ConsumableOutResponse>> consumableOuts(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(AssetResponses.page(assetService.listConsumableOuts(keyword, current, size),
                AssetResponses.ConsumableOutResponse::from));
    }

    @PostMapping("/consumable-outs")
    @Permit(PermissionCodes.ASSET_CONSUMABLE_EDIT)
    public R<AssetResponses.ConsumableOutResponse> consumableOut(@RequestBody AssetRequests.ConsumableOutSaveRequest req) {
        return R.ok(AssetResponses.ConsumableOutResponse.from(assetService.consumableOut(req)));
    }
}
