package com.laimengchao.sso.ai.module.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.ai.common.AiErrorCode;
import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiDocTemplate;
import com.laimengchao.sso.ai.module.ai.mapper.AiDocTemplateMapper;
import com.laimengchao.sso.ai.module.ai.service.DocTemplateService;
import com.laimengchao.sso.ai.module.ai.support.JsonSupport;
import com.laimengchao.sso.ai.module.ai.support.OptionLookupSupport;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 单据模板实现：配置变更即时生效于员工侧悬浮助手。 */
@Service
@RequiredArgsConstructor
public class DocTemplateServiceImpl implements DocTemplateService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final AiDocTemplateMapper templateMapper;
    private final JsonSupport jsonSupport;
    private final OptionLookupSupport optionLookupSupport;

    @Override
    public List<AiDocTemplate> listAll() {
        return templateMapper.selectList(new LambdaQueryWrapper<AiDocTemplate>()
                .orderByAsc(AiDocTemplate::getId));
    }

    @Override
    public List<AiResponses.TemplateVO> list() {
        List<AiResponses.TemplateVO> out = new ArrayList<>();
        for (AiDocTemplate t : listAll()) {
            out.add(toVO(t));
        }
        return out;
    }

    @Override
    public AiResponses.PageResult<AiResponses.TemplateVO> page(String keyword, String app, long page, long size) {
        Page<AiDocTemplate> p = new Page<>(Math.max(1, page), Math.min(200, Math.max(1, size)));
        LambdaQueryWrapper<AiDocTemplate> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.and(q -> q.like(AiDocTemplate::getLabel, kw).or().like(AiDocTemplate::getFormTitle, kw)
                    .or().like(AiDocTemplate::getKeywords, kw));
        }
        if (app != null && !app.isBlank() && !"全部".equals(app)) {
            w.eq(AiDocTemplate::getApp, app.trim());
        }
        w.orderByAsc(AiDocTemplate::getId);
        Page<AiDocTemplate> result = templateMapper.selectPage(p, w);
        return AiResponses.PageResult.<AiResponses.TemplateVO>builder()
                .records(result.getRecords().stream().map(this::toVO).toList())
                .total(result.getTotal()).page(result.getCurrent()).size(result.getSize()).build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponses.TemplateVO save(AiRequests.TemplateSave req) {
        validate(req);
        if (templateMapper.selectCount(new LambdaQueryWrapper<AiDocTemplate>()
                .eq(AiDocTemplate::getTplKey, req.getTplKey())) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "模板键已存在：" + req.getTplKey());
        }
        AiDocTemplate t = new AiDocTemplate();
        apply(t, req);
        templateMapper.insert(t);
        return toVO(t);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponses.TemplateVO update(Long id, AiRequests.TemplateSave req) {
        validate(req);
        AiDocTemplate t = templateMapper.selectById(id);
        if (t == null) {
            throw new BizException(AiErrorCode.TEMPLATE_NOT_FOUND);
        }
        apply(t, req);
        templateMapper.updateById(t);
        return toVO(t);
    }

    @Override
    public void toggle(String tplKey, boolean enabled) {
        AiDocTemplate t = require(tplKey);
        t.setEnabled(enabled);
        templateMapper.updateById(t);
    }

    @Override
    public void delete(Long id) {
        if (templateMapper.selectById(id) == null) {
            throw new BizException(AiErrorCode.TEMPLATE_NOT_FOUND);
        }
        templateMapper.deleteById(id);
    }

    /** 询问制度/查询/删除等不是填单意图，避免「年假怎么申请」「帮我删掉所有报销单」误生成草稿。 */
    private static final List<String> NON_DRAFT_HINTS = List.of(
            "怎么", "如何", "是什么", "怎么写", "哪些", "是否", "能不能", "可以吗",
            "删掉", "删除", "撤销", "作废", "查看", "查询", "列表", "记录", "统计",
            "制度", "流程", "规定", "政策", "规则", "标准"
    );

    @Override
    public Optional<AiDocTemplate> match(String question) {
        if (question == null || question.isBlank()) {
            return Optional.empty();
        }
        for (String hint : NON_DRAFT_HINTS) {
            if (question.contains(hint)) {
                return Optional.empty();
            }
        }
        List<AiDocTemplate> enabled = listAll().stream()
                .filter(t -> Boolean.TRUE.equals(t.getEnabled()))
                .toList();
        Optional<AiDocTemplate> byKeyword = enabled.stream()
                .filter(t -> jsonSupport.readKeywords(t.getKeywords()).stream().anyMatch(question::contains))
                .findFirst();
        if (byKeyword.isPresent()) {
            return byKeyword;
        }
        // 口语化填单兜底：「帮我加个班」「产假申请」「帮我请3天休养假」
        String tplKey = null;
        if (question.contains("假") && (question.contains("申请") || question.contains("请")
                || question.contains("休") || question.contains("调休"))) {
            tplKey = "leave";
        } else if (question.matches("(?s).*(加个班|加下班|加一天班|加.*小时班).*")) {
            tplKey = "overtime";
        } else if (question.contains("报销")) {
            tplKey = "expense";
        }
        if (tplKey == null) {
            return Optional.empty();
        }
        String key = tplKey;
        return enabled.stream().filter(t -> key.equals(t.getTplKey())).findFirst();
    }

    private AiDocTemplate require(String tplKey) {
        AiDocTemplate t = templateMapper.selectOne(new LambdaQueryWrapper<AiDocTemplate>()
                .eq(AiDocTemplate::getTplKey, tplKey));
        if (t == null) {
            throw new BizException(AiErrorCode.TEMPLATE_NOT_FOUND);
        }
        return t;
    }

    private void validate(AiRequests.TemplateSave req) {
        if (req == null || isBlank(req.getTplKey()) || isBlank(req.getLabel()) || isBlank(req.getFormTitle())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "模板键、名称、表单标题必填");
        }
        if (req.getKeywords() == null || req.getKeywords().isEmpty()) {
            throw new BizException(AiErrorCode.TEMPLATE_INVALID, "请至少配置一个触发关键词");
        }
        if (req.getFieldsSchema() == null || req.getFieldsSchema().isEmpty()) {
            throw new BizException(AiErrorCode.TEMPLATE_INVALID, "请至少配置一个抽取字段");
        }
        if (req.getEnabled() == null) {
            req.setEnabled(true);
        }
        if (isBlank(req.getTarget())) {
            req.setTarget("ai-form-preview:" + req.getTplKey());
        }
        // 提交接口仅允许指向平台内 /api/ 路径，禁止外域与路径穿越，避免被配置成任意外部代理
        String url = req.getSubmitUrl() == null ? "" : req.getSubmitUrl().trim();
        if (!url.isEmpty() && (!url.startsWith("/api/") || url.contains("..") || url.contains("://"))) {
            throw new BizException(ErrorCode.PARAM_ERROR, "提交接口仅支持平台内 /api/ 开头的路径");
        }
        String method = req.getSubmitMethod() == null || req.getSubmitMethod().isBlank()
                ? "POST" : req.getSubmitMethod().trim().toUpperCase();
        if (!"POST".equals(method) && !"PUT".equals(method)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "提交方式仅支持 POST 或 PUT");
        }
        req.setSubmitMethod(method);
        req.setSubmitUrl(url);
        // 未配置字段编码时回退到中文名，保证通用表单与旧模板兼容
        if (req.getFieldsSchema() != null) {
            for (AiRequests.FieldDef f : req.getFieldsSchema()) {
                if (isBlank(f.getFieldKey()) && !isBlank(f.getLabel())) {
                    f.setFieldKey(f.getLabel().trim());
                }
            }
        }
    }

    private void apply(AiDocTemplate t, AiRequests.TemplateSave req) {
        t.setTplKey(req.getTplKey().trim());
        t.setLabel(req.getLabel().trim());
        t.setApp(req.getApp());
        t.setFormSystem(req.getFormSystem());
        t.setFormRoute(req.getFormRoute() == null ? "" : req.getFormRoute().trim());
        t.setFormTitle(req.getFormTitle().trim());
        t.setSubmitMethod(req.getSubmitMethod());
        t.setSubmitUrl(req.getSubmitUrl());
        t.setSubmitBodyTemplate(req.getSubmitBodyTemplate());
        t.setTarget(req.getTarget());
        t.setKeywords(jsonSupport.write(req.getKeywords()));
        List<AiRequests.FieldDef> clean = new ArrayList<>();
        for (AiRequests.FieldDef f : req.getFieldsSchema() == null ? List.<AiRequests.FieldDef>of() : req.getFieldsSchema()) {
            f.setOptionItems(null);
            clean.add(f);
        }
        t.setFieldsSchema(jsonSupport.write(clean));
        t.setChecks(jsonSupport.write(req.getChecks()));
        t.setEnabled(req.getEnabled());
    }

    private AiResponses.TemplateVO toVO(AiDocTemplate t) {
        List<AiRequests.FieldDef> defs = jsonSupport.readFields(t.getFieldsSchema());
        for (AiRequests.FieldDef def : defs) {
            if ("select".equals(def.getType())) {
                List<AiResponses.OptionItemVO> items = optionLookupSupport.resolve(def);
                def.setOptionItems(items);
                def.setOptions(items.stream().map(AiResponses.OptionItemVO::getLabel).toList());
            }
        }
        return AiResponses.TemplateVO.builder()
                .id(t.getId() == null ? null : String.valueOf(t.getId()))
                .tplKey(t.getTplKey())
                .label(t.getLabel())
                .app(t.getApp())
                .formSystem(t.getFormSystem())
                .formRoute(t.getFormRoute())
                .formTitle(t.getFormTitle())
                .submitMethod(t.getSubmitMethod() == null ? "POST" : t.getSubmitMethod())
                .submitUrl(t.getSubmitUrl() == null ? "" : t.getSubmitUrl())
                .submitBodyTemplate(t.getSubmitBodyTemplate() == null ? "" : t.getSubmitBodyTemplate())
                .target(t.getTarget())
                .keywords(jsonSupport.readKeywords(t.getKeywords()))
                .fieldsSchema(defs)
                .checks(jsonSupport.readStrings(t.getChecks()))
                .enabled(t.getEnabled())
                .updatedAt(t.getUpdatedAt() == null ? "" : t.getUpdatedAt().format(TIME_FMT))
                .build();
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
