package com.laimengchao.sso.service.module.service.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 服务台请求对象集中放置，避免每个接口一个空壳类。 */
public final class ServiceRequests {

    private ServiceRequests() {
    }

    @Data
    public static class TicketSaveRequest {
        private String title;
        private String category;
        private String itemCode;
        private String itemName;
        private String kind;
        private String urgency;
        private String description;
        /** 附件 file_id 列表（逗号分隔落库，本体由统一文件服务托管）。 */
        private String fileIds;
        private String deptName;
        private String orgCode;
        private String handlerName;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
        private LocalDateTime expectDate;
        private String sourceNo;
    }

    @Data
    public static class TicketActionRequest {
        private String note;
        private String handlerName;
    }

    /** 附件上传代理入参：base64 内容，业务服务不接收二进制。 */
    @Data
    public static class UploadBodyRequest {
        private String originalName;
        private String contentType;
        private String content;
    }

    @Data
    public static class BatchAssignRequest {
        private List<String> ticketIds;
        private String handlerName;
        private String note;
    }

    @Data
    public static class TicketNoteRequest {
        private String note;
        /** 展示用发言人名（中文昵称）；为空时服务端回退登录名。 */
        private String operatorName;
        /** 本条处理记录附带的 file_id（逗号分隔），随日志一起落库并在读取时签名预览。 */
        private String fileIds;
    }

    @Data
    public static class AssignmentRuleSaveRequest {
        private String name;
        /** 存量单事项编码，兼容旧规则；新规则使用 itemCodes。 */
        private String itemCode;
        private List<String> itemCodes;
        private List<String> deptNames;
        private Integer priority;
        private String handlerName;
        private String handlerOrg;
        private Integer enabled;
        private String orgCode;
    }

    @Data
    public static class SatisfactionSaveRequest {
        /** 雪花 ID 必须以字符串接收，避免前端 number 转换丢精度。 */
        private String ticketId;
        private Integer score;
        private String comment;
        /** 多选标签（来源 settings 字典 service.satisfaction_tag），落库为英文逗号分隔。 */
        private List<String> tags;
        private String raterName;
        private String orgCode;
    }

    @Data
    public static class FaqSaveRequest {
        private String question;
        private String answer;
        private String itemCode;
        private Integer helpCount;
        private Integer featured;
        private Integer enabled;
        private String orgCode;
    }

    @Data
    public static class TodoSaveRequest {
        private String title;
        private String source;
        private String sourceNo;
        private String status;
        private String orgCode;
    }
}
