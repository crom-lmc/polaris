package com.laimengchao.sso.service.module.service.dto;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse;
import com.laimengchao.sso.service.module.service.entity.ServiceAssignmentRule;
import com.laimengchao.sso.service.module.service.entity.ServiceFaq;
import com.laimengchao.sso.service.module.service.entity.ServiceSatisfaction;
import com.laimengchao.sso.service.module.service.entity.ServiceTicket;
import com.laimengchao.sso.service.module.service.entity.ServiceTicketLog;
import com.laimengchao.sso.service.module.service.entity.ServiceTodo;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/** 服务台 Controller 响应对象集中放置，Controller 不直接返回 Entity/Map/DTO。 */
public final class ServiceResponses {

    private ServiceResponses() {
    }

    public static <T, R> PageResult<R> page(PageResult<T> page, Function<T, R> converter) {
        if (page == null) {
            return null;
        }
        List<R> records = page.getRecords() == null ? List.of() : page.getRecords().stream().map(converter).toList();
        return PageResult.of(records, page.getTotal(), page.getPage(), page.getSize());
    }

    @Data
    public static class TicketResponse {
        private String id;
        private String no;
        private String title;
        private String category;
        private String itemCode;
        private String itemName;
        private String kind;
        private String urgency;
        private String description;
        /** 附件 file_id（逗号分隔），前端凭此换签名预览地址。 */
        private String fileIds;
        private String applicantId;
        private String applicantName;
        private String deptName;
        private String orgCode;
        private String handlerName;
        private String status;
        private String sourceNo;
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm")
        private LocalDateTime expectDate;
        /** 创建/更新时间：工作台「今日新增」、近 7 日工单量按创建时间派生，不能让前端猜。 */
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        /** SLA 展示文本：阈值 + 首次响应状态/剩余时长，无配置时为空由前端显示「—」。 */
        private String slaText;
        /** SLA 是否已超时，供列表标红。 */
        private boolean slaOverdue;
        /** 本工单的发起人评价摘要（坐席无满意度列表权限，靠工单接口带出；仅本工单一条）。 */
        private SatisfactionResponse rating;

        public static TicketResponse from(ServiceTicket e) {
            TicketResponse r = new TicketResponse();
            BeanUtils.copyProperties(e, r, "id", "rating");
            r.setId(id(e.getId()));
            if (e.getRating() != null) r.setRating(SatisfactionResponse.from(e.getRating()));
            return r;
        }
    }

    /** 工单处理记录：NOTE 为富文本 HTML，其余为系统流转留痕。 */
    @Data
    public static class TicketLogResponse {
        private String id;
        private String action;
        private String operatorName;
        /** APPLICANT / AGENT / SYSTEM，前端据此排左右对话气泡。 */
        private String role;
        private String note;
        /** 处理记录附件：按 fileIds 实时签名的预览链接，不落库 URL。 */
        private List<AttachmentVO> attachments;
        private LocalDateTime createdAt;

        public static TicketLogResponse from(ServiceTicketLog e, String role, List<AttachmentVO> attachments) {
            TicketLogResponse r = new TicketLogResponse();
            r.setId(id(e.getId()));
            r.setAction(e.getAction());
            r.setOperatorName(e.getOperatorName());
            r.setRole(role);
            r.setNote(e.getNote());
            r.setAttachments(attachments == null ? List.of() : attachments);
            r.setCreatedAt(e.getCreatedAt());
            return r;
        }
    }

    /** 附件预览项：文件名来自文件服务元数据，URL 为临时签名地址，不落业务表。 */
    @Data
    public static class AttachmentVO {
        private String fileId;
        private String name;
        private String url;
    }

    @Data
    public static class AssignmentRuleResponse {
        private String id;
        private String name;
        private String itemCode;
        private List<String> itemCodes;
        private List<String> deptNames;
        private Integer priority;
        private String handlerName;
        private String handlerOrg;
        private Integer enabled;
        private String orgCode;

        public static AssignmentRuleResponse from(ServiceAssignmentRule e) {
            AssignmentRuleResponse r = new AssignmentRuleResponse();
            BeanUtils.copyProperties(e, r, "id", "itemCodes", "deptNames");
            r.setId(id(e.getId()));
            r.setItemCodes(split(e.getItemCodes()));
            r.setDeptNames(split(e.getDeptNames()));
            return r;
        }
    }

    @Data
    public static class SatisfactionResponse {
        private String id;
        private String ticketId;
        private String ticketNo;
        private Integer score;
        private String comment;
        /** 多选标签：库里英文逗号分隔，出参拆成列表。 */
        private List<String> tags;
        private String raterName;
        private String orgCode;
        /** 处理坐席与评价时间：按工单反查填充，评价明细表直接展示。 */
        private String handlerName;
        private LocalDateTime createdAt;

        public static SatisfactionResponse from(ServiceSatisfaction e) {
            SatisfactionResponse r = new SatisfactionResponse();
            BeanUtils.copyProperties(e, r, "id", "ticketId", "tags");
            r.setId(id(e.getId()));
            r.setTicketId(e.getTicketId() == null ? "" : String.valueOf(e.getTicketId()));
            r.setTags(split(e.getTags()));
            return r;
        }
    }

    @Data
    public static class FaqResponse {
        private String id;
        private String question;
        private String answer;
        private String itemCode;
        private Integer helpCount;
        private Integer featured;
        private Integer enabled;
        private String orgCode;

        public static FaqResponse from(ServiceFaq e) {
            FaqResponse r = new FaqResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            return r;
        }
    }

    @Data
    public static class TodoResponse {
        private String id;
        private String no;
        private String title;
        private String source;
        private String sourceNo;
        private String status;
        private String orgCode;

        public static TodoResponse from(ServiceTodo e) {
            TodoResponse r = new TodoResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            return r;
        }
    }

    @Data
    public static class CatalogItemResponse {
        private String value;
        private String label;
        private String category;
        private String remark;
    }

    @Data
    public static class CatalogResponse {
        private List<CatalogItemResponse> categories;
        private List<CatalogItemResponse> items;
    }

    @Data
    public static class DashboardResponse {
        private long total;
        private long waiting;
        private long processing;
        private long resolved;
        private long mine;
        /** 平均首次受理时长（分钟）：创建 → 首次派单/认领/发言，无样本返回 null。 */
        private Double avgResponseMinutes;
        /** 平均解决时长（小时）：创建 → 首次 RESOLVE，无样本返回 null。 */
        private Double avgResolveHours;
        /** 一次解决率（%）：已解决工单中解决后无催办/补充沟通/重开的比例。 */
        private Double firstSolveRate;
        private long responseSample;
        private long resolveSample;
        private long firstSolveSample;
        /** SLA 达标率（%）：首次响应耗时不超过阈值即达标；阈值取 settings 的事项→分类→全局，无配置或无样本返回 null。 */
        private Double slaRate;
        /** SLA 达标样本：有首次响应且解析到阈值的工单数。 */
        private long slaSample;
        /** SLA 达标工单数。 */
        private long slaMet;
        /** 本月 SLA 达标率（%）：按工单创建时间落在本月过滤，口径同 slaRate。 */
        private Double slaMonthRate;
        private long slaMonthSample;
        private long slaMonthMet;
    }

    /** 概览聚合：状态分布/趋势/热门事项/坐席工作量/满意度，由 SQL 全量聚合，供真分页页面统计卡片使用。 */
    @Data
    public static class OverviewResponse {
        private long total;
        private long waiting;
        private long processing;
        private long pending;
        private long done;
        private long closed;
        private long urgent;
        private long today;
        /** 当前账号作为申请人的状态计数（我的工单页签）。 */
        private long mineAll;
        private long mineProgress;
        private long minePending;
        private long mineDone;
        /** 当前账号作为接单人的在处理数（工单池「我处理中」页签）。 */
        private long myHandle;
        /** 最近 7 天 [{date:'MM/dd', count:n}]，日期由 Java 补齐 0 值。 */
        private List<LabelCount> weeklyBars;
        /** 最近 7 个自然周 [{date:'MM/dd', count:n}]，date 为周起始日。 */
        private List<LabelCount> weeklyTrend;
        /** 热门事项全量 [{name,count}]，按工单数倒序，卡片展示 Top5、弹窗展示全部。 */
        private List<NameCount> hotServices;
        /** 坐席工作量全量 [{name,count,active}]，按总量倒序，卡片展示 Top5、弹窗展示全部。 */
        private List<HandlerLoad> agentWorkload;
        private long ratings;
        private String score;
        private long ratedTickets;
        private String coverage;
        private long fiveCount;
        private String fiveRate;
        private long badCount;
        /** 评分分布 [[star,percent]]，只保留有样本项。 */
        private List<List<Object>> scoreDist;
        /** 各大类平均分 [[group,avg]]。 */
        private List<List<Object>> groupScore;
    }

    @Data
    public static class LabelCount {
        private String date;
        private long count;
        public LabelCount(String date, long count) { this.date = date; this.count = count; }
    }

    @Data
    public static class NameCount {
        private String name;
        private long count;
        public NameCount(String name, long count) { this.name = name; this.count = count; }
    }

    @Data
    public static class HandlerLoad {
        private String name;
        private long count;
        private long active;
        public HandlerLoad(String name, long count, long active) {
            this.name = name; this.count = count; this.active = active;
        }
    }

    @Data
    public static class ApprovalInfoResponse {
        private String instanceId;
        private String bizType;
        private String bizNo;
        private String title;
        private Integer status;
        private String statusName;
        private String applicantName;
        private String createdAt;
        private String finishedAt;

        public static ApprovalInfoResponse from(ApprovalInstanceResponse inst) {
            if (inst == null) {
                return null;
            }
            ApprovalInfoResponse r = new ApprovalInfoResponse();
            r.setInstanceId(inst.getId() == null ? "" : String.valueOf(inst.getId()));
            r.setBizType(inst.getBizType());
            r.setBizNo(inst.getBizNo());
            r.setTitle(inst.getTitle());
            r.setStatus(inst.getStatus());
            r.setStatusName(inst.getStatusName());
            r.setApplicantName(inst.getApplicantName());
            r.setCreatedAt(inst.getCreatedAt() == null ? null : inst.getCreatedAt().toString());
            r.setFinishedAt(inst.getFinishedAt() == null ? null : inst.getFinishedAt().toString());
            return r;
        }
    }

    @Data
    public static class SsoExchangeResponse {
        private String accessToken;
        private String refreshToken;
        private String tokenType;
        private Long expiresIn;

        public static SsoExchangeResponse of(java.util.Map<String, Object> source) {
            SsoExchangeResponse r = new SsoExchangeResponse();
            if (source == null) {
                return r;
            }
            r.setAccessToken((String) source.get("accessToken"));
            r.setRefreshToken((String) source.get("refreshToken"));
            r.setTokenType((String) source.get("tokenType"));
            Object expiresIn = source.get("expiresIn");
            if (expiresIn instanceof Number number) {
                r.setExpiresIn(number.longValue());
            } else if (expiresIn != null && !expiresIn.toString().isBlank()) {
                try {
                    r.setExpiresIn(Long.valueOf(expiresIn.toString()));
                } catch (NumberFormatException ignored) {
                    r.setExpiresIn(null);
                }
            }
            return r;
        }
    }

    private static String id(Long id) {
        return id == null ? "" : String.valueOf(id);
    }

    private static List<String> split(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(v -> !v.isEmpty())
                .distinct()
                .toList();
    }
}
