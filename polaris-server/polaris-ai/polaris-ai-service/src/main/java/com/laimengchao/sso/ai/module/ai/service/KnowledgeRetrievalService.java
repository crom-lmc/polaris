package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.entity.AiKnowledgeChunk;

import java.util.List;

/** 轻量 RAG 检索：ACL 硬过滤 + 关键词召回 + Top-K 摘要。 */
public interface KnowledgeRetrievalService {

    List<AiKnowledgeChunk> search(String question, int topK);

    /** 知识库中是否存在切片（用于区分「无相关命中」与「知识库为空」）。 */
    boolean hasAnyChunks();

    /** 问题是否明确指向某篇 wiki 文档，但该文档当前账号无数据权限（不泄露文档标题与内容）。 */
    boolean deniedWikiDocument(String question);
}
