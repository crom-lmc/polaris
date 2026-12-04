package com.laimengchao.sso.service.module.service.controller;

import com.laimengchao.sso.service.module.service.dto.ServiceResponses;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.FaqSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceFaq;
import com.laimengchao.sso.service.module.service.service.ServiceFaqService;
import com.laimengchao.sso.service.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 服务台 FAQ 接口。 */
@RestController
@RequiredArgsConstructor
public class ServiceFaqController {

    private final ServiceFaqService service;

    @GetMapping("/api/service/faqs")
    @Permit(PermissionCodes.SERVICE_FAQ_LIST)
    public R<PageResult<ServiceResponses.FaqResponse>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "featured", required = false) Integer featured,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(ServiceResponses.page(service.list(keyword, featured, current, size), ServiceResponses.FaqResponse::from));
    }

    @PostMapping("/api/service/faqs")
    @Permit(PermissionCodes.SERVICE_FAQ_EDIT)
    public R<ServiceResponses.FaqResponse> create(@RequestBody FaqSaveRequest request) {
        return R.ok(ServiceResponses.FaqResponse.from(service.create(request)));
    }

    @PutMapping("/api/service/faqs/{id}")
    @Permit(PermissionCodes.SERVICE_FAQ_EDIT)
    public R<ServiceResponses.FaqResponse> update(@PathVariable("id") String id, @RequestBody FaqSaveRequest request) {
        return R.ok(ServiceResponses.FaqResponse.from(service.update(id, request)));
    }

    @PostMapping("/api/service/faqs/{id}/help")
    @Permit(PermissionCodes.SERVICE_FAQ_LIST)
    public R<Void> help(@PathVariable("id") String id) {
        service.help(id);
        return R.ok();
    }

    @DeleteMapping("/api/service/faqs/{id}")
    @Permit(PermissionCodes.SERVICE_FAQ_EDIT)
    public R<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return R.ok();
    }
}
