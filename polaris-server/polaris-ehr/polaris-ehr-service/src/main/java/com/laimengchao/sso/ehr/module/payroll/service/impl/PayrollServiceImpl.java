package com.laimengchao.sso.ehr.module.payroll.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.SecurityUser;
import com.laimengchao.sso.common.security.SecurityUtils;
import com.laimengchao.sso.utils.SensitiveMasker;
import com.laimengchao.sso.ehr.module.approval.support.ApprovalLauncher;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceDaily;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceMonth;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendanceDailyMapper;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendanceMonthMapper;
import com.laimengchao.sso.ehr.module.audit.service.AuditLogService;
import com.laimengchao.sso.ehr.module.audit.service.impl.AuditLogServiceImpl;
import com.laimengchao.sso.ehr.module.employee.constant.EmployeeStatus;
import com.laimengchao.sso.ehr.module.employee.dto.ApprovalCallbackRequest;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.entity.EmployeeBank;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeBankMapper;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.ehr.module.payroll.dto.PayrollItemRequest;
import com.laimengchao.sso.ehr.module.payroll.dto.PayrollSaveRequest;
import com.laimengchao.sso.ehr.module.payroll.dto.SalaryArchiveRequest;
import com.laimengchao.sso.ehr.module.payroll.entity.Payroll;
import com.laimengchao.sso.ehr.module.payroll.entity.PayrollItem;
import com.laimengchao.sso.ehr.module.payroll.entity.SalaryArchive;
import com.laimengchao.sso.ehr.module.payroll.entity.SalaryChange;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollItemMapper;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollMapper;
import com.laimengchao.sso.ehr.module.payroll.mapper.SalaryArchiveMapper;
import com.laimengchao.sso.ehr.module.payroll.service.PayrollService;
import com.laimengchao.sso.ehr.module.payroll.service.PayrollTaxService;
import com.laimengchao.sso.ehr.module.payroll.service.SalaryChangeService;
import com.laimengchao.sso.ehr.module.payroll.service.SocialConfigService;
import com.laimengchao.sso.ehr.module.payroll.service.impl.SalaryChangeServiceImpl;
import com.laimengchao.sso.ehr.module.payroll.support.PayrollNoticeSupport;
import com.laimengchao.sso.ehr.module.payroll.support.SalaryArchiveTodoSupport;
import com.laimengchao.sso.ehr.security.DataScopeService;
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
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 发薪业务实现：薪资档案 + 薪资核算单 + 审批 + 员工自助。财务联动见 PayrollFinanceService。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayrollServiceImpl implements PayrollService {

    public static final String BIZ_PAYROLL = "ehr.payroll.approve";
    /** 薪资档案审批：两级（档案人部门主管 → 人力资源中心负责人），区别于薪资异动的三级 */
    public static final String BIZ_ARCHIVE = "ehr.salary.archive.approve";
    private static final String CALLBACK_PATH = "/internal/ehr/approval-callback";
    private static final String CALLBACK_URL = "ehr.payroll.approve";

    private static final String S_DRAFT = "DRAFT";
    private static final String S_APPROVING = "APPROVING";
    private static final String S_REJECTED = "REJECTED";
    private static final String S_FINANCE = "FINANCE_PROCESSING";
    private static final String S_FINANCE_FAILED = "FINANCE_FAILED";
    private static final String S_PAID = "PAID";

    /** 档案审批状态（与核算单状态相互独立） */
    private static final String A_DRAFT = "DRAFT";
    private static final String A_APPROVING = "APPROVING";
    private static final String A_EFFECTIVE = "EFFECTIVE";
    private static final String A_REJECTED = "REJECTED";

    /** 用户口径：每分钟扣款 = 五项固定工资 ÷ 月应出勤天数 ÷ 640 分钟 × 缺勤分钟 */
    private static final BigDecimal MINUTES_PER_WORKDAY = BigDecimal.valueOf(640);

    private final PayrollMapper payrollMapper;
    private final PayrollItemMapper itemMapper;
    private final SalaryArchiveMapper archiveMapper;
    private final EmployeeMapper employeeMapper;
    private final EmployeeBankMapper bankMapper;
    private final ApprovalLauncher approvalLauncher;
    private final ApprovalApi approvalApi;
    private final DataScopeService dataScopeService;
    private final AuditLogService auditLogService;
    private final PayrollNoticeSupport noticeSupport;
    private final SalaryArchiveTodoSupport archiveTodoSupport;
    private final SalaryChangeService salaryChangeService;
    private final SocialConfigService socialConfigService;
    private final PayrollTaxService payrollTaxService;
    private final AttendanceMonthMapper attendanceMonthMapper;
    private final AttendanceDailyMapper attendanceDailyMapper;

    @Value("${ehr.internal-base-url:http://127.0.0.1:9015}")
    private String selfBaseUrl;

    /* ==================== 薪资档案 ==================== */

    @Override
    public R.Page<Map<String, Object>> pageArchives(String keyword, int page, int size) {
        LambdaQueryWrapper<SalaryArchive> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.trim();
            w.and(x -> x.like(SalaryArchive::getName, k).or().like(SalaryArchive::getEmpNo, k));
        }
        w.orderByDesc(SalaryArchive::getUpdatedAt);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<SalaryArchive> ip =
                archiveMapper.selectPage(new Page<>(page, size), w);
        Map<Long, Employee> employees = employeeMap(ip.getRecords().stream()
                .map(SalaryArchive::getEmployeeId).collect(Collectors.toList()));
        // 列表一律打码：薪资明文必须点「查看薪资」走 sensitiveArchive（含敏感权限校验 + PLAIN 审计）
        List<Map<String, Object>> rows = ip.getRecords().stream().map(a -> {
            Map<String, Object> vo = archiveVO(a, employees.get(a.getEmployeeId()));
            for (String f : SALARY_FIELDS) {
                vo.put(f, MASK);
            }
            vo.put("salaryMasked", true);
            return vo;
        }).collect(Collectors.toList());
        return R.Page.of(rows, ip.getTotal());
    }

    private static final String MASK = "***";
    private static final java.util.List<String> SALARY_FIELDS = java.util.List.of(
            "baseSalary", "positionSalary", "allowance", "performanceSalary", "senioritySalary");

    @Override
    public Map<String, Object> sensitiveArchive(Long id) {
        SalaryArchive a = archiveMapper.selectById(id);
        if (a == null || Boolean.TRUE.equals(a.getDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "薪资档案不存在");
        }
        if (a.getOrgCode() != null && !a.getOrgCode().isBlank()
                && !dataScopeService.canAccessOrg(a.getOrgCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看该薪资档案");
        }
        Map<String, Object> vo = archiveVO(a, employeeMapper.selectById(a.getEmployeeId()));
        vo.put("salaryMasked", false);
        auditLogService.record(AuditLogServiceImpl.ACTION_PLAIN,
                AuditLogServiceImpl.TARGET_EMPLOYEE, a.getEmployeeId(), String.join(",", SALARY_FIELDS));
        return vo;
    }

    @Override
    public Map<String, Object> employeeBankForArchive(Long employeeId) {
        Employee emp = employeeMapper.selectById(employeeId);
        if (emp == null || Boolean.TRUE.equals(emp.getDeleted())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "员工不存在");
        }
        EmployeeBank bank = bankMapper.selectOne(new LambdaQueryWrapper<EmployeeBank>()
                .eq(EmployeeBank::getEmployeeId, employeeId)
                .eq(EmployeeBank::getIsPrimary, 1)
                .orderByDesc(EmployeeBank::getUpdatedAt).last("limit 1"));
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("bankAccount", bank == null ? "" : nvl(bank.getAccountNo()));
        vo.put("bankName", bank == null ? "" : nvl(bank.getBank()));
        vo.put("bankBranch", bank == null ? "" : nvl(bank.getBranch()));
        return vo;
    }

    /* ==================== 薪资档案审批 ==================== */

    @Override
    public Map<String, Object> submitArchive(Long id) {
        SalaryArchive a = requireArchive(id);
        String st = nvl(a.getApprovalStatus(), A_DRAFT);
        if (!A_DRAFT.equals(st) && !A_REJECTED.equals(st)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅草稿或已驳回的薪资档案可提交审批");
        }
        Employee emp = employeeMapper.selectById(a.getEmployeeId());
        String previousStatus = st;
        approvalLauncher.inTx(() -> archiveMapper.update(null, new LambdaUpdateWrapper<SalaryArchive>()
                .eq(SalaryArchive::getId, id).set(SalaryArchive::getApprovalStatus, A_APPROVING)));
        approvalLauncher.launch(() -> buildArchiveStart(a, emp), inst -> { },
                () -> archiveMapper.update(null, new LambdaUpdateWrapper<SalaryArchive>()
                        .eq(SalaryArchive::getId, id).eq(SalaryArchive::getApprovalStatus, A_APPROVING)
                        .set(SalaryArchive::getApprovalStatus, previousStatus)));
        // 制单人业务待办：提交后发，审批终审/撤回后置读
        archiveTodoSupport.created(id, nvl(a.getName()) + " · " + nvl(a.getEmpNo()));
        return archiveVO(requireArchive(id), emp);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawArchive(Long id) {
        SalaryArchive a = requireArchive(id);
        if (!A_APPROVING.equals(nvl(a.getApprovalStatus(), A_DRAFT))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "只有审批中的薪资档案可撤回");
        }
        if (!isArchiveApplicantOrAdmin(a)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能撤回自己提交的薪资档案");
        }
        Long instId = approvalLauncher.latestRunningId(BIZ_ARCHIVE, String.valueOf(id));
        if (instId != null) {
            SecurityUser user = currentUser();
            ApprovalActionRequest action = new ApprovalActionRequest();
            action.setOperatorId(user.getAccountId());
            action.setOperatorName(user.getUsername());
            action.setNote("撤回薪资档案审批");
            try {
                com.laimengchao.sso.settings.client.dto.R<ApprovalInstanceResponse> resp = approvalApi.withdraw(instId, action);
                if (resp == null || !resp.ok()) throw new BizException(ErrorCode.PARAM_ERROR, "撤回审批失败，请稍后重试");
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                throw new BizException(ErrorCode.PARAM_ERROR, "撤回审批失败：" + e.getMessage());
            }
        }
        archiveMapper.update(null, new LambdaUpdateWrapper<SalaryArchive>()
                .eq(SalaryArchive::getId, id).eq(SalaryArchive::getApprovalStatus, A_APPROVING)
                .set(SalaryArchive::getApprovalStatus, A_REJECTED));
        archiveTodoSupport.handled(id);
    }

    @Override
    public String archiveApprovalInstance(Long id) {
        try {
            com.laimengchao.sso.settings.client.dto.R<ApprovalInstanceResponse> r =
                    approvalApi.latest(BIZ_ARCHIVE, String.valueOf(id));
            if (r != null && r.ok() && r.getData() != null && r.getData().getId() != null) {
                return String.valueOf(r.getData().getId());
            }
        } catch (Exception e) {
            log.warn("反查薪资档案审批实例失败 bizId={}：{}", id, e.getMessage());
        }
        return null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleArchiveApprovalResult(String bizId, boolean pass, Integer result) {
        Long id = parseLongOrNull(bizId);
        if (id == null) return;
        SalaryArchive a = archiveMapper.selectById(id);
        if (a == null || !A_APPROVING.equals(nvl(a.getApprovalStatus(), A_DRAFT))) {
            log.info("薪资档案审批回调重复或非在途单据，忽略：id={} pass={}", id, pass);
            return;
        }
        if (pass) {
            // 审批通过：把待生效变更快照覆盖到正式列；新建档案 pendingJson 为空，保持表单值直接生效
            if (hasPending(a)) {
                Map<String, Object> pending = pendingMap(a);
                a.setBaseSalary(pendingDecimal(pending, "baseSalary"));
                a.setPositionSalary(pendingDecimal(pending, "positionSalary"));
                a.setAllowance(pendingDecimal(pending, "allowance"));
                a.setPerformanceSalary(pendingDecimal(pending, "performanceSalary"));
                a.setSenioritySalary(pendingDecimal(pending, "senioritySalary"));
                a.setBankAccount(nvl(str(pending.get("bankAccount"))));
                a.setBankName(nvl(str(pending.get("bankName"))));
                a.setBankBranch(nvl(str(pending.get("bankBranch"))));
                String eff = str(pending.get("effectiveFrom"));
                a.setEffectiveFrom(eff == null || eff.isBlank() ? null : LocalDate.parse(eff));
            }
            a.setPendingJson(null);
            a.setApprovalStatus(A_EFFECTIVE);
        } else {
            a.setApprovalStatus(A_REJECTED);
        }
        archiveMapper.updateById(a);
        archiveTodoSupport.handled(id);
        log.info("薪资档案审批终态回写：id={} result={} status={}", id, result, a.getApprovalStatus());
    }

    /** 审批单展示字段与档案查看抽屉一致：工号/姓名/部门/五项薪资/生效日期/工资卡/开户行/变更事由 */
    private ApprovalStartRequest buildArchiveStart(SalaryArchive a, Employee emp) {
        ApprovalStartRequest dto = new ApprovalStartRequest();
        dto.setBizType(BIZ_ARCHIVE);
        dto.setBizId(String.valueOf(a.getId()));
        dto.setBizNo("SALARC-" + a.getId());
        // subject = 档案所属员工，第一级「部门主管」按 FIELD:employeeId:USER 解析其部门负责人
        dto.setSubjectId(String.valueOf(a.getEmployeeId()));
        dto.setBizIdKind("DOC");
        boolean isChange = hasPending(a);
        dto.setTitle((isChange ? "薪资档案变更审批 · " : "薪资档案审批 · ")
                + nvl(a.getName()) + " · " + nvl(a.getEmpNo()));
        dto.setApplicantId(a.getApplicantId() == null ? currentUserId() : a.getApplicantId());
        dto.setApplicantName(nvl(a.getApplicantName(), currentUserName()));
        dto.setCallbackUrl(selfBaseUrl + CALLBACK_PATH);
        Map<String, Object> form = new LinkedHashMap<>();
        // 审批详情展示的是「本次提交值」：变更取快照（待生效），新建取档案正式列
        Map<String, Object> view = isChange ? pendingMap(a) : archiveViewMap(a);
        form.put("archiveId", String.valueOf(a.getId()));
        form.put("employeeId", String.valueOf(a.getEmployeeId()));
        form.put("empNo", nvl(a.getEmpNo()));
        form.put("name", nvl(a.getName()));
        form.put("orgCode", nvl(a.getOrgCode()));
        form.put("baseSalary", view.get("baseSalary"));
        form.put("positionSalary", view.get("positionSalary"));
        form.put("allowance", view.get("allowance"));
        form.put("performanceSalary", view.get("performanceSalary"));
        form.put("senioritySalary", view.get("senioritySalary"));
        form.put("effectiveFrom", view.get("effectiveFrom"));
        form.put("bankAccount", view.get("bankAccount"));
        form.put("bankName", view.get("bankName"));
        form.put("bankBranch", view.get("bankBranch"));
        form.put("changeType", isChange ? "变更" : "新建");
        form.put("changeRemark", nvl(a.getChangeRemark()));
        form.put("applicantName", nvl(a.getApplicantName(), currentUserName()));
        dto.setFormData(form);
        return dto;
    }

    private Map<String, Object> archiveViewMap(SalaryArchive a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("baseSalary", a.getBaseSalary());
        m.put("positionSalary", a.getPositionSalary());
        m.put("allowance", a.getAllowance());
        m.put("performanceSalary", a.getPerformanceSalary());
        m.put("senioritySalary", a.getSenioritySalary());
        m.put("bankAccount", nvl(a.getBankAccount()));
        m.put("bankName", nvl(a.getBankName()));
        m.put("bankBranch", nvl(a.getBankBranch()));
        m.put("effectiveFrom", a.getEffectiveFrom() == null ? null : a.getEffectiveFrom().toString());
        return m;
    }

    private SalaryArchive requireArchive(Long id) {
        SalaryArchive a = archiveMapper.selectById(id);
        if (a == null || Boolean.TRUE.equals(a.getDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "薪资档案不存在");
        }
        return a;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> saveArchive(SalaryArchiveRequest req) {
        Employee emp = employeeMapper.selectById(req.getEmployeeId());
        if (emp == null || Boolean.TRUE.equals(emp.getDeleted())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "员工不存在");
        }
        SalaryArchive a = req.getId() == null ? null : archiveMapper.selectById(req.getId());
        boolean create = a == null;
        if (create) {
            SalaryArchive exist = archiveMapper.selectOne(new LambdaQueryWrapper<SalaryArchive>()
                    .eq(SalaryArchive::getEmployeeId, req.getEmployeeId()).last("limit 1"));
            if (exist != null) {
                throw new BizException(ErrorCode.PARAM_ERROR, "该员工已有薪资档案，请编辑或发起变更");
            }
            a = new SalaryArchive();
            a.setEmployeeId(req.getEmployeeId());
        } else {
            // 已生效档案是业务凭证，禁止直接编辑，必须走「发起变更」审批流
            assertArchiveEditable(a);
            // 变更被驳回（带待生效快照）时不能直接改正式列，须走 changeArchive 重新编辑快照
            if (hasPending(a)) {
                throw new BizException(ErrorCode.PARAM_ERROR, "该变更审批已驳回，请通过「发起变更」修改后重新提交");
            }
            // 新建草稿/驳回后重新编辑：放弃原待生效变更快照
            a.setPendingJson(null);
            a.setChangeRemark("");
        }
        applyArchiveInput(a, emp, req);
        a.setApprovalStatus(A_DRAFT);
        SecurityUser user = currentUserQuiet();
        a.setApplicantId(user == null ? null : user.getAccountId());
        a.setApplicantName(user == null ? "" : user.getUsername());
        if (create) archiveMapper.insert(a); else archiveMapper.updateById(a);
        return archiveVO(a, emp);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> changeArchive(Long id, SalaryArchiveRequest req) {
        SalaryArchive a = archiveMapper.selectById(id);
        if (a == null || Boolean.TRUE.equals(a.getDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "薪资档案不存在");
        }
        // 变更针对已生效档案；驳回的变更允许重新修改快照后再提
        String st = nvl(a.getApprovalStatus(), A_DRAFT);
        if (!A_EFFECTIVE.equals(st) && !(A_REJECTED.equals(st) && hasPending(a))) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "仅已生效档案可发起变更；草稿或审批中的档案请直接编辑/撤回");
        }
        if (req.getChangeRemark() == null || req.getChangeRemark().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "变更事由必填");
        }
        // 把本次变更的五项薪资/工资卡/生效日期冻结为待生效快照，原档案正式值保持不变
        Map<String, Object> pending = new LinkedHashMap<>();
        pending.put("baseSalary", nvl(req.getBaseSalary()));
        pending.put("positionSalary", nvl(req.getPositionSalary()));
        pending.put("allowance", nvl(req.getAllowance()));
        pending.put("performanceSalary", nvl(req.getPerformanceSalary()));
        pending.put("senioritySalary", nvl(req.getSenioritySalary()));
        pending.put("bankAccount", nvl(req.getBankAccount()));
        pending.put("bankName", nvl(req.getBankName()));
        pending.put("bankBranch", nvl(req.getBankBranch()));
        pending.put("effectiveFrom", req.getEffectiveFrom() == null ? null : req.getEffectiveFrom().toString());
        try {
            a.setPendingJson(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(pending));
        } catch (Exception e) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "保存变更快照失败");
        }
        a.setChangeRemark(req.getChangeRemark().trim());
        a.setApprovalStatus(A_DRAFT);
        SecurityUser user = currentUserQuiet();
        a.setApplicantId(user == null ? null : user.getAccountId());
        a.setApplicantName(user == null ? "" : user.getUsername());
        archiveMapper.updateById(a);
        return archiveVO(a, employeeMapper.selectById(a.getEmployeeId()));
    }

    @Override
    public void deleteArchive(Long id) {
        throw new BizException(ErrorCode.PARAM_ERROR, "薪资档案不可删除，如需调整请发起变更审批");
    }

    private void assertArchiveEditable(SalaryArchive a) {
        String st = nvl(a.getApprovalStatus(), A_DRAFT);
        if (A_EFFECTIVE.equals(st)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "已生效的薪资档案不可直接编辑，请发起变更");
        }
        if (A_APPROVING.equals(st)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "审批中的薪资档案不可编辑，请先撤回");
        }
    }

    /** 把表单值写入档案正式列（工资卡留空时从员工主卡带出），生命周期状态由员工在职状态派生 */
    private void applyArchiveInput(SalaryArchive a, Employee emp, SalaryArchiveRequest req) {
        a.setEmpNo(nvl(emp.getEmpNo()));
        a.setName(nvl(emp.getName()));
        a.setOrgCode(nvl(emp.getOrgCode()));
        a.setBaseSalary(nvl(req.getBaseSalary()));
        a.setPositionSalary(nvl(req.getPositionSalary()));
        a.setAllowance(nvl(req.getAllowance()));
        a.setPerformanceSalary(nvl(req.getPerformanceSalary()));
        a.setSenioritySalary(nvl(req.getSenioritySalary()));
        String bankAccount = req.getBankAccount();
        String bankName = req.getBankName();
        String bankBranch = req.getBankBranch();
        if ((bankAccount == null || bankAccount.isBlank())) {
            EmployeeBank bank = bankMapper.selectOne(new LambdaQueryWrapper<EmployeeBank>()
                    .eq(EmployeeBank::getEmployeeId, req.getEmployeeId())
                    .eq(EmployeeBank::getIsPrimary, 1).last("limit 1"));
            if (bank != null) {
                bankAccount = bank.getAccountNo();
                bankName = bank.getBank();
                bankBranch = bank.getBranch();
            }
        }
        a.setBankAccount(nvl(bankAccount));
        a.setBankName(nvl(bankName));
        a.setBankBranch(nvl(bankBranch));
        a.setEffectiveFrom(req.getEffectiveFrom());
        a.setStatus(employmentStatus(emp).equals("LEFT") ? "INACTIVE" : "ACTIVE");
    }

    @Override
    public List<Map<String, Object>> listArchives() {
        // 核算单只能带入已生效档案：草稿/审批中/驳回档案不得进入薪资核算
        List<SalaryArchive> archives = archiveMapper.selectList(new LambdaQueryWrapper<SalaryArchive>()
                .eq(SalaryArchive::getApprovalStatus, A_EFFECTIVE)
                .orderByAsc(SalaryArchive::getEmpNo));
        Map<Long, Employee> employees = employeeMap(archives.stream()
                .map(SalaryArchive::getEmployeeId).collect(Collectors.toList()));
        return archives.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(a.getId()));
            m.put("employeeId", String.valueOf(a.getEmployeeId()));
            m.put("empNo", a.getEmpNo());
            m.put("name", a.getName());
            m.put("orgCode", a.getOrgCode());
            m.put("base", a.getBaseSalary());
            m.put("position", a.getPositionSalary());
            m.put("allowance", a.getAllowance());
            m.put("performance", a.getPerformanceSalary());
            m.put("seniority", a.getSenioritySalary());
            m.put("bankAccount", a.getBankAccount());
            m.put("bankName", a.getBankName());
            m.put("employmentStatus", employmentStatus(employees.get(a.getEmployeeId())));
            m.put("statusText", employmentText(employees.get(a.getEmployeeId())));
            return m;
        }).collect(Collectors.toList());
    }

    @Override
    public Map<String, Object> archiveByEmployee(Long employeeId) {
        if (employeeId == null) return null;
        SalaryArchive a = archiveMapper.selectOne(new LambdaQueryWrapper<SalaryArchive>()
                .eq(SalaryArchive::getEmployeeId, employeeId).last("limit 1"));
        return a == null ? null : archiveVO(a, employeeMapper.selectById(employeeId));
    }

    /* ==================== 薪资核算单 ==================== */

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> attendanceDraft(String period) {
        YearMonth ym = parsePeriod(period);
        assertPeriodOperable(ym);
        String p = ym.toString();
        List<AttendanceMonth> months = attendanceMonthMapper.selectList(
                new LambdaQueryWrapper<AttendanceMonth>().eq(AttendanceMonth::getMonth, p)
                        .orderByAsc(AttendanceMonth::getEmployeeId));
        if (months.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, p + " 暂无月度考勤汇总，无法预填核算明细");
        }
        Map<Long, List<AttendanceDaily>> dailiesByEmp = attendanceDailies(ym);
        Map<Long, SalaryArchive> archives = new LinkedHashMap<>();
        // 只带入在职员工：已离职员工档案 status=INACTIVE，其当月考勤汇总可能残留，
        // 若不过滤会把离职人员也带入核算单（如 381 在职被算成 394）。
        for (SalaryArchive a : archiveMapper.selectList(new LambdaQueryWrapper<SalaryArchive>()
                .eq(SalaryArchive::getDeleted, 0)
                .eq(SalaryArchive::getApprovalStatus, A_EFFECTIVE)
                .ne(SalaryArchive::getStatus, "INACTIVE"))) {
            archives.putIfAbsent(a.getEmployeeId(), a);
        }

        // 薪资异动：与 save() 同口径，按核算月份取已生效异动自动带入
        Map<Long, List<SalaryChange>> changesByEmp = salaryChangeService.activeByPeriod(p).stream()
                .collect(Collectors.groupingBy(SalaryChange::getEmployeeId));

        List<Map<String, Object>> rows = new ArrayList<>();
        int unconfirmed = 0;
        for (AttendanceMonth att : months) {
            SalaryArchive a = archives.get(att.getEmployeeId());
            if (a == null) continue;
            if (att.getConfirmed() == null || att.getConfirmed() != 1) unconfirmed++;
            BigDecimal base = a.getBaseSalary(), position = a.getPositionSalary();
            BigDecimal allowance = a.getAllowance(), performance = a.getPerformanceSalary();
            BigDecimal seniority = a.getSenioritySalary();
            // 异动奖励/调整（与 save() 口径一致）
            BigDecimal changeBonus = BigDecimal.ZERO, changeAdjust = BigDecimal.ZERO;
            StringBuilder changeText = new StringBuilder();
            for (SalaryChange c : changesByEmp.getOrDefault(att.getEmployeeId(), List.of())) {
                BigDecimal signed = SalaryChangeServiceImpl.signedAmount(c);
                if (SalaryChangeServiceImpl.isIncome(c)) changeBonus = changeBonus.add(signed);
                else changeAdjust = changeAdjust.add(signed);
                if (changeText.length() > 0) changeText.append("；");
                changeText.append(c.getReason()).append(" ").append(signed.toPlainString()).append("元");
            }
            int absentMin = absentMinutes(att, dailiesByEmp);
            BigDecimal fixed = nvl(base).add(nvl(position)).add(nvl(allowance))
                    .add(nvl(performance)).add(nvl(seniority));
            BigDecimal attendanceDeduct = attendanceDeduct(fixed, att.getShouldDays(), absentMin);
            BigDecimal gross = fixed.add(changeBonus).add(changeAdjust);
            // 社保/个税按本地口径预算，仅作草稿展示；落库时 save() 会重算
            var socialCfg = socialConfigService.resolve(att.getEmployeeId());
            BigDecimal social = socialConfigService.socialAmount(socialCfg);
            String socialDetail = socialConfigService.socialDetail(socialCfg);
            BigDecimal taxableGross = gross.subtract(attendanceDeduct);
            BigDecimal tax = payrollTaxService.calculate(att.getEmployeeId(), p, taxableGross, social, null);
            BigDecimal net = gross.subtract(social).subtract(tax).subtract(attendanceDeduct);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("employeeId", String.valueOf(att.getEmployeeId()));
            row.put("empNo", nvl(a.getEmpNo())); row.put("name", nvl(a.getName()));
            row.put("orgCode", firstNotBlank(att.getOrgCode(), a.getOrgCode()));
            row.put("base", base); row.put("position", position); row.put("allowance", allowance);
            row.put("performance", performance); row.put("seniority", seniority);
            row.put("bonus", changeBonus); row.put("adjustment", changeAdjust);
            row.put("changeRemark", changeText.toString());
            row.put("shouldDays", att.getShouldDays()); row.put("actualDays", att.getActualDays());
            row.put("leaveDays", att.getLeaveDays()); row.put("absentDays", att.getAbsentDays());
            row.put("absentMinutes", absentMin); row.put("lateMinutes", att.getLateMinutes());
            row.put("overtimeHours", att.getOvertimeHours());
            row.put("attendanceConfirmed", att.getConfirmed() == null ? 0 : att.getConfirmed());
            row.put("attendanceDeduct", attendanceDeduct);
            row.put("gross", gross); row.put("social", social); row.put("socialDetail", socialDetail);
            row.put("tax", tax); row.put("otherDeduct", BigDecimal.ZERO); row.put("net", net);
            row.put("bankAccount", nvl(a.getBankAccount())); row.put("bankName", nvl(a.getBankName()));
            rows.add(row);
        }
        if (rows.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "考勤对应员工均无薪资档案，请先补齐薪资档案");
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("period", p);
        vo.put("title", p + " 薪资核算");
        vo.put("items", rows);
        if (unconfirmed > 0) {
            vo.put("attendanceWarning", unconfirmed + " 人月度考勤尚未确认，请核对后再提交审批");
        }
        return vo;
    }

    @Override
    public List<String> usedPeriods() {
        return payrollMapper.selectUsedPeriods();
    }

    @Override
    public R.Page<Map<String, Object>> page(String period, String status, String keyword, int page, int size) {
        LambdaQueryWrapper<Payroll> w = new LambdaQueryWrapper<>();
        if (period != null && !period.isBlank()) w.eq(Payroll::getPeriod, period.trim());
        if (status != null && !status.isBlank()) w.eq(Payroll::getStatus, status.trim());
        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.trim();
            w.and(x -> x.like(Payroll::getNo, k).or().like(Payroll::getTitle, k));
        }
        dataScopeService.applyOrgScope(w, Payroll::getOrgCode);
        w.orderByDesc(Payroll::getCreatedAt);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<Payroll> ip =
                payrollMapper.selectPage(new Page<>(page, size), w);
        List<Map<String, Object>> rows = ip.getRecords().stream().map(p -> payrollVO(p, false)).collect(Collectors.toList());
        return R.Page.of(rows, ip.getTotal());
    }

    @Override
    public Map<String, Object> detail(Long id) {
        Payroll p = requirePayroll(id);
        dataScopeService.assertCanAccessOrg(p.getOrgCode());
        return payrollVO(p, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> save(PayrollSaveRequest req) {
        SecurityUser user = currentUser();
        assertPeriodOperable(parsePeriod(req.getPeriod()));
        Payroll p = req.getId() == null ? null : payrollMapper.selectById(req.getId());
        boolean create = p == null;
        if (!create && !S_DRAFT.equals(p.getStatus()) && !S_REJECTED.equals(p.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "当前状态不允许编辑，仅草稿或驳回可修改");
        }
        if (create) {
            p = new Payroll();
            p.setNo(nextNo(req.getPeriod()));
            p.setApplicantId(user.getAccountId());
            p.setApplicantName(user.getUsername());
            p.setStatus(S_DRAFT);
            p.setFinanceStatus("NONE");
        }
        p.setPeriod(req.getPeriod().trim());
        p.setTitle(req.getTitle() == null || req.getTitle().isBlank()
                ? req.getPeriod() + " 薪资核算" : req.getTitle().trim());
        // 部门取制单人所属员工档案的组织编码（数据权限也用它）；无档案则回退当前数据范围
        String applicantOrg = applicantOrgCode(user.getAccountId());
        p.setDept(applicantOrg == null || applicantOrg.isBlank()
                ? nvl(dataScopeService.currentScopeCode()) : applicantOrg);
        p.setOrgCode(applicantOrg == null || applicantOrg.isBlank()
                ? nvl(dataScopeService.currentScopeCode()) : applicantOrg);

        // 薪资异动：按核算月份取已生效异动，未手工填写时自动带入并汇总事由
        Map<Long, List<SalaryChange>> changesByEmp = salaryChangeService.activeByPeriod(p.getPeriod()).stream()
                .collect(Collectors.groupingBy(SalaryChange::getEmployeeId));

        BigDecimal totalGross = BigDecimal.ZERO, totalDeduct = BigDecimal.ZERO, totalNet = BigDecimal.ZERO;
        List<PayrollItem> newItems = new ArrayList<>();
        for (PayrollItemRequest ir : req.getItems()) {
            SalaryArchive archive = archiveMapper.selectOne(new LambdaQueryWrapper<SalaryArchive>()
                    .eq(SalaryArchive::getEmployeeId, ir.getEmployeeId()).last("limit 1"));
            Employee emp = employeeMapper.selectById(ir.getEmployeeId());
            PayrollItem item = (ir.getId() == null) ? new PayrollItem() : itemMapper.selectById(ir.getId());
            if (item == null) item = new PayrollItem();
            item.setEmployeeId(ir.getEmployeeId());
            item.setEmpNo(firstNotBlank(ir.getEmpNo(), archive == null ? null : archive.getEmpNo(), emp == null ? null : emp.getEmpNo()));
            item.setName(firstNotBlank(ir.getName(), archive == null ? null : archive.getName(), emp == null ? null : emp.getName()));
            item.setOrgCode(firstNotBlank(ir.getOrgCode(), archive == null ? null : archive.getOrgCode(), emp == null ? null : emp.getOrgCode()));
            BigDecimal base = nvl(ir.getBase(), archive == null ? null : archive.getBaseSalary());
            BigDecimal position = nvl(ir.getPosition(), archive == null ? null : archive.getPositionSalary());
            BigDecimal allowance = nvl(ir.getAllowance(), archive == null ? null : archive.getAllowance());
            BigDecimal performance = nvl(ir.getPerformance(), archive == null ? null : archive.getPerformanceSalary());
            BigDecimal seniority = nvl(ir.getSeniority(), archive == null ? null : archive.getSenioritySalary());
            item.setBase(base); item.setPosition(position); item.setAllowance(allowance);
            item.setPerformance(performance); item.setSeniority(seniority);
            List<SalaryChange> changes = changesByEmp.getOrDefault(ir.getEmployeeId(), List.of());
            BigDecimal changeBonus = BigDecimal.ZERO, changeAdjust = BigDecimal.ZERO;
            StringBuilder changeText = new StringBuilder();
            for (SalaryChange c : changes) {
                BigDecimal signed = SalaryChangeServiceImpl.signedAmount(c);
                if (SalaryChangeServiceImpl.isIncome(c)) {
                    changeBonus = changeBonus.add(signed);
                } else {
                    changeAdjust = changeAdjust.add(signed);
                }
                if (changeText.length() > 0) changeText.append("；");
                changeText.append(c.getReason()).append(" ").append(signed.toPlainString()).append("元");
            }
            BigDecimal bonus = nvl(ir.getBonus(), changeBonus);
            BigDecimal adjustment = nvl(ir.getAdjustment(), changeAdjust);
            String changeRemark = firstNotBlank(ir.getChangeRemark(), changeText.toString());
            item.setBonus(bonus); item.setAdjustment(adjustment); item.setChangeRemark(changeRemark);
            BigDecimal gross = ir.getGross() != null ? ir.getGross()
                    : base.add(position).add(allowance).add(performance).add(seniority).add(bonus).add(adjustment);
            // 考勤快照 + 缺勤扣款：固定工资 / 月应出勤天数 / 640分钟 × 缺勤分钟（用户口径，精确到分钟）
            item.setShouldDays(ir.getShouldDays()); item.setActualDays(ir.getActualDays());
            item.setLeaveDays(ir.getLeaveDays()); item.setAbsentDays(ir.getAbsentDays());
            item.setAbsentMinutes(ir.getAbsentMinutes()); item.setLateMinutes(ir.getLateMinutes());
            item.setOvertimeHours(ir.getOvertimeHours()); item.setAttendanceConfirmed(ir.getAttendanceConfirmed());
            BigDecimal fixed = base.add(position).add(allowance).add(performance).add(seniority);
            BigDecimal attendanceDeduct = attendanceDeduct(fixed, ir.getShouldDays(), ir.getAbsentMinutes());
            item.setAttendanceDeduct(attendanceDeduct);
            // 社保：命中员工参保城市+部门配置时，合计与分项一律按配置重算（逐项基数 × 本项费率）。
            // 前端透传值不再作为准——保证社保配置是唯一数据源、分项与合计严格勾稽；
            // 未命中配置时才保留前端填写值兜底（例如员工未设参保城市的特殊情况）。
            var socialCfg = socialConfigService.resolve(ir.getEmployeeId());
            BigDecimal social;
            String socialDetail;
            if (socialCfg != null) {
                social = socialConfigService.socialAmount(socialCfg);
                socialDetail = socialConfigService.socialDetail(socialCfg);
            } else {
                social = ir.getSocial() == null ? BigDecimal.ZERO : ir.getSocial();
                socialDetail = firstNotBlank(ir.getSocialDetail(), "");
            }
            // 个税：社保金额变更后按新社保重算，避免沿用前端基于旧社保的税额导致数据不自洽；
            // 考勤缺勤扣款属于工资薪金扣减，按扣减后收入计算累计预扣税额
            BigDecimal taxableGross = gross.subtract(attendanceDeduct);
            BigDecimal tax = payrollTaxService.calculate(ir.getEmployeeId(), p.getPeriod(), taxableGross, social, p.getId());
            BigDecimal other = nvl(ir.getOtherDeduct());
            BigDecimal deduct = social.add(tax).add(other).add(attendanceDeduct);
            // 实发：按重算后的扣款计算，保证应发-扣款-实发勾稽
            BigDecimal net = gross.subtract(deduct);
            item.setGross(gross); item.setSocial(social); item.setSocialDetail(socialDetail);
            item.setTax(tax); item.setOtherDeduct(other);
            item.setNet(net);
            item.setBankAccount(firstNotBlank(ir.getBankAccount(), archive == null ? null : archive.getBankAccount()));
            item.setBankName(firstNotBlank(ir.getBankName(), archive == null ? null : archive.getBankName()));
            item.setPaymentStatus("NONE");
            newItems.add(item);
            totalGross = totalGross.add(gross);
            totalDeduct = totalDeduct.add(deduct);
            totalNet = totalNet.add(net);
        }
        p.setHeadCount(newItems.size());
        p.setTotalGross(totalGross); p.setTotalDeduct(totalDeduct); p.setTotalNet(totalNet);

        if (create) payrollMapper.insert(p); else payrollMapper.updateById(p);

        // 明细：删除旧的，插入新的（草稿/驳回态才可编辑）
        if (!create) {
            itemMapper.delete(new LambdaQueryWrapper<PayrollItem>().eq(PayrollItem::getPayrollId, p.getId()));
        }
        for (PayrollItem item : newItems) {
            item.setPayrollId(p.getId());
            itemMapper.insert(item);
        }
        noticeSupport.created(p.getId(), p.getNo(), p.getTitle());
        return payrollVO(p, true);
    }

    @Override
    public Map<String, Object> submit(Long id) {
        Payroll p = requirePayroll(id);
        assertPeriodOperable(parsePeriod(p.getPeriod()));
        if (!S_DRAFT.equals(p.getStatus()) && !S_REJECTED.equals(p.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅草稿或驳回单据可提交审批");
        }
        List<PayrollItem> items = itemMapper.selectList(new LambdaQueryWrapper<PayrollItem>()
                .eq(PayrollItem::getPayrollId, p.getId()));
        if (items.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "薪资明细不能为空");

        // 提交时把已带入的异动锁定为 APPLIED，避免同一条异动被下一张单重复并入
        Set<Long> itemEmpIds = items.stream().map(PayrollItem::getEmployeeId).collect(Collectors.toSet());
        List<Long> changeIds = salaryChangeService.activeByPeriod(p.getPeriod()).stream()
                .filter(c -> itemEmpIds.contains(c.getEmployeeId()))
                .map(SalaryChange::getId).collect(Collectors.toList());
        salaryChangeService.markApplied(changeIds, p.getNo(), p.getId());

        String previousStatus = p.getStatus();
        approvalLauncher.inTx(() -> payrollMapper.update(null, new LambdaUpdateWrapper<Payroll>()
                .eq(Payroll::getId, id).set(Payroll::getStatus, S_APPROVING)));

        approvalLauncher.launch(() -> buildStart(p), inst -> { }, () -> compensate(id, previousStatus));
        Payroll fresh = requirePayroll(id);
        return payrollVO(fresh, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long id) {
        Payroll p = requirePayroll(id);
        assertPeriodOperable(parsePeriod(p.getPeriod()));
        if (!S_APPROVING.equals(p.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "只有审批中的单据可以撤回");
        }
        if (!isApplicantOrAdmin(p)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能撤回自己提交的单据");
        }
        Long instId = approvalLauncher.latestRunningId(BIZ_PAYROLL, String.valueOf(id));
        if (instId != null) {
            SecurityUser user = currentUser();
            ApprovalActionRequest action = new ApprovalActionRequest();
            action.setOperatorId(user.getAccountId());
            action.setOperatorName(user.getUsername());
            action.setNote("撤销薪资核算单");
            try {
                com.laimengchao.sso.settings.client.dto.R<ApprovalInstanceResponse> resp = approvalApi.withdraw(instId, action);
                if (resp == null || !resp.ok()) throw new BizException(ErrorCode.PARAM_ERROR, "撤回审批失败，请稍后重试");
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                throw new BizException(ErrorCode.PARAM_ERROR, "撤回审批失败：" + e.getMessage());
            }
        }
        payrollMapper.update(null, new LambdaUpdateWrapper<Payroll>()
                .eq(Payroll::getId, id).set(Payroll::getStatus, S_REJECTED));
        salaryChangeService.resetApplied(id);
        noticeSupport.handled(String.valueOf(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Payroll p = requirePayroll(id);
        assertPeriodOperable(parsePeriod(p.getPeriod()));
        if (!S_DRAFT.equals(p.getStatus()) && !S_REJECTED.equals(p.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅草稿或驳回单据可删除");
        }
        if (!isApplicantOrAdmin(p)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能删除自己创建的单据");
        }
        itemMapper.delete(new LambdaQueryWrapper<PayrollItem>().eq(PayrollItem::getPayrollId, id));
        payrollMapper.deleteById(id);
        salaryChangeService.resetApplied(id);
        noticeSupport.deleted(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleApprovalResult(String bizId, boolean pass, Integer result) {
        Long id = parseLongOrNull(bizId);
        if (id == null) return;
        Payroll p = payrollMapper.selectById(id);
        if (p == null || !S_APPROVING.equals(p.getStatus())) {
            log.info("发薪审批回调重复或非在途单据，忽略：id={} pass={}", id, pass);
            return;
        }
        String target = pass ? S_FINANCE : S_REJECTED;
        int updated = payrollMapper.update(null, new LambdaUpdateWrapper<Payroll>()
                .eq(Payroll::getId, id).eq(Payroll::getStatus, S_APPROVING)
                .set(Payroll::getStatus, target)
                .set(pass, Payroll::getFinanceStatus, "PENDING"));
        if (updated == 0) return;
        if (!pass) salaryChangeService.resetApplied(id);
        noticeSupport.handled(bizId);
    }

    @Override
    public void financeRetry(Long id) {
        Payroll p = requirePayroll(id);
        assertPeriodOperable(parsePeriod(p.getPeriod()));
        if (!S_FINANCE_FAILED.equals(p.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅财务失败的单据可重试");
        }
        payrollMapper.update(null, new LambdaUpdateWrapper<Payroll>()
                .eq(Payroll::getId, id)
                .set(Payroll::getStatus, S_FINANCE)
                .set(Payroll::getFinanceStatus, "PENDING")
                .set(Payroll::getFinanceRetryCount, 0)
                .set(Payroll::getFinanceError, ""));
    }

    /* ==================== 员工自助 ==================== */

    @Override
    public R.Page<Map<String, Object>> selfPage(String period, String year, String keyword, int page, int size) {
        Long employeeId = currentEmployeeId();
        if (employeeId == null) return R.Page.of(List.of(), 0);
        // 先找出包含该员工的薪资单
        LambdaQueryWrapper<PayrollItem> iw = new LambdaQueryWrapper<PayrollItem>()
                .eq(PayrollItem::getEmployeeId, employeeId).select(PayrollItem::getPayrollId);
        List<Long> payrollIds = itemMapper.selectList(iw).stream()
                .map(PayrollItem::getPayrollId).distinct().collect(Collectors.toList());
        if (payrollIds.isEmpty()) return R.Page.of(List.of(), 0);
        LambdaQueryWrapper<Payroll> w = new LambdaQueryWrapper<Payroll>()
                .in(Payroll::getId, payrollIds)
                .in(Payroll::getStatus, List.of(S_FINANCE, S_FINANCE_FAILED, S_PAID))
                .orderByDesc(Payroll::getPeriod);
        if (period != null && !period.isBlank()) w.eq(Payroll::getPeriod, period.trim());
        // 年份/关键字下推 SQL，保证分页 total 与筛选结果一致（不在前端本地切片）
        if (year != null && year.matches("\\d{4}")) {
            w.ge(Payroll::getPeriod, year + "-01").le(Payroll::getPeriod, year + "-12");
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.nested(k -> k.like(Payroll::getPeriod, kw)
                    .or().like(Payroll::getTitle, kw)
                    .or().like(Payroll::getNo, kw));
        }
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<Payroll> ip =
                payrollMapper.selectPage(new Page<>(page, size), w);
        List<Long> pageIds = ip.getRecords().stream().map(Payroll::getId).collect(Collectors.toList());
        Map<Long, PayrollItem> myItems = new LinkedHashMap<>();
        if (!pageIds.isEmpty()) {
            myItems.putAll(itemMapper.selectList(new LambdaQueryWrapper<PayrollItem>()
                    .in(PayrollItem::getPayrollId, pageIds)
                    .eq(PayrollItem::getEmployeeId, employeeId)).stream()
                    .collect(Collectors.toMap(PayrollItem::getPayrollId, x -> x, (a, b) -> a)));
        }
        List<Map<String, Object>> rows = ip.getRecords().stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(p.getId()));
            m.put("period", p.getPeriod());
            m.put("title", p.getTitle());
            m.put("no", p.getNo());
            m.put("paidAt", p.getFinanceProcessedAt() == null ? null : p.getFinanceProcessedAt().toString());
            PayrollItem myItem = myItems.get(p.getId());
            m.put("confirmStatus", myItem == null ? "PENDING" : nvl(myItem.getConfirmStatus(), "PENDING"));
            m.put("confirmedAt", myItem == null || myItem.getConfirmedAt() == null
                    ? null : myItem.getConfirmedAt().toString());
            return m;
        }).collect(Collectors.toList());
        return R.Page.of(rows, ip.getTotal());
    }

    @Override
    public List<String> selfYears() {
        Long employeeId = currentEmployeeId();
        if (employeeId == null) return List.of();
        LambdaQueryWrapper<PayrollItem> iw = new LambdaQueryWrapper<PayrollItem>()
                .eq(PayrollItem::getEmployeeId, employeeId).select(PayrollItem::getPayrollId);
        List<Long> payrollIds = itemMapper.selectList(iw).stream()
                .map(PayrollItem::getPayrollId).distinct().collect(Collectors.toList());
        if (payrollIds.isEmpty()) return List.of();
        return payrollMapper.selectList(new LambdaQueryWrapper<Payroll>()
                        .in(Payroll::getId, payrollIds)
                        .in(Payroll::getStatus, List.of(S_FINANCE, S_FINANCE_FAILED, S_PAID))
                        .select(Payroll::getPeriod))
                .stream().map(Payroll::getPeriod)
                .filter(p -> p != null && p.length() >= 4)
                .map(p -> p.substring(0, 4))
                .distinct().sorted(Comparator.reverseOrder())
                .collect(Collectors.toList());
    }

    @Override
    public Map<String, Object> selfDetail(Long id) {
        Long employeeId = currentEmployeeId();
        if (employeeId == null) throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定员工档案");
        Payroll p = requirePayroll(id);
        // 审批通过后（财务处理中/失败/已发放）员工即可查看并确认，避免 11 号待办点开无权查看
        if (!S_FINANCE.equals(p.getStatus()) && !S_FINANCE_FAILED.equals(p.getStatus())
                && !S_PAID.equals(p.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅审批通过的薪资可查看");
        }
        PayrollItem item = itemMapper.selectOne(new LambdaQueryWrapper<PayrollItem>()
                .eq(PayrollItem::getPayrollId, id).eq(PayrollItem::getEmployeeId, employeeId).last("limit 1"));
        if (item == null) throw new BizException(ErrorCode.FORBIDDEN, "无权查看该薪资明细");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(p.getId()));
        m.put("period", p.getPeriod());
        m.put("no", p.getNo());
        m.put("base", item.getBase()); m.put("position", item.getPosition());
        m.put("allowance", item.getAllowance()); m.put("performance", item.getPerformance());
        m.put("seniority", item.getSeniority());
        m.put("bonus", item.getBonus()); m.put("adjustment", item.getAdjustment());
        m.put("changeRemark", item.getChangeRemark());
        m.put("gross", item.getGross());
        m.put("social", item.getSocial()); m.put("socialDetail", item.getSocialDetail());
        m.put("tax", item.getTax());
        m.put("otherDeduct", item.getOtherDeduct());
        m.put("attendanceDeduct", item.getAttendanceDeduct());
        m.put("shouldDays", item.getShouldDays()); m.put("actualDays", item.getActualDays());
        m.put("absentDays", item.getAbsentDays()); m.put("absentMinutes", item.getAbsentMinutes());
        m.put("net", item.getNet());
        m.put("paidAt", p.getFinanceProcessedAt() == null ? null : p.getFinanceProcessedAt().toString());
        m.put("confirmStatus", nvl(item.getConfirmStatus(), "PENDING"));
        m.put("confirmedAt", item.getConfirmedAt() == null ? null : item.getConfirmedAt().toString());
        m.put("confirmRemark", item.getConfirmRemark());
        return m;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> selfConfirm(Long id, String remark) {
        Long employeeId = currentEmployeeId();
        if (employeeId == null) throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定员工档案");
        Payroll p = requirePayroll(id);
        PayrollItem item = itemMapper.selectOne(new LambdaQueryWrapper<PayrollItem>()
                .eq(PayrollItem::getPayrollId, id).eq(PayrollItem::getEmployeeId, employeeId).last("limit 1"));
        if (item == null) throw new BizException(ErrorCode.FORBIDDEN, "无权确认该薪资明细");
        if (!"PENDING".equals(nvl(item.getConfirmStatus(), "PENDING"))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "该薪资已确认，无需重复确认");
        }
        item.setConfirmStatus("CONFIRMED");
        item.setConfirmedAt(java.time.LocalDateTime.now());
        item.setConfirmRemark(nvl(remark));
        itemMapper.updateById(item);
        noticeSupport.confirmHandled(employeeId + "|" + p.getPeriod());
        return selfDetail(id);
    }

    @Override
    public Long findIdByNo(String no) {
        if (no == null || no.isBlank()) return null;
        Payroll p = payrollMapper.selectOne(new LambdaQueryWrapper<Payroll>().eq(Payroll::getNo, no.trim()).last("limit 1"));
        return p == null ? null : p.getId();
    }

    /* ==================== 内部工具 ==================== */

    private ApprovalStartRequest buildStart(Payroll p) {
        ApprovalStartRequest dto = new ApprovalStartRequest();
        dto.setBizType(BIZ_PAYROLL);
        dto.setBizId(String.valueOf(p.getId()));
        dto.setBizNo(p.getNo());
        dto.setSubjectId(String.valueOf(p.getId()));
        dto.setBizIdKind("DOC");
        dto.setTitle("薪资核算审批 · " + p.getPeriod() + " · " + p.getApplicantName());
        dto.setApplicantId(p.getApplicantId());
        dto.setApplicantName(p.getApplicantName());
        dto.setApplicantOrgId(null);
        dto.setCallbackUrl(selfBaseUrl + CALLBACK_PATH);
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("payrollId", String.valueOf(p.getId()));
        form.put("no", p.getNo());
        form.put("period", p.getPeriod());
        // 审批单字段与业务单据对齐：标题
        form.put("title", nvl(p.getTitle()));
        form.put("dept", nvl(p.getDept()));
        form.put("headCount", p.getHeadCount());
        form.put("totalGross", p.getTotalGross());
        form.put("totalDeduct", p.getTotalDeduct());
        form.put("totalNet", p.getTotalNet());
        form.put("submitter", nvl(p.getApplicantName()));
        dto.setFormData(form);
        return dto;
    }

    private void compensate(Long id, String previousStatus) {
        payrollMapper.update(null, new LambdaUpdateWrapper<Payroll>()
                .eq(Payroll::getId, id).eq(Payroll::getStatus, S_APPROVING)
                .set(Payroll::getStatus, previousStatus));
    }

    private Map<String, Object> payrollVO(Payroll p, boolean withItems) {
        SecurityUser user = currentUserQuiet();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(p.getId()));
        m.put("no", p.getNo());
        m.put("period", p.getPeriod());
        m.put("title", p.getTitle());
        m.put("headCount", p.getHeadCount());
        m.put("totalGross", p.getTotalGross());
        m.put("totalDeduct", p.getTotalDeduct());
        m.put("totalNet", p.getTotalNet());
        m.put("applicantId", p.getApplicantId() == null ? null : String.valueOf(p.getApplicantId()));
        m.put("applicantName", p.getApplicantName());
        m.put("dept", p.getDept());
        m.put("orgCode", p.getOrgCode());
        m.put("status", p.getStatus());
        m.put("financeStatus", p.getFinanceStatus());
        m.put("financeError", p.getFinanceError());
        m.put("financeRetryCount", p.getFinanceRetryCount());
        m.put("financeProcessedAt", p.getFinanceProcessedAt() == null ? null : p.getFinanceProcessedAt().toString());
        // 实例号已退役：本地字段只作历史兼容；统一按 (bizType, bizId) 反查审批中心。
        // 不限状态：已发放/已驳回的单据实例已是终态，但「查看审批」仍需可点；
        // 只查在途会导致本地实例号为空的历史单（如走完闭环的新单）看不到审批详情。
        String instanceId = p.getApprovalInstanceId();
        if (instanceId == null || instanceId.isBlank()) {
            Long latestId = approvalLauncher.latestAnyId(BIZ_PAYROLL, String.valueOf(p.getId()));
            if (latestId != null) instanceId = String.valueOf(latestId);
        }
        m.put("approvalInstanceId", instanceId);
        boolean applicant = user != null && p.getApplicantId() != null && p.getApplicantId().equals(user.getAccountId());
        boolean admin = user != null && (user.isSuperAdmin()
                || user.getPermissions().contains("payroll:delete"));
        m.put("canWithdraw", S_APPROVING.equals(p.getStatus()) && applicant);
        m.put("canDelete", (S_DRAFT.equals(p.getStatus()) || S_REJECTED.equals(p.getStatus())) && (applicant || admin));
        m.put("canSubmit", (S_DRAFT.equals(p.getStatus()) || S_REJECTED.equals(p.getStatus())) && applicant);
        m.put("canApprovalDetail", instanceId != null && !instanceId.isBlank());
        m.put("payableNo", p.getPayableNo());
        m.put("paymentNo", p.getPaymentNo());
        m.put("voucherNo", p.getVoucherNo());
        m.put("voucherSsNo", p.getVoucherSsNo());
        if (withItems) {
            List<PayrollItem> items = itemMapper.selectList(new LambdaQueryWrapper<PayrollItem>()
                    .eq(PayrollItem::getPayrollId, p.getId()).orderByAsc(PayrollItem::getEmpNo));
            List<Map<String, Object>> itemVOs = items.stream().map(it -> {
                Map<String, Object> im = new LinkedHashMap<>();
                im.put("id", String.valueOf(it.getId()));
                im.put("employeeId", String.valueOf(it.getEmployeeId()));
                im.put("empNo", it.getEmpNo()); im.put("name", it.getName());
                im.put("orgCode", it.getOrgCode());
                im.put("base", it.getBase()); im.put("position", it.getPosition());
                im.put("allowance", it.getAllowance()); im.put("performance", it.getPerformance());
                im.put("seniority", it.getSeniority());
                im.put("bonus", it.getBonus()); im.put("adjustment", it.getAdjustment());
                im.put("changeRemark", it.getChangeRemark());
                im.put("gross", it.getGross());
                im.put("social", it.getSocial()); im.put("socialDetail", it.getSocialDetail());
                im.put("tax", it.getTax());
                im.put("otherDeduct", it.getOtherDeduct());
                im.put("attendanceDeduct", it.getAttendanceDeduct());
                im.put("shouldDays", it.getShouldDays()); im.put("actualDays", it.getActualDays());
                im.put("leaveDays", it.getLeaveDays()); im.put("absentDays", it.getAbsentDays());
                im.put("absentMinutes", it.getAbsentMinutes()); im.put("lateMinutes", it.getLateMinutes());
                im.put("overtimeHours", it.getOvertimeHours()); im.put("attendanceConfirmed", it.getAttendanceConfirmed());
                im.put("net", it.getNet());
                im.put("bankAccount", it.getBankAccount()); im.put("bankName", it.getBankName());
                im.put("paymentStatus", it.getPaymentStatus());
                im.put("confirmStatus", nvl(it.getConfirmStatus(), "PENDING"));
                im.put("confirmedAt", it.getConfirmedAt() == null ? null : it.getConfirmedAt().toString());
                return im;
            }).collect(Collectors.toList());
            m.put("items", itemVOs);
        }
        return m;
    }

    private Map<String, Object> archiveVO(SalaryArchive a) {
        return archiveVO(a, null);
    }

    private Map<String, Object> archiveVO(SalaryArchive a, Employee emp) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(a.getId()));
        m.put("employeeId", String.valueOf(a.getEmployeeId()));
        m.put("empNo", a.getEmpNo()); m.put("name", a.getName()); m.put("orgCode", a.getOrgCode());
        m.put("baseSalary", a.getBaseSalary()); m.put("positionSalary", a.getPositionSalary());
        m.put("allowance", a.getAllowance()); m.put("performanceSalary", a.getPerformanceSalary());
        m.put("senioritySalary", a.getSenioritySalary());
        m.put("bankAccount", a.getBankAccount()); m.put("bankName", a.getBankName());
        m.put("bankBranch", a.getBankBranch());
        m.put("effectiveFrom", a.getEffectiveFrom() == null ? null : a.getEffectiveFrom().toString());
        m.put("status", a.getStatus());
        m.put("employmentStatus", employmentStatus(emp));
        m.put("statusText", employmentText(emp));
        m.put("resignDate", emp == null || emp.getResignDate() == null ? null : emp.getResignDate().toString());
        // 审批状态与可操作性：已生效档案锁定编辑，变更与新审批走两级流程
        String st = nvl(a.getApprovalStatus(), A_DRAFT);
        m.put("approvalStatus", st);
        m.put("approvalStatusText", archiveStatusText(st));
        m.put("applicantName", nvl(a.getApplicantName()));
        m.put("changeRemark", nvl(a.getChangeRemark()));
        m.put("hasPending", hasPending(a));
        boolean applicant = isArchiveApplicantOrAdmin(a);
        boolean pending = hasPending(a);
        // 带待生效快照的驳回档案是「变更被驳回」，继续走 changeArchive；无快照的草稿/驳回才直接编辑
        m.put("canEdit", (A_DRAFT.equals(st) || A_REJECTED.equals(st)) && !pending);
        m.put("canChange", A_EFFECTIVE.equals(st) || (A_REJECTED.equals(st) && pending));
        m.put("canSubmit", (A_DRAFT.equals(st) || A_REJECTED.equals(st)) && applicant);
        m.put("canWithdraw", A_APPROVING.equals(st) && applicant);
        return m;
    }

    private static String archiveStatusText(String st) {
        if (A_APPROVING.equals(st)) return "审批中";
        if (A_EFFECTIVE.equals(st)) return "已生效";
        if (A_REJECTED.equals(st)) return "已驳回";
        return "草稿";
    }

    private static String employmentStatus(Employee emp) {
        return emp != null && emp.getStatus() != null && emp.getStatus() == EmployeeStatus.LEFT.getCode()
                ? "LEFT" : "ACTIVE";
    }

    private static String employmentText(Employee emp) {
        return "LEFT".equals(employmentStatus(emp)) ? "已离职" : "在职";
    }

    private Map<Long, Employee> employeeMap(List<Long> ids) {
        List<Long> distinct = ids.stream().filter(java.util.Objects::nonNull).distinct().collect(Collectors.toList());
        if (distinct.isEmpty()) return Map.of();
        Map<Long, Employee> map = new LinkedHashMap<>();
        for (Employee e : employeeMapper.selectBatchIds(distinct)) {
            map.put(e.getId(), e);
        }
        return map;
    }

    private void applyArchiveBankSnapshot(SalaryArchive archive, Long employeeId) {
        EmployeeBank bank = bankMapper.selectOne(new LambdaQueryWrapper<EmployeeBank>()
                .eq(EmployeeBank::getEmployeeId, employeeId)
                .eq(EmployeeBank::getIsPrimary, 1)
                .orderByDesc(EmployeeBank::getUpdatedAt).last("limit 1"));
        if (bank == null) return;
        archive.setBankAccount(nvl(bank.getAccountNo()));
        archive.setBankName(nvl(bank.getBank()));
        archive.setBankBranch(nvl(bank.getBranch()));
    }

    private Payroll requirePayroll(Long id) {
        Payroll p = payrollMapper.selectById(id);
        if (p == null) throw new BizException(ErrorCode.NOT_FOUND, "薪资核算单不存在");
        return p;
    }

    private boolean isApplicantOrAdmin(Payroll p) {
        SecurityUser user = currentUserQuiet();
        if (user == null) return false;
        return user.isSuperAdmin() || (p.getApplicantId() != null && p.getApplicantId().equals(user.getAccountId()));
    }

    private boolean isArchiveApplicantOrAdmin(SalaryArchive a) {
        SecurityUser user = currentUserQuiet();
        if (user == null) return false;
        return user.isSuperAdmin() || (a.getApplicantId() != null && a.getApplicantId().equals(user.getAccountId()));
    }

    private Long currentUserId() {
        SecurityUser user = currentUserQuiet();
        return user == null ? null : user.getAccountId();
    }

    private String currentUserName() {
        SecurityUser user = currentUserQuiet();
        return user == null ? "" : user.getUsername();
    }

    private boolean hasPending(SalaryArchive a) {
        return a.getPendingJson() != null && !a.getPendingJson().isBlank();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> pendingMap(SalaryArchive a) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readValue(a.getPendingJson(), Map.class);
        } catch (Exception e) {
            log.warn("解析薪资档案变更快照失败 id={}：{}", a.getId(), e.getMessage());
            return Map.of();
        }
    }

    private static BigDecimal pendingDecimal(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v instanceof BigDecimal) return (BigDecimal) v;
        if (v instanceof Number) return BigDecimal.valueOf(((Number) v).doubleValue());
        return BigDecimal.ZERO;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private Long currentEmployeeId() {
        SecurityUser user = currentUserQuiet();
        if (user == null) return null;
        Employee emp = employeeMapper.selectOne(new LambdaQueryWrapper<Employee>()
                .eq(Employee::getAccountId, user.getAccountId()).last("limit 1"));
        return emp == null ? null : emp.getId();
    }

    private SecurityUser currentUser() {
        return SecurityUtils.currentUser().orElseThrow(() ->
                new BizException(ErrorCode.UNAUTHORIZED, "未登录"));
    }

    private SecurityUser currentUserQuiet() {
        return SecurityUtils.currentUser().orElse(null);
    }

    /** 核算月份必须是 yyyy-MM，且只允许在次月 10 号及之后操作上月核算单 */
    private YearMonth parsePeriod(String period) {
        if (period == null || !period.trim().matches("\\d{4}-\\d{2}")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "核算月份格式应为 yyyy-MM");
        }
        try {
            return YearMonth.parse(period.trim());
        } catch (Exception e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "核算月份格式应为 yyyy-MM");
        }
    }

    private void assertPeriodOperable(YearMonth period) {
        LocalDate open = period.plusMonths(1).atDay(10);
        if (LocalDate.now().isBefore(open)) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "仅支持次月 10 号及之后生成/操作上个月的薪资核算单，最早可操作日期为 " + open);
        }
    }

    private Map<Long, List<AttendanceDaily>> attendanceDailies(YearMonth ym) {
        List<AttendanceDaily> rows = attendanceDailyMapper.selectList(new LambdaQueryWrapper<AttendanceDaily>()
                .ge(AttendanceDaily::getWorkDate, ym.atDay(1))
                .le(AttendanceDaily::getWorkDate, ym.atEndOfMonth()));
        return rows.stream().collect(Collectors.groupingBy(AttendanceDaily::getEmployeeId));
    }

    private int absentMinutes(AttendanceMonth month, Map<Long, List<AttendanceDaily>> dailiesByEmp) {
        int exact = dailiesByEmp.getOrDefault(month.getEmployeeId(), List.of()).stream()
                .mapToInt(d -> d.getAbsentMinutes() == null ? 0 : d.getAbsentMinutes()).sum();
        if (exact > 0) return exact;
        return month.getAbsentHours() == null ? 0 : month.getAbsentHours()
                .multiply(BigDecimal.valueOf(60)).setScale(0, RoundingMode.HALF_UP).intValue();
    }

    /** 用户口径：固定工资 / 月应出勤天数 / 640 分钟 × 缺勤分钟。缺少应出勤天数时不扣款。 */
    private BigDecimal attendanceDeduct(BigDecimal fixed, BigDecimal shouldDays, Integer absentMinutes) {
        if (fixed == null || shouldDays == null || shouldDays.compareTo(BigDecimal.ZERO) <= 0
                || absentMinutes == null || absentMinutes <= 0) {
            return BigDecimal.ZERO;
        }
        return fixed.divide(shouldDays, 10, RoundingMode.HALF_UP)
                .divide(MINUTES_PER_WORKDAY, 10, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(absentMinutes))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private String nextNo(String period) {
        String p = period == null ? LocalDate.now().toString().substring(0, 7).replace("-", "") : period.replace("-", "");
        // 自主生成序号（毫秒低位 + 随机），不依赖配置中心单号规则，确保开箱即用
        long n = Math.abs(System.nanoTime());
        String tail = String.format("%04d", (int) (n % 10000));
        return "PAY-" + p + "-" + tail;
    }

    private String applicantOrgCode(Long accountId) {
        if (accountId == null) return null;
        Employee emp = employeeMapper.selectOne(new LambdaQueryWrapper<Employee>()
                .eq(Employee::getAccountId, accountId).last("limit 1"));
        return emp == null ? null : emp.getOrgCode();
    }

    private static BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal nvl(BigDecimal v, BigDecimal fallback) {
        return v != null ? v : (fallback == null ? BigDecimal.ZERO : fallback);
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private static String nvl(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }

    private static String firstNotBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v;
        return "";
    }

    private static Long parseLongOrNull(String s) {
        try { return s == null || s.isBlank() ? null : Long.valueOf(s.trim()); }
        catch (NumberFormatException e) { return null; }
    }
}
