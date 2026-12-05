package com.laimengchao.sso.contract.internal;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.contract.module.contract.entity.ContractAcceptance;
import com.laimengchao.sso.contract.module.contract.entity.ContractHeader;
import com.laimengchao.sso.contract.module.contract.entity.ContractItem;
import com.laimengchao.sso.contract.module.contract.entity.ContractMaterial;
import com.laimengchao.sso.contract.module.contract.entity.ContractPartner;
import com.laimengchao.sso.contract.module.contract.mapper.ContractAcceptanceMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractHeaderMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractItemMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractMaterialMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractPartnerMapper;
import com.laimengchao.sso.contract.module.contract.service.ContractItemService;
import com.laimengchao.sso.contract.module.contract.service.ContractService;
import com.laimengchao.sso.contract.module.contract.service.MaterialService;
import com.laimengchao.sso.contract.module.contract.service.PartnerService;
import com.laimengchao.sso.contract.module.contract.service.PaymentPlanService;
import com.laimengchao.sso.contract.module.contract.vo.ContractVOs;
import com.laimengchao.sso.contract.security.DataScopeService;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 合同域跨服务只读接口：供财务域经 contract-client 引用。
 * 无 @Permit，准入由 common 的 InternalTokenInterceptor 处理；数据范围按 X-Account-Id 解析。
 */
@RestController
@RequestMapping("/internal/contract")
@RequiredArgsConstructor
public class InternalContractController {

    /** 物料一级分类：仅 06 硬件设备类作为固定资产入库；01/02 视为耗材礼品，03~05 为服务，均不入库。 */
    private static final Map<String, String> MATERIAL_CATEGORY_LABEL = Map.of(
            "01", "办公耗材",
            "02", "礼品耗材",
            "03", "软件服务",
            "04", "外包服务",
            "05", "二开服务",
            "06", "硬件设备（资产）"
    );

    private final ContractService contractService;
    private final ContractItemService contractItemService;
    private final PartnerService partnerService;
    private final MaterialService materialService;
    private final ContractAcceptanceMapper acceptanceMapper;
    private final ContractItemMapper itemMapper;
    private final ContractHeaderMapper headerMapper;
    private final ContractPartnerMapper partnerMapper;
    private final ContractMaterialMapper materialMapper;
    private final PaymentPlanService paymentPlanService;
    private final DataScopeService dataScopeService;

    @GetMapping("/contracts")
    public R<List<ContractVOs.ContractVO>> list(
            @RequestParam(value = "type", required = false) String type,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "projectNo", required = false) String projectNo) {
        return R.ok(contractService.list(type, status, projectNo));
    }

    /**
     * 财务凭证「关联合同号」下拉。internal Feign 无登录上下文，显式传账号由合同域解析数据范围；
     * 不用 /contracts/options 以免与 /contracts/{no} 混淆。
     */
    @GetMapping("/contract-options")
    public R<List<ContractVOs.ContractVO>> options(@RequestParam(value = "accountId", required = false) Long accountId) {
        return R.ok(contractService.optionsForAccount(accountId));
    }

    /** 财务手工建应付单：按合同列出已审批待付的付款申请，显式账号解析数据范围 */
    @GetMapping("/payment-plans/payable-options")
    public R<List<ContractVOs.PaymentPlanOptionVO>> payableOptions(
            @RequestParam("contractNo") String contractNo,
            @RequestParam(value = "accountId", required = false) Long accountId) {
        return R.ok(paymentPlanService.payableOptions(contractNo, accountId));
    }

    /** 财务手工建应收单：按销售合同列出已审批待收的收款计划，显式账号解析数据范围 */
    @GetMapping("/payment-plans/receivable-options")
    public R<List<ContractVOs.PaymentPlanOptionVO>> receivableOptions(
            @RequestParam("contractNo") String contractNo,
            @RequestParam(value = "accountId", required = false) Long accountId) {
        return R.ok(paymentPlanService.receivableOptions(contractNo, accountId));
    }

    @GetMapping("/contracts/{no}")
    public R<ContractVOs.ContractVO> getByNo(@PathVariable("no") String no) {
        return R.ok(contractService.getByNo(no));
    }

    @GetMapping("/contracts/{no}/items")
    public R<List<ContractVOs.ItemVO>> items(@PathVariable("no") String no) {
        return R.ok(contractItemService.list(no));
    }

    @GetMapping("/partners")
    public R<List<ContractVOs.PartnerVO>> partners(
            @RequestParam(value = "role", required = false) String role,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "excludeBlacklisted", defaultValue = "false") boolean excludeBlacklisted) {
        return R.ok(partnerService.list(role, status, excludeBlacklisted));
    }

    /** 跨服务下拉：用显式账号解析数据范围，internal Feign 无 X-Account-Id */
    @GetMapping("/partner-options")
    public R<List<ContractVOs.PartnerVO>> partnerOptions(
            @RequestParam(value = "role", required = false) String role,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "accountId", required = false) Long accountId,
            @RequestParam(value = "excludeBlacklisted", defaultValue = "false") boolean excludeBlacklisted) {
        return R.ok(partnerService.optionsForAccount(role, status, accountId, excludeBlacklisted));
    }

    @GetMapping("/partners/{code}")
    public R<ContractVOs.PartnerVO> partner(@PathVariable("code") String code) {
        ContractPartner partner = partnerService.requireByCode(code);
        return R.ok(partnerService.toVO(partner,
                dataScopeService.hasPermission(PermissionCodes.CONTRACT_PARTNER_BANK_VIEW)));
    }

    @GetMapping("/materials/tree")
    public R<List<ContractVOs.MaterialVO>> materialTree() {
        return R.ok(materialService.tree());
    }

    @GetMapping("/materials/{code}")
    public R<ContractVOs.MaterialVO> material(@PathVariable("code") String code) {
        ContractMaterial material = materialService.requireByCode(code);
        return R.ok(materialService.detail(material.getId()));
    }

    /**
     * 验收单选项分页列表：资产入库弹窗按合同验收单选择时复用，数据范围由合同侧收口。
     * internal Feign 无 X-Account-Id，显式账号解析范围；合同/物料档案批量补齐，避免下游逐行回查。
     * 入库候选口径（采购合同 + 硬件设备类物料）已下推 SQL，total 与分页基于同一批条件。
     */
    @GetMapping("/acceptances")
    public R<PageResult<ContractVOs.AcceptanceOptionVO>> acceptances(
            @RequestParam(value = "accountId", required = false) Long accountId,
            @RequestParam(value = "page", defaultValue = "1") long page,
            @RequestParam(value = "size", defaultValue = "20") long size,
            @RequestParam(value = "keyword", required = false) String keyword) {
        String scopeCode = accountId == null ? null : dataScopeService.scopeCodeOf(accountId);
        long current = Math.max(1, page);
        long limit = Math.min(200, Math.max(1, size));
        LambdaQueryWrapper<ContractAcceptance> qw = new LambdaQueryWrapper<ContractAcceptance>();
        dataScopeService.applyOrgScope(qw, ContractAcceptance::getOrgCode, scopeCode);
        // 资产入库只允许采购合同验收单；物料一级分类 06 才是可转固资产（inboundEligible 口径）。
        // 两个条件都下推 SQL：分页与 count 一致，不能再在分页后做 Java filter。
        qw.likeRight(ContractAcceptance::getMaterialCode, "06");
        qw.apply("EXISTS (SELECT 1 FROM contract_header h WHERE h.no = contract_no AND h.type = {0})", "PURCHASE");
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            String like = "%" + kw + "%";
            qw.and(w -> w.like(ContractAcceptance::getNo, kw)
                    .or().like(ContractAcceptance::getContractNo, kw)
                    // 物料名在关联表，下推为 EXISTS + LIKE，不做分页后过滤
                    .or().apply("EXISTS (SELECT 1 FROM contract_material m WHERE m.code = material_code AND m.name LIKE {0})", like)
                    // 供应商名在合同往来单位表，同样下推
                    .or().apply("EXISTS (SELECT 1 FROM contract_header h JOIN contract_partner p ON p.code = h.partner_code "
                            + "WHERE h.no = contract_no AND p.name LIKE {0})", like));
        }
        qw.orderByDesc(ContractAcceptance::getDate);
        Page<ContractAcceptance> p = acceptanceMapper.selectPage(Page.of(current, limit), qw);
        List<ContractAcceptance> rows = p.getRecords() == null ? List.of() : p.getRecords();
        if (rows.isEmpty()) {
            return R.ok(PageResult.of(List.of(), p.getTotal(), p.getCurrent(), p.getSize()));
        }
        Set<String> contractNos = new HashSet<>();
        for (ContractAcceptance row : rows) {
            if (row.getContractNo() != null && !row.getContractNo().isBlank()) contractNos.add(row.getContractNo());
        }
        Map<String, String> partnerCodeByContractNo = new HashMap<>();
        if (!contractNos.isEmpty()) {
            LambdaQueryWrapper<ContractHeader> hq = new LambdaQueryWrapper<ContractHeader>()
                    .in(ContractHeader::getNo, contractNos);
            dataScopeService.applyOrgScope(hq, ContractHeader::getOrgCode, scopeCode);
            for (ContractHeader h : headerMapper.selectList(hq)) {
                // 资产入库只允许采购合同验收单；销售合同验收单不进入候选。
                if (!"PURCHASE".equals(h.getType())) continue;
                if (h.getPartnerCode() != null && !h.getPartnerCode().isBlank()) {
                    partnerCodeByContractNo.put(h.getNo(), h.getPartnerCode());
                }
            }
        }
        Set<String> materialCodes = new HashSet<>();
        for (ContractAcceptance row : rows) {
            if (row.getMaterialCode() != null && !row.getMaterialCode().isBlank()) materialCodes.add(row.getMaterialCode());
        }
        Map<String, String> supplierByPartnerCode = new HashMap<>();
        if (!partnerCodeByContractNo.isEmpty()) {
            LambdaQueryWrapper<ContractPartner> pq = new LambdaQueryWrapper<ContractPartner>()
                    .in(ContractPartner::getCode, new HashSet<>(partnerCodeByContractNo.values()));
            dataScopeService.applyOrgScope(pq, ContractPartner::getOrgCode, scopeCode);
            for (ContractPartner partner : partnerMapper.selectList(pq)) {
                supplierByPartnerCode.put(partner.getCode(), partner.getName());
            }
        }
        Map<String, ContractMaterial> materialByCode = new HashMap<>();
        if (!materialCodes.isEmpty()) {
            LambdaQueryWrapper<ContractMaterial> mq = new LambdaQueryWrapper<ContractMaterial>()
                    .in(ContractMaterial::getCode, materialCodes);
            dataScopeService.applyOrgScope(mq, ContractMaterial::getOrgCode, scopeCode);
            for (ContractMaterial m : materialMapper.selectList(mq)) {
                materialByCode.put(m.getCode(), m);
            }
        }
        // 转固金额取本批验收数量 × 合同清单单价，与付款进度解耦。
        // 验收单 item_id 历史上有两种口径：老数据是合同清单行号 line_no（小整数），
        // 新数据是 contract_item.id（雪花 ID）。按合同号批量取清单，双索引兜底：
        // 先按 id 命中，未命中再按 contractNo + lineNo 命中，避免单价取不到导致转固金额为 0。
        Map<Long, BigDecimal> priceById = new HashMap<>();
        Map<String, BigDecimal> priceByContractLine = new HashMap<>();
        if (!contractNos.isEmpty()) {
            LambdaQueryWrapper<ContractItem> iq = new LambdaQueryWrapper<ContractItem>()
                    .in(ContractItem::getContractNo, contractNos);
            dataScopeService.applyOrgScope(iq, ContractItem::getOrgCode, scopeCode);
            for (ContractItem item : itemMapper.selectList(iq)) {
                if (item.getPrice() == null) continue;
                priceById.put(item.getId(), item.getPrice());
                if (item.getContractNo() != null && item.getLineNo() != null) {
                    priceByContractLine.put(item.getContractNo() + "#" + item.getLineNo(), item.getPrice());
                }
            }
        }
        List<ContractVOs.AcceptanceOptionVO> vos = rows.stream().map(row -> {
            ContractVOs.AcceptanceOptionVO vo = new ContractVOs.AcceptanceOptionVO();
            vo.setNo(row.getNo());
            vo.setContractNo(row.getContractNo());
            vo.setQty(row.getQty());
            Long itemId = row.getItemId();
            BigDecimal unitPrice = priceById.get(itemId);
            if (unitPrice == null && row.getContractNo() != null && itemId != null) {
                unitPrice = priceByContractLine.get(row.getContractNo() + "#" + itemId);
            }
            BigDecimal qty = row.getQty() == null ? BigDecimal.ZERO : row.getQty();
            vo.setAmount(unitPrice == null ? BigDecimal.ZERO
                    : unitPrice.multiply(qty).setScale(2, RoundingMode.HALF_UP));
            vo.setDate(row.getDate() == null ? null : row.getDate().toString());
            String partnerCode = partnerCodeByContractNo.get(row.getContractNo());
            if (partnerCode != null) vo.setSupplierName(supplierByPartnerCode.get(partnerCode));
            ContractMaterial material = materialByCode.get(row.getMaterialCode());
            String rootCode = materialRootCode(material == null ? null : material.getCode());
            String categoryLabel = MATERIAL_CATEGORY_LABEL.getOrDefault(rootCode, "其他");
            boolean eligible = "06".equals(rootCode);
            vo.setCategoryCode(rootCode);
            vo.setCategoryName(categoryLabel);
            vo.setInboundEligible(eligible);
            vo.setInboundLabel(eligible ? "资产类 · 可入库" : categoryLabel + " · 不入库");
            if (material != null) {
                vo.setItemName(material.getName());
                vo.setSpec(material.getSpec());
                vo.setUnit(material.getUnit());
            }
            return vo;
        }).toList();
        return R.ok(PageResult.of(vos, p.getTotal(), p.getCurrent(), p.getSize()));
    }

    private static String materialRootCode(String materialCode) {
        return materialCode != null && materialCode.length() >= 2 ? materialCode.substring(0, 2) : "";
    }

    @GetMapping("/acceptances/{no}")
    public R<ContractVOs.AcceptanceVO> acceptance(@PathVariable("no") String no) {
        LambdaQueryWrapper<ContractAcceptance> qw = new LambdaQueryWrapper<ContractAcceptance>()
                .eq(ContractAcceptance::getNo, no);
        dataScopeService.applyOrgScope(qw, ContractAcceptance::getOrgCode);
        ContractAcceptance entity = acceptanceMapper.selectOne(qw.last(" LIMIT 1"));
        return entity == null ? R.ok() : R.ok(toAcceptanceVO(entity));
    }

    private ContractVOs.AcceptanceVO toAcceptanceVO(ContractAcceptance entity) {
        ContractVOs.AcceptanceVO vo = new ContractVOs.AcceptanceVO();
        vo.setId(entity.getId());
        vo.setNo(entity.getNo());
        vo.setContractNo(entity.getContractNo());
        vo.setItemId(entity.getItemId());
        vo.setMaterialCode(entity.getMaterialCode());
        vo.setQty(entity.getQty());
        vo.setDate(entity.getDate() == null ? null : entity.getDate().toString());
        vo.setResult(entity.getResult());
        vo.setStatus(entity.getStatus());
        vo.setVoucherNo(entity.getVoucherNo());
        vo.setOrgCode(entity.getOrgCode());
        return vo;
    }

    /** 财务域过账后回写验收单状态；voucherNo 为过账凭证号 */
    @PostMapping("/acceptances/{no}/posted")
    public R<Void> posted(@PathVariable("no") String no,
                          @RequestParam(value = "voucherNo", required = false) String voucherNo) {
        contractItemService.markPosted(no, voucherNo);
        return R.ok();
    }

    /**
     * 销售合同应收核销完成回调：财务域在应收单全部核销后投递，触发合同 EXECUTING→COMPLETED。
     * 幂等；条件不满足（清单未全验收/有验收单未推应收）时静默跳过。
     */
    @PostMapping("/contracts/{no}/ar-settled")
    public R<Void> arSettled(@PathVariable("no") String no) {
        contractItemService.tryCompleteOnArSettled(no);
        return R.ok();
    }

    /**
     * 财务域建应付/付款单并过账后回写付款计划：来源单据号、凭证号、状态。
     * 幂等，由财务域在凭证过账后投递。
     */
    @PostMapping("/payment-plans/{id}/writeback")
    public R<ContractVOs.PaymentPlanVO> paymentPlanWriteBack(
            @PathVariable("id") Long id,
            @RequestParam(value = "sourceDocNo", required = false) String sourceDocNo,
            @RequestParam(value = "voucherNo", required = false) String voucherNo,
            @RequestParam(value = "status", required = false) String status) {
        return R.ok(paymentPlanService.writeBack(id, sourceDocNo, voucherNo, status));
    }

    /** 财务域按 FK 单号回写累计入账金额与状态（支持同一申请分批建应付单） */
    @PostMapping("/payment-plans/by-no/{no}/writeback")
    public R<ContractVOs.PaymentPlanVO> paymentPlanWriteBackByNo(
            @PathVariable("no") String no,
            @RequestParam(value = "sourceDocNo", required = false) String sourceDocNo,
            @RequestParam(value = "voucherNo", required = false) String voucherNo,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "settledAmount", required = false) BigDecimal settledAmount) {
        return R.ok(paymentPlanService.writeBackByNo(no, sourceDocNo, voucherNo, status, settledAmount));
    }
}
