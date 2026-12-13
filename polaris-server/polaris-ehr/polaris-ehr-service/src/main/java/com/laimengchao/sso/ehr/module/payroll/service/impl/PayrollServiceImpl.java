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
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollItemMapper;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollMapper;
import com.laimengchao.sso.ehr.module.payroll.mapper.SalaryArchiveMapper;
import com.laimengchao.sso.ehr.module.payroll.service.PayrollService;
import com.laimengchao.sso.ehr.module.payroll.support.PayrollNoticeSupport;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 发薪业务实现：薪资档案 + 薪资核算单 + 审批 + 员工自助。财务联动见 PayrollFinanceService。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayrollServiceImpl implements PayrollService {

    public static final String BIZ_PAYROLL = "ehr.payroll.approve";
    private static final String CALLBACK_PATH = "/internal/ehr/approval-callback";
    private static final String CALLBACK_URL = "ehr.payroll.approve";

    private static final String S_DRAFT = "DRAFT";
    private static final String S_APPROVING = "APPROVING";
    private static final String S_REJECTED = "REJECTED";
    private static final String S_FINANCE = "FINANCE_PROCESSING";
    private static final String S_FINANCE_FAILED = "FINANCE_FAILED";
    private static final String S_PAID = "PAID";

    private final PayrollMapper payrollMapper;
    private final PayrollItemMapper itemMapper;
    private final SalaryArchiveMapper archiveMapper;
    private final EmployeeMapper employeeMapper;
    private final EmployeeBankMapper bankMapper;
    private final ApprovalLauncher approvalLauncher;
    private final ApprovalApi approvalApi;
    private final DataScopeService dataScopeService;
    private final PayrollNoticeSupport noticeSupport;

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
        List<Map<String, Object>> rows = ip.getRecords().stream().map(this::archiveVO).collect(Collectors.toList());
        return R.Page.of(rows, ip.getTotal());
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
                throw new BizException(ErrorCode.PARAM_ERROR, "该员工已有薪资档案，请编辑");
            }
            a = new SalaryArchive();
            a.setEmployeeId(req.getEmployeeId());
        }
        a.setEmpNo(emp.getEmpNo());
        a.setName(emp.getName());
        a.setOrgCode(emp.getOrgCode());
        a.setBaseSalary(nvl(req.getBaseSalary()));
        a.setPositionSalary(nvl(req.getPositionSalary()));
        a.setAllowance(nvl(req.getAllowance()));
        a.setPerformanceSalary(nvl(req.getPerformanceSalary()));
        a.setSenioritySalary(nvl(req.getSenioritySalary()));
        // 工资卡快照：优先手工录入，否则从 ehr_emp_bank 主卡带入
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
        a.setStatus(req.getStatus() == null || req.getStatus().isBlank() ? "ACTIVE" : req.getStatus());
        if (create) archiveMapper.insert(a); else archiveMapper.updateById(a);
        return archiveVO(a);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteArchive(Long id) {
        SalaryArchive a = archiveMapper.selectById(id);
        if (a == null) throw new BizException(ErrorCode.NOT_FOUND, "薪资档案不存在");
        archiveMapper.deleteById(id);
    }

    @Override
    public List<Map<String, Object>> listArchives() {
        LambdaQueryWrapper<SalaryArchive> w = new LambdaQueryWrapper<SalaryArchive>()
                .eq(SalaryArchive::getStatus, "ACTIVE").orderByAsc(SalaryArchive::getEmpNo);
        return archiveMapper.selectList(w).stream().map(a -> {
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
            return m;
        }).collect(Collectors.toList());
    }

    /* ==================== 薪资核算单 ==================== */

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
            BigDecimal gross = ir.getGross() != null ? ir.getGross()
                    : base.add(position).add(allowance).add(performance).add(seniority);
            BigDecimal social = nvl(ir.getSocial());
            BigDecimal tax = nvl(ir.getTax());
            BigDecimal other = nvl(ir.getOtherDeduct());
            BigDecimal deduct = social.add(tax).add(other);
            BigDecimal net = ir.getNet() != null ? ir.getNet() : gross.subtract(deduct);
            item.setGross(gross); item.setSocial(social); item.setTax(tax); item.setOtherDeduct(other);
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
        if (!S_DRAFT.equals(p.getStatus()) && !S_REJECTED.equals(p.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅草稿或驳回单据可提交审批");
        }
        List<PayrollItem> items = itemMapper.selectList(new LambdaQueryWrapper<PayrollItem>()
                .eq(PayrollItem::getPayrollId, p.getId()));
        if (items.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "薪资明细不能为空");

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
        noticeSupport.handled(String.valueOf(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Payroll p = requirePayroll(id);
        if (!S_DRAFT.equals(p.getStatus()) && !S_REJECTED.equals(p.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅草稿或驳回单据可删除");
        }
        if (!isApplicantOrAdmin(p)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能删除自己创建的单据");
        }
        itemMapper.delete(new LambdaQueryWrapper<PayrollItem>().eq(PayrollItem::getPayrollId, id));
        payrollMapper.deleteById(id);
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
        noticeSupport.handled(bizId);
    }

    @Override
    public void financeRetry(Long id) {
        Payroll p = requirePayroll(id);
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
    public R.Page<Map<String, Object>> selfPage(String period, int page, int size) {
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
                .eq(Payroll::getStatus, S_PAID)
                .orderByDesc(Payroll::getPeriod);
        if (period != null && !period.isBlank()) w.eq(Payroll::getPeriod, period.trim());
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<Payroll> ip =
                payrollMapper.selectPage(new Page<>(page, size), w);
        List<Map<String, Object>> rows = ip.getRecords().stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(p.getId()));
            m.put("period", p.getPeriod());
            m.put("title", p.getTitle());
            m.put("no", p.getNo());
            m.put("paidAt", p.getFinanceProcessedAt() == null ? null : p.getFinanceProcessedAt().toString());
            return m;
        }).collect(Collectors.toList());
        return R.Page.of(rows, ip.getTotal());
    }

    @Override
    public Map<String, Object> selfDetail(Long id) {
        Long employeeId = currentEmployeeId();
        if (employeeId == null) throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定员工档案");
        Payroll p = requirePayroll(id);
        if (!S_PAID.equals(p.getStatus())) throw new BizException(ErrorCode.FORBIDDEN, "仅已发放的薪资可查看");
        PayrollItem item = itemMapper.selectOne(new LambdaQueryWrapper<PayrollItem>()
                .eq(PayrollItem::getPayrollId, id).eq(PayrollItem::getEmployeeId, employeeId).last("limit 1"));
        if (item == null) throw new BizException(ErrorCode.FORBIDDEN, "无权查看该薪资明细");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(p.getId()));
        m.put("period", p.getPeriod());
        m.put("no", p.getNo());
        m.put("base", item.getBase()); m.put("position", item.getPosition());
        m.put("allowance", item.getAllowance()); m.put("performance", item.getPerformance());
        m.put("seniority", item.getSeniority()); m.put("gross", item.getGross());
        m.put("social", item.getSocial()); m.put("tax", item.getTax());
        m.put("otherDeduct", item.getOtherDeduct()); m.put("net", item.getNet());
        m.put("paidAt", p.getFinanceProcessedAt() == null ? null : p.getFinanceProcessedAt().toString());
        return m;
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
        m.put("approvalInstanceId", p.getApprovalInstanceId());
        boolean applicant = user != null && p.getApplicantId() != null && p.getApplicantId().equals(user.getAccountId());
        boolean admin = user != null && (user.isSuperAdmin()
                || user.getPermissions().contains("payroll:delete"));
        m.put("canWithdraw", S_APPROVING.equals(p.getStatus()) && applicant);
        m.put("canDelete", (S_DRAFT.equals(p.getStatus()) || S_REJECTED.equals(p.getStatus())) && (applicant || admin));
        m.put("canSubmit", (S_DRAFT.equals(p.getStatus()) || S_REJECTED.equals(p.getStatus())) && applicant);
        m.put("canApprovalDetail", p.getApprovalInstanceId() != null && !p.getApprovalInstanceId().isBlank());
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
                im.put("seniority", it.getSeniority()); im.put("gross", it.getGross());
                im.put("social", it.getSocial()); im.put("tax", it.getTax());
                im.put("otherDeduct", it.getOtherDeduct()); im.put("net", it.getNet());
                im.put("bankAccount", it.getBankAccount()); im.put("bankName", it.getBankName());
                im.put("paymentStatus", it.getPaymentStatus());
                return im;
            }).collect(Collectors.toList());
            m.put("items", itemVOs);
        }
        return m;
    }

    private Map<String, Object> archiveVO(SalaryArchive a) {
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
        return m;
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

    private static String firstNotBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v;
        return "";
    }

    private static Long parseLongOrNull(String s) {
        try { return s == null || s.isBlank() ? null : Long.valueOf(s.trim()); }
        catch (NumberFormatException e) { return null; }
    }
}
