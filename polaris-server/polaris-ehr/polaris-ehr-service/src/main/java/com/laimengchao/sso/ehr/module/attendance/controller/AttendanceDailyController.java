package com.laimengchao.sso.ehr.module.attendance.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.ehr.module.attendance.dto.AttendancePunchRequest;
import com.laimengchao.sso.ehr.module.attendance.dto.AttendanceSelfPunchRequest;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendancePunch;
import com.laimengchao.sso.ehr.module.attendance.service.AttendanceDailyService;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendanceDailyVO;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendancePunchConfigVO;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendancePunchVO;
import com.laimengchao.sso.ehr.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 考勤日结果与打卡记录。 */
@RestController
@RequestMapping("/api/ehr/attendance")
@RequiredArgsConstructor
public class AttendanceDailyController {

    private final AttendanceDailyService dailyService;

    @GetMapping("/daily")
    @Permit(PermissionCodes.ATTENDANCE_DAILY)
    public R<R.Page<AttendanceDailyVO>> page(@RequestParam String month,
                                             @RequestParam(required = false) Long employeeId,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return R.ok(dailyService.page(month, employeeId, status, page, size));
    }

    /** 当前登录员工本人某月考勤。 */
    @GetMapping("/my")
    @Permit(PermissionCodes.ATTENDANCE_MY)
    public R<List<AttendanceDailyVO>> my(@RequestParam String month) {
        return R.ok(dailyService.my(month));
    }

    /** 当前登录人的打卡地点配置与定位判定（App 打卡前读取）。 */
    @GetMapping("/punch-config")
    @Permit(PermissionCodes.ATTENDANCE_MY)
    public R<AttendancePunchConfigVO> punchConfig(@RequestParam(required = false) BigDecimal longitude,
                                                   @RequestParam(required = false) BigDecimal latitude) {
        return R.ok(dailyService.punchConfig(longitude, latitude));
    }

    /** 当前考勤业务日（按配置中心日切点换算，yyyy-MM-dd），供 App 对齐「今日打卡」日期口径。 */
    @GetMapping("/today")
    @Permit(PermissionCodes.ATTENDANCE_MY)
    public R<String> today() {
        return R.ok(dailyService.currentBusinessDate().toString());
    }

    /** App 定位打卡：位置/外勤开关与上下班类型由服务端判定。 */
    @PostMapping("/punches/self")
    @Permit(PermissionCodes.ATTENDANCE_PUNCHES_CREATE)
    public R<AttendancePunch> selfPunch(@RequestBody AttendanceSelfPunchRequest req) {
        return R.ok(dailyService.selfPunch(req));
    }

    /** 打卡记录 - 全部：沿用原打卡记录权限，授权给原来有权限的角色。 */
    @GetMapping("/punches")
    @Permit(PermissionCodes.ATTENDANCE_PUNCHES_ALL)
    public R<R.Page<AttendancePunchVO>> punches(@RequestParam(required = false) Long employeeId,
                                                @RequestParam(required = false)
                                                @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date,
                                                @RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "50") int size) {
        return R.ok(dailyService.punches(employeeId, date, page, size));
    }

    /** 打卡记录 - 我的：员工自助角色只看本人打卡记录。 */
    @GetMapping("/punches/mine")
    @Permit(PermissionCodes.ATTENDANCE_PUNCHES_MINE)
    public R<R.Page<AttendancePunchVO>> myPunches(@RequestParam(required = false)
                                                 @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date,
                                                 @RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "50") int size) {
        return R.ok(dailyService.myPunches(date, page, size));
    }

    /** 我的页签补卡：员工只能给自己补，employeeId 由服务端按登录人推导。 */
    @PostMapping("/punches/mine")
    @Permit(PermissionCodes.ATTENDANCE_PUNCHES_CREATE)
    public R<AttendancePunch> addMyPunch(@RequestBody AttendancePunchRequest req) {
        return R.ok(dailyService.addMyPunch(req));
    }

    @PostMapping("/punches")
    @Permit(PermissionCodes.ATTENDANCE_PUNCHES_CREATE)
    public R<AttendancePunch> addPunch(@RequestBody AttendancePunchRequest req) {
        return R.ok(dailyService.addPunch(req));
    }
}
