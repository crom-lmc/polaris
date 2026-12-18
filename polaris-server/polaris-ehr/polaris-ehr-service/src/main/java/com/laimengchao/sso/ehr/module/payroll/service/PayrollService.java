package com.laimengchao.sso.ehr.module.payroll.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.ehr.module.employee.dto.ApprovalCallbackRequest;
import com.laimengchao.sso.ehr.module.payroll.dto.PayrollSaveRequest;
import com.laimengchao.sso.ehr.module.payroll.dto.SalaryArchiveRequest;
import com.laimengchao.sso.ehr.module.payroll.entity.Payroll;

import java.util.List;
import java.util.Map;

/** 发薪业务：薪资档案、薪资核算单、审批、员工自助。 */
public interface PayrollService {

    /* ---------- 薪资档案 ---------- */
    R.Page<Map<String, Object>> pageArchives(String keyword, int page, int size);
    /** 保存档案草稿：新建/驳回可改；已生效(EFFECTIVE)档案禁止直接编辑，须走发起变更 */
    Map<String, Object> saveArchive(SalaryArchiveRequest req);
    /** 发起变更：把五项薪资/工资卡/生效日期写入待生效快照，状态回 DRAFT 并走审批，通过后覆盖原档案 */
    Map<String, Object> changeArchive(Long id, SalaryArchiveRequest req);
    /** 薪资档案不可删除：保留方法以给出明确业务错误 */
    void deleteArchive(Long id);
    /** 按员工列出可选档案（核算单带入用，仅 EFFECTIVE） */
    List<Map<String, Object>> listArchives();
    /** 按员工查薪资档案：入职表单/人员编辑回填用，未录入返回 null */
    Map<String, Object> archiveByEmployee(Long employeeId);
    /** 查看薪资档案五项收入明文：数据范围 + 敏感权限双校验，必留 PLAIN 审计 */
    Map<String, Object> sensitiveArchive(Long id);
    /** 从员工银行卡档案取工资卡（主卡）带出到薪资档案表单 */
    Map<String, Object> employeeBankForArchive(Long employeeId);
    /** 提交薪资档案审批（新建或变更），两级：档案人部门主管 → 人力资源中心负责人 */
    Map<String, Object> submitArchive(Long id);
    /** 撤回薪资档案审批：仅制单人/管理员，在途单据 */
    void withdrawArchive(Long id);
    /** 反查薪资档案审批实例号（不限状态），供前端「查看审批」 */
    String archiveApprovalInstance(Long id);
    /** 薪资档案终审回调：通过→EFFECTIVE（变更则覆盖生效值），驳回/撤回→REJECTED */
    void handleArchiveApprovalResult(String bizId, boolean pass, Integer result);

    /* ---------- 薪资核算单 ---------- */
    /** 按考勤月份预填核算明细草稿（只读、不落库）：五项固定工资+考勤快照+缺勤扣款；新建核算单时调用 */
    Map<String, Object> attendanceDraft(String period);
    /** 已有薪资核算单的月份，供薪资异动月份选择器禁用 */
    List<String> usedPeriods();
    R.Page<Map<String, Object>> page(String period, String status, String keyword, int page, int size);
    Map<String, Object> detail(Long id);
    Map<String, Object> save(PayrollSaveRequest req);
    Map<String, Object> submit(Long id);
    void withdraw(Long id);
    void delete(Long id);
    /** 终审回调：pass=true 推财务，否则驳回 */
    void handleApprovalResult(String bizId, boolean pass, Integer result);
    /** 财务失败重试 */
    void financeRetry(Long id);

    /* ---------- 员工自助：仅本人 ---------- */
    /** 员工自助工资条分页：year 按期间年份过滤，keyword 模糊匹配期间/标题/单号。 */
    R.Page<Map<String, Object>> selfPage(String period, String year, String keyword, int page, int size);
    /** 员工可见工资条的年份列表（倒序），供 App 年份选择器使用。 */
    List<String> selfYears();
    Map<String, Object> selfDetail(Long id);
    /** 员工确认本人薪资明细；确认后关闭对应待办 */
    Map<String, Object> selfConfirm(Long id, String remark);

    /** 审批详情深链定位用：按单号查 ID */
    Long findIdByNo(String no);
}
