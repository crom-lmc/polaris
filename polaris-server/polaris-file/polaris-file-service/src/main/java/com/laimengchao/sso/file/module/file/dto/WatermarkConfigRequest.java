package com.laimengchao.sso.file.module.file.dto;

import com.laimengchao.sso.file.module.file.entity.WatermarkConfig;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 水印配置新增/编辑请求。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class WatermarkConfigRequest extends WatermarkConfig {
}
