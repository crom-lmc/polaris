package com.laimengchao.sso.ehr.module.payroll.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.SecurityUser;
import com.laimengchao.sso.common.security.SecurityUtils;
import com.laimengchao.sso.ehr.module.approval.support.ApprovalLauncher;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.ehr.module.payroll.dto.SalaryChangeRequest;
import com.laimengchao.sso.ehr.module.payroll.entity.SalaryChange;
import com.laimengchao.sso.ehr.module.payroll.support.SalaryChangeTodoSupport;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollMapper;
import com.laimengchao.sso.ehr.module.payroll.mapper.SalaryChangeMapper;
import com.laimengchao.sso.ehr.module.payroll.service.SalaryChangeService;
import com.laimengchao.sso.settings.client.api.ApprovalApi;
import com.laimengchao.sso.settings.client.dto.ApprovalActionRequest;
import com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 薪资异动实现。保存为草稿 DRAFT → 提交审批 APPROVING → 通过 ACTIVE / 驳回 REJECTED，
 * ACTIVE 才能并入薪资核算单（APPLIED）；VOID 为人工作废。
 * <p>
 * 审批链固定三级：异动人主管（FIELD:employeeId:USER）→ 人力资源中心负责人 → 财务中心负责人，
 * 具体审批人由 settings 的 cfg_approval_node 配置，代码只负责三段式发起与终态回写。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SalaryChangeServiceImpl implements SalaryChangeService {

    /** 奖励类：计入应发（正数） */
    public static final String T_BONUS = "BONUS";
    public static final String T_AWARD = "AWARD";
    /** 补发：上月少发，计入应发（正数） */
    public static final String T_REISSUE = "REISSUE";
    /** 扣回：上月多发，计入调整（核算时取负数） */
    public static final String T_DEDUCT = "DEDUCT";

    public static final String BIZ_SALARY_CHANGE = "ehr.salary.change.approve";
    private static final String CALLBACK_PATH = "/internal/ehr/approval-callback";

    private static final Set<String> TYPES = Set.of(T_BONUS, T_AWARD, T_REISSUE, T_DEDUCT);
    private static final String S_DRAFT = "DRAFT";
    private static final String S_APPROVING = "APPROVING";
    private static final String S_ACTIVE = "ACTIVE";
    private static final String S_REJECTED = "REJECTED";
    private static final String S_APPLIED = "APPLIED";
    private static final String S_VOID = "VOID";

    private final SalaryChangeMapper mapper;
    private final PayrollMapper payrollMapper;
    private final EmployeeMapper employeeMapper;
    private final ApprovalLauncher approvalLauncher;
    private final ApprovalApi approvalApi;
    private final SalaryChangeTodoSupport todoSupport;

    @Value("${ehr.internal-base-url:http://127.0.0.1:9015}")
    private String selfBaseUrl;

    @Override
    public R.Page<Map<String, Object>> page(String period, String status, String keyword, int page, int size) {
        LambdaQueryWrapper<SalaryChange> w = new LambdaQueryWrapper<>();
        if (period != null && !period.isBlank()) w.eq(SalaryChange::getPeriod, period.trim());
        if (status != null && !status.isBlank()) w.eq(SalaryChange::getStatus, status.trim());
        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.trim();
            w.and(x -> x.like(SalaryChange::getName, k).or().like(SalaryChange::getEmpNo, k)
                    .or().like(SalaryChange::getReason, k));
        }
        w.orderByDesc(SalaryChange::getCreatedAt);
        Page<SalaryChange> ip = mapper.selectPage(new Page<>(page, size), w);
        List<Map<String, Object>> rows = ip.getRecords().stream().map(c -> vo(c, false)).collect(Collectors.toList());
        return R.Page.of(rows, ip.getTotal());
    }

    @Override
    public Map<String, Object> save(SalaryChangeRequest req) {
        SalaryChange c = validateAndBuild(req);
        boolean create = c.getId() == null;
        if (create) rejectAlreadyCalculatedPeriod(c.getPeriod());
        // 本地写入独立提交：远程发起审批必须在其之外（见 ApprovalLauncher 类注释）
        approvalLauncher.inTx(() -> {
            if (create) mapper.insert(c); else mapper.updateById(c);
        });
        // 制单人侧业务待办：新建或驳回后重新保存都发一条；审批人侧「待我审批」由审批引擎负责
        String no = changeNo(c);
        todoSupport.created(c.getId(), no, c.getReason());
        return vo(c, false);
    }

    @Override
    public Map<String, Object> submit(Long id) {
        SalaryChange c = mapper.selectById(id);
        if (c == null) throw new BizException(ErrorCode.NOT_FOUND, "薪资异动不存在");
        if (!S_DRAFT.equals(c.getStatus()) && !S_REJECTED.equals(c.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅草稿或已驳回的异动可提交审批");
        }
        rejectAlreadyCalculatedPeriod(c.getPeriod());
        String previousStatus = c.getStatus();
        approvalLauncher.inTx(() -> mapper.update(null, new LambdaUpdateWrapper<SalaryChange>()
                .eq(SalaryChange::getId, id).set(SalaryChange::getStatus, S_APPROVING)));
        try {
            approvalLauncher.launch(() -> buildStart(c), inst -> { },
                    () -> mapper.update(null, new LambdaUpdateWrapper<SalaryChange>()
                            .eq(SalaryChange::getId, id).eq(SalaryChange::getStatus, S_APPROVING)
                            .set(SalaryChange::getStatus, previousStatus)));
        } catch (RuntimeException e) {
            throw e;
        }
        return vo(mapper.selectById(id), true);
    }

    @Override
    public void withdraw(Long id) {
        SalaryChange c = mapper.selectById(id);
        if (c == null) throw new BizException(ErrorCode.NOT_FOUND, "薪资异动不存在");
        if (!S_APPROVING.equals(c.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "只有审批中的异动可以撤回");
        }
        SecurityUser user = currentUser();
        if (c.getApplicantId() != null && user != null && !c.getApplicantId().equals(user.getAccountId())
                && !user.isSuperAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能撤回自己提交的异动");
        }
        Long instId = approvalLauncher.latestRunningId(BIZ_SALARY_CHANGE, String.valueOf(id));
        if (instId != null) {
            ApprovalActionRequest action = new ApprovalActionRequest();
            action.setOperatorId(user == null ? null : user.getAccountId());
            action.setOperatorName(user == null ? "" : user.getUsername());
            action.setNote("撤回薪资异动");
            try {
                com.laimengchao.sso.settings.client.dto.R<ApprovalInstanceResponse> resp =
                        approvalApi.withdraw(instId, action);
                if (resp == null || !resp.ok()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "撤回审批失败，请稍后重试");
                }
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                throw new BizException(ErrorCode.PARAM_ERROR, "撤回审批失败：" + e.getMessage());
            }
        }
        // 回调可能同步回来，用状态条件保证幂等
        mapper.update(null, new LambdaUpdateWrapper<SalaryChange>()
                .eq(SalaryChange::getId, id).eq(SalaryChange::getStatus, S_APPROVING)
                .set(SalaryChange::getStatus, S_REJECTED));
        // 撤回视为办理完成，置读制单人待办
        todoSupport.handled(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleApprovalResult(String bizId, boolean pass, Integer result) {
        Long id = parseLongOrNull(bizId);
        if (id == null) return;
        SalaryChange c = mapper.selectById(id);
        if (c == null || !S_APPROVING.equals(c.getStatus())) {
            log.info("薪资异动审批回调重复或非在途单据，忽略：id={} pass={}", id, pass);
            return;
        }
        int updated = mapper.update(null, new LambdaUpdateWrapper<SalaryChange>()
                .eq(SalaryChange::getId, id).eq(SalaryChange::getStatus, S_APPROVING)
                .set(SalaryChange::getStatus, pass ? S_ACTIVE : S_REJECTED));
        if (updated == 0) return;
        log.info("薪资异动审批终态回写：id={} result={} status={}", id, result, pass ? S_ACTIVE : S_REJECTED);
        // 审批终审：通过/驳回都算办理完成，置读制单人业务待办
        todoSupport.handled(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidChange(Long id) {
        SalaryChange c = mapper.selectById(id);
        if (c == null) throw new BizException(ErrorCode.NOT_FOUND, "薪资异动不存在");
        if (S_APPLIED.equals(c.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "已并入薪资单的异动不可作废");
        }
        if (S_APPROVING.equals(c.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "审批中的异动不可作废，请先撤回");
        }
        mapper.update(null, new LambdaUpdateWrapper<SalaryChange>()
                .eq(SalaryChange::getId, id)
                .set(SalaryChange::getStatus, S_VOID));
        // 作废等同终态，置读制单人待办
        todoSupport.handled(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SalaryChange c = mapper.selectById(id);
        if (c == null) throw new BizException(ErrorCode.NOT_FOUND, "薪资异动不存在");
        // 仅草稿/驳回单据可删除：已并入、审批中、已生效、已作废的都是业务凭证，不可物理删除
        if (!S_DRAFT.equals(c.getStatus()) && !S_REJECTED.equals(c.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅草稿或已驳回的异动可删除");
        }
        SecurityUser user = currentUser();
        if (c.getApplicantId() != null && user != null
                && !c.getApplicantId().equals(user.getAccountId()) && !user.isSuperAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能删除自己创建的异动");
        }
        mapper.deleteById(id);
        // 随单移除制单人业务待办
        todoSupport.deleted(id);
    }

    @Override
    public List<Map<String, Object>> listActive(String period) {
        return activeByPeriod(period).stream().map(c -> {
            Map<String, Object> m = vo(c, false);
            m.put("signedAmount", signedAmount(c));
            return m;
        }).collect(Collectors.toList());
    }

    @Override
    public List<SalaryChange> activeByPeriod(String period) {
        if (period == null || period.isBlank()) return List.of();
        return mapper.selectList(new LambdaQueryWrapper<SalaryChange>()
                .eq(SalaryChange::getPeriod, period.trim())
                .eq(SalaryChange::getStatus, S_ACTIVE)
                .orderByAsc(SalaryChange::getEmpNo));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markApplied(List<Long> ids, String payrollNo, Long payrollId) {
        if (ids == null || ids.isEmpty()) return;
        mapper.update(null, new LambdaUpdateWrapper<SalaryChange>()
                .in(SalaryChange::getId, ids)
                .eq(SalaryChange::getStatus, S_ACTIVE)
                .set(SalaryChange::getStatus, S_APPLIED)
                .set(SalaryChange::getAppliedPayrollNo, nvl(payrollNo))
                .set(SalaryChange::getAppliedPayrollId, payrollId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetApplied(Long payrollId) {
        if (payrollId == null) return;
        mapper.update(null, new LambdaUpdateWrapper<SalaryChange>()
                .eq(SalaryChange::getAppliedPayrollId, payrollId)
                .eq(SalaryChange::getStatus, S_APPLIED)
                .set(SalaryChange::getStatus, S_ACTIVE)
                .set(SalaryChange::getAppliedPayrollNo, "")
                .set(SalaryChange::getAppliedPayrollId, null));
    }

    /* ==================== 内部工具 ==================== */

    /** 薪资异动无独立单号：优先来源单号，否则回退用 id 作为待办展示编号 */
    private String changeNo(SalaryChange c) {
        if (c.getSourceNo() != null && !c.getSourceNo().isBlank()) return c.getSourceNo();
        return c.getId() == null ? "" : String.valueOf(c.getId());
    }

    /** 组装并校验异动内容，状态统一落 DRAFT。已 APPLIED / 审批中不可编辑。 */
    private SalaryChange validateAndBuild(SalaryChangeRequest req) {
        String period = requirePeriod(req.getPeriod());
        String type = req.getType() == null ? "" : req.getType().trim().toUpperCase();
        if (!TYPES.contains(type)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "异动类型仅支持：奖金/奖项/补发/扣回");
        }
        BigDecimal amount = req.getAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "金额必填且不能为负数；扣回请选「扣回」类型并填正金额");
        }
        if (req.getReason() == null || req.getReason().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "事由必填");
        }
        Employee emp = employeeMapper.selectById(req.getEmployeeId());
        if (emp == null || Boolean.TRUE.equals(emp.getDeleted())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "员工不存在");
        }
        SalaryChange c = req.getId() == null ? null : mapper.selectById(req.getId());
        if (c != null && (S_APPLIED.equals(c.getStatus()) || S_APPROVING.equals(c.getStatus()))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "已并入薪资单或审批中的异动不可修改");
        }
        boolean create = c == null;
        if (create) c = new SalaryChange();
        c.setEmployeeId(emp.getId());
        c.setEmpNo(emp.getEmpNo());
        c.setName(emp.getName());
        c.setOrgCode(emp.getOrgCode());
        c.setPeriod(period);
        c.setType(type);
        c.setReason(req.getReason().trim());
        c.setAmount(amount);
        c.setSourceNo(nvl(req.getSourceNo()));
        c.setOccurrenceDate(req.getOccurrenceDate());
        c.setRemark(nvl(req.getRemark()));
        c.setStatus(S_DRAFT);
        c.setAppliedPayrollNo("");
        c.setAppliedPayrollId(null);
        SecurityUser user = SecurityUtils.currentUser().orElse(null);
        if (create) {
            c.setApplicantId(user == null ? null : user.getAccountId());
            c.setApplicantName(user == null ? "" : nvl(user.getUsername()));
        }
        return c;
    }

    private ApprovalStartRequest buildStart(SalaryChange c) {
        ApprovalStartRequest dto = new ApprovalStartRequest();
        dto.setBizType(BIZ_SALARY_CHANGE);
        dto.setBizId(String.valueOf(c.getId()));
        dto.setBizNo("SALCHG-" + c.getPeriod() + "-" + c.getId());
        // subject = 异动人（员工），异动人主管节点按 FIELD:employeeId:USER 解析其部门负责人
        dto.setSubjectId(String.valueOf(c.getEmployeeId()));
        dto.setBizIdKind("DOC");
        dto.setTitle("薪资异动审批 · " + c.getPeriod() + " · " + nvl(c.getName()));
        dto.setApplicantId(c.getApplicantId());
        dto.setApplicantName(nvl(c.getApplicantName()));
        dto.setCallbackUrl(selfBaseUrl + CALLBACK_PATH);
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("changeId", String.valueOf(c.getId()));
        form.put("employeeId", String.valueOf(c.getEmployeeId()));
        form.put("empNo", nvl(c.getEmpNo()));
        form.put("name", nvl(c.getName()));
        form.put("orgCode", nvl(c.getOrgCode()));
        form.put("dept", nvl(c.getOrgCode()));
        form.put("period", c.getPeriod());
        form.put("type", c.getType());
        form.put("typeName", typeName(c.getType()));
        form.put("reason", nvl(c.getReason()));
        form.put("amount", c.getAmount());
        form.put("signedAmount", signedAmount(c));
        // 审批单字段与业务表单对齐：发生日期 / 奖项来源单号 / 备注
        form.put("occurrenceDate", c.getOccurrenceDate() == null ? "" : c.getOccurrenceDate().toString());
        form.put("sourceNo", nvl(c.getSourceNo()));
        form.put("remark", nvl(c.getRemark()));
        form.put("applicantName", nvl(c.getApplicantName()));
        dto.setFormData(form);
        return dto;
    }

    /** 反查审批实例号（不限状态），供前端「查看审批」打开统一抽屉；失败不影响业务列表。 */
    @Override
    public String approvalInstanceId(Long id) {
        try {
            com.laimengchao.sso.settings.client.dto.R<ApprovalInstanceResponse> r =
                    approvalApi.latest(BIZ_SALARY_CHANGE, String.valueOf(id));
            if (r != null && r.ok() && r.getData() != null && r.getData().getId() != null) {
                return String.valueOf(r.getData().getId());
            }
        } catch (Exception e) {
            log.warn("反查薪资异动审批实例失败 bizId={}：{}", id, e.getMessage());
        }
        return null;
    }

    private Map<String, Object> vo(SalaryChange c, boolean withInstance) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(c.getId()));
        m.put("employeeId", String.valueOf(c.getEmployeeId()));
        m.put("empNo", c.getEmpNo());
        m.put("name", c.getName());
        m.put("orgCode", c.getOrgCode());
        m.put("period", c.getPeriod());
        m.put("type", c.getType());
        m.put("typeName", typeName(c.getType()));
        m.put("reason", c.getReason());
        m.put("amount", c.getAmount());
        m.put("signedAmount", signedAmount(c));
        m.put("sourceNo", c.getSourceNo());
        m.put("occurrenceDate", c.getOccurrenceDate() == null ? null : c.getOccurrenceDate().toString());
        m.put("remark", c.getRemark());
        m.put("status", c.getStatus());
        m.put("applicantName", c.getApplicantName());
        m.put("appliedPayrollNo", c.getAppliedPayrollNo());
        if (withInstance) {
            String instanceId = approvalInstanceId(c.getId());
            m.put("approvalInstanceId", instanceId);
            m.put("canApprovalDetail", instanceId != null);
        } else {
            // 列表页不做 N+1 远程查询：有提交过审批的状态才可能有实例号，前端按状态显示入口
            m.put("canApprovalDetail", S_APPROVING.equals(c.getStatus()) || S_ACTIVE.equals(c.getStatus())
                    || S_APPLIED.equals(c.getStatus()) || S_REJECTED.equals(c.getStatus()));
        }
        SecurityUser user = currentUserQuiet();
        boolean applicant = user != null && c.getApplicantId() != null
                && c.getApplicantId().equals(user.getAccountId());
        boolean admin = user != null && user.isSuperAdmin();
        boolean editable = S_DRAFT.equals(c.getStatus()) || S_REJECTED.equals(c.getStatus());
        m.put("canSubmit", editable && (applicant || admin));
        m.put("canWithdraw", S_APPROVING.equals(c.getStatus()) && (applicant || admin));
        m.put("canDelete", editable && (applicant || admin));
        return m;
    }

    /** 异动对实发的符号：扣回为负，其余为正。 */
    public static BigDecimal signedAmount(SalaryChange c) {
        BigDecimal v = c.getAmount() == null ? BigDecimal.ZERO : c.getAmount();
        return T_DEDUCT.equals(c.getType()) ? v.negate() : v;
    }

    /** 判断是否为收入类（计入 bonus/adjustment 时分流用） */
    public static boolean isIncome(SalaryChange c) {
        return !T_DEDUCT.equals(c.getType());
    }

    /** 已生成核算单的月份不能再新增/提交薪资异动，避免归属月份错配 */
    private void rejectAlreadyCalculatedPeriod(String period) {
        if (period == null || period.isBlank()) return;
        if (payrollMapper.selectUsedPeriods().contains(period.trim())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "该归属月份已进行薪资核算，不能新增或提交薪资异动");
        }
    }

    private String requirePeriod(String period) {
        if (period == null || period.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "归属核算月份必填");
        }
        try {
            YearMonth.parse(period.trim());
        } catch (Exception e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "核算月份格式应为 yyyy-MM");
        }
        return period.trim();
    }

    private SecurityUser currentUser() {
        return SecurityUtils.currentUser()
                .orElseThrow(() -> new BizException(ErrorCode.FORBIDDEN, "请先登录"));
    }

    private SecurityUser currentUserQuiet() {
        return SecurityUtils.currentUser().orElse(null);
    }

    private static Long parseLongOrNull(String s) {
        if (s == null || s.isBlank()) return null;
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static String typeName(String type) {
        if (type == null) return "";
        return switch (type) {
            case T_BONUS -> "奖金";
            case T_AWARD -> "奖项";
            case T_REISSUE -> "补发(上月少发)";
            case T_DEDUCT -> "扣回(上月多发)";
            default -> type;
        };
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
