package com.laimengchao.sso.cms.module.banner.dto;

import com.laimengchao.sso.cms.module.banner.entity.Banner;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** Banner 新增/编辑请求。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BannerRequest extends Banner {
}
