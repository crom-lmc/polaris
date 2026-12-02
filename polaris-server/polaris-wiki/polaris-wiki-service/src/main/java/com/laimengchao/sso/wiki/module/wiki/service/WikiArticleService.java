package com.laimengchao.sso.wiki.module.wiki.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;

import java.util.List;

/** 知识条目：公开/授权双轨列表、详情、草稿维护、提交审批与回调。 */
public interface WikiArticleService {

    /** 按视图（public/scoped）与数据权限查询列表。 */
    R.Page<WikiVOs.ArticleVO> list(String view, String keyword, String category, String status,
                                   Long dirId, String orgCode, Integer current, Integer size);

    /** 详情；文件类知识签发临时预览 URL。 */
    WikiVOs.ArticleVO detail(Long id);

    /** 下载：附件类签发 DOWNLOAD 直链，富文本/Markdown 生成 PDF 字节。 */
    WikiVOs.DownloadVO download(Long id);

    /** 新建知识：公开知识直接发布，授权知识落草稿待审批。 */
    Long create(WikiRequests.ArticleSaveRequest req);

    /** 编辑知识：公开知识可编辑已发布条目，授权知识仅草稿可编辑。 */
    void update(Long id, WikiRequests.ArticleSaveRequest req);

    /** 删除知识：公开知识可直接删除，授权知识仅草稿可删除。 */
    void delete(Long id);

    /** 公开知识直接发布或下线，不走审批。 */
    void changeStatus(Long id, String status);

    /** 提交审批；bizType 决定发布还是下线；公开知识禁止发起审批。 */
    void submit(Long id, String bizType);

    /** 反查审批实例信息；未发起返回 null。 */
    WikiVOs.ApprovalInfoVO approvalInfo(Long id);

    /** 审批终审回调，按 instanceId 与状态幂等。 */
    void handleApprovalResult(String bizId, String bizType, Boolean approved, Integer result);

    /** 概览聚合：统计卡、热门、最近更新一次返回。 */
    WikiVOs.OverviewVO overview(Integer limit);

    /** 热门知识（按浏览量，先过滤再聚合）。 */
    List<WikiVOs.ArticleVO> hot(int limit);

    /** 最近更新。 */
    List<WikiVOs.ArticleVO> recent(int limit);
}
