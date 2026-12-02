package com.laimengchao.sso.forum.module.member.mapper;

import com.laimengchao.sso.forum.module.forum.entity.ForumMember;
import com.laimengchao.sso.forum.module.forum.entity.ForumThread;
import com.laimengchao.sso.forum.module.member.dto.MemberDetailResponse;
import com.laimengchao.sso.forum.module.member.dto.MemberStatsResponse;
import com.laimengchao.sso.forum.module.member.dto.PointRankingResponse;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface MemberMapper {

    MemberDetailResponse findById(@Param("accountId") long accountId);

    int updateProfile(ForumMember values);

    MemberStatsResponse stats(@Param("accountId") long accountId);

    List<PointRankingResponse> pointRanking(@Param("limit") int limit);

    List<PointRankingResponse> levelRanking(@Param("limit") int limit);

    List<ForumThread> memberThreads(@Param("accountId") long accountId, @Param("kind") String kind);
}
