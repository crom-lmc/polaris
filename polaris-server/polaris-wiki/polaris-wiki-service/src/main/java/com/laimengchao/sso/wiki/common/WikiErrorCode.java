package com.laimengchao.sso.wiki.common;

import com.laimengchao.sso.common.IErrorCode;
import lombok.Getter;

/** 知识库业务码段（8601+，与 contract 8401+ / finance 8501+ 不冲突）。 */
@Getter
public enum WikiErrorCode implements IErrorCode {

    ARTICLE_NOT_FOUND(8601, "知识条目不存在或已删除"),
    ARTICLE_STATUS_INVALID(8602, "知识状态不支持该操作"),
    DIR_NOT_FOUND(8603, "目录不存在或已删除"),
    DIR_NOT_OWNER(8604, "仅目录创建人可修改或删除该目录"),
    DIR_HAS_CHILDREN(8605, "目录下仍有子目录，请先删除子目录"),
    TEMPLATE_NOT_FOUND(8606, "模板不存在或已删除"),
    BIZ_NO_EMPTY(8607, "单号规则未配置或返回为空"),
    ORG_REQUIRED(8608, "归属组织不能为空且无法从数据权限推导"),
    APPROVAL_START_FAILED(8609, "发起审批失败，请稍后重试"),
    ATTACHMENT_UPLOAD_FAILED(8610, "附件上传失败，请稍后重试"),
    CONTENT_TYPE_INVALID(8611, "内容形式不支持"),
    PUBLIC_DIR_REQUIRED(8612, "公开知识必须选择自建目录"),
    TOPIC_NOT_FOUND(8613, "专题不存在或已删除"),
    COMMENT_NOT_FOUND(8614, "评论不存在或已删除"),
    TEMPLATE_STATUS_INVALID(8615, "模板状态不支持该操作"),
    DOWNLOAD_FAILED(8616, "知识下载失败，请稍后重试");

    private final int code;
    private final String message;

    WikiErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
