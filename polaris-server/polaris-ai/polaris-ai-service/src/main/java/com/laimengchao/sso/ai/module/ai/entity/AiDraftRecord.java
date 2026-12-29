package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** AI 生成单据草稿留存记录：只记草稿与带入状态，不写业务库、不自动提交。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_draft_record")
public class AiDraftRecord extends BaseEntity {

    private String accountId;
    private String username;
    private String tplKey;
    private String label;
    private String formTitle;
    private String formSystem;
    private String formRoute;
    private String question;
    private String fieldsJson;
    private String modelKey;
    private String state;
    private LocalDateTime gotoAt;
}
