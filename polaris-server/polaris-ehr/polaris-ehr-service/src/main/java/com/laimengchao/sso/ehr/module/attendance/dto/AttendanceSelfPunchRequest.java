package com.laimengchao.sso.ehr.module.attendance.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/** App 定位打卡请求：打卡时间与上下班类型由服务端按中午 12 点规则推导，不接受客户端指定。 */
@Data
public class AttendanceSelfPunchRequest {

    @NotNull(message = "定位经度不能为空")
    @DecimalMin(value = "-180", message = "经度不合法")
    @DecimalMax(value = "180", message = "经度不合法")
    private BigDecimal longitude;
    @NotNull(message = "定位纬度不能为空")
    @DecimalMin(value = "-90", message = "纬度不合法")
    @DecimalMax(value = "90", message = "纬度不合法")
    private BigDecimal latitude;
    private String remark;
}
