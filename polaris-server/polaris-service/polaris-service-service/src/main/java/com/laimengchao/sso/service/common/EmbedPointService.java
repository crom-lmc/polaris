package com.laimengchao.sso.service.common;

/** 埋点读取：审批开关与阈值统一从 settings 读取，调用方决定默认值。 */
public interface EmbedPointService {

    /** 审批开关；读取失败默认 false（fail-close）。 */
    boolean approvalEnabled();

    /** 整数阈值；缺失或非法返回默认值。 */
    int number(String code, int defaultValue);

    /** 原始埋点值；读取失败返回 null。 */
    String raw(String code);
}
