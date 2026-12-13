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
    Map<String, Object> saveArchive(SalaryArchiveRequest req);
    void deleteArchive(Long id);
    /** 按员工列出可选档案（核算单带入用） */
    List<Map<String, Object>> listArchives();

    /* ---------- 薪资核算单 ---------- */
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
    R.Page<Map<String, Object>> selfPage(String period, int page, int size);
    Map<String, Object> selfDetail(Long id);

    /** 审批详情深链定位用：按单号查 ID */
    Long findIdByNo(String no);
}
