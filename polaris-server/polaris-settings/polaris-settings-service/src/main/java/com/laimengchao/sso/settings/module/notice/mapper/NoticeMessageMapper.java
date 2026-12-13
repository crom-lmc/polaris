package com.laimengchao.sso.settings.module.notice.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.settings.module.notice.dto.NoticeFeedQuery;
import com.laimengchao.sso.settings.module.notice.entity.NoticeMessage;
import com.laimengchao.sso.settings.module.notice.vo.NoticeFeedVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.SelectProvider;

import java.util.List;

@Mapper
public interface NoticeMessageMapper extends BaseMapper<NoticeMessage> {

    /** 消息中心 feed 真分页：站内待办/消息 + 审批待我审批合并后的总数。 */
    @SelectProvider(type = NoticeFeedSqlProvider.class, method = "countFeed")
    long countFeed(@Param("q") NoticeFeedQuery q);

    /** 消息中心 feed 真分页：当前页数据。 */
    @SelectProvider(type = NoticeFeedSqlProvider.class, method = "pageFeed")
    List<NoticeFeedVO> pageFeed(@Param("q") NoticeFeedQuery q);
}
