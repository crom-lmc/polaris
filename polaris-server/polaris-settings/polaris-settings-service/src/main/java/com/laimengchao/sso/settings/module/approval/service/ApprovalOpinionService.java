package com.laimengchao.sso.settings.module.approval.service;

import com.laimengchao.sso.settings.module.approval.entity.ApprovalOpinion;

import java.util.List;

/**
 * 常用审批意见配置。
 */
public interface ApprovalOpinionService {

    /** 管理端：全部意见，按分组+排序。 */
    List<ApprovalOpinion> all();

    /** 审批端：按分组拉可用意见，含全局 + 指定应用（去重、排序）。 */
    List<ApprovalOpinion> listForUse(String groupType, String appCode);

    /** 新增/编辑（有 id 更新，无 id 新增）。 */
    ApprovalOpinion save(ApprovalOpinion opinion);

    /** 删除。 */
    void delete(Long id);
}
