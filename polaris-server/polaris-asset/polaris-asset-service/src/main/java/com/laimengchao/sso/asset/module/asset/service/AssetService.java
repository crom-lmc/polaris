package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests;
import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumable;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumableOut;
import com.laimengchao.sso.asset.module.asset.entity.AssetInbound;
import com.laimengchao.sso.asset.module.asset.entity.AssetUse;
import com.laimengchao.sso.common.PageResult;

import java.util.List;

/** 资产中心一期：卡片台账、合同验收入库、领用归还、低值易耗品与概览。 */
public interface AssetService {

    PageResult<AssetCard> listCards(String keyword, String status, String category, long current, long size);

    PageResult<AssetInbound> listInbounds(String keyword, String status, long current, long size);

    PageResult<AssetUse> listUses(String keyword, String status, long current, long size);

    PageResult<AssetConsumable> listConsumables(String keyword, long current, long size);

    PageResult<AssetConsumableOut> listConsumableOuts(String keyword, long current, long size);

    AssetCard detailCard(String id);

    AssetCard createCard(AssetRequests.CardSaveRequest req);

    AssetCard updateCard(String id, AssetRequests.CardSaveRequest req);

    AssetInbound createInbound(AssetRequests.InboundSaveRequest req);

    /** 入库单弹窗数据源：合同域提供的验收单选项（含合同号、供应商、物料规格单位）。 */
    List<AssetResponses.AcceptanceOptionResponse> acceptanceOptions();

    AssetUse createUse(AssetRequests.UseSaveRequest req);

    void returnUse(String id);

    AssetConsumable createConsumable(AssetRequests.ConsumableSaveRequest req);

    AssetConsumableOut consumableOut(AssetRequests.ConsumableOutSaveRequest req);

    AssetResponses.DashboardResponse dashboard();

    /** 审批中心终审回调：领用/报废等接入审批后由 Impl 覆盖；当前审批默认关闭，保留空实现兜底。 */
    default void handleApprovalResult(String bizId, boolean pass, Integer result) {
        // 审批开关由埋点 asset.approval.enabled 控制，默认关闭
    }
}
