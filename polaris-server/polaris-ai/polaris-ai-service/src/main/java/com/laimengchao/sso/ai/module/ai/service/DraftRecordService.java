package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiResponses;

import java.util.List;

/** AI 生成单据草稿的独立留存：生成即落库，用户带入原表单时回写状态。 */
public interface DraftRecordService {

    /** 保存一条已生成的草稿，返回记录ID；落库失败不影响问答主流程。 */
    String save(AiResponses.DraftCardVO draft, String question, String modelKey);

    /** 用户点击「去原表单核对」后标记已带入（仅本人可操作）。 */
    void markGoto(String id);

    /** 通用核对表单提交业务接口成功后标记已提交（仅本人可操作）。 */
    void markSubmitted(String id);

    /** 管理端分页查询（按账号/单据/提问/字段摘要搜索）。 */
    AiResponses.PageResult<AiResponses.DraftRecordVO> page(String keyword, long page, long size);

    /** 当前账号最近 50 条生成记录。 */
    List<AiResponses.DraftRecordVO> mine();
}
