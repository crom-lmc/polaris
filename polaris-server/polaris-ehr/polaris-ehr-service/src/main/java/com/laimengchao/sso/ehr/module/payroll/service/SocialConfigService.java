package com.laimengchao.sso.ehr.module.payroll.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.ehr.module.payroll.dto.SocialConfigRequest;
import com.laimengchao.sso.ehr.module.payroll.entity.SocialConfig;

import java.util.Map;

/** 社保配置：城市必填、部门可选；按城市+部门优先匹配，自动算员工个人扣款。 */
public interface SocialConfigService {

    R.Page<Map<String, Object>> page(String city, String status, String keyword, int page, int size);

    Map<String, Object> save(SocialConfigRequest req);

    void delete(Long id);

    /** 启用/停用城市基础配置（org_code 为空的城市通用配置） */
    Map<String, Object> updateStatus(Long id, String status);

    /** 按员工的参保城市 + 部门解析配置；无匹配返回 null */
    SocialConfig resolve(Long employeeId);

    /** 按指定城市和部门解析配置（优先精确部门）；无匹配返回 null */
    SocialConfig resolve(String city, String orgCode);

    /** 个人社保+公积金扣款合计 */
    java.math.BigDecimal socialAmount(SocialConfig c);

    /** 分项说明文本，如 养老320.00+医疗80.00... */
    String socialDetail(SocialConfig c);
}
