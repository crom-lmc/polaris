package com.laimengchao.sso.cms.module.banner.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.cms.module.banner.entity.Banner;
import java.util.List;

public interface BannerService {

    List<Banner> listAll();

    /** 管理端分页：keyword/page/size 下推，返回 records/total（R.Page.list/total）。 */
    R.Page<Banner> page(String keyword, int page, int size);

    Banner save(Banner banner);

    void delete(Long id);
}
