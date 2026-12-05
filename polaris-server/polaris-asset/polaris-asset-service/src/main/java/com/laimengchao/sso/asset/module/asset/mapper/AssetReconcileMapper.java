package com.laimengchao.sso.asset.module.asset.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.asset.module.asset.entity.AssetReconcile;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AssetReconcileMapper extends BaseMapper<AssetReconcile> {

    /**
     * 同期间重算必须物理清理历史记录：唯一键 (period, deleted) 无法容纳多个历史版本，
     * 逻辑删除会把在删记录写成 deleted=1，与上一次逻辑删除的记录撞键。
     */
    @Delete("DELETE FROM ast_reconcile WHERE period = #{period} AND org_code LIKE CONCAT(#{orgCode}, '%')")
    int deletePhysicalByPeriod(@Param("period") String period, @Param("orgCode") String orgCode);
}
