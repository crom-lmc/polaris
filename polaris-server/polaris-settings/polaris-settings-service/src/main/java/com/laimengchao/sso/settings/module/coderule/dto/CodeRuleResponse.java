package com.laimengchao.sso.settings.module.coderule.dto;

import com.laimengchao.sso.settings.module.coderule.entity.CodeRule;
import lombok.Data;

import java.time.LocalDateTime;

/** 管理端单号规则响应。 */
@Data
public class CodeRuleResponse {

    /** 雪花 ID 以字符串下发，避免前端精度丢失 */
    private String id;
    /** 归属应用编码 */
    private String appCode;
    /** 业务库表名 */
    private String tableName;
    /** 业务单据说明 */
    private String remark;
    /** 单号前缀 */
    private String prefix;
    /** 分隔符 */
    private String separatorChar;
    /** 流水号位数 */
    private Integer seqLength;
    /** 1 补 0 / 0 不补 */
    private Integer padZero;
    /** 1 按月重置 / 0 不重置 */
    private Integer resetMonthly;
    /** 起始流水号 */
    private Integer startNo;
    /** 日期格式 */
    private String dateFormat;
    /** 表达式格式 */
    private String exprFormat;
    /** 最近流水号 */
    private Integer lastNo;
    /** 最近生成周期 */
    private String lastPeriod;
    /** 创建时间 */
    private LocalDateTime createdAt;
    /** 更新时间 */
    private LocalDateTime updatedAt;

    public static CodeRuleResponse from(CodeRule rule) {
        CodeRuleResponse out = new CodeRuleResponse();
        out.setId(rule.getId() == null ? null : String.valueOf(rule.getId()));
        out.setAppCode(rule.getAppCode());
        out.setTableName(rule.getTableName());
        out.setRemark(rule.getRemark());
        out.setPrefix(rule.getPrefix());
        out.setSeparatorChar(rule.getSeparatorChar());
        out.setSeqLength(rule.getSeqLength());
        out.setPadZero(rule.getPadZero());
        out.setResetMonthly(rule.getResetMonthly());
        out.setStartNo(rule.getStartNo());
        out.setDateFormat(rule.getDateFormat());
        out.setExprFormat(rule.getExprFormat());
        out.setLastNo(rule.getLastNo());
        out.setLastPeriod(rule.getLastPeriod());
        out.setCreatedAt(rule.getCreatedAt());
        out.setUpdatedAt(rule.getUpdatedAt());
        return out;
    }
}
