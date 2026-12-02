package com.laimengchao.sso.wiki.module.wiki.service;

import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;

import java.util.List;

/** 公开知识自建目录：仅创建人可重命名/删除，不按组织过滤。 */
public interface WikiDirService {

    /** 全量目录扁平列表，前端自行组树。 */
    List<WikiVOs.DirVO> tree();

    /** 新建目录。 */
    WikiVOs.DirVO create(WikiRequests.DirSaveRequest req);

    /** 重命名目录（仅创建人）。 */
    void rename(Long id, WikiRequests.DirSaveRequest req);

    /** 删除目录及其子目录（仅创建人），目录内文章移入未分类。 */
    void delete(Long id);

    /** 目录及其所有子孙 ID，供公开知识按目录筛选。 */
    List<Long> descendantIds(Long rootId);
}
