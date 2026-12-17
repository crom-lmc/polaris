package com.laimengchao.sso.ehr.module.attendance.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.ehr.module.attendance.dto.AttendanceLocationRequest;
import com.laimengchao.sso.ehr.module.attendance.service.AttendanceLocationService;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendanceLocationVO;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendancePunchConfigVO;
import com.laimengchao.sso.ehr.security.Permit;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/** 移动打卡地点配置：PC 维护，App 只读当前登录人城市命中结果。 */
@RestController
@RequestMapping("/api/ehr/attendance/locations")
@RequiredArgsConstructor
public class AttendanceLocationController {

    private final AttendanceLocationService locationService;

    /** 管理端分页列表。 */
    @GetMapping
    @Permit(PermissionCodes.ATTENDANCE_LOCATIONS)
    public R<R.Page<AttendanceLocationVO>> page(@RequestParam(required = false) String city,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) Long orgId,
                                               @RequestParam(required = false) Long employeeId,
                                               @RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return R.ok(locationService.page(city, keyword, orgId, employeeId, page, size));
    }

    /** 当前登录人的城市打卡配置；员工本人有「我的考勤」权限即可读取。 */
    @GetMapping("/current")
    @Permit(PermissionCodes.ATTENDANCE_MY)
    public R<AttendancePunchConfigVO> current(@RequestParam(required = false) BigDecimal longitude,
                                              @RequestParam(required = false) BigDecimal latitude) {
        return R.ok(locationService.current(longitude, latitude));
    }

    @PostMapping
    @Permit(PermissionCodes.ATTENDANCE_LOCATIONS_SAVE)
    public R<AttendanceLocationVO> save(@Valid @RequestBody AttendanceLocationRequest req) {
        return R.ok(locationService.save(req));
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.ATTENDANCE_LOCATIONS_DELETE)
    public R<Void> delete(@PathVariable Long id) {
        locationService.delete(id);
        return R.ok();
    }
}
