package com.laimengchao.sso.wiki.module.wiki.service;

import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;

import java.util.List;

/** 知识模板：新建知识时带出分类并载入正文模板，模板变更不回溯历史知识。 */
public interface WikiTemplateService {

    /** 列表；keyword 匹配名称/分类/负责人。 */
    List<WikiVOs.TemplateVO> list(String keyword, Boolean enabled);

    /** 仅启用模板，供新建知识下拉。 */
    List<WikiVOs.TemplateVO> options();

    /** 新增模板。 */
    WikiVOs.TemplateVO create(WikiRequests.TemplateSaveRequest req);

    /** 编辑模板。 */
    void update(Long id, WikiRequests.TemplateSaveRequest req);

    /** 启用/停用。 */
    void toggle(Long id, Boolean enabled);

    /** 删除模板。 */
    void delete(Long id);
}
