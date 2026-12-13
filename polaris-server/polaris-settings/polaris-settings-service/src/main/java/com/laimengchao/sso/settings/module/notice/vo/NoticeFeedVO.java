package com.laimengchao.sso.settings.module.notice.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 消息中心统一 feed 行：站内待办/消息与审批「待我审批」合成项共用的扁平结构。
 * id 对合成项由 mapper 生成负数，避免与 notice_message 雪花主键冲突。
 */
@Data
public class NoticeFeedVO {
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    private Integer kind;
    private String title;
    private String content;
    private String bizType;
    private String bizId;
    private String bizNo;
    private String applicantName;
    private String link;
    private String module;
    private String todoType;
    private String groupApp;
    private String groupName;
    private LocalDateTime readAt;
    private LocalDateTime createdAt;
    private List<NoticeAttachmentVO> attachments = List.of();
}
