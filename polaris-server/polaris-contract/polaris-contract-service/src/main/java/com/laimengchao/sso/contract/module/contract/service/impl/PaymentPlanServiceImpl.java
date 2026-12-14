package com.laimengchao.sso.contract.module.contract.service.impl;

import com.laimengchao.sso.contract.module.contract.service.PaymentPlanService;
import com.laimengchao.sso.contract.module.contract.service.ContractService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.contract.common.BizNoService;
import com.laimengchao.sso.contract.common.ContractErrorCode;
import com.laimengchao.sso.contract.common.EmbedPointService;
import com.laimengchao.sso.contract.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.contract.module.contract.dto.ContractRequests;
import com.laimengchao.sso.contract.module.contract.entity.ContractAcceptance;
import com.laimengchao.sso.contract.module.contract.entity.ContractHeader;
import com.laimengchao.sso.contract.module.contract.entity.ContractItem;
import com.laimengchao.sso.contract.module.contract.entity.ContractPaymentPlan;
import com.laimengchao.sso.contract.module.contract.entity.ContractPaymentTerm;
import com.laimengchao.sso.contract.module.contract.mapper.ContractAcceptanceMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractItemMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractPaymentPlanMapper;
import com.laimengchao.sso.contract.module.contract.support.ContractApprovalLauncher;
import com.laimengchao.sso.contract.module.contract.support.ContractAttachments;
import com.laimengchao.sso.contract.module.contract.support.ContractTodoSupport;
import com.laimengchao.sso.contract.module.contract.vo.ContractVOs;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import com.laimengchao.sso.contract.security.DataScopeService;
import com.laimengchao.sso.file.client.api.FileApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 合同付款计划：发起付款申请进审批中心，终审通过后置已审批待付；来源单据号由财务域生成后回写。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentPlanServiceImpl implements PaymentPlanService {

    private static final Set<String> PAID_STATUS = Set.of("PAID", "POSTED");
    private static final Set<String> IN_FLIGHT_STATUS = Set.of("PENDING", "APPROVED");
    /** 计入付款节点「已申请」的状态：驳回释放额度，其余均占用 */
    private static final Set<String> TERM_APPLIED_STATUS = Set.of("WAITING", "PENDING", "APPROVED", "POSTED", "PAID");
    /** 阶段中文标签：列表关键字搜索既匹配编码也匹配中文（与前端 paymentStageLabel 同口径） */
    private static final Map<String, String> STAGE_LABELS = Map.of(
            "PREPAY", "预付款", "GOODS", "到货款", "ACCEPT", "验收款", "WARRANTY", "质保金");

    /** 付款计划审批 bizType；超升级线用 senior 模板多一级审批 */
    public static final String BIZ_PAYMENT = "contract.payment";
    public static final String BIZ_PAYMENT_SENIOR = "contract.payment.senior";
    /** 收款计划审批 bizType（销售合同，对称付款计划） */
    public static final String BIZ_RECEIPT = "contract.receipt";
    public static final String BIZ_RECEIPT_SENIOR = "contract.receipt.senior";
    public static final String DIR_PURCHASE = "PURCHASE";
    public static final String DIR_SALES = "SALES";

    private final ContractPaymentPlanMapper mapper;
    private final ContractAcceptanceMapper acceptanceMapper;
    private final ContractItemMapper itemMapper;
    private final com.laimengchao.sso.contract.module.contract.mapper.ContractPaymentTermMapper paymentTermMapper;
    private final ContractService contractService;
    private final com.laimengchao.sso.contract.module.contract.service.PaymentTermService paymentTermService;
    private final EmbedPointService embedPointService;
    private final DataScopeService dataScopeService;
    private final FileApi fileApi;
    private final ContractApprovalLauncher approvalLauncher;
    private final com.laimengchao.sso.contract.module.contract.support.ContractApprovalInfoSupport approvalInfoSupport;
    private final BizNoService bizNoService;
    private final ContractTodoSupport todoSupport;

    @Value("${contract.internal-base-url:http://127.0.0.1:9015}")
    private String internalBaseUrl;

    public List<ContractVOs.PaymentPlanVO> list(String contractNo, String direction) {
        ContractHeader header = contractService.requireByNo(contractNo);
        LambdaQueryWrapper<ContractPaymentPlan> qw = new LambdaQueryWrapper<ContractPaymentPlan>()
                .eq(ContractPaymentPlan::getContractNo, header.getNo())
                .eq(direction != null && !direction.isBlank(), ContractPaymentPlan::getDirection, direction)
                .orderByAsc(ContractPaymentPlan::getDueDate);
        dataScopeService.applyOrgScope(qw, ContractPaymentPlan::getOrgCode);
        return mapper.selectList(qw).stream().map(this::toVO).toList();
    }

    @Override
    public PageResult<ContractVOs.PaymentPlanVO> page(String direction, String contractNo, String status,
                                                      String keyword, LocalDate from, LocalDate to, int page, int size) {
        Page<ContractPaymentPlan> p = mapper.selectPage(new Page<>(Math.max(page, 1), Math.max(size, 1)),
                query(direction, contractNo, status, keyword, from, to));
        return PageResult.of(p.getRecords().stream().map(this::toVO).toList(),
                p.getTotal(), p.getCurrent(), p.getSize());
    }

    @Override
    public ContractVOs.PaymentPlanStatsVO stats(String direction, String contractNo, String status,
                                                String keyword, LocalDate from, LocalDate to) {
        // 顶部统计必须基于当前筛选 + 数据范围的全量结果，不能复用列表分页后的当前页
        List<ContractPaymentPlan> plans = mapper.selectList(query(direction, contractNo, status, keyword, from, to));
        ContractVOs.PaymentPlanStatsVO vo = new ContractVOs.PaymentPlanStatsVO();
        vo.setTotal(plans.size());
        vo.setAmount(plans.stream().map(ContractPaymentPlan::getAmount)
                .filter(a -> a != null).reduce(BigDecimal.ZERO, BigDecimal::add));
        vo.setPending(plans.stream().filter(p -> "PENDING".equals(p.getStatus())).count());
        vo.setApplied(plans.stream().filter(p -> p.getStatus() != null && !"WAITING".equals(p.getStatus())).count());
        return vo;
    }

    /** 列表与统计共用同一套筛选 + 数据范围条件，保证两处口径一致 */
    private LambdaQueryWrapper<ContractPaymentPlan> query(String direction, String contractNo, String status,
                                                          String keyword, LocalDate from, LocalDate to) {
        String kw = keyword == null ? "" : keyword.trim();
        Set<String> stageCodes = STAGE_LABELS.entrySet().stream()
                .filter(e -> e.getValue().contains(kw) || e.getKey().equalsIgnoreCase(kw))
                .map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toSet());
        LambdaQueryWrapper<ContractPaymentPlan> qw = new LambdaQueryWrapper<ContractPaymentPlan>()
                .eq(direction != null && !direction.isBlank(), ContractPaymentPlan::getDirection, direction)
                .eq(contractNo != null && !contractNo.isBlank(), ContractPaymentPlan::getContractNo, contractNo)
                .eq(status != null && !status.isBlank(), ContractPaymentPlan::getStatus, status)
                .ge(from != null, ContractPaymentPlan::getCreatedAt, from == null ? null : from.atStartOfDay())
                .lt(to != null, ContractPaymentPlan::getCreatedAt, to == null ? null : to.plusDays(1).atStartOfDay())
                .and(!kw.isEmpty(), w -> {
                    w.like(ContractPaymentPlan::getNo, kw)
                            .or().like(ContractPaymentPlan::getContractNo, kw)
                            .or().like(ContractPaymentPlan::getSourceDocNo, kw)
                            .or().like(ContractPaymentPlan::getSummary, kw)
                            .or().like(ContractPaymentPlan::getStage, kw);
                    if (!stageCodes.isEmpty()) {
                        w.or().in(ContractPaymentPlan::getStage, stageCodes);
                    }
                })
                .orderByDesc(ContractPaymentPlan::getCreatedAt)
                .orderByDesc(ContractPaymentPlan::getId);
        dataScopeService.applyOrgScope(qw, ContractPaymentPlan::getOrgCode);
        return qw;
    }

    /** 跨服务只读：internal Feign 无 X-Account-Id，显式传账号解析范围；只出 APPROVED（已审批待付） */
    @Override
    public List<ContractVOs.PaymentPlanOptionVO> payableOptions(String contractNo, Long accountId) {
        return approvedOptions(contractNo, accountId, DIR_PURCHASE);
    }

    /** 财务手工建应收单用：销售合同已审批待收的收款计划候选 */
    @Override
    public List<ContractVOs.PaymentPlanOptionVO> receivableOptions(String contractNo, Long accountId) {
        return approvedOptions(contractNo, accountId, DIR_SALES);
    }

    private List<ContractVOs.PaymentPlanOptionVO> approvedOptions(String contractNo, Long accountId, String direction) {
        if (contractNo == null || contractNo.isBlank()) {
            return List.of();
        }
        String scopeCode = accountId == null ? null : dataScopeService.scopeCodeOf(accountId);
        LambdaQueryWrapper<ContractPaymentPlan> qw = new LambdaQueryWrapper<ContractPaymentPlan>()
                .eq(ContractPaymentPlan::getContractNo, contractNo.trim())
                .eq(ContractPaymentPlan::getDirection, direction)
                .eq(ContractPaymentPlan::getStatus, "APPROVED")
                .orderByAsc(ContractPaymentPlan::getDueDate);
        dataScopeService.applyOrgScope(qw, ContractPaymentPlan::getOrgCode, scopeCode);
        return mapper.selectList(qw).stream().map(p -> {
            ContractVOs.PaymentPlanOptionVO vo = new ContractVOs.PaymentPlanOptionVO();
            vo.setNo(p.getNo());
            vo.setContractNo(p.getContractNo());
            vo.setStage(p.getStage());
            vo.setAmount(p.getAmount());
            vo.setDueDate(p.getDueDate() == null ? null : p.getDueDate().toString());
            vo.setStatus(p.getStatus());
            return vo;
        }).toList();
    }

    /**
     * 已被付款申请占用的清单行：非 REJECTED 计划引用的行都算占用（WAITING 也占用，驳回释放）。
     * excludePlanId 用于编辑待申请计划时排除自身，避免把自己已选的行过滤掉。
     */
    @Override
    public List<String> appliedItemIds(String contractNo, Long excludePlanId) {
        ContractHeader header = contractService.requireByNo(contractNo);
        LambdaQueryWrapper<ContractPaymentPlan> qw = new LambdaQueryWrapper<ContractPaymentPlan>()
                .eq(ContractPaymentPlan::getContractNo, header.getNo())
                .in(ContractPaymentPlan::getStatus, TERM_APPLIED_STATUS)
                .isNotNull(ContractPaymentPlan::getItemIds);
        dataScopeService.applyOrgScope(qw, ContractPaymentPlan::getOrgCode);
        java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        for (ContractPaymentPlan p : mapper.selectList(qw)) {
            if (excludePlanId != null && excludePlanId.equals(p.getId())) {
                continue;
            }
            if (p.getItemIds() == null || p.getItemIds().isBlank()) {
                continue;
            }
            for (String part : p.getItemIds().split(",")) {
                if (part != null && !part.isBlank()) {
                    ids.add(part.trim());
                }
            }
        }
        return new java.util.ArrayList<>(ids);
    }

    public ContractVOs.PaymentPlanVO detail(Long id) {
        return toVO(require(id));
    }

    public ContractPaymentPlan require(Long id) {
        ContractPaymentPlan entity = id == null ? null : mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ContractErrorCode.PAYMENT_PLAN_NOT_FOUND);
        }
        dataScopeService.assertCanAccessOrg(entity.getOrgCode());
        return entity;
    }

    @Transactional(rollbackFor = Exception.class)
    public ContractVOs.PaymentPlanVO save(String contractNo, ContractRequests.PaymentPlanSaveRequest req) {
        ContractHeader header = contractService.requireByNo(contractNo);
        dataScopeService.assertCanAccessOrg(header.getOrgCode());
        if (req == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请求体不能为空");
        }
        // 引用节点：阶段由节点决定（忽略请求体 stage），金额受节点可用余额约束
        ContractPaymentTerm term = resolveTerm(header, req.getTermId());
        String stage = term != null ? term.getStage() : nvl(req.getStage(), "");
        if (stage.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择付款阶段");
        }
        if (req.getDueDate() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择应付日期");
        }
        // GOODS 必须选清单行，且都属本合同；其余阶段忽略 itemIds
        String itemIds = "";
        if ("GOODS".equals(stage)) {
            itemIds = validateGoodsItems(header, req.getItemIds(), null);
        }
        BigDecimal limit = availableLimit(term, stage, itemIds, null, header);
        // 额度被已发起申请占满时优先说明原因，不让「金额必须大于 0」掩盖真实情况
        if (limit.signum() <= 0) {
            throw new BizException(ContractErrorCode.PAYMENT_TERM_LIMIT, noAvailableMessage(term, stage, null));
        }
        if (req.getAmount() == null || req.getAmount().signum() <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "本期付款金额必须大于 0");
        }
        if (req.getAmount().compareTo(limit) > 0) {
            throw new BizException(term != null ? ContractErrorCode.PAYMENT_TERM_LIMIT : ErrorCode.PARAM_ERROR,
                    limitLabel(term, stage) + limit);
        }
        ContractPaymentPlan entity = new ContractPaymentPlan();
        boolean sales = ContractServiceImpl.SALES.equals(header.getType());
        entity.setDirection(sales ? DIR_SALES : DIR_PURCHASE);
        entity.setNo(bizNoService.next(sales ? BizNoServiceImpl.TABLE_RECEIPT_PLAN : BizNoServiceImpl.TABLE_PAYMENT_PLAN));
        entity.setContractNo(header.getNo());
        entity.setStage(stage);
        entity.setTermId(term == null ? null : term.getId());
        entity.setItemIds(itemIds);
        entity.setDueDate(req.getDueDate());
        entity.setAmount(req.getAmount());
        entity.setSummary(nvl(req.getSummary(), ""));
        entity.setFileIds(ContractAttachments.join(req.getFileIds()));
        entity.setStatus(nvl(req.getStatus(), "WAITING"));
        entity.setOrgCode(header.getOrgCode());
        entity.setCreatedAt(LocalDateTime.now());
        mapper.insert(entity);
        todoSupport.created(ContractTodoSupport.BIZ_PAYMENT_PLAN, ContractTodoSupport.RULE_PAYMENT_PLAN,
                entity.getId(), entity.getNo(),
                (sales ? "收款计划 " : "付款计划 ") + entity.getNo() + " " + nvl(entity.getSummary(), ""),
                sales ? "/contract/receipt" : "/contract/payment");
        return toVO(entity);
    }

    /**
     * 节点引用校验：合同已配置付款节点时 MUST 引用节点（termId 必填），不再自由录入阶段/金额；
     * 仅存量无节点合同允许 termId 为空沿用原全验收逻辑（方案「存量数据处理」口径）。
     */
    private ContractPaymentTerm resolveTerm(ContractHeader header, Long termId) {
        Long termCount = paymentTermMapper.selectCount(new LambdaQueryWrapper<ContractPaymentTerm>()
                .eq(ContractPaymentTerm::getContractNo, header.getNo()));
        boolean hasTerms = termCount != null && termCount > 0;
        if (termId == null) {
            if (hasTerms) {
                throw new BizException(ContractErrorCode.PAYMENT_TERM_REQUIRED);
            }
            return null;
        }
        ContractPaymentTerm term = paymentTermService.require(termId);
        if (!header.getNo().equals(term.getContractNo())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "付款节点不属于该合同");
        }
        return term;
    }

    /** 节点可用余额 = 节点金额 - 该节点已申请金额（非 REJECTED）；excludePlanId 用于编辑时排除自身 */
    private BigDecimal termAvailable(ContractPaymentTerm term, Long excludePlanId) {
        BigDecimal used = BigDecimal.ZERO;
        List<ContractPaymentPlan> plans = mapper.selectList(new LambdaQueryWrapper<ContractPaymentPlan>()
                .eq(ContractPaymentPlan::getTermId, term.getId()));
        if (plans != null) {
            for (ContractPaymentPlan p : plans) {
                if ((excludePlanId == null || !excludePlanId.equals(p.getId()))
                        && p.getAmount() != null && TERM_APPLIED_STATUS.contains(p.getStatus())) {
                    used = used.add(p.getAmount());
                }
            }
        }
        BigDecimal amount = term.getAmount() == null ? BigDecimal.ZERO : term.getAmount();
        return amount.subtract(used).max(BigDecimal.ZERO);
    }

    /**
     * 可申请金额上限：GOODS 阶段按「所选清单行金额 × 节点比例」计算，且不超过节点可用余额。
     * 节点余额本身已扣除该节点全部已申请额，不得再减一次，否则最后一行额度会被扣成 0 而无法发起。
     * 其他阶段沿用节点余额；存量无节点沿用合同剩余额。
     */
    private BigDecimal availableLimit(ContractPaymentTerm term, String stage, String itemIds,
                                      Long excludePlanId, ContractHeader header) {
        if (term == null) {
            return remainingAmount(header, excludePlanId);
        }
        BigDecimal termAvail = termAvailable(term, excludePlanId);
        if (!"GOODS".equals(stage)) {
            return termAvail;
        }
        BigDecimal ratio = term.getRatio() == null ? BigDecimal.ZERO : term.getRatio();
        BigDecimal byItems = goodsItemsAmount(itemIds).multiply(ratio)
                .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
        return termAvail.min(byItems.max(BigDecimal.ZERO));
    }

    /** 所选清单行金额合计（行 amount 字段，与合同清单合计口径一致） */
    private BigDecimal goodsItemsAmount(String itemIds) {
        if (itemIds == null || itemIds.isBlank()) {
            return BigDecimal.ZERO;
        }
        java.util.List<Long> ids = new java.util.ArrayList<>();
        for (String part : itemIds.split(",")) {
            if (part == null || part.isBlank()) {
                continue;
            }
            try {
                ids.add(Long.valueOf(part.trim()));
            } catch (NumberFormatException ignored) {
                // 非法 ID 由 validateGoodsItems 统一拦截，此处跳过避免金额计算中断
            }
        }
        if (ids.isEmpty()) {
            return BigDecimal.ZERO;
        }
        List<ContractItem> items = itemMapper.selectBatchIds(ids);
        if (items == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (ContractItem item : items) {
            if (item.getAmount() != null) {
                total = total.add(item.getAmount());
            }
        }
        return total;
    }

    /** 可申请额度为 0 的提示：说明是否已被付款申请占用，与前端「已发起付款申请」口径一致 */
    private String noAvailableMessage(ContractPaymentTerm term, String stage, Long excludePlanId) {
        if (term == null) {
            return "合同剩余金额为 0，不能再新增付款计划";
        }
        BigDecimal applied = (term.getAmount() == null ? BigDecimal.ZERO : term.getAmount())
                .subtract(termAvailable(term, excludePlanId)).max(BigDecimal.ZERO);
        String reason = applied.signum() > 0
                ? "该付款节点已发起付款申请（已占用 " + applied.stripTrailingZeros().toPlainString() + " 元），当前可申请金额为 0，"
                : "该付款节点可申请金额为 0，";
        return reason + ("GOODS".equals(stage) ? "请重新选择清单行或到付款计划列表查看" : "不能新增付款计划");
    }

    /** 金额超限提示前缀：GOODS 按所选清单行口径，其余按节点/合同口径 */
    private String limitLabel(ContractPaymentTerm term, String stage) {
        if (term == null) {
            return "本期付款金额不能超过合同剩余金额 ";
        }
        return "GOODS".equals(stage) ? "超出所选清单行可申请金额 " : "超出该付款节点可申请金额 ";
    }

    /** GOODS 清单行校验：非空、属本合同、已签收且未被其它付款申请占用；excludePlanId 排除自身 */
    private String validateGoodsItems(ContractHeader header, String itemIds, Long excludePlanId) {
        if (itemIds == null || itemIds.isBlank()) {
            throw new BizException(ContractErrorCode.GOODS_ITEMS_REQUIRED);
        }
        java.util.List<Long> ids = new java.util.ArrayList<>();
        for (String part : itemIds.split(",")) {
            if (part == null || part.isBlank()) {
                continue;
            }
            try {
                ids.add(Long.valueOf(part.trim()));
            } catch (NumberFormatException e) {
                throw new BizException(ErrorCode.PARAM_ERROR, "清单行 ID 不合法");
            }
        }
        if (ids.isEmpty()) {
            throw new BizException(ContractErrorCode.GOODS_ITEMS_REQUIRED);
        }
        List<ContractItem> items = itemMapper.selectBatchIds(ids);
        if (items == null || items.size() != ids.size()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "所选清单行不存在");
        }
        // 已被其它付款申请占用的清单行不允许重复引用（编辑时排除自身已选的行）
        java.util.Set<String> applied = new java.util.HashSet<>(appliedItemIds(header.getNo(), excludePlanId));
        for (ContractItem item : items) {
            if (!header.getNo().equals(item.getContractNo())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "所选清单行不属于该合同");
            }
            BigDecimal signed = item.getSignedQty() == null ? BigDecimal.ZERO : item.getSignedQty();
            if (signed.signum() <= 0) {
                throw new BizException(ContractErrorCode.SIGN_REQUIRED, "所选清单行尚未到货签收");
            }
            if (applied.contains(String.valueOf(item.getId()))) {
                throw new BizException(ContractErrorCode.PAYMENT_TERM_LIMIT,
                        "清单行 " + item.getMaterialCode() + " 已发起付款申请，请重新选择清单行");
            }
        }
        return ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, ContractRequests.PaymentPlanSaveRequest req) {
        ContractPaymentPlan entity = require(id);
        // 仅待申请（未发起审批）的计划可编辑：发起后金额/阶段即锁定，变更须另行走变更流程
        if (!"WAITING".equals(entity.getStatus())) {
            throw new BizException(ContractErrorCode.PAYMENT_PLAN_NOT_FOUND, "仅待申请计划可编辑");
        }
        if (req == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请求体不能为空");
        }
        ContractHeader header = contractService.requireByNo(entity.getContractNo());
        // 节点引用以请求为准；未传时沿用原节点（阶段由原节点决定，不接受请求体覆盖 stage）
        Long termId = req.getTermId() != null ? req.getTermId() : entity.getTermId();
        ContractPaymentTerm term = resolveTerm(header, termId);
        String stage = term != null ? term.getStage() : entity.getStage();
        BigDecimal amount = req.getAmount() == null ? entity.getAmount() : req.getAmount();
        if (amount == null || amount.signum() <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "本期付款金额必须大于 0");
        }
        String itemIds = entity.getItemIds() == null ? "" : entity.getItemIds();
        if ("GOODS".equals(stage)) {
            String requested = req.getItemIds() != null ? req.getItemIds() : entity.getItemIds();
            itemIds = validateGoodsItems(header, requested, id);
        }
        BigDecimal limit = availableLimit(term, stage, itemIds, id, header);
        if (limit.signum() <= 0) {
            throw new BizException(ContractErrorCode.PAYMENT_TERM_LIMIT, noAvailableMessage(term, stage, id));
        }
        if (amount.compareTo(limit) > 0) {
            throw new BizException(term != null ? ContractErrorCode.PAYMENT_TERM_LIMIT : ErrorCode.PARAM_ERROR,
                    limitLabel(term, stage) + limit);
        }
        entity.setStage(stage);
        entity.setTermId(term == null ? null : term.getId());
        entity.setItemIds(itemIds);
        entity.setDueDate(req.getDueDate() == null ? entity.getDueDate() : req.getDueDate());
        entity.setAmount(amount);
        if (req.getSummary() != null) {
            entity.setSummary(req.getSummary().trim());
        }
        if (req.getFileIds() != null) {
            entity.setFileIds(ContractAttachments.join(req.getFileIds()));
        }
        // 状态是流程结果，编辑 MUST NOT 改状态；仅待申请可编辑，状态保持 WAITING
        entity.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        ContractPaymentPlan entity = require(id);
        if (!canDelete(entity)) {
            throw new BizException(ContractErrorCode.PAYMENT_PLAN_NOT_FOUND, "仅待申请或已驳回计划可由制单人删除");
        }
        mapper.deleteById(id);
        todoSupport.deleted(ContractTodoSupport.BIZ_PAYMENT_PLAN, entity.getId());
    }

    /**
     * 是否允许当前登录人删除该付款计划：状态 ∈ {待申请 WAITING, 已驳回 REJECTED} 且是制单人。
     * <p>驳回态一定发起过审批，按审批实例 applicant_id（账号 ID）精确判定制单人，
     * 雪花 ID 精度与姓名重名都不影响；待申请态未发起审批、计划表也无制单人列，沿用数据范围内可删的既有能力。
     */
    private boolean canDelete(ContractPaymentPlan e) {
        String st = e.getStatus();
        if (!"WAITING".equals(st) && !"REJECTED".equals(st)) {
            return false;
        }
        if (!"REJECTED".equals(st)) {
            return true;
        }
        Long current = com.laimengchao.sso.utils.AccountContext.getAccountId();
        if (current == null) {
            return false;
        }
        var found = approvalInfoSupport.latest(String.valueOf(e.getId()),
                BIZ_PAYMENT, BIZ_PAYMENT_SENIOR, BIZ_RECEIPT, BIZ_RECEIPT_SENIOR);
        return found != null && current.equals(found.getApplicantId());
    }

    /**
     * 发起付款申请：置 PENDING 并进审批中心；终审通过后由回调推进 APPROVED。
     * 此处不用事务：审批中心回调可能同步到达，必须保证申请行先落库再发起审批。
     */
    public ContractVOs.PaymentPlanVO apply(Long id, ContractRequests.PaymentApplyRequest req) {
        ContractPaymentPlan entity = require(id);
        String beforeStatus = entity.getStatus();
        if (!"WAITING".equals(beforeStatus) && !"REJECTED".equals(beforeStatus)) {
            throw new BizException(ContractErrorCode.PAYMENT_PLAN_NOT_FOUND, "当前付款计划状态不支持发起申请");
        }
        // 合同必须已生效并执行中；草稿/审批中/完成/终止均不能发起付款
        ContractHeader header = contractService.requireByNo(entity.getContractNo());
        String contractStatus = header.getStatus();
        if (!"EFFECTIVE".equals(contractStatus) && !"EXECUTING".equals(contractStatus)) {
            throw new BizException(ContractErrorCode.CONTRACT_STATUS_INVALID,
                    "合同状态不支持付款，仅已生效或执行中的合同可发起付款申请");
        }
        // 付款门槛按节点阶段分流；termId 为空的存量计划沿用「全验收」原逻辑
        ContractPaymentTerm term = entity.getTermId() == null ? null : resolveTerm(header, entity.getTermId());
        String stage = term != null ? term.getStage() : entity.getStage();
        List<ContractItem> items = itemMapper.selectList(new LambdaQueryWrapper<ContractItem>()
                .eq(ContractItem::getContractNo, entity.getContractNo()));
        boolean allAccepted = items != null && !items.isEmpty() && items.stream().allMatch(this::fullyAccepted);
        boolean needsAcceptance = term == null || "GOODS".equals(stage) || "ACCEPT".equals(stage);
        if (needsAcceptance) {
            if ("ACCEPT".equals(stage) || term == null) {
                // 验收款 / 存量：全部清单行验收完成
                if (!allAccepted) {
                    throw new BizException(ContractErrorCode.ACCEPTANCE_REQUIRED,
                            "合同清单尚未全部验收完成，验收完成后才能发起付款申请");
                }
            } else {
                // 到货款：所选清单行已到货签收（signedQty > 0），按行/按批放行；与验收独立，不要求验收单
                validateGoodsItems(header, entity.getItemIds(), entity.getId());
            }
            // 埋点 contract.acceptance.required-before-pay 仅对 ACCEPT / 存量生效；
            // GOODS 已由签收单放行（签收独立于验收），不再要求合格验收单。
            // 不校验验收单 status=POSTED——过账在应付单之后，要求先过账会死锁。
            if (embedPointService.acceptanceRequiredBeforePay() && !(term != null && "GOODS".equals(stage))) {
                Long accepted = acceptanceMapper.selectCount(new LambdaQueryWrapper<ContractAcceptance>()
                        .eq(ContractAcceptance::getContractNo, entity.getContractNo())
                        .in(ContractAcceptance::getResult, "合格", "通过", "PASS", "OK")
                        .last("limit 1"));
                if (accepted == null || accepted == 0) {
                    throw new BizException(ContractErrorCode.ACCEPTANCE_REQUIRED,
                            "埋点要求付款前完成验收：合同 " + entity.getContractNo() + " 尚无合格验收单");
                }
            }
        } else if ("WARRANTY".equals(stage)) {
            // 质保金：质保到期日非空且 <= 今天；不重复要求验收
            if (header.getWarrantyDueDate() == null
                    || header.getWarrantyDueDate().isAfter(java.time.LocalDate.now())) {
                throw new BizException(ContractErrorCode.WARRANTY_NOT_DUE);
            }
        }
        // PREPAY：仅合同状态校验（上面已做），生效即可发起，跳过验收
        // 金额上限复核（防节点金额/清单变动后旧计划超额）：GOODS 按所选清单行额度，其余按节点余额，存量按合同剩余
        BigDecimal cap = availableLimit(term, stage, entity.getItemIds(), entity.getId(), header);
        if (cap.signum() <= 0) {
            throw new BizException(ContractErrorCode.PAYMENT_TERM_LIMIT, noAvailableMessage(term, stage, entity.getId()));
        }
        if (entity.getAmount() != null && entity.getAmount().compareTo(cap) > 0) {
            throw new BizException(term != null ? ContractErrorCode.PAYMENT_TERM_LIMIT : ErrorCode.PARAM_ERROR,
                    "本期付款金额 " + entity.getAmount() + " 超出" + limitLabel(term, stage).trim() + " " + cap);
        }
        if (req != null) {
            if (req.getSourceDocNo() != null && !req.getSourceDocNo().isBlank()) {
                entity.setSourceDocNo(req.getSourceDocNo().trim());
            }
            if (req.getSummary() != null && !req.getSummary().isBlank()) {
                entity.setSummary(req.getSummary().trim());
            }
            if (req.getFileIds() != null) {
                entity.setFileIds(ContractAttachments.join(req.getFileIds()));
            }
        }
        entity.setStatus("PENDING");
        entity.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(entity);
        // 先落库再发起：审批终审可能同步回调，避免回调读到未提交行
        try {
            approvalLauncher.launch(() -> buildApprovalStart(entity, header));
        } catch (RuntimeException e) {
            // 审批发起失败必须退回原状态，否则会卡在 PENDING 且不允许重试
            mapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ContractPaymentPlan>()
                    .eq(ContractPaymentPlan::getId, entity.getId())
                    .eq(ContractPaymentPlan::getStatus, "PENDING")
                    .set(ContractPaymentPlan::getStatus, beforeStatus));
            entity.setStatus(beforeStatus);
            throw e;
        }
        return toVO(entity);
    }

    /** 构造付款计划审批发起请求；dept 取自合同归口部门（组织名或编码均可） */
    private ApprovalStartRequest buildApprovalStart(ContractPaymentPlan entity, ContractHeader header) {
        ApprovalStartRequest dto = new ApprovalStartRequest();
        boolean sales = DIR_SALES.equals(entity.getDirection());
        boolean senior = entity.getAmount().compareTo(
                BigDecimal.valueOf(sales ? embedPointService.receiptApprovalAmount()
                        : embedPointService.paymentApprovalAmount())) > 0;
        dto.setBizType(sales ? (senior ? BIZ_RECEIPT_SENIOR : BIZ_RECEIPT)
                : (senior ? BIZ_PAYMENT_SENIOR : BIZ_PAYMENT));
        dto.setBizId(String.valueOf(entity.getId()));
        dto.setBizNo(entity.getNo() == null ? entity.getContractNo() + "-" + entity.getId() : entity.getNo());
        // applicant_id 在 appr_instance 非空无默认值；不传会让 settings 侧 INSERT 失败返回 500
        Long applicantId = com.laimengchao.sso.utils.AccountContext.getAccountId();
        if (applicantId == null) {
            throw new BizException(ContractErrorCode.APPROVAL_START_FAILED, "无法获取当前登录人，请重新登录后再发起审批");
        }
        dto.setApplicantId(applicantId);
        dto.setApplicantName(com.laimengchao.sso.utils.AccountContext.getUsername());
        String docWord = DIR_SALES.equals(entity.getDirection()) ? "收款计划" : "付款计划";
        dto.setTitle(docWord + " " + entity.getContractNo() + " " + nvl(entity.getStage(), "") + " "
                + entity.getAmount() + " 元");
        dto.setSubjectId(String.valueOf(header.getId()));
        dto.setBizIdKind("DOC");
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("paymentId", String.valueOf(entity.getId()));
        form.put("contractNo", entity.getContractNo());
        form.put("contractName", header.getName());
        form.put("amount", entity.getAmount());
        form.put("stage", entity.getStage());
        form.put("dueDate", entity.getDueDate() == null ? "" : entity.getDueDate().toString());
        form.put("dept", header.getDept() == null || header.getDept().isBlank()
                ? header.getOrgCode() : header.getDept());
        form.put("partnerCode", header.getPartnerCode());
        dto.setFormData(form);
        dto.setCallbackUrl(internalBaseUrl + "/internal/contract/approval-callback");
        return dto;
    }

    /**
     * 审批中心终审回调：通过 PENDING→APPROVED，驳回/撤回/终止 PENDING→REJECTED。
     * internal 调用无登录上下文，不套 dataScope；仅 PENDING 才更新，重复投递返回 false。
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean handleApprovalResult(String bizId, Boolean approved, Integer result) {
        Long id;
        try {
            id = Long.valueOf(bizId);
        } catch (NumberFormatException e) {
            log.warn("付款计划审批回调 bizId 非数字：{}", bizId);
            return false;
        }
        ContractPaymentPlan entity = mapper.selectById(id);
        if (entity == null || !"PENDING".equals(entity.getStatus())) {
            log.info("付款计划审批回调忽略：id={} status={}", id,
                    entity == null ? "deleted" : entity.getStatus());
            return false;
        }
        boolean pass = Boolean.TRUE.equals(approved) || Integer.valueOf(1).equals(result);
        return mapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ContractPaymentPlan>()
                .eq(ContractPaymentPlan::getId, id)
                .eq(ContractPaymentPlan::getStatus, "PENDING")
                .set(ContractPaymentPlan::getStatus, pass ? "APPROVED" : "REJECTED")) > 0;
    }

    @Override
    public ContractVOs.ApprovalInfoVO approvalInfo(Long id) {
        require(id); // 复用数据权限校验，未发起的付款计划也允许查（返回 null）
        // 同一付款计划可能因金额是否超升级线走 contract.payment / contract.payment.senior 两套模板，
        // 共享 Support 两处都查并取雪花 ID 最大的那张。
        ContractPaymentPlan plan = require(id);
        String biz1 = DIR_SALES.equals(plan.getDirection()) ? BIZ_RECEIPT : BIZ_PAYMENT;
        String biz2 = DIR_SALES.equals(plan.getDirection()) ? BIZ_RECEIPT_SENIOR : BIZ_PAYMENT_SENIOR;
        com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse found =
                approvalInfoSupport.latest(String.valueOf(id), biz1, biz2);
        return approvalInfoSupport.toVO(found);
    }

    /**
     * 财务域回写来源单据号、凭证号与状态（YS/FK 与凭证号由财务域规则生成）。
     * internal token 准入，无登录上下文，故不套 dataScope assert；按 status 白名单幂等推进。
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public ContractVOs.PaymentPlanVO writeBack(Long id, String sourceDocNo, String voucherNo, String status) {
        ContractPaymentPlan entity = id == null ? null : mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ContractErrorCode.PAYMENT_PLAN_NOT_FOUND);
        }
        String normalized = status == null || status.isBlank() ? null : status.trim();
        BigDecimal settled = normalized != null && PAID_STATUS.contains(normalized)
                ? amountOf(entity) : amount(entity.getSettledAmount());
        return applyWriteBack(entity, sourceDocNo, voucherNo, normalized, settled);
    }

    /**
     * 财务按 FK 单号回写累计入账金额：同一付款申请分批建应付单时，累计未达申请金额只更新已结算金额，
     * 达到后才推进 POSTED / PAID，避免第一批小额应付就把整笔申请计为已付。
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public ContractVOs.PaymentPlanVO writeBackByNo(String no, String sourceDocNo, String voucherNo,
                                                   String status, BigDecimal settledAmount) {
        if (no == null || no.isBlank()) {
            throw new BizException(ContractErrorCode.PAYMENT_PLAN_NOT_FOUND);
        }
        ContractPaymentPlan entity = mapper.selectOne(new LambdaQueryWrapper<ContractPaymentPlan>()
                .eq(ContractPaymentPlan::getNo, no.trim()).last("limit 1"));
        if (entity == null) {
            throw new BizException(ContractErrorCode.PAYMENT_PLAN_NOT_FOUND);
        }
        String normalized = status == null || status.isBlank() ? null : status.trim();
        return applyWriteBack(entity, sourceDocNo, voucherNo, normalized, settledAmount);
    }

    private ContractVOs.PaymentPlanVO applyWriteBack(ContractPaymentPlan entity, String sourceDocNo,
                                                     String voucherNo, String status, BigDecimal settledAmount) {
        BigDecimal amount = amountOf(entity);
        BigDecimal settled = settledAmount == null
                ? (status != null && PAID_STATUS.contains(status) ? amount : amount(entity.getSettledAmount()))
                : amount(settledAmount);
        if (settled.compareTo(amount) > 0) {
            settled = amount;
        }
        entity.setSettledAmount(settled);
        if (sourceDocNo != null && !sourceDocNo.isBlank()) {
            entity.setSourceDocNo(sourceDocNo.trim());
        }
        if (voucherNo != null && !voucherNo.isBlank()) {
            entity.setVoucherNo(voucherNo.trim());
        }
        // 分批建单只有累计入账金额覆盖整笔申请才改状态；未覆盖时保持 APPROVED，剩余额度仍在途。
        if (amount.compareTo(BigDecimal.ZERO) > 0 && settled.compareTo(amount) >= 0
                && status != null && PAID_STATUS.contains(status)) {
            entity.setStatus(status);
        }
        entity.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(entity);
        // 付款结清自动完成：合同所有付款计划均 PAID/POSTED 且清单全部验收完成时，EXECUTING → COMPLETED
        tryCompleteOnSettled(entity.getContractNo());
        return toVO(entity);
    }

    private BigDecimal amountOf(ContractPaymentPlan plan) {
        return amount(plan.getAmount());
    }

    private BigDecimal amount(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** 结清判定：状态已入账/已付款，或财务回写的累计入账金额覆盖申请金额 */
    private boolean isSettled(ContractPaymentPlan plan) {
        BigDecimal total = amountOf(plan);
        return (plan.getStatus() != null && PAID_STATUS.contains(plan.getStatus()))
                || (total.compareTo(BigDecimal.ZERO) > 0 && amount(plan.getSettledAmount()).compareTo(total) >= 0);
    }

    /** 清单行是否验收完成：数量已交付 >= 合同数量（无数量视为完成，避免 0 数量行卡住付款）。 */
    private boolean fullyAccepted(ContractItem item) {
        BigDecimal qty = item.getQty() == null ? BigDecimal.ZERO : item.getQty();
        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            return true;
        }
        BigDecimal delivered = item.getDeliveredQty() == null ? BigDecimal.ZERO : item.getDeliveredQty();
        return delivered.compareTo(qty) >= 0;
    }

    /** 所有付款计划结清 + 清单验收完成 → 自动推进合同为已完成（未达条件幂等跳过）。 */
    private void tryCompleteOnSettled(String contractNo) {
        if (contractNo == null || contractNo.isBlank()) {
            return;
        }
        // 只按本合同所属方向的计划判定：销售合同看 SK 收款计划、采购合同看 FK 付款计划，互不串。
        String direction;
        try {
            // internal 回写无登录上下文：用不套 dataScope 的只读查询，避免空集导致完成推进被静默吞掉
            direction = ContractServiceImpl.SALES.equals(contractService.requireByNoForInternal(contractNo).getType())
                    ? DIR_SALES : DIR_PURCHASE;
        } catch (BizException e) {
            return;
        }
        List<ContractPaymentPlan> plans = mapper.selectList(new LambdaQueryWrapper<ContractPaymentPlan>()
                .eq(ContractPaymentPlan::getContractNo, contractNo)
                .eq(ContractPaymentPlan::getDirection, direction));
        if (plans == null || plans.isEmpty()) {
            return;
        }
        boolean allSettled = plans.stream().allMatch(this::isSettled);
        if (!allSettled) {
            return;
        }
        List<ContractItem> items = itemMapper.selectList(new LambdaQueryWrapper<ContractItem>()
                .eq(ContractItem::getContractNo, contractNo));
        boolean allAccepted = items != null && !items.isEmpty() && items.stream().allMatch(this::fullyAccepted);
        if (!allAccepted) {
            return;
        }
        contractService.advanceIfStatus(contractNo, "EXECUTING", "COMPLETED");
    }

    private ContractVOs.PaymentPlanVO toVO(ContractPaymentPlan e) {
        ContractVOs.PaymentPlanVO vo = new ContractVOs.PaymentPlanVO();
        vo.setId(e.getId());
        vo.setNo(e.getNo());
        vo.setDirection(e.getDirection());
        vo.setContractNo(e.getContractNo());
        vo.setStage(e.getStage());
        vo.setDueDate(e.getDueDate() == null ? null : e.getDueDate().toString());
        if (e.getTermId() != null) {
            vo.setTermId(String.valueOf(e.getTermId()));
            ContractPaymentTerm term = paymentTermMapper.selectById(e.getTermId());
            if (term != null) {
                vo.setTermName(termName(term.getStage()));
            }
        }
        vo.setItemIds(e.getItemIds());
        vo.setAmount(e.getAmount());
        vo.setSettledAmount(e.getSettledAmount());
        vo.setSummary(e.getSummary());
        vo.setSourceDocNo(e.getSourceDocNo());
        vo.setVoucherNo(e.getVoucherNo());
        vo.setStatus(e.getStatus());
        vo.setOrgCode(e.getOrgCode());
        vo.setCanDelete(canDelete(e));
        java.util.List<String> fileIds = ContractAttachments.split(e.getFileIds());
        vo.setFileIds(fileIds);
        vo.setAttachmentUrls(ContractAttachments.signedUrls(fileIds, fileApi));
        // 付款到期提醒：天数来自埋点；仅未完成（非 PAID/POSTED）的计划参与判定
        int remind = embedPointService.paymentRemindDays();
        vo.setRemindDays(remind);
        boolean finished = "PAID".equals(e.getStatus()) || "POSTED".equals(e.getStatus());
        if (!finished && e.getDueDate() != null) {
            java.time.LocalDate due = e.getDueDate();
            java.time.LocalDate today = java.time.LocalDate.now();
            vo.setOverdue(due.isBefore(today));
            vo.setDueSoon(!vo.isOverdue() && !due.isAfter(today.plusDays(remind)));
        }
        try {
            ContractHeader h = contractService.requireByNo(e.getContractNo());
            vo.setContractName(h.getName());
            vo.setWarrantyDueDate(h.getWarrantyDueDate() == null ? null : h.getWarrantyDueDate().toString());
        } catch (BizException ignored) {
            // 合同不在当前数据范围时不泄露名称，仅保留编号
        }
        return vo;
    }

    /**
     * 合同剩余金额：合同金额 - 已付 - 在途，与合同台账「待付款金额」同口径。
     * 更新时把当前计划（未付款、未在途）金额加回，避免把自己算进占用。
     */
    private BigDecimal remainingAmount(ContractHeader header, Long excludePlanId) {
        List<ContractVOs.ContractVO> decorated = contractService.decorate(List.of(header));
        BigDecimal remaining = decorated.isEmpty() || decorated.get(0).getPendingAmount() == null
                ? BigDecimal.ZERO : decorated.get(0).getPendingAmount();
        if (excludePlanId != null) {
            ContractPaymentPlan own = mapper.selectById(excludePlanId);
            if (own != null && header.getNo().equals(own.getContractNo()) && own.getAmount() != null
                    && !PAID_STATUS.contains(own.getStatus()) && !IN_FLIGHT_STATUS.contains(own.getStatus())) {
                remaining = remaining.add(own.getAmount());
            }
        }
        return remaining.max(BigDecimal.ZERO);
    }

    /** 付款节点阶段中文名（与字典 contract.payment_stage 一致） */
    private String termName(String stage) {
        return java.util.Map.of("PREPAY", "预付款", "GOODS", "到货款", "ACCEPT", "验收款", "WARRANTY", "质保金")
                .getOrDefault(stage, stage);
    }

    private String nvl(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
