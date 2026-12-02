package com.laimengchao.sso.openapi.module.endpoint.dto;

import com.laimengchao.sso.openapi.module.endpoint.entity.ApiOpenEndpoint;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 开放 API 目录新增/编辑请求。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ApiOpenEndpointRequest extends ApiOpenEndpoint {
}
