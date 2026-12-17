package com.laimengchao.sso.ehr.module.attendance.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 打卡地点配置列表展示。 */
@Data
public class AttendanceLocationVO {

    private String id;
    private String city;
    /** 部门组织节点 ID（字符串，避免前端精度丢失）；空=非部门配置 */
    private String orgId;
    private String orgName;
    /** 指定员工 ID 列表（字符串，避免前端精度丢失）；空=非人员配置 */
    private List<String> employeeIds;
    /** 指定员工姓名，与 employeeIds 顺序一致，供列表直接展示 */
    private List<String> employeeNames;
    /** 是否内置默认点：内置点禁止删除 */
    private Boolean builtin;
    private String locationName;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private Integer radiusMeters;
    private Boolean allowFieldwork;
    private Boolean enabled;
    private String remark;
}
