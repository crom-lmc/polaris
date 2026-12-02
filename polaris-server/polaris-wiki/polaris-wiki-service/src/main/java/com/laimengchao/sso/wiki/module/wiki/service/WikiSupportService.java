package com.laimengchao.sso.wiki.module.wiki.service;

import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;

import java.util.List;
import java.util.Map;

/** 平台代理与统计：EHR 组织树、当前人、附件上传、各类统计。 */
public interface WikiSupportService {

    /** 代理 EHR 组织树，供公共组织选择弹窗。 */
    List<Map<String, Object>> orgTree();

    /** 按 AccountContext 返回当前账号与数据范围。 */
    WikiVOs.ProfileVO myProfile();

    /** 附件上传代理，落 file_id。 */
    String upload(WikiRequests.UploadBodyRequest body);

    /** 统计卡。 */
    List<WikiVOs.StatCardVO> overviewStats();

    /** 统计报表聚合：同一批可见知识只扫描一次。 */
    WikiVOs.DashboardVO dashboardStats();

    /** 近 6 个月发布/浏览趋势。 */
    List<Map<String, Object>> trend();

    /** 分类分布。 */
    List<Map<String, Object>> categoryStats();

    /** 组织节点文章数：当前可见的已发布授权知识，按 org_code 精确分组。 */
    Map<String, Long> orgArticleCounts();

    /** 空间排行（按 org_code 过滤后聚合）。 */
    List<Map<String, Object>> spaceStats();

    /** 贡献榜（按 org_code 过滤后聚合）。 */
    List<Map<String, Object>> contributors();
}
