package com.laimengchao.sso.ai.module.ai.controller;

import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.service.BusinessRecordSourceService;
import com.laimengchao.sso.ai.module.ai.service.DocTemplateService;
import com.laimengchao.sso.ai.module.ai.service.DraftRecordService;
import com.laimengchao.sso.ai.module.ai.service.KnowledgeSyncService;
import com.laimengchao.sso.ai.module.ai.service.ModelConfigService;
import com.laimengchao.sso.ai.module.ai.service.SourceConfigService;
import com.laimengchao.sso.ai.module.ai.service.UsageLogService;
import com.laimengchao.sso.ai.security.Permit;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import lombok.RequiredArgsConstructor;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** AI 页面接口：所有页面与按钮均按权限控制，不区分员工侧与管理端。 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiAdminController {

    private final ModelConfigService modelConfigService;
    private final SourceConfigService sourceConfigService;
    private final KnowledgeSyncService syncService;
    private final DocTemplateService templateService;
    private final UsageLogService usageLogService;
    private final DraftRecordService draftRecordService;
    private final BusinessRecordSourceService recordSourceService;

    @GetMapping("/overview")
    @Permit(PermissionCodes.AI_OVERVIEW_VIEW)
    public R<AiResponses.OverviewVO> overview() {
        return R.ok(usageLogService.overview());
    }

    @GetMapping("/models")
    @Permit(PermissionCodes.AI_MODEL_VIEW)
    public R<AiResponses.PageResult<AiResponses.ModelVO>> models(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return R.ok(modelConfigService.page(keyword, page, size));
    }

    @PostMapping("/models")
    @Permit(PermissionCodes.AI_MODEL_EDIT)
    public R<AiResponses.ModelVO> createModel(@RequestBody AiRequests.ModelSave req) {
        return R.ok(modelConfigService.save(req));
    }

    @PutMapping("/models/{id}")
    @Permit(PermissionCodes.AI_MODEL_EDIT)
    public R<AiResponses.ModelVO> updateModel(@PathVariable Long id, @RequestBody AiRequests.ModelSave req) {
        return R.ok(modelConfigService.update(id, req));
    }

    @DeleteMapping("/models/{id}")
    @Permit(PermissionCodes.AI_MODEL_EDIT)
    public R<Void> deleteModel(@PathVariable Long id) {
        modelConfigService.delete(id);
        return R.ok();
    }

    @PostMapping("/models/{modelKey}/test")
    @Permit(PermissionCodes.AI_MODEL_EDIT)
    public R<AiResponses.ModelVO> testModel(@PathVariable String modelKey) {
        return R.ok(modelConfigService.test(modelKey));
    }

    @GetMapping("/sources")
    @Permit(PermissionCodes.AI_SOURCE_VIEW)
    public R<AiResponses.PageResult<AiResponses.SourceVO>> sources(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return R.ok(sourceConfigService.page(keyword, page, size));
    }

    @PatchMapping("/sources/{sourceKey}/enabled")
    @Permit(PermissionCodes.AI_SOURCE_EDIT)
    public R<AiResponses.SourceVO> toggleSource(@PathVariable String sourceKey,
                                                @RequestBody AiRequests.ToggleRequest req) {
        return R.ok(sourceConfigService.toggle(sourceKey, Boolean.TRUE.equals(req.getEnabled())));
    }

    @PostMapping("/sources/{sourceKey}/sync")
    @Permit(PermissionCodes.AI_SOURCE_EDIT)
    public R<Void> syncSource(@PathVariable String sourceKey) {
        syncService.sync(sourceKey, "MANUAL");
        return R.ok();
    }

    @PostMapping("/sources/sync-all")
    @Permit(PermissionCodes.AI_SOURCE_EDIT)
    public R<Void> syncAll() {
        syncService.syncAll("MANUAL");
        return R.ok();
    }

    @GetMapping("/chunks")
    @Permit(PermissionCodes.AI_SOURCE_VIEW)
    public R<AiResponses.PageResult<AiResponses.ChunkVO>> chunks(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return R.ok(syncService.chunks(keyword, page, size));
    }

    @GetMapping("/templates")
    @Permit(PermissionCodes.AI_TEMPLATE_VIEW)
    public R<AiResponses.PageResult<AiResponses.TemplateVO>> templates(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String app,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return R.ok(templateService.page(keyword, app, page, size));
    }

    @PostMapping("/templates")
    @Permit(PermissionCodes.AI_TEMPLATE_EDIT)
    public R<AiResponses.TemplateVO> createTemplate(@RequestBody AiRequests.TemplateSave req) {
        return R.ok(templateService.save(req));
    }

    @PutMapping("/templates/{id}")
    @Permit(PermissionCodes.AI_TEMPLATE_EDIT)
    public R<AiResponses.TemplateVO> updateTemplate(@PathVariable Long id,
                                                    @RequestBody AiRequests.TemplateSave req) {
        return R.ok(templateService.update(id, req));
    }

    @PatchMapping("/templates/{tplKey}/enabled")
    @Permit(PermissionCodes.AI_TEMPLATE_EDIT)
    public R<Void> toggleTemplate(@PathVariable String tplKey, @RequestBody AiRequests.ToggleRequest req) {
        templateService.toggle(tplKey, Boolean.TRUE.equals(req.getEnabled()));
        return R.ok();
    }

    @DeleteMapping("/templates/{id}")
    @Permit(PermissionCodes.AI_TEMPLATE_EDIT)
    public R<Void> deleteTemplate(@PathVariable Long id) {
        templateService.delete(id);
        return R.ok();
    }

    @GetMapping("/usage")
    @Permit(PermissionCodes.AI_USAGE_VIEW)
    public R<AiResponses.PageResult<AiResponses.UsageVO>> usage(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return R.ok(usageLogService.page(keyword, page, size));
    }

    /** 表单记录：AI 生成的单据草稿留存，按账号/单据/字段查询。 */
    @GetMapping("/drafts")
    @Permit(PermissionCodes.AI_DRAFT_VIEW)
    public R<AiResponses.PageResult<AiResponses.DraftRecordVO>> drafts(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size) {
        return R.ok(draftRecordService.page(keyword, page, size));
    }

    /** 业务单据检索源：纯配置接入业务系统，含数据权限与详情回跳。 */
    @GetMapping("/record-sources")
    @Permit(PermissionCodes.AI_TEMPLATE_VIEW)
    public R<List<AiResponses.RecordSourceVO>> recordSources() {
        return R.ok(recordSourceService.list());
    }

    @PostMapping("/record-sources")
    @Permit(PermissionCodes.AI_TEMPLATE_EDIT)
    public R<AiResponses.RecordSourceVO> createRecordSource(@RequestBody AiRequests.RecordSourceSave req) {
        return R.ok(recordSourceService.save(req));
    }

    @PutMapping("/record-sources/{id}")
    @Permit(PermissionCodes.AI_TEMPLATE_EDIT)
    public R<AiResponses.RecordSourceVO> updateRecordSource(@PathVariable Long id,
                                                            @RequestBody AiRequests.RecordSourceSave req) {
        return R.ok(recordSourceService.update(id, req));
    }

    @DeleteMapping("/record-sources/{id}")
    @Permit(PermissionCodes.AI_TEMPLATE_EDIT)
    public R<Void> deleteRecordSource(@PathVariable Long id) {
        recordSourceService.delete(id);
        return R.ok();
    }

    @PatchMapping("/record-sources/{id}/enabled")
    @Permit(PermissionCodes.AI_TEMPLATE_EDIT)
    public R<Void> toggleRecordSource(@PathVariable Long id, @RequestParam boolean enabled) {
        recordSourceService.toggle(id, enabled);
        return R.ok();
    }
}
