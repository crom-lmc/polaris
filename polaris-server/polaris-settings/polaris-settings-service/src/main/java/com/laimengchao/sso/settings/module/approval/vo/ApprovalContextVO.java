package com.laimengchao.sso.settings.module.approval.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审批弹窗的渲染上下文：**页面配置 + 已经算好的字段值**。
 * <p>
 * 关键约定是「服务端算值，前端只画」：
 * <ul>
 *   <li>{@code page} 是配置器里画出来的版式（分组、列数、字段顺序、可用动作），
 *       前端照着它排版，不再自己写死「所属组织/职位/入职日期」这几行；</li>
 *   <li>{@code values} 是每个字段 <b>最终要显示的字符串</b>，
 *       取值口径（表单快照 / 实例属性 / 派生值）全在本服务定完，
 *       前端拿到直接 {@code v-for} 铺开，不参与任何计算。</li>
 * </ul>
 * 这样做的好处是权限与数据口径只有一处：审批人能不能看到某个字段、值该不该随业务变化，
 * 都在服务端判断，前端改版式不会改出「看到了不该看的数据」。
 */
@Data
public class ApprovalContextVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long instanceId;

    private String bizType;
    private String bizName;
    private String title;
    private String applicantName;
    private Integer status;
    private String statusName;

    /** 字段 key → 展示值；缺失的字段不出现在这里，前端显示占位符 */
    private Map<String, Object> values = new LinkedHashMap<>();

    /**
     * 字段 key → 中文展示名。字典 / 主数据类型的业务点在快照里存的是编码，
     * 服务端按业务点的 valueSource 反查中文写这里；前端 display() 优先取它，
     * 取不到时回退原编码。不覆盖 values，保证审批引擎与快照口径不变。
     */
    private Map<String, String> labels = new LinkedHashMap<>();

    /**
     * 表格字段 key → 行下标 → 列 key → 中文展示名。
     * 表格（format=table）里每一行的列值同样是字典 / 主数据编码（如 stage=PREPAY），
     * 顶层 labels 只覆盖扁平字段，翻译时按行逐列补这里；前端表格单元格按
     * rowLabels[表格key][行下标][列key] 优先取中文，取不到回退原值。
     * 下标与 values[表格key] 行数组一一对应，不覆盖 values，流程判定口径不变。
     */
    private Map<String, List<Map<String, String>>> rowLabels = new LinkedHashMap<>();

    /**
     * 字段 key → 附件链接列表。ATTACHMENT 类型字段的 file_ids 逗号串经 FileApi.sign
     * 签发临时 URL 后写这里；签名失败的条目跳过，全部失败时前端降级为「N 个附件」。
     */
    private Map<String, List<AttachmentLink>> attachmentUrls = new LinkedHashMap<>();

    /** 单个附件链接：展示名 + 临时预览 URL */
    public record AttachmentLink(String fileId, String name, String url) {
    }

    /**
     * 表名 → 定位模式（MAIN_ROW / BIZ_ROW / FK_LIST）。
     * 前端据此判断「表名.列名」缺值时能否降级取 values[表名] 的首行：
     * 只有 FK_LIST（档案子表）允许首行降级，BIZ_ROW/MAIN_ROW 一律用扁平键。
     * 老单没有该字段时前端保持原有兼容行为。
     */
    private Map<String, String> tableModes = new LinkedHashMap<>();

    /** 解析后的页面配置（Map 结构）；未配置时为 null，前端走内置默认版式 */
    private Map<String, Object> page;

    /** 版式类型，便于前端快速分支：SECTIONS / GRID / TEMPLATE / COMPONENT */
    private String renderMode;

    /** 配置里声明的可执行动作，前端据此显隐按钮 */
    private List<String> actions = new ArrayList<>();

    /** 当前查看人在这张单上的待办任务；没有则 null（按钮就该置灰） */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long myTaskId;
}
