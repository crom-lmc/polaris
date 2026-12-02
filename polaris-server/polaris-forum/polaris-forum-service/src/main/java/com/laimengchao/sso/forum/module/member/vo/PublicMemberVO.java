package com.laimengchao.sso.forum.module.member.vo;

import com.laimengchao.sso.forum.module.badge.dto.BadgeAcquiredResponse;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class PublicMemberVO extends MemberVO {

    private List<BadgeAcquiredResponse> badges;
    private Integer followingCount;
    private Integer followersCount;
    private Boolean following;
}
