package com.laimengchao.sso.settings.module.coderule.dto;

import lombok.Data;

/** 管理端单号规则新增/编辑请求。 */
@Data
public class CodeRuleRequest {

    /** 归属应用编码 */
    private String appCode;
    /** 业务库表名 */
    private String tableName;
    /** 业务单据说明，新增/编辑 MUST 填写 */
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
}
