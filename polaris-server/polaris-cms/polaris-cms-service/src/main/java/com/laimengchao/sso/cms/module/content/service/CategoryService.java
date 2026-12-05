package com.laimengchao.sso.cms.module.content.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.cms.module.content.dto.CategorySaveRequest;
import com.laimengchao.sso.cms.module.content.dto.TagVO;
import java.util.List;

public interface CategoryService {

    List<TagVO> listAll();

    /** 管理端分页：keyword/page/size 下推，返回 records/total（R.Page.list/total）。 */
    R.Page<TagVO> page(String keyword, int page, int size);

    void save(CategorySaveRequest req);

    void delete(Long id);
}
