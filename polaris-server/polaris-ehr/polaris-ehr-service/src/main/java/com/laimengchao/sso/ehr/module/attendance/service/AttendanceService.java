package com.laimengchao.sso.ehr.module.attendance.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.ehr.module.attendance.dto.OvertimeRequest;
import com.laimengchao.sso.ehr.module.attendance.entity.Overtime;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendanceMonthVO;
import com.laimengchao.sso.ehr.module.attendance.vo.OvertimePreviewVO;
import com.laimengchao.sso.ehr.module.attendance.vo.OvertimeVO;
import com.laimengchao.sso.ehr.module.employee.dto.ApprovalCallbackRequest;

import java.math.BigDecimal;
import java.util.List;

public interface AttendanceService {

    OvertimeVO submit(OvertimeRequest req);

    OvertimePreviewVO preview(OvertimeRequest req);

    void cancel(Long id);

    /** 删除本人未提交的加班草稿（状态 9）：草稿未发起审批、未结算调休。 */
    void deleteDraft(Long id);

    /** 我的 / 团队 / 全部列表；功能权限与数据范围同时生效，避免越权。 */
    R.Page<OvertimeVO> list(String scope, Long employeeId, String month, int page, int size);

    void handleApprovalResult(ApprovalCallbackRequest req);

    /**
     * 加班转调休（所有日类型统一 1:1）：每次结算时按当年全部已结算加班统一计算，
     * 避免逐笔累加导致精度漂移（3h/8+4h/8+1h/8 分别四舍五入 ≠ 8h/8 一次性计算）。
     */
    void grantCompensatory(Overtime o, BigDecimal effectiveHours);

    List<AttendanceMonthVO> monthly(String month, Long employeeId);

    AttendanceMonthVO confirm(String month, Long employeeId);

    /**
     * 系统级确认（调度/批处理用）：不做登录账号的数据范围校验，仅按员工 id 确认。
     * 调度线程无 SecurityUser，走 confirm() 的 requireAccessible 会被判无权而失败。
     */
    AttendanceMonthVO confirmSystem(String month, Long employeeId);

    /** 员工本人的月度考勤（待办深链「只看自己」用），只返回当前账号绑定的员工一条 */
    List<AttendanceMonthVO> monthlyMe(String month);

    /**
     * 员工本人确认上个月度考勤（待办深链入口）：只确认当前登录账号绑定的员工，
     * 确认成功后把该员工该月的考勤确认待办置为已读。
     */
    AttendanceMonthVO confirmMe(String month);

    /** 解锁已确认的月度考勤；必须填写原因，解锁后立即按日结果重算汇总。 */
    AttendanceMonthVO unlock(String month, Long employeeId, String reason);
}
