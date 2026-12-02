package com.laimengchao.sso.asset.common;

import com.laimengchao.sso.common.IErrorCode;
import lombok.Getter;

/** 资产中心业务码段（8801+，与 contract 8401+ / finance 8501+ / wiki 8601+ / service 8701+ 不冲突）。 */
@Getter
public enum AssetErrorCode implements IErrorCode {

    CARD_NOT_FOUND(8801, "资产卡片不存在或已删除"),
    CARD_STATUS_INVALID(8802, "资产状态不支持该操作"),
    INBOUND_NOT_FOUND(8803, "入库单不存在或已删除"),
    USE_NOT_FOUND(8804, "领用单不存在或已删除"),
    CONSUMABLE_NOT_FOUND(8805, "低值易耗品不存在或已删除"),
    STOCK_NOT_ENOUGH(8806, "库存不足，无法领用出库"),
    BIZ_NO_EMPTY(8807, "单号规则未配置或返回为空"),
    ORG_REQUIRED(8808, "归属组织不能为空且无法从数据权限推导"),
    ACCEPTANCE_REQUIRED(8809, "入库必须关联已验收合同清单"),
    APPROVAL_START_FAILED(8810, "发起审批失败，请稍后重试");

    private final int code;
    private final String message;

    AssetErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
