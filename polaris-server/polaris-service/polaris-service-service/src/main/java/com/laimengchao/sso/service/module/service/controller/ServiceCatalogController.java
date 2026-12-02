package com.laimengchao.sso.service.module.service.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.module.service.dto.ServiceResponses;
import com.laimengchao.sso.service.module.service.service.ServiceTicketService;
import com.laimengchao.sso.service.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 服务目录：分类与事项均来自 settings 字典，按分类码前缀联动。 */
@RestController
@RequestMapping("/api/service/catalog")
@RequiredArgsConstructor
public class ServiceCatalogController {

    private final ServiceTicketService ticketService;

    @GetMapping
    @Permit(value = {PermissionCodes.SERVICE_CATALOG_LIST, PermissionCodes.SERVICE_SUBMIT_CREATE})
    public R<ServiceResponses.CatalogResponse> catalog(@RequestParam(value = "category", required = false) String category) {
        return R.ok(ticketService.catalog(category));
    }
}
