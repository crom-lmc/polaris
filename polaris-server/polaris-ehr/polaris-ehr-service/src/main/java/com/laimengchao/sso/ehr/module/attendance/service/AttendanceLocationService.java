package com.laimengchao.sso.ehr.module.attendance.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.ehr.module.attendance.dto.AttendanceLocationRequest;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendanceLocationVO;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendancePunchConfigVO;

import java.math.BigDecimal;

/** 移动打卡地点配置：按人员/部门/城市维护办公点与外勤开关，并按当前登录人解析定位结果。 */
public interface AttendanceLocationService {

    /** 管理端分页列表：keyword 下推到城市/地点/地址模糊查询，orgId/employeeId 过滤适用范围。 */
    R.Page<AttendanceLocationVO> page(String city, String keyword, Long orgId, Long employeeId, int page, int size);

    AttendanceLocationVO save(AttendanceLocationRequest req);

    void delete(Long id);

    /** 当前登录人：个人 > 部门（含祖先） > 城市默认点。 */
    AttendancePunchConfigVO current(BigDecimal longitude, BigDecimal latitude);

    /** 指定城市的打卡配置与定位判定；无配置时 configured=false。 */
    AttendancePunchConfigVO config(String city, BigDecimal longitude, BigDecimal latitude);
}
