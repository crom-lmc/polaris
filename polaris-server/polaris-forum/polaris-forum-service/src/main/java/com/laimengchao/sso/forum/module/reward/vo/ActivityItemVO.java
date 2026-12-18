package com.laimengchao.sso.forum.module.reward.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

/**
 * 社区明细通用行：经验流水 / 我点赞的 / 谁赞我的 / 签到记录 共用。
 * kind 区分业务，title 主文案，sub 副文案，value 数值展示（经验+5/-、积分+10 等），time 展示时间。
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ActivityItemVO {

    private String kind;
    private String title;
    private String sub;
    private String value;
    private String time;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long targetId;

    /** 点赞记录用：目标类型 thread/comment */
    private String targetType;
}
