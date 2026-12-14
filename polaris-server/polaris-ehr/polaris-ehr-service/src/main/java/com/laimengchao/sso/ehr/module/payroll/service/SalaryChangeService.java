package com.laimengchao.sso.ehr.module.payroll.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.ehr.module.employee.dto.ApprovalCallbackRequest;
import com.laimengchao.sso.ehr.module.payroll.dto.SalaryChangeRequest;
import com.laimengchao.sso.ehr.module.payroll.entity.SalaryChange;

import java.util.List;
import java.util.Map;

/**
 * 薪资异动：奖金、奖项、上月多发/少发调整等。
 * <p>
 * 审批链：异动人主管 → 人力资源中心 → 财务中心。审批通过后为 ACTIVE（可并入薪资单），
 * 并入后为 APPLIED；草稿 DRAFT 可编辑/删除，审批中 APPROVING 只能撤回，驳回 REJECTED 可修改后重提。
 */
public interface SalaryChangeService {

    R.Page<Map<String, Object>> page(String period, String status, String keyword, int page, int size);

    Map<String, Object> save(SalaryChangeRequest req);

    /** 提交审批：DRAFT / REJECTED → APPROVING */
    Map<String, Object> submit(Long id);

    /** 撤回审批：APPROVING → REJECTED */
    void withdraw(Long id);

    /** 审批终审回调：通过 → ACTIVE，驳回/撤回/终止 → REJECTED */
    void handleApprovalResult(String bizId, boolean pass, Integer result);

    /** 反查审批实例号（不限状态），供「查看审批」按需打开抽屉，避免列表 N+1 */
    String approvalInstanceId(Long id);

    /** 作废：审批通过但未并入的异动不再参与后续核算 */
    void voidChange(Long id);

    void delete(Long id);

    /** 可供核算单带入的异动（ACTIVE，按期间） */
    List<Map<String, Object>> listActive(String period);

    /** 内部：按期间取全部已审批生效异动，供薪资核算单并入 */
    List<SalaryChange> activeByPeriod(String period);

    /** 内部：并入核算单后回写状态与关联单号 */
    void markApplied(List<Long> ids, String payrollNo, Long payrollId);

    /** 内部：单据驳回/删除时把已并入的异动恢复为 ACTIVE，允许重新并入 */
    void resetApplied(Long payrollId);

    /** 兼容审批中心通用回调入参（保留重载，便于回调侧只传一个 DTO） */
    default void handleApprovalResult(ApprovalCallbackRequest req) {
        handleApprovalResult(req.getBizId(),
                Boolean.TRUE.equals(req.getApproved()) || Integer.valueOf(1).equals(req.getResult()),
                req.getResult());
    }
}
