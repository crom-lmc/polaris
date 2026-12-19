package com.laimengchao.sso.settings.module.approval.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.settings.common.SettingsErrorCode;
import com.laimengchao.sso.settings.module.approval.entity.ApprovalOpinion;
import com.laimengchao.sso.settings.module.approval.mapper.ApprovalOpinionMapper;
import com.laimengchao.sso.settings.module.approval.service.ApprovalOpinionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ApprovalOpinionServiceImpl implements ApprovalOpinionService {

    private final ApprovalOpinionMapper mapper;

    @Override
    public List<ApprovalOpinion> all() {
        return mapper.selectList(Wrappers.<ApprovalOpinion>lambdaQuery()
                .orderByAsc(ApprovalOpinion::getGroupType, ApprovalOpinion::getSort));
    }

    @Override
    public List<ApprovalOpinion> listForUse(String groupType, String appCode) {
        List<ApprovalOpinion> rows = mapper.selectList(Wrappers.<ApprovalOpinion>lambdaQuery()
                .eq(ApprovalOpinion::getEnabled, 1)
                .eq(groupType != null && !groupType.isBlank(), ApprovalOpinion::getGroupType, groupType)
                .orderByAsc(ApprovalOpinion::getSort));
        // 全局 + 指定应用，按 id 去重（全局在前，应用专属在后）
        Map<Long, ApprovalOpinion> merged = new LinkedHashMap<>();
        for (ApprovalOpinion o : rows) {
            if (o.getAppCode() == null || o.getAppCode().isBlank()) {
                merged.putIfAbsent(o.getId(), o);
            }
        }
        if (appCode != null && !appCode.isBlank()) {
            for (ApprovalOpinion o : rows) {
                if (appCode.equals(o.getAppCode())) {
                    merged.putIfAbsent(o.getId(), o);
                }
            }
        }
        List<ApprovalOpinion> out = new ArrayList<>(merged.values());
        out.sort(Comparator.comparing(o -> o.getSort() == null ? Integer.MAX_VALUE : o.getSort()));
        return out;
    }

    @Override
    public ApprovalOpinion save(ApprovalOpinion opinion) {
        if (opinion.getGroupType() == null || opinion.getContent() == null || opinion.getContent().isBlank()) {
            throw new BizException(SettingsErrorCode.APPROVAL_STEP_INVALID, "分组与意见内容不能为空");
        }
        opinion.setAppCode(opinion.getAppCode() == null || opinion.getAppCode().isBlank() ? null : opinion.getAppCode().trim());
        opinion.setEnabled(opinion.getEnabled() == null ? 1 : opinion.getEnabled());
        opinion.setSort(opinion.getSort() == null ? 0 : opinion.getSort());
        if (opinion.getId() == null) {
            mapper.insert(opinion);
        } else {
            if (mapper.selectById(opinion.getId()) == null) {
                throw new BizException(SettingsErrorCode.APPROVAL_OPINION_NOT_FOUND);
            }
            mapper.updateById(opinion);
        }
        return opinion;
    }

    @Override
    public void delete(Long id) {
        mapper.deleteById(id);
    }
}
