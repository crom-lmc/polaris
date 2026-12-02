package com.laimengchao.sso.contract.module.contract.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.contract.module.contract.dto.ContractRequests;
import com.laimengchao.sso.contract.module.contract.service.PartnerBlacklistService;
import com.laimengchao.sso.contract.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** 供应商黑名单：移入/移出均走审批中心，业务侧只提供申请与只读查询。 */
@RestController
@RequestMapping("/api/contract/partner-blacklists")
@RequiredArgsConstructor
public class PartnerBlacklistController {

    private final PartnerBlacklistService partnerBlacklistService;

    @GetMapping
    @Permit(PermissionCodes.CONTRACT_BLACKLIST_LIST)
    public R<?> page(@RequestParam(required = false) String keyword,
                     @RequestParam(required = false) String partnerCode,
                     @RequestParam(required = false) String status,
                     @RequestParam(required = false) Boolean permanent,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                     @RequestParam(defaultValue = "1") int page,
                     @RequestParam(defaultValue = "20") int size) {
        return R.ok(partnerBlacklistService.page(keyword, partnerCode, status, permanent, from, to, page, size));
    }

    @GetMapping("/active-partner-codes")
    @Permit(PermissionCodes.CONTRACT_BLACKLIST_LIST)
    public R<List<String>> activePartnerCodes() {
        return R.ok(partnerBlacklistService.activePartnerCodes());
    }

    @GetMapping("/{id}")
    @Permit(PermissionCodes.CONTRACT_BLACKLIST_LIST)
    public R<?> detail(@PathVariable("id") Long id) {
        return R.ok(partnerBlacklistService.detail(id));
    }

    @GetMapping("/{id}/approval")
    @Permit(PermissionCodes.CONTRACT_BLACKLIST_LIST)
    public R<?> approval(@PathVariable("id") Long id) {
        return R.ok(partnerBlacklistService.approvalInfo(id));
    }

    @PostMapping
    @Permit(PermissionCodes.CONTRACT_BLACKLIST_EDIT)
    public R<?> save(@RequestBody ContractRequests.PartnerBlacklistSaveRequest req) {
        return R.ok(partnerBlacklistService.save(req));
    }

    @PutMapping("/{id}")
    @Permit(PermissionCodes.CONTRACT_BLACKLIST_EDIT)
    public R<Void> update(@PathVariable("id") Long id, @RequestBody ContractRequests.PartnerBlacklistSaveRequest req) {
        partnerBlacklistService.update(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/submit")
    @Permit(PermissionCodes.CONTRACT_BLACKLIST_SUBMIT)
    public R<Void> submit(@PathVariable("id") Long id) {
        partnerBlacklistService.submit(id);
        return R.ok();
    }

    @PostMapping("/{id}/release")
    @Permit(PermissionCodes.CONTRACT_BLACKLIST_RELEASE)
    public R<Void> release(@PathVariable("id") Long id,
                           @RequestBody(required = false) ContractRequests.PartnerBlacklistReleaseRequest req) {
        partnerBlacklistService.requestRelease(id, req);
        return R.ok();
    }
}
