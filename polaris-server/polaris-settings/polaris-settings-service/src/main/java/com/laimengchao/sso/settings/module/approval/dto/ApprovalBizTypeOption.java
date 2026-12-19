package com.laimengchao.sso.settings.module.approval.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 审批类型下拉项：从场景注册表投影出的轻量结构。
 * <p>
 * 不直接返回 {@code BizScene}：后者带 formSchema/fieldSchema/tableBindings 等大字段，
 * 前端选类型只需要「编码 + 名称 + 归属应用」，顺带按 appCode 过滤。
 */
@Data
@AllArgsConstructor
public class ApprovalBizTypeOption {

    /** 审批类型编码，提交转签时原样回写 bizType */
    private String bizType;

    /** 场景中文名，下拉展示用；未配置时前端回退 bizType */
    private String bizName;

    /** 归属应用编码，前端按所选应用过滤；空表示未登记应用 */
    private String appCode;
}
