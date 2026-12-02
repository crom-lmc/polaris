package com.laimengchao.sso.settings.module.dict.service;

import com.laimengchao.sso.settings.module.dict.vo.DictItemVO;
import com.laimengchao.sso.settings.module.dict.vo.DictTypeVO;
import java.util.List;
import java.util.Map;

public interface DictService {

    List<DictTypeVO> listTypes(String keyword);

    DictTypeVO createType(String code, String name, String appCode, String remark);

    DictTypeVO updateType(Long id, String name, String appCode, String remark, Integer status);

    void deleteType(Long id);

    List<DictItemVO> listItems(String typeCode, Boolean includeDisabled);

    /** 管理端「全部字典项」列表：可跨类型按编码/名称/备注搜索，默认包含停用项。 */
    List<DictItemVO> listAllItems(String typeCode, String keyword, Integer status);

    /** 按「前缀-0001」格式生成下一个未使用的字典项编码。 */
    String nextItemValue(String typeCode, String prefix);

    DictItemVO createItem(String typeCode, String value, String label, Integer sort, Integer status, String remark,
                          Boolean autoCode, String prefix);

    DictItemVO updateItem(Long id, String label, Integer sort, Integer status, String remark);

    /** 字典项列表内快捷启用/停用。 */
    DictItemVO updateItemStatus(Long id, Integer status);

    void deleteItem(Long id);

    /**
     * 类型编码 → 启用项列表（value/label/sort）。类型不存在或已停用返回空列表，
     * 不抛异常——调用方拿到空列表自然走自己的兜底。
     */
    List<DictItemVO> internalItems(String typeCode);

    /** 批量：typeCodes → { code: items }，减少调用方启动时的往返次数 */
    Map<String, List<DictItemVO>> internalBatch(List<String> typeCodes);
}
