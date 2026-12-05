package com.laimengchao.sso.cms.module.content.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.cms.module.content.dto.TagVO;
import java.util.List;

public interface TagService {

    List<TagVO> listAll(String keyword);

    /** 管理端分页：keyword/page/size 下推，返回 records/total（R.Page.list/total）。 */
    R.Page<TagVO> page(String keyword, int page, int size);

    /** 创建（按名+orgCode 去重，存在即返回已有） */
    TagVO create(String name);

    void rename(Long id, String name);

    void delete(Long id);
}
