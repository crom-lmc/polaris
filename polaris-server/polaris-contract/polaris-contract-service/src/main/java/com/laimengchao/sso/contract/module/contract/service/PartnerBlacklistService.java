package com.laimengchao.sso.contract.module.contract.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.contract.module.contract.dto.ContractRequests;
import com.laimengchao.sso.contract.module.contract.vo.ContractVOs;

import java.time.LocalDate;
import java.util.List;

/**
 * 供应商黑名单：移入、移出均经审批中心；仅 ACTIVE 阻止新合同引用，不影响存量合同及其下游单据。
 */
public interface PartnerBlacklistService {

    /** 分页查询：状态/供应商/日期范围均为可选项 */
    PageResult<ContractVOs.PartnerBlacklistVO> page(String keyword, String partnerCode, String status,
                                                    Boolean permanent, LocalDate from, LocalDate to,
                                                    int page, int size);

    /** 详情（带数据权限校验） */
    ContractVOs.PartnerBlacklistVO detail(Long id);

    /** 新建移入申请，固定 DRAFT */
    ContractVOs.PartnerBlacklistVO save(ContractRequests.PartnerBlacklistSaveRequest req);

    /** 编辑 DRAFT/REJECTED 的移入申请，不允许改状态 */
    void update(Long id, ContractRequests.PartnerBlacklistSaveRequest req);

    /** 提交移入审批：DRAFT/REJECTED → PENDING，先落库再发起审批 */
    void submit(Long id);

    /** 申请移出：ACTIVE → RELEASING，审批通过后才真正释放 */
    void requestRelease(Long id, ContractRequests.PartnerBlacklistReleaseRequest req);

    /** 移入审批回调：通过 ACTIVE；驳回 REJECTED；撤回 DRAFT */
    boolean handleApprovalResult(String bizId, Boolean approved, Integer result);

    /** 移出审批回调：通过 RELEASED；驳回/撤回恢复 ACTIVE */
    boolean handleReleaseApprovalResult(String bizId, Boolean approved, Integer result);

    /** 反查最新审批实例（移入或移出，取雪花 ID 最大），雪花 ID 按 String 下发 */
    ContractVOs.ApprovalInfoVO approvalInfo(Long id);

    /** 新合同引用校验：命中 ACTIVE 且日期区间覆盖 bizDate 时抛业务错误 */
    void assertNotBlacklisted(String partnerCode, LocalDate bizDate);

    /** 当前生效中的供应商编码，供供应商选择弹窗二次过滤 */
    List<String> activePartnerCodes();

    /** 到期自动解除：按日期拉黑且结束日期已过的 ACTIVE 记录归档为 RELEASED，返回处理条数 */
    int expireByDate();
}
