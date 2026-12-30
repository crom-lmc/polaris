package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** AI 业务单据检索源配置：表名、字段、数据权限与详情链接全配置化，不写单据兼容代码。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_business_record_source")
public class AiBusinessRecordSource extends BaseEntity {

    private String tplKey;
    private String name;
    private String keywords;
    private String tableName;
    private String noField;
    private String searchFields;
    private String displayFields;
    private String ownerField;
    private String ownerMode;
    private String orgField;
    private String aclMode;
    private String detailUrl;
    private String valueLabels;
    /** 日期/月份列；配合 dateScope 做 SQL 层时间过滤（如 month / work_date / created_at）。 */
    private String dateField;
    /** MONTH：识别到年月或本月/上月时按该月过滤；RANGE：识别到时间范围时按范围过滤。 */
    private String dateScope;
    private Integer limitSize;
    private Boolean enabled;
}
