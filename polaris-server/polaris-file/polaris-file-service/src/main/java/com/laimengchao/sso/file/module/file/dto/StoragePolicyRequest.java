package com.laimengchao.sso.file.module.file.dto;

import com.laimengchao.sso.file.module.file.entity.StoragePolicy;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 存储策略新增/编辑请求。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class StoragePolicyRequest extends StoragePolicy {
}
