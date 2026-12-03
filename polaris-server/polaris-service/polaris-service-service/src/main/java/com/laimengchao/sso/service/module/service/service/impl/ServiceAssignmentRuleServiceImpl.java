package com.laimengchao.sso.service.module.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.AssignmentRuleSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceAssignmentRule;
import com.laimengchao.sso.service.module.service.mapper.ServiceAssignmentRuleMapper;
import com.laimengchao.sso.service.module.service.service.ServiceAssignmentRuleService;
import com.laimengchao.sso.service.module.service.support.ServiceExtensionSupport;
import com.laimengchao.sso.service.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/** 服务台分派规则实现：指定人负责的事项类型与部门范围。 */
@Service
@RequiredArgsConstructor
public class ServiceAssignmentRuleServiceImpl implements ServiceAssignmentRuleService {

    private final ServiceAssignmentRuleMapper mapper;
    private final DataScopeService dataScopeService;
    private final ServiceExtensionSupport support;

    @Override
    public PageResult<ServiceAssignmentRule> list(String keyword, String status, long current, long size) {
        String kw = trimToNull(keyword);
        LambdaQueryWrapper<ServiceAssignmentRule> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, ServiceAssignmentRule::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(ServiceAssignmentRule::getName, kw)
                    .or().like(ServiceAssignmentRule::getItemCodes, kw)
                    .or().like(ServiceAssignmentRule::getItemCode, kw)
                    .or().like(ServiceAssignmentRule::getDeptNames, kw)
                    .or().like(ServiceAssignmentRule::getHandlerName, kw));
        }
        w.orderByDesc(ServiceAssignmentRule::getPriority).orderByDesc(ServiceAssignmentRule::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceAssignmentRule create(AssignmentRuleSaveRequest request) {
        validate(request);
        ServiceAssignmentRule e = new ServiceAssignmentRule();
        apply(request, e);
        e.setId(null);
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceAssignmentRule update(String id, AssignmentRuleSaveRequest request) {
        validate(request);
        ServiceAssignmentRule old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        ServiceAssignmentRule e = new ServiceAssignmentRule();
        apply(request, e);
        e.setId(old.getId());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, ServiceAssignmentRule::getOrgCode);
    }

    @Override
    public String resolveHandler(String itemCode, String category, String deptName) {
        if (trimToNull(itemCode) == null && trimToNull(category) == null) {
            return "";
        }
        LambdaQueryWrapper<ServiceAssignmentRule> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, ServiceAssignmentRule::getOrgCode);
        w.eq(ServiceAssignmentRule::getEnabled, 1)
                .orderByDesc(ServiceAssignmentRule::getPriority)
                .orderByDesc(ServiceAssignmentRule::getCreatedAt);
        for (ServiceAssignmentRule rule : mapper.selectList(w)) {
            if (itemMatches(rule, itemCode, category) && deptMatches(rule, deptName)) {
                return trimToNull(rule.getHandlerName()) == null ? "" : rule.getHandlerName().trim();
            }
        }
        return "";
    }

    @Override
    public List<Candidate> resolveCandidates(String itemCode, String category, String deptName, String ticketOrgCode) {
        if (trimToNull(itemCode) == null && trimToNull(category) == null) {
            return List.of();
        }
        // 系统自动派单不依赖登录上下文（审批回调无 AccountContext），故不套 dataScope；
        // 组织归属改由「规则 org_code 是工单 org_code 的前缀」判断，保证集团规则能覆盖子公司工单。
        LambdaQueryWrapper<ServiceAssignmentRule> w = new LambdaQueryWrapper<>();
        w.eq(ServiceAssignmentRule::getEnabled, 1);
        List<Candidate> out = new ArrayList<>();
        for (ServiceAssignmentRule rule : mapper.selectList(w)) {
            if (!orgMatches(rule, ticketOrgCode)) continue;
            if (!itemMatches(rule, itemCode, category) || !deptMatches(rule, deptName)) continue;
            String handler = trimToNull(rule.getHandlerName());
            if (handler == null) continue;
            out.add(new Candidate(handler, rule.getPriority() == null ? 0 : rule.getPriority()));
        }
        return out;
    }

    /** 规则未配 org_code 视为全局；否则规则 org_code 必须是工单 org_code 的前缀（集团规则覆盖子公司工单）。 */
    private boolean orgMatches(ServiceAssignmentRule rule, String ticketOrgCode) {
        String ruleOrg = trimToNull(rule.getOrgCode());
        if (ruleOrg == null) return true;
        String ticketOrg = trimToNull(ticketOrgCode);
        return ticketOrg != null && ticketOrg.startsWith(ruleOrg);
    }

    private void validate(AssignmentRuleSaveRequest request) {
        if (request == null || trimToNull(request.getHandlerName()) == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择处理人");
        }
    }

    private void apply(AssignmentRuleSaveRequest request, ServiceAssignmentRule e) {
        e.setName(trimToNull(request.getName()) == null ? "" : request.getName().trim());
        e.setItemCode(trimToNull(request.getItemCode()) == null ? "" : request.getItemCode().trim());
        List<String> codes = normalize(request.getItemCodes());
        if (codes.isEmpty()) {
            codes = split(e.getItemCode());
        }
        e.setItemCodes(join(codes));
        e.setDeptNames(join(normalize(request.getDeptNames())));
        e.setPriority(request.getPriority() == null ? 1 : request.getPriority());
        e.setHandlerName(request.getHandlerName().trim());
        e.setHandlerOrg(trimToNull(request.getHandlerOrg()) == null ? "" : request.getHandlerOrg().trim());
        e.setEnabled(request.getEnabled() == null ? 1 : request.getEnabled());
        if (trimToNull(request.getOrgCode()) != null) {
            e.setOrgCode(request.getOrgCode().trim());
        }
    }

    private boolean itemMatches(ServiceAssignmentRule rule, String itemCode, String category) {
        List<String> allowed = split(rule.getItemCodes());
        if (allowed.isEmpty()) {
            allowed = split(rule.getItemCode());
        }
        if (allowed.isEmpty()) {
            return true;
        }
        String code = trimToNull(itemCode);
        String cat = trimToNull(category);
        for (String value : allowed) {
            if (value.equals(code) || value.equals(cat) || (code != null && code.startsWith(value + "-"))) {
                return true;
            }
        }
        return false;
    }

    private boolean deptMatches(ServiceAssignmentRule rule, String deptName) {
        List<String> allowed = split(rule.getDeptNames());
        if (allowed.isEmpty()) {
            return true;
        }
        String dept = trimToNull(deptName);
        return dept != null && allowed.contains(dept);
    }

    private static List<String> normalize(Collection<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        return values.stream()
                .map(ServiceAssignmentRuleServiceImpl::trimToNull)
                .filter(v -> v != null)
                .distinct()
                .toList();
    }

    private static List<String> split(String csv) {
        if (trimToNull(csv) == null) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(ServiceAssignmentRuleServiceImpl::trimToNull)
                .filter(v -> v != null)
                .distinct()
                .toList();
    }

    private static String join(List<String> values) {
        return values == null ? "" : String.join(",", values);
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
