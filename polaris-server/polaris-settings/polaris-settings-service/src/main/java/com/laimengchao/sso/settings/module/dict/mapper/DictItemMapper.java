package com.laimengchao.sso.settings.module.dict.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.settings.module.dict.entity.DictItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DictItemMapper extends BaseMapper<DictItem> {

    /**
     * 读取该类型下所有字典项编码（含停用项），用于自动生成编码时避让已用序号。
     * 这里刻意绕过逻辑删除过滤：删掉后再次自动编码不应重用旧序号。
     */
    @Select("SELECT `value` FROM `cfg_dict_item` WHERE `type_code` = #{typeCode}")
    List<String> selectAllValuesByType(@Param("typeCode") String typeCode);
}
