package com.laimengchao.sso.ai.module.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.ai.common.AiErrorCode;
import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiBusinessRecordSource;
import com.laimengchao.sso.ai.module.ai.mapper.AiBusinessRecordSourceMapper;
import com.laimengchao.sso.ai.module.ai.service.BusinessRecordSourceService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** 业务单据检索源配置实现：新建单据检索只需配置，不需要写业务兼容代码。 */
@Service
@RequiredArgsConstructor
public class BusinessRecordSourceServiceImpl implements BusinessRecordSourceService {

    private static final Pattern IDENT = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*$");
    private static final Pattern TABLE = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*\\.[a-zA-Z_][a-zA-Z0-9_]*$");
    private static final Set<String> ACL_MODES = Set.of("SELF", "ORG", "PUBLIC");
    private static final Set<String> OWNER_MODES = Set.of("ACCOUNT", "NAME", "BOTH", "EMPLOYEE_ID");
    private static final Set<String> DATE_SCOPES = Set.of("", "MONTH", "RANGE");

    private final AiBusinessRecordSourceMapper mapper;

    @Override
    public List<AiResponses.RecordSourceVO> list() {
        List<AiResponses.RecordSourceVO> out = new ArrayList<>();
        for (AiBusinessRecordSource s : mapper.selectList(
                new LambdaQueryWrapper<AiBusinessRecordSource>().orderByAsc(AiBusinessRecordSource::getId))) {
            out.add(toVO(s));
        }
        return out;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponses.RecordSourceVO save(AiRequests.RecordSourceSave req) {
        validate(req);
        if (mapper.selectCount(new LambdaQueryWrapper<AiBusinessRecordSource>()
                .eq(AiBusinessRecordSource::getTplKey, req.getTplKey())) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单据键已存在：" + req.getTplKey());
        }
        AiBusinessRecordSource row = new AiBusinessRecordSource();
        apply(row, req);
        mapper.insert(row);
        return toVO(row);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponses.RecordSourceVO update(Long id, AiRequests.RecordSourceSave req) {
        validate(req);
        AiBusinessRecordSource row = mapper.selectById(id);
        if (row == null) throw new BizException(AiErrorCode.TEMPLATE_NOT_FOUND);
        apply(row, req);
        mapper.updateById(row);
        return toVO(row);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        mapper.deleteById(id);
    }

    @Override
    public void toggle(Long id, boolean enabled) {
        AiBusinessRecordSource row = mapper.selectById(id);
        if (row == null) throw new BizException(AiErrorCode.TEMPLATE_NOT_FOUND);
        row.setEnabled(enabled);
        mapper.updateById(row);
    }

    private void validate(AiRequests.RecordSourceSave req) {
        if (req == null || isBlank(req.getTplKey()) || isBlank(req.getName())
                || isBlank(req.getTableName()) || isBlank(req.getDisplayFields())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单据键、名称、表名与展示字段不能为空");
        }
        if (!TABLE.matcher(req.getTableName().trim()).matches()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "表名须为「库名.表名」格式：" + req.getTableName());
        }
        String acl = req.getAclMode() == null ? "SELF" : req.getAclMode().trim().toUpperCase();
        if (!ACL_MODES.contains(acl)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "数据权限模式仅支持 SELF / ORG / PUBLIC");
        }
        String ownerMode = req.getOwnerMode() == null ? "ACCOUNT" : req.getOwnerMode().trim().toUpperCase();
        if (!OWNER_MODES.contains(ownerMode)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "归属人匹配模式仅支持 ACCOUNT / NAME / BOTH / EMPLOYEE_ID");
        }
        for (String col : split(req.getDisplayFields())) {
            String name = col.contains(":") ? col.substring(0, col.indexOf(':')).trim() : col;
            if (!IDENT.matcher(name).matches()) {
                throw new BizException(ErrorCode.PARAM_ERROR, "非法展示列：" + name);
            }
        }
        for (String col : split(req.getSearchFields())) {
            if (!IDENT.matcher(col).matches()) {
                throw new BizException(ErrorCode.PARAM_ERROR, "非法检索列：" + col);
            }
        }
        for (String col : new String[]{req.getNoField(), req.getOwnerField(), req.getOrgField(), req.getDateField()}) {
            if (!isBlank(col) && !IDENT.matcher(col.trim()).matches()) {
                throw new BizException(ErrorCode.PARAM_ERROR, "非法列名：" + col);
            }
        }
        String scope = req.getDateScope() == null ? "" : req.getDateScope().trim().toUpperCase();
        if (!DATE_SCOPES.contains(scope)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "时间过滤模式仅支持 MONTH / RANGE");
        }
    }

    private void apply(AiBusinessRecordSource row, AiRequests.RecordSourceSave req) {
        row.setTplKey(req.getTplKey().trim());
        row.setName(req.getName().trim());
        row.setKeywords(req.getKeywords());
        row.setTableName(req.getTableName().trim());
        row.setNoField(trimToNull(req.getNoField()));
        row.setSearchFields(req.getSearchFields());
        row.setDisplayFields(req.getDisplayFields());
        row.setOwnerField(trimToNull(req.getOwnerField()));
        row.setOwnerMode(req.getOwnerMode() == null ? "ACCOUNT" : req.getOwnerMode().trim().toUpperCase());
        row.setOrgField(trimToNull(req.getOrgField()));
        row.setAclMode(req.getAclMode() == null ? "SELF" : req.getAclMode().trim().toUpperCase());
        row.setDetailUrl(req.getDetailUrl());
        row.setValueLabels(req.getValueLabels());
        row.setDateField(trimToNull(req.getDateField()));
        row.setDateScope(trimToNull(req.getDateScope()));
        row.setLimitSize(req.getLimitSize() == null ? 8 : Math.max(1, Math.min(req.getLimitSize(), 20)));
        row.setEnabled(req.getEnabled() == null || req.getEnabled());
    }

    private AiResponses.RecordSourceVO toVO(AiBusinessRecordSource s) {
        return AiResponses.RecordSourceVO.builder()
                .id(String.valueOf(s.getId()))
                .tplKey(s.getTplKey()).name(s.getName()).keywords(s.getKeywords())
                .tableName(s.getTableName()).noField(s.getNoField()).searchFields(s.getSearchFields())
                .displayFields(s.getDisplayFields()).ownerField(s.getOwnerField()).ownerMode(s.getOwnerMode())
                .orgField(s.getOrgField()).aclMode(s.getAclMode()).detailUrl(s.getDetailUrl())
                .valueLabels(s.getValueLabels()).dateField(s.getDateField()).dateScope(s.getDateScope())
                .limitSize(s.getLimitSize()).enabled(s.getEnabled())
                .build();
    }

    private static List<String> split(String s) {
        if (s == null || s.isBlank()) return List.of();
        List<String> out = new ArrayList<>();
        for (String p : s.split("[,，]")) {
            if (!p.trim().isEmpty()) out.add(p.trim());
        }
        return out;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String trimToNull(String s) {
        return isBlank(s) ? null : s.trim();
    }
}
