package com.laimengchao.sso.ehr.module.attendance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 移动打卡地点配置：按城市维护办公点、经纬度、允许范围与外勤开关。
 * 同一城市可配置多个办公点；任一启用配置在范围内即可正常打卡。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ehr_attendance_location")
public class AttendanceLocation extends BaseEntity {

    /** 城市（字典 ehr.job_city 的 value，与员工所属二级单位继承城市一致） */
    private String city;
    /** 部门组织节点 ID；NULL=非部门打卡点。配置部门对该部门及其下级生效 */
    private Long orgId;
    /** 指定员工 ID 列表（逗号分隔）；空=非人员维度。人员配置优先级高于部门/城市 */
    private String employeeIds;
    /** 办公点名称 */
    private String locationName;
    /** 详细地址 */
    private String address;
    /** 经度，GCJ-02 */
    private BigDecimal longitude;
    /** 纬度，GCJ-02 */
    private BigDecimal latitude;
    /** 允许打卡半径（米） */
    private Integer radiusMeters;
    /** 是否允许外勤打卡：1 允许 / 0 禁止 */
    private Integer allowFieldwork;
    /** 是否启用：1 启用 / 0 停用 */
    private Integer enabled;
    /** 是否内置默认点：1 禁止删除（294 初始化的 4 条城市默认点） */
    private Integer builtin;
    private String remark;
}
