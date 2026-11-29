package com.laimengchao.sso.settings.module.approval.service;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/**
 * 审批业务点「值域」查询：给配置端提供字典类型 / 主数据表清单，给下拉提供 value/label 选项。
 * <p>
 * 值域定义本身存在业务点的 formSchema JSON 里（valueSource 字段），没有独立表；
 * 这里只负责「按定义取当前候选值」与「按值反查展示名」，不持有配置状态。
 */
public interface ValueSourceService {

    /** 可作值来源的字典类型（复用 DictService.listTypes，审批配置权限即可读） */
    JsonNode dictTypes(String keyword);

    /** 已开通数据绑定的应用 → 基址，主数据「所属应用」下拉用 */
    JsonNode entityApps();

    /** 某应用下可选的表清单 */
    JsonNode entityTables(String appCode);

    /** 某表的列元数据（挑值列 / 显示列 / 搜索列） */
    JsonNode entityColumns(String appCode, String table);

    /**
     * 统一选项查询：按 keyword 搜候选，或按 values 批量反查展示名。
     *
     * @param source 值来源定义（valueSource JSON：kind + dictType 或 entity{...}）
     * @param keyword 搜索词，与 values 二选一
     * @param values 逗号分隔的编码串，与 keyword 二选一
     * @param limit 最多返回条数，服务端钳到 1~100
     */
    List<OptionItem> options(JsonNode source, String keyword, String values, int limit);

    /** 选项条目：value 落库编码，label 界面中文 */
    record OptionItem(String value, String label) {
    }
}
