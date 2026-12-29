package com.laimengchao.sso.ai.module.ai.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.ai.module.ai.entity.AiKnowledgeChunk;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

/** AiKnowledgeChunk Mapper。 */
public interface AiKnowledgeChunkMapper extends BaseMapper<AiKnowledgeChunk> {

    /**
     * 物理删除同一原文的旧切片。
     * 唯一键 uk_ai_chunk_src 含 deleted，逻辑删除会产生 tombstone，再次逻辑删除或重建时撞键。
     */
    @Delete("DELETE FROM ai_knowledge_chunk WHERE source_key = #{sourceKey} AND source_id = #{sourceId}")
    int deletePhysicalBySource(@Param("sourceKey") String sourceKey, @Param("sourceId") String sourceId);
}
