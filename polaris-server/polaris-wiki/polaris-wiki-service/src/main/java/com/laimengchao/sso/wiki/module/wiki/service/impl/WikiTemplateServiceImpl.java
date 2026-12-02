package com.laimengchao.sso.wiki.module.wiki.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.utils.AccountContext;
import com.laimengchao.sso.wiki.common.WikiErrorCode;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiTemplate;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiTemplateMapper;
import com.laimengchao.sso.wiki.module.wiki.service.WikiTemplateService;
import com.laimengchao.sso.wiki.module.wiki.support.WikiAuditSupport;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;
import com.laimengchao.sso.wiki.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/** 模板正文模板直接载入知识编辑器，模板变更不回溯已发布知识。 */
@Service
@RequiredArgsConstructor
public class WikiTemplateServiceImpl implements WikiTemplateService {

    private final WikiTemplateMapper templateMapper;
    private final DataScopeService dataScopeService;
    private final WikiAuditSupport auditSupport;

    @Override
    public List<WikiVOs.TemplateVO> list(String keyword, Boolean enabled) {
        LambdaQueryWrapper<WikiTemplate> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.and(q -> q.like(WikiTemplate::getName, kw)
                    .or().like(WikiTemplate::getCategory, kw)
                    .or().like(WikiTemplate::getOwnerName, kw));
        }
        if (enabled != null) {
            w.eq(WikiTemplate::getEnabled, enabled ? 1 : 0);
        }
        w.orderByDesc(WikiTemplate::getUpdatedAt);
        List<WikiVOs.TemplateVO> out = new ArrayList<>();
        for (WikiTemplate row : templateMapper.selectList(w)) {
            out.add(toVO(row));
        }
        return out;
    }

    @Override
    public List<WikiVOs.TemplateVO> options() {
        return list(null, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WikiVOs.TemplateVO create(WikiRequests.TemplateSaveRequest req) {
        validate(req);
        WikiTemplate row = new WikiTemplate();
        apply(row, req);
        row.setUsedCount(0);
        row.setEnabled(req.getEnabled() == null || req.getEnabled() ? 1 : 0);
        row.setOwnerName(AccountContext.getUsername() == null ? "" : AccountContext.getUsername());
        row.setOrgCode(scopeRoot());
        templateMapper.insert(row);
        auditSupport.report("TEMPLATE_CREATE", "WIKI_TEMPLATE", String.valueOf(row.getId()), row.getName());
        return toVO(row);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, WikiRequests.TemplateSaveRequest req) {
        WikiTemplate row = require(id);
        ensureDisabled(row);
        validate(req);
        apply(row, req);
        if (req.getEnabled() != null) {
            row.setEnabled(req.getEnabled() ? 1 : 0);
        }
        templateMapper.updateById(row);
        auditSupport.report("TEMPLATE_UPDATE", "WIKI_TEMPLATE", String.valueOf(id), row.getName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void toggle(Long id, Boolean enabled) {
        WikiTemplate row = require(id);
        row.setEnabled(Boolean.TRUE.equals(enabled) ? 1 : 0);
        templateMapper.updateById(row);
        auditSupport.report("TEMPLATE_TOGGLE", "WIKI_TEMPLATE", String.valueOf(id), row.getName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        WikiTemplate row = require(id);
        ensureDisabled(row);
        templateMapper.deleteById(id);
        auditSupport.report("TEMPLATE_DELETE", "WIKI_TEMPLATE", String.valueOf(id), null);
    }

    private void ensureDisabled(WikiTemplate row) {
        if (Integer.valueOf(1).equals(row.getEnabled())) {
            throw new BizException(WikiErrorCode.TEMPLATE_STATUS_INVALID, "启用的模板不可编辑或删除，请先停用");
        }
    }

    private void apply(WikiTemplate row, WikiRequests.TemplateSaveRequest req) {
        row.setName(req.getName().trim());
        row.setCategory(req.getCategory().trim());
        row.setDescription(req.getDescription() == null ? "" : req.getDescription().trim());
        row.setBodyTemplate(req.getBodyTemplate() == null ? "" : req.getBodyTemplate());
        row.setBodyFormat(normalizeBodyFormat(req.getBodyFormat()));
    }

    /** 空值/非法值一律按 RICH_TEXT，保证存量手写 HTML 模板行为不变。 */
    private String normalizeBodyFormat(String format) {
        return "MARKDOWN".equalsIgnoreCase(format) ? "MARKDOWN" : "RICH_TEXT";
    }

    private void validate(WikiRequests.TemplateSaveRequest req) {
        if (req == null || req.getName() == null || req.getName().isBlank()
                || req.getCategory() == null || req.getCategory().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "模板名称与适用分类不能为空");
        }
    }

    private WikiTemplate require(Long id) {
        WikiTemplate row = id == null ? null : templateMapper.selectById(id);
        if (row == null) {
            throw new BizException(WikiErrorCode.TEMPLATE_NOT_FOUND);
        }
        return row;
    }

    private WikiVOs.TemplateVO toVO(WikiTemplate row) {
        WikiVOs.TemplateVO vo = new WikiVOs.TemplateVO();
        vo.setId(String.valueOf(row.getId()));
        vo.setName(row.getName());
        vo.setCategory(row.getCategory());
        vo.setUsedCount(row.getUsedCount());
        vo.setEnabled(row.getEnabled() != null && row.getEnabled() == 1);
        vo.setOwnerName(row.getOwnerName());
        vo.setDescription(row.getDescription());
        vo.setBodyTemplate(row.getBodyTemplate());
        vo.setBodyFormat(normalizeBodyFormat(row.getBodyFormat()));
        vo.setUpdatedAt(row.getUpdatedAt() == null ? null : row.getUpdatedAt().toString());
        return vo;
    }

    private String scopeRoot() {
        String scope = dataScopeService.currentScopeCode();
        if (scope == null || scope.isBlank()) {
            return "";
        }
        return scope.split(",")[0].trim();
    }
}
