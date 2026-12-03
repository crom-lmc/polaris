package com.laimengchao.sso.service.common;

import com.laimengchao.sso.common.IErrorCode;
import lombok.Getter;

/** 服务台业务码段（8701+，与 contract 8401+ / finance 8501+ / wiki 8601+ 不冲突）。 */
@Getter
public enum ServiceErrorCode implements IErrorCode {

    TICKET_NOT_FOUND(8701, "工单不存在或已删除"),
    TICKET_STATUS_INVALID(8702, "工单状态不支持该操作"),
    TICKET_ITEM_REQUIRED(8703, "请选择服务事项"),
    TICKET_DESC_REQUIRED(8704, "请填写问题描述"),
    BIZ_NO_EMPTY(8705, "单号规则未配置或返回为空"),
    ORG_REQUIRED(8706, "归属组织不能为空且无法从数据权限推导"),
    APPROVAL_START_FAILED(8707, "发起审批失败，请稍后重试"),
    ATTACHMENT_UPLOAD_FAILED(8708, "附件上传失败，请稍后重试");

    private final int code;
    private final String message;

    ServiceErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
