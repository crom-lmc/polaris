package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests;
import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumable;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumableOut;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumableRestock;
import com.laimengchao.sso.asset.module.asset.entity.AssetInbound;
import com.laimengchao.sso.asset.module.asset.entity.AssetUse;
import com.laimengchao.sso.common.PageResult;

/** 资产中心一期：卡片台账、合同验收入库、领用归还、低值易耗品与概览。 */
public interface AssetService {

    /** custodian 精确过滤用于调拨「按原保管人列出名下在用资产」，其余场景传 null。 */
    PageResult<AssetCard> listCards(String keyword, String status, String category, String custodian, long current, long size);

    /** scope=mine 时强制只看当前登录人保管的资产（移动端自助口径，超管亦不例外）。 */
    PageResult<AssetCard> listCards(String keyword, String status, String category, String custodian, long current, long size, String scope);

    PageResult<AssetInbound> listInbounds(String keyword, String status, long current, long size);

    PageResult<AssetUse> listUses(String keyword, String status, boolean overdue, long current, long size);

    /** scope=mine 时只返回当前登录人作为申请人的领用单（移动端自助口径）。 */
    PageResult<AssetUse> listUses(String keyword, String status, boolean overdue, long current, long size, String scope);

    PageResult<AssetConsumable> listConsumables(String keyword, long current, long size);

    PageResult<AssetConsumableOut> listConsumableOuts(String keyword, Long itemId, long current, long size);

    /** 库存补充记录：按物品与关键字过滤，后端真分页。 */
    PageResult<AssetConsumableRestock> listConsumableRestocks(String keyword, Long itemId, long current, long size);

    AssetCard detailCard(String id);

    AssetCard createCard(AssetRequests.CardSaveRequest req);

    AssetCard updateCard(String id, AssetRequests.CardSaveRequest req);

    AssetInbound createInbound(AssetRequests.InboundSaveRequest req);

    /** 入库单弹窗数据源：合同域提供的验收单选项分页数据（含合同号、供应商、物料规格单位）。 */
    PageResult<AssetResponses.AcceptanceOptionResponse> acceptanceOptions(long page, long size, String keyword);

    AssetUse createUse(AssetRequests.UseSaveRequest req);

    void returnUse(String id);

    AssetConsumable createConsumable(AssetRequests.ConsumableSaveRequest req);

    AssetConsumableOut consumableOut(AssetRequests.ConsumableOutSaveRequest req);

    /** 补充库存：只增加既有物品库存并写补充记录，不新建物品。 */
    AssetConsumableRestock restock(AssetRequests.ConsumableRestockSaveRequest req);

    AssetResponses.DashboardResponse dashboard();

    /** 审批中心终审回调：领用/报废等接入审批后由 Impl 覆盖；当前审批默认关闭，保留空实现兜底。 */
    default void handleApprovalResult(String bizId, boolean pass, Integer result) {
        // 审批开关由埋点 asset.approval.enabled 控制，默认关闭
    }
}
