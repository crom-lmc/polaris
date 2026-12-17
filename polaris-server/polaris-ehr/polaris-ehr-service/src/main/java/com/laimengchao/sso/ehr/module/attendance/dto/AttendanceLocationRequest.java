package com.laimengchao.sso.ehr.module.attendance.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 打卡地点配置入参：城市 + 办公点 + 经纬度 + 范围 + 外勤开关。 */
@Data
public class AttendanceLocationRequest {

    private Long id;
    @NotBlank(message = "城市必填")
    private String city;
    /** 部门组织节点 ID；空=非部门配置。部门配置对其自身及下级生效 */
    private Long orgId;
    /** 指定员工 ID；非空时为人员打卡点，优先级高于部门/城市 */
    @Size(max = 50, message = "最多选择 50 名员工")
    private List<Long> employeeIds;
    @NotBlank(message = "打卡地点名称必填")
    private String locationName;
    private String address;
    @NotNull(message = "经度必填")
    @DecimalMin(value = "-180", message = "经度不合法")
    @DecimalMax(value = "180", message = "经度不合法")
    private BigDecimal longitude;
    @NotNull(message = "纬度必填")
    @DecimalMin(value = "-90", message = "纬度不合法")
    @DecimalMax(value = "90", message = "纬度不合法")
    private BigDecimal latitude;
    @NotNull(message = "打卡范围必填")
    @Min(value = 1, message = "打卡范围必须大于 0 米")
    @Max(value = 100000, message = "打卡范围不能超过 100 公里")
    private Integer radiusMeters;
    /** 是否允许外勤打卡 */
    private Boolean allowFieldwork = false;
    /** 是否启用 */
    private Boolean enabled = true;
    private String remark;
}
