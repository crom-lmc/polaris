package com.laimengchao.sso.contract.module.contract.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.contract.module.contract.dto.ContractRequests;
import com.laimengchao.sso.contract.module.contract.service.PaymentPlanService;
import com.laimengchao.sso.contract.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** 合同付款计划：发起申请不生成 YS/FK 单号，由财务域建单后回写。 */
@RestController
@RequestMapping("/api/contract/payment-plans")
@RequiredArgsConstructor
public class PaymentPlanController {

    private final PaymentPlanService planService;

    /** 收付款计划全局分页：菜单固定 direction，from/to 按创建日期过滤，清空表示不限 */
    @GetMapping
    @Permit(PermissionCodes.CONTRACT_PAYMENT_LIST)
    public R<?> page(@RequestParam(required = false) String direction,
                     @RequestParam(required = false) String contractNo,
                     @RequestParam(required = false) String status,
                     @RequestParam(required = false) String keyword,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                     @RequestParam(defaultValue = "1") int page,
                     @RequestParam(defaultValue = "20") int size) {
        return R.ok(planService.page(direction, contractNo, status, keyword, from, to, page, size));
    }

    /** 顶部统计：与列表同筛选 + 数据范围全量聚合，与分页无关 */
    @GetMapping("/stats")
    @Permit(PermissionCodes.CONTRACT_PAYMENT_LIST)
    public R<?> stats(@RequestParam(required = false) String direction,
                      @RequestParam(required = false) String contractNo,
                      @RequestParam(required = false) String status,
                      @RequestParam(required = false) String keyword,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return R.ok(planService.stats(direction, contractNo, status, keyword, from, to));
    }

    @GetMapping("/contract/{contractNo}")
    @Permit(PermissionCodes.CONTRACT_PAYMENT_LIST)
    public R<?> list(@PathVariable("contractNo") String contractNo,
                     @RequestParam(value = "direction", required = false) String direction) {
        return R.ok(planService.list(contractNo, direction));
    }

    /** 已被付款申请占用的清单行（前端到货清单行下拉据此过滤，雪花 ID 用 String） */
    @GetMapping("/contract/{contractNo}/applied-items")
    @Permit(PermissionCodes.CONTRACT_PAYMENT_LIST)
    public R<?> appliedItems(@PathVariable("contractNo") String contractNo,
                             @RequestParam(value = "excludeId", required = false) Long excludeId) {
        return R.ok(planService.appliedItemIds(contractNo, excludeId));
    }

    @PostMapping("/contract/{contractNo}")
    @Permit(PermissionCodes.CONTRACT_PAYMENT_EDIT)
    public R<?> save(@PathVariable("contractNo") String contractNo,
                     @RequestBody ContractRequests.PaymentPlanSaveRequest req) {
        return R.ok(planService.save(contractNo, req));
    }

    @PutMapping("/{id}")
    @Permit(PermissionCodes.CONTRACT_PAYMENT_EDIT)
    public R<Void> update(@PathVariable("id") Long id,
                          @RequestBody ContractRequests.PaymentPlanSaveRequest req) {
        planService.update(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/apply")
    @Permit(PermissionCodes.CONTRACT_PAYMENT_EDIT)
    public R<?> apply(@PathVariable("id") Long id,
                      @RequestBody(required = false) ContractRequests.PaymentApplyRequest req) {
        return R.ok(planService.apply(id, req));
    }

    @DeleteMapping("/{id}")
    @Permit({PermissionCodes.CONTRACT_PAYMENT_PURCHASE_DELETE, PermissionCodes.CONTRACT_PAYMENT_SALES_DELETE, PermissionCodes.CONTRACT_PAYMENT_EDIT})
    public R<Void> delete(@PathVariable("id") Long id) {
        planService.delete(id);
        return R.ok();
    }

    /** 已发起审批的付款计划查看审批信息（复用 settings 审批中心；未发起时 data=null） */
    @GetMapping("/{id}/approval")
    @Permit(PermissionCodes.CONTRACT_PAYMENT_LIST)
    public R<?> approvalInfo(@PathVariable("id") Long id) {
        return R.ok(planService.approvalInfo(id));
    }
}
