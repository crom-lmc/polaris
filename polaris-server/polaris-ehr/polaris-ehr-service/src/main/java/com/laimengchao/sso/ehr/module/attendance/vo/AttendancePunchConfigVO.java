package com.laimengchao.sso.ehr.module.attendance.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 当前登录人的移动打卡配置与定位判定结果。 */
@Data
public class AttendancePunchConfigVO {

    /** 员工所属城市（继承二级单位） */
    private String city;
    /** 命中的部门组织节点 ID；空=非部门配置 */
    private String orgId;
    /** 命中的部门名称；空=非部门配置 */
    private String orgName;
    /** 命中的员工 ID；仅 source=EMPLOYEE 时有值 */
    private String employeeId;
    /** 配置来源：EMPLOYEE=个人配置 / DEPT=部门配置 / CITY=城市默认点 */
    private String source;
    /** 当前城市是否配置了启用的打卡地点 */
    private boolean configured;
    /** 当前城市是否允许外勤打卡（任一启用配置为 true 即允许） */
    private boolean allowFieldwork;
    /** 当前定位是否命中任一办公点范围 */
    private boolean withinRange;
    /** 距最近办公点的直线距离（米）；无定位或无配置时为 -1 */
    private int distanceMeters = -1;
    /** 命中的办公点或最近办公点名称 */
    private String locationName;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private Integer radiusMeters;
}
