package com.laimengchao.sso.ehr.module.attendance.service.impl;

import com.laimengchao.sso.ehr.module.attendance.service.AttendanceCorrectionService;
import com.laimengchao.sso.ehr.module.attendance.service.AttendanceDailyService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.SecurityUser;
import com.laimengchao.sso.common.security.SecurityUtils;
import com.laimengchao.sso.ehr.common.BizNoService;
import com.laimengchao.sso.ehr.common.EhrErrorCode;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.ehr.module.attendance.dto.AttendanceCorrectionApproveRequest;
import com.laimengchao.sso.ehr.module.attendance.dto.AttendanceCorrectionRequest;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceCorrection;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceDaily;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendancePunch;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendanceCorrectionMapper;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendanceDailyMapper;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendancePunchMapper;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendanceCorrectionVO;
import com.laimengchao.sso.ehr.module.approval.support.ApprovalLauncher;
import com.laimengchao.sso.ehr.module.employee.dto.ApprovalCallbackRequest;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.settings.client.api.ApprovalApi;
import com.laimengchao.sso.settings.client.dto.ApprovalActionRequest;
import com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 补卡：员工申请 → 审批中心流转 → 通过后插入 CORRECTION 打卡并重算当日。
 * 审批通过前日结果始终是 MISSING_PUNCH，不记旷工。
 * 接入审批中心后，审批动作由 settings 回调驱动；approve/reject 方法保留仅供存量 HR 直审兜底。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceCorrectionServiceImpl implements AttendanceCorrectionService {

    /** 补卡审批业务类型（与 settings cfg_biz_scene.biz_type 对齐） */
    public static final String BIZ_CORRECTION = "ehr.correction";
    private static final String CALLBACK_PATH = "/internal/ehr/approval-callback";

    private static final Map<Integer, String> STATUS_NAMES = Map.of(
            0, "待审批",
            1, "已通过",
            2, "已驳回",
            3, "已撤销"
    );

    private final AttendanceCorrectionMapper correctionMapper;
    private final AttendancePunchMapper punchMapper;
    private final AttendanceDailyMapper dailyMapper;
    private final AttendanceDailyService dailyService;
    private final EmployeeMapper employeeMapper;
    private final BizNoService bizNoService;
    private final ApprovalLauncher approvalLauncher;
    private final ApprovalApi approvalApi;

    @Value("${ehr.self-base-url:http://127.0.0.1:9006}")
    private String selfBaseUrl;

    public AttendanceCorrectionVO apply(AttendanceCorrectionRequest req) {
        if (req == null || req.getWorkDate() == null || req.getPunchTime() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "补卡日期与补卡时间不能为空");
        }
        if (req.getReason() == null || req.getReason().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请填写补卡原因");
        }
        Employee emp = currentEmployee();
        String type = req.getType() == null || req.getType().isBlank()
                ? "MISSING_PUNCH" : req.getType().trim().toUpperCase();
        if (!"MISSING_PUNCH".equals(type) && !"OVERTIME_PUNCH".equals(type)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "补卡类型不合法");
        }
        AttendanceCorrection row = new AttendanceCorrection();
        row.setId(IdWorker.getId());
        row.setCorrectionNo(bizNoService.next("ehr_attendance_correction"));
        row.setEmployeeId(emp.getId());
        row.setWorkDate(req.getWorkDate());
        row.setType(type);
        row.setPunchType(normalizePunchType(req.getPunchType()));
        row.setPunchTime(req.getPunchTime());
        row.setReason(req.getReason().trim());
        row.setStatus(0);
        row.setApplicantAccountId(currentUser().getAccountId());
        row.setApplicantName(nvl(currentUser().getUsername()));
        row.setApproveNote("");
        // 三段式：本地行先提交（审批中心可能同步回调），再远程发起，失败则本地撤销
        approvalLauncher.inTx(() -> {
            correctionMapper.insert(row);
            // 有日结果时立即标记「补卡审批中」，列表可提示员工
            dailyMapper.update(null, new LambdaUpdateWrapper<AttendanceDaily>()
                    .eq(AttendanceDaily::getEmployeeId, emp.getId())
                    .eq(AttendanceDaily::getWorkDate, req.getWorkDate())
                    .set(AttendanceDaily::getCorrectionStatus, 1));
        });
        SecurityUser user = currentUser();
        approvalLauncher.launch(
                () -> buildCorrectionStart(row, emp, user),
                instanceId -> { /* 实例号已退役：详情统一按 (bizType, bizId) 反查审批中心 */ },
                () -> {
                    correctionMapper.update(null, new LambdaUpdateWrapper<AttendanceCorrection>()
                            .eq(AttendanceCorrection::getId, row.getId())
                            .eq(AttendanceCorrection::getStatus, 0)
                            .set(AttendanceCorrection::getStatus, 3)
                            .set(AttendanceCorrection::getApproveNote, "发起审批失败，系统自动撤销"));
                    dailyService.generate(row.getWorkDate());
                });
        return toVO(correctionMapper.selectById(row.getId()), nvl(emp.getName()));
    }

    /** 构造补卡审批发起请求（表单快照字段即审批详情页展示字段） */
    private ApprovalStartRequest buildCorrectionStart(AttendanceCorrection row, Employee emp, SecurityUser user) {
        ApprovalStartRequest dto = new ApprovalStartRequest();
        dto.setBizType(BIZ_CORRECTION);
        dto.setBizId(String.valueOf(row.getId()));
        dto.setBizNo(nvl(row.getCorrectionNo()));
        dto.setTitle("补卡审批 · " + nvl(emp.getName()) + " · " + row.getWorkDate());
        dto.setApplicantId(user.getAccountId());
        dto.setApplicantName(user.getDisplayName());
        dto.setApplicantOrgId(emp.getOrgId());
        dto.setCallbackUrl(selfBaseUrl + CALLBACK_PATH);

        Map<String, Object> form = new LinkedHashMap<>();
        form.put("employeeId", String.valueOf(emp.getId()));
        form.put("empNo", nvl(emp.getEmpNo()));
        form.put("name", nvl(emp.getName()));
        form.put("workDate", row.getWorkDate() == null ? null : row.getWorkDate().toString());
        form.put("correctionNo", nvl(row.getCorrectionNo()));
        form.put("type", row.getType());
        form.put("typeName", "MISSING_PUNCH".equals(row.getType()) ? "缺卡补卡" : "加班补卡");
        form.put("punchType", row.getPunchType());
        form.put("punchTypeName", "IN".equals(row.getPunchType()) ? "上班卡（IN）" : "下班卡（OUT）");
        form.put("punchTime", row.getPunchTime() == null ? null : row.getPunchTime().toString());
        form.put("reason", nvl(row.getReason()));
        form.put("submitter", nvl(user.getDisplayName()));
        dto.setFormData(form);
        return dto;
    }

    /** 审批中心终审回调：通过 → 插打卡流水并重算；驳回/撤回 → 仅置状态 */
    @Transactional(rollbackFor = Exception.class)
    public void handleApprovalResult(ApprovalCallbackRequest req) {
        Long id = parseLong(req.getBizId());
        if (id == null) {
            return;
        }
        AttendanceCorrection row = correctionMapper.selectById(id);
        if (row == null || row.getStatus() == null || row.getStatus() != 0) {
            log.info("补卡回调重复投递或单据不存在，忽略 id={}", id);
            return;
        }
        Integer result = req.getResult();
        boolean approved = Boolean.TRUE.equals(req.getApproved()) || Integer.valueOf(1).equals(result);
        String note = nvl(req.getResultName());
        if (approved) {
            int updated = correctionMapper.update(null, new LambdaUpdateWrapper<AttendanceCorrection>()
                    .eq(AttendanceCorrection::getId, id)
                    .eq(AttendanceCorrection::getStatus, 0)
                    .set(AttendanceCorrection::getStatus, 1)
                    .set(AttendanceCorrection::getApproveNote, nvl(note.isEmpty() ? "审批通过" : note))
                    .set(AttendanceCorrection::getApprovedAt, LocalDateTime.now()));
            if (updated == 0) {
                return;
            }
            AttendancePunch punch = new AttendancePunch();
            punch.setId(IdWorker.getId());
            punch.setEmployeeId(row.getEmployeeId());
            punch.setPunchTime(row.getPunchTime());
            punch.setPunchType(row.getPunchType());
            punch.setSource("CORRECTION");
            punch.setDeviceNo("");
            punch.setLocation("");
            punch.setRemark("补卡通过 #" + id);
            punchMapper.insert(punch);
            dailyService.generate(row.getWorkDate());
            log.info("补卡审批通过并生效：id={} employeeId={} workDate={}", id, row.getEmployeeId(), row.getWorkDate());
        } else {
            int target = result != null && (result == 3 || result == 4) ? 3 : 2;
            correctionMapper.update(null, new LambdaUpdateWrapper<AttendanceCorrection>()
                    .eq(AttendanceCorrection::getId, id)
                    .eq(AttendanceCorrection::getStatus, 0)
                    .set(AttendanceCorrection::getStatus, target)
                    .set(AttendanceCorrection::getApproveNote, nvl(note))
                    .set(AttendanceCorrection::getApprovedAt, LocalDateTime.now()));
            dailyService.generate(row.getWorkDate());
        }
    }

    public R.Page<AttendanceCorrectionVO> page(Integer status, String month, int page, int size) {
        SecurityUser user = currentUser();
        LambdaQueryWrapper<AttendanceCorrection> w = new LambdaQueryWrapper<>();
        if (!canManage(user)) {
            Employee emp = findEmployee(user.getAccountId());
            if (emp == null) {
                return R.Page.of(List.of(), 0);
            }
            w.eq(AttendanceCorrection::getEmployeeId, emp.getId());
        }
        if (status != null) {
            w.eq(AttendanceCorrection::getStatus, status);
        }
        if (month != null && !month.isBlank()) {
            YearMonth ym = parseMonth(month);
            w.ge(AttendanceCorrection::getWorkDate, ym.atDay(1))
                    .le(AttendanceCorrection::getWorkDate, ym.atEndOfMonth());
        }
        w.orderByDesc(AttendanceCorrection::getCreatedAt).orderByDesc(AttendanceCorrection::getId);
        IPage<AttendanceCorrection> ip = correctionMapper.selectPage(new Page<>(page, size), w);
        Map<Long, String> names = employeeNames(ip.getRecords().stream()
                .map(AttendanceCorrection::getEmployeeId).collect(Collectors.toSet()));
        List<AttendanceCorrectionVO> rows = ip.getRecords().stream()
                .map(c -> {
                    AttendanceCorrectionVO vo = toVO(c, names.getOrDefault(c.getEmployeeId(), ""));
                    // 终态也反查审批实例号，供前端「审批详情」打开统一抽屉（造数单全是已通过）
                    fillApprovalRef(vo, c);
                    return vo;
                })
                .toList();
        return R.Page.of(rows, ip.getTotal());
    }

    @Transactional(rollbackFor = Exception.class)
    public AttendanceCorrectionVO approve(Long id, AttendanceCorrectionApproveRequest req) {
        AttendanceCorrection row = require(id);
        if (!Integer.valueOf(0).equals(row.getStatus())) {
            log.warn("拒绝审批非待审批状态的补卡：id={} status={}", id, row.getStatus());
            throw new BizException(EhrErrorCode.APPROVAL_STATE_INVALID, "只有待审批的补卡可以审批");
        }
        LocalDateTime now = LocalDateTime.now();
        String note = req == null || req.getNote() == null ? "" : req.getNote();
        int updated = correctionMapper.update(null, new LambdaUpdateWrapper<AttendanceCorrection>()
                .eq(AttendanceCorrection::getId, id)
                .eq(AttendanceCorrection::getStatus, 0)
                .set(AttendanceCorrection::getStatus, 1)
                .set(AttendanceCorrection::getApproveNote, note)
                .set(AttendanceCorrection::getApprovedAt, now));
        if (updated == 0) {
            // CAS 并发冲突：另一个审批人已先处理
            log.warn("补卡审批并发冲突（已被处理）：id={}", id);
            throw new BizException(EhrErrorCode.APPROVAL_STATE_INVALID, "补卡单已被处理");
        }

        AttendancePunch punch = new AttendancePunch();
        punch.setId(IdWorker.getId());
        punch.setEmployeeId(row.getEmployeeId());
        punch.setPunchTime(row.getPunchTime());
        punch.setPunchType(row.getPunchType());
        punch.setSource("CORRECTION");
        punch.setDeviceNo("");
        punch.setLocation("");
        punch.setRemark("补卡通过 #" + id);
        punchMapper.insert(punch);

        dailyService.generate(row.getWorkDate());
        log.info("补卡审批通过并生效：id={} employeeId={} workDate={} punchTime={}",
                id, row.getEmployeeId(), row.getWorkDate(), row.getPunchTime());
        return toVO(correctionMapper.selectById(id), employeeName(row.getEmployeeId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public AttendanceCorrectionVO reject(Long id, AttendanceCorrectionApproveRequest req) {
        AttendanceCorrection row = require(id);
        if (!Integer.valueOf(0).equals(row.getStatus())) {
            throw new BizException(EhrErrorCode.APPROVAL_STATE_INVALID, "只有待审批的补卡可以驳回");
        }
        String note = req == null || req.getNote() == null ? "" : req.getNote();
        int updated = correctionMapper.update(null, new LambdaUpdateWrapper<AttendanceCorrection>()
                .eq(AttendanceCorrection::getId, id)
                .eq(AttendanceCorrection::getStatus, 0)
                .set(AttendanceCorrection::getStatus, 2)
                .set(AttendanceCorrection::getApproveNote, note)
                .set(AttendanceCorrection::getApprovedAt, LocalDateTime.now()));
        if (updated == 0) {
            throw new BizException(EhrErrorCode.APPROVAL_STATE_INVALID, "补卡单已被处理");
        }
        dailyService.generate(row.getWorkDate());
        return toVO(correctionMapper.selectById(id), employeeName(row.getEmployeeId()));
    }

    public void cancel(Long id) {
        AttendanceCorrection row = require(id);
        SecurityUser user = currentUser();
        if (!Integer.valueOf(0).equals(row.getStatus())) {
            throw new BizException(EhrErrorCode.APPROVAL_STATE_INVALID, "只有待审批的补卡可以撤销");
        }
        if (row.getApplicantAccountId() != null
                && !row.getApplicantAccountId().equals(user.getAccountId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能撤销自己的补卡申请");
        }
        // 有在途审批单则走审批中心撤回，由回调统一置状态；无单则本地直接撤销（存量兼容）
        Long runningId = approvalLauncher.latestRunningId(BIZ_CORRECTION, String.valueOf(id));
        if (runningId != null) {
            ApprovalActionRequest act = new ApprovalActionRequest();
            act.setOperatorId(user.getAccountId());
            act.setOperatorName(user.getUsername());
            act.setNote("申请人撤销补卡");
            try {
                com.laimengchao.sso.settings.client.dto.R<ApprovalInstanceResponse> resp = approvalApi.withdraw(runningId, act);
                if (resp == null || !resp.ok()) {
                    throw new BizException(EhrErrorCode.APPROVAL_STATE_INVALID,
                            resp == null || resp.getMessage() == null ? "撤回审批单失败" : resp.getMessage());
                }
                return;
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                log.error("撤回补卡审批单失败 instanceId={}", runningId, e);
                throw new BizException(EhrErrorCode.APPROVAL_STATE_INVALID, "撤回审批单失败，请稍后重试");
            }
        }
        approvalLauncher.inTx(() -> {
            correctionMapper.update(null, new LambdaUpdateWrapper<AttendanceCorrection>()
                    .eq(AttendanceCorrection::getId, id)
                    .eq(AttendanceCorrection::getStatus, 0)
                    .set(AttendanceCorrection::getStatus, 3));
            dailyService.generate(row.getWorkDate());
        });
    }

    /* ---------- 工具 ---------- */

    /** 反查审批中心实例号（不限状态）：终态单据也要能打开统一审批详情抽屉 */
    private void fillApprovalRef(AttendanceCorrectionVO vo, AttendanceCorrection row) {
        try {
            com.laimengchao.sso.settings.client.dto.R<ApprovalInstanceResponse> r =
                    approvalApi.latest(BIZ_CORRECTION, String.valueOf(row.getId()));
            if (r != null && r.ok() && r.getData() != null && r.getData().getId() != null) {
                vo.setApprovalInstanceId(String.valueOf(r.getData().getId()));
                vo.setApprovalBizType(BIZ_CORRECTION);
            }
        } catch (Exception e) {
            log.warn("反查补卡审批实例失败 bizId={}：{}", row.getId(), e.getMessage());
        }
    }

    private Long parseLong(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private AttendanceCorrection require(Long id) {
        AttendanceCorrection row = id == null ? null : correctionMapper.selectById(id);
        if (row == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "补卡申请不存在");
        }
        return row;
    }

    private boolean canManage(SecurityUser user) {
        return user.isSuperAdmin()
                || (user.getPermissions() != null
                && user.getPermissions().contains(PermissionCodes.ATTENDANCE_CORRECTIONS));
    }

    private Employee currentEmployee() {
        Employee emp = findEmployee(currentUser().getAccountId());
        if (emp == null) {
            throw new BizException(EhrErrorCode.EMP_NOT_FOUND, "当前账号未绑定员工档案");
        }
        return emp;
    }

    private Employee findEmployee(Long accountId) {
        if (accountId == null) {
            return null;
        }
        return employeeMapper.selectOne(new LambdaQueryWrapper<Employee>()
                .eq(Employee::getAccountId, accountId).last("limit 1"));
    }

    private String employeeName(Long employeeId) {
        Employee emp = employeeId == null ? null : employeeMapper.selectById(employeeId);
        return emp == null ? "" : nvl(emp.getName());
    }

    private Map<Long, String> employeeNames(Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> map = new HashMap<>();
        for (Employee e : employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                .in(Employee::getId, ids))) {
            map.put(e.getId(), nvl(e.getName()));
        }
        return map;
    }

    private String normalizePunchType(String type) {
        if (type == null || type.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择补卡类型（上班卡/下班卡）");
        }
        String t = type.trim().toUpperCase();
        if (!"IN".equals(t) && !"OUT".equals(t)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "补卡类型只能是 IN 或 OUT");
        }
        return t;
    }

    private AttendanceCorrectionVO toVO(AttendanceCorrection c, String employeeName) {
        AttendanceCorrectionVO vo = new AttendanceCorrectionVO();
        vo.setId(c.getId());
        vo.setEmployeeId(c.getEmployeeId());
        vo.setEmployeeName(employeeName);
        vo.setWorkDate(c.getWorkDate());
        vo.setType(c.getType());
        vo.setPunchType(c.getPunchType());
        vo.setPunchTime(c.getPunchTime());
        vo.setReason(c.getReason());
        vo.setStatus(c.getStatus());
        vo.setStatusName(STATUS_NAMES.getOrDefault(c.getStatus(), String.valueOf(c.getStatus())));
        vo.setApproveNote(nvl(c.getApproveNote()));
        vo.setApprovedAt(c.getApprovedAt());
        vo.setApplicantName(nvl(c.getApplicantName()));
        vo.setCreatedAt(c.getCreatedAt());
        return vo;
    }

    private YearMonth parseMonth(String month) {
        try {
            return YearMonth.parse(month);
        } catch (Exception e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "月份格式应为 yyyy-MM");
        }
    }

    private SecurityUser currentUser() {
        return SecurityUtils.currentUser().orElseThrow();
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
