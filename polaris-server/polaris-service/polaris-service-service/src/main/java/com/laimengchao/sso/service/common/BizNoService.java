package com.laimengchao.sso.service.common;

/** 业务单号：统一从 settings.cfg_code_rule 取号，业务侧不自行拼写。 */
public interface BizNoService {

    /** 按业务表名取下一个单号，规则缺失时抛业务异常，不返回空串。 */
    String next(String tableName);
}
