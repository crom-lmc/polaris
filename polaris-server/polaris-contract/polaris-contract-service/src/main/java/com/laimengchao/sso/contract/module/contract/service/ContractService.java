package com.laimengchao.sso.contract.module.contract.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.contract.module.contract.dto.ContractRequests;
import com.laimengchao.sso.contract.module.contract.entity.ContractHeader;
import com.laimengchao.sso.contract.module.contract.vo.ContractVOs;
import java.time.LocalDate;
import java.util.List;

public interface ContractService {

    /** 列表与 internal 列表共用同一套 wrapper 构造 */
    PageResult<ContractVOs.ContractVO> page(String type, String status, String keyword, String projectNo, String partnerCode,
                                            LocalDate from, LocalDate to, int page, int size);

    /** internal 只读：不分页，返回同一份 VO（字段与 contract-client 对齐） */
    List<ContractVOs.ContractVO> list(String type, String status, String projectNo);

    /**
     * 跨服务下拉候选：internal Feign 无登录上下文，按显式传入的账号解析数据范围。
     * 账号为空或范围为空一律返回空集，不绕过数据权限。
     */
    List<ContractVOs.ContractVO> optionsForAccount(Long accountId);

    ContractVOs.ContractVO detail(Long id);

    ContractVOs.ContractVO getByNo(String no);

    ContractHeader require(Long id);

    ContractHeader requireByNo(String no);

    /**
     * internal 业务回调专用：按合同号取合同，不套 dataScope。
     * 财务过账/核销经 internal token 投递无登录上下文，dataScope 会写空集导致完成推进被静默吞掉；
     * 本方法只供服务端业务动作驱动的状态推进读取合同类型，MUST NOT 用于面向用户的查询。
     */
    ContractHeader requireByNoForInternal(String no);

    ContractVOs.ContractVO save(ContractRequests.ContractSaveRequest req);

    /** 采购计划转合同复用：直接落库并返回实体，清单由调用方写入；fileIds 逗号分隔 file_id 串，planNo 为来源采购计划号 */
    ContractHeader createForPlan(String type, String name, String partnerCode, String projectNo, String dept, String owner, String paymentTerms, String subject, String orgCode, String fileIds, String planNo, LocalDate signedDate, LocalDate effectiveDate, LocalDate endDate, String note);

    void update(Long id, ContractRequests.ContractSaveRequest req);

    /** 合同变更记录查询（按合同号，数据范围收口） */
    List<ContractVOs.ChangeLogVO> changeLogs(Long contractId);

    /**
     * 状态流转。所有合同转 PENDING（提交审批）都走统一审批引擎等回调，
     * 埋点 contract.purchase.approval-amount 仅用于采购合同普通/高级模板分流；其余状态按状态机直接流转。
     */
    void changeStatus(Long id, String status);

    /**
     * 审批中心终审回调：通过 → EFFECTIVE，驳回/撤回/终止 → DRAFT（可重新编辑提交）。
     * 幂等：仅 PENDING 才更新，重复投递返回 false。
     */
    boolean handleApprovalResult(String bizId, Boolean approved, Integer result);

    /** 审批信息只读查询（按合同 id 反查审批中心，未发起返回 null） */
    ContractVOs.ApprovalInfoVO approvalInfo(Long id);

    /**
     * 业务动作驱动的状态推进（不走手工白名单，幂等且带当前状态乐观锁）：
     * 首次到货验收把 EFFECTIVE 推进为 EXECUTING。仅当合同处于 expected 状态才更新。
     *
     * @param contractNo 合同编号
     * @param expected   期望的当前状态（如 EFFECTIVE）
     * @param target     目标状态（如 EXECUTING）
     * @return 是否发生了推进
     */
    boolean advanceIfStatus(String contractNo, String expected, String target);

    void delete(Long id);

    /** 顶部统计：与列表同筛选 + 数据范围的全量聚合，不受分页影响 */
    ContractVOs.ContractStatsVO stats(String type, String status, String keyword,
                                      String projectNo, String partnerCode, LocalDate from, LocalDate to);

    /** 批量派生金额与统计；子表查询同样带数据范围 */
    List<ContractVOs.ContractVO> decorate(List<ContractHeader> headers);

    ContractVOs.ContractVO toVO(ContractHeader e);
}
