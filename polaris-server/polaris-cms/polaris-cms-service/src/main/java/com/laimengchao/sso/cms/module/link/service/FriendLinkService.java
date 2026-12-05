package com.laimengchao.sso.cms.module.link.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.cms.module.link.entity.FriendLink;
import java.util.List;

public interface FriendLinkService {

    /** 管理端：全部（含停用） */
    List<FriendLink> listAll();

    /** 管理端分页：keyword/page/size 下推，返回 records/total（R.Page.list/total）。 */
    R.Page<FriendLink> page(String keyword, int page, int size);

    /** 门户：仅启用 */
    List<FriendLink> listEnabled();

    FriendLink save(FriendLink link);

    void delete(Long id);
}
