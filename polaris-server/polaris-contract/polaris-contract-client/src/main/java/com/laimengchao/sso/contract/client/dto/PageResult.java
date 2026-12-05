package com.laimengchao.sso.contract.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

/**
 * 合同服务分页壳的客户端侧映射：{@code {records, total, page, size}}。
 * 与 common 的 PageResult 字段对齐，避免 client 模块反向依赖 common。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PageResult<T> {

    private List<T> records;
    private long total;
    private long page;
    private long size;
}
