package com.laimengchao.sso.cms.module.link.dto;

import com.laimengchao.sso.cms.module.link.entity.FriendLink;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 友情链接新增/编辑请求。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FriendLinkRequest extends FriendLink {
}
