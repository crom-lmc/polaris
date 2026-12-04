package com.laimengchao.sso.settings.module.sla.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.settings.common.SettingsErrorCode;
import com.laimengchao.sso.settings.module.sla.dto.SlaThresholdRequest;
import com.laimengchao.sso.settings.module.sla.entity.SlaThreshold;
import com.laimengchao.sso.settings.module.sla.mapper.SlaThresholdMapper;
import com.laimengchao.sso.settings.module.sla.service.SlaThresholdService;
import com.laimengchao.sso.settings.module.sla.vo.SlaThresholdVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Set;

/** 服务台 SLA 阈值配置：全局默认必填且唯一，事项/分类可覆盖。 */
@Service
@RequiredArgsConstructor
public class SlaThresholdServiceImpl implements SlaThresholdService {

    private static final Set<String> SCOPES = Set.of("GLOBAL", "CATEGORY", "ITEM");

    private final SlaThresholdMapper mapper;

    @Override
    public List<SlaThresholdVO> list(String keyword) {
        LambdaQueryWrapper<SlaThreshold> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String k = keyword.trim();
            qw.and(w -> w.like(SlaThreshold::getTargetCode, k).or().like(SlaThreshold::getTargetName, k));
        }
        qw.orderByAsc(SlaThreshold::getScope).orderByAsc(SlaThreshold::getSort).orderByAsc(SlaThreshold::getId);
        return mapper.selectList(qw).stream().map(this::toVO).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SlaThresholdVO create(SlaThresholdRequest req) {
        SlaThreshold row = normalize(req, null);
        assertUnique(row);
        mapper.insert(row);
        return toVO(row);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SlaThresholdVO update(Long id, SlaThresholdRequest req) {
        SlaThreshold existing = require(id);
        if (existing.getBuiltIn() != null && existing.getBuiltIn() == 1) {
            // 全局默认行只允许改阈值与排序，作用域/目标锁定，防止把兜底行改成具体分类导致无全局阈值。
            existing.setSlaHours(normalizeHours(req.getSlaHours()));
            existing.setSort(req.getSort() == null ? existing.getSort() : req.getSort());
            existing.setEnabled(1);
            mapper.updateById(existing);
            return toVO(existing);
        }
        SlaThreshold row = normalize(req, id);
        assertUnique(row);
        mapper.updateById(row);
        return toVO(row);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SlaThreshold row = require(id);
        if (row.getBuiltIn() != null && row.getBuiltIn() == 1) {
            throw new BizException(ErrorCode.PARAM_ERROR, "全局默认 SLA 不允许删除，请修改阈值即可");
        }
        mapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SlaThresholdVO updateEnabled(Long id, Integer enabled) {
        SlaThreshold row = require(id);
        if (row.getBuiltIn() != null && row.getBuiltIn() == 1 && (enabled == null || enabled != 1)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "全局默认 SLA 不允许停用");
        }
        row.setEnabled(enabled != null && enabled == 1 ? 1 : 0);
        mapper.updateById(row);
        return toVO(row);
    }

    @Override
    public List<SlaThreshold> internalEnabled() {
        return mapper.selectList(new LambdaQueryWrapper<SlaThreshold>()
                .eq(SlaThreshold::getEnabled, 1)
                .orderByAsc(SlaThreshold::getScope).orderByAsc(SlaThreshold::getSort).orderByAsc(SlaThreshold::getId));
    }

    private SlaThreshold require(Long id) {
        SlaThreshold row = id == null ? null : mapper.selectById(id);
        if (row == null) throw new BizException(SettingsErrorCode.DICT_ITEM_NOT_FOUND);
        return row;
    }

    /** 校验并规范化：scope 合法、目标非空（GLOBAL 除外）、小时 > 0，全局默认行创建时置 builtIn。 */
    private SlaThreshold normalize(SlaThresholdRequest req, Long id) {
        if (req == null) throw new BizException(ErrorCode.PARAM_ERROR, "配置内容不能为空");
        String scope = req.getScope() == null ? "" : req.getScope().trim().toUpperCase();
        if (!SCOPES.contains(scope)) throw new BizException(ErrorCode.PARAM_ERROR, "作用域必须是 GLOBAL/CATEGORY/ITEM");
        String target = req.getTargetCode() == null ? "" : req.getTargetCode().trim();
        if (!"GLOBAL".equals(scope) && target.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "分类/事项编码不能为空");
        }
        if ("GLOBAL".equals(scope)) target = "";

        SlaThreshold row = id == null ? new SlaThreshold() : require(id);
        row.setScope(scope);
        row.setTargetCode(target);
        row.setTargetName(StringUtils.hasText(req.getTargetName()) ? req.getTargetName().trim() : target);
        row.setSlaHours(normalizeHours(req.getSlaHours()));
        row.setEnabled(req.getEnabled() == null || req.getEnabled() == 1 ? 1 : 0);
        row.setBuiltIn("GLOBAL".equals(scope) ? 1 : 0);
        row.setSort(req.getSort() == null ? 0 : req.getSort());
        return row;
    }

    private int normalizeHours(Integer hours) {
        if (hours == null || hours <= 0 || hours > 24 * 30) {
            throw new BizException(ErrorCode.PARAM_ERROR, "SLA 阈值必须是 1~720 之间的小时数");
        }
        return hours;
    }

    /** 同一作用域+目标只允许一条（逻辑删除的实例不参与唯一性）。 */
    private void assertUnique(SlaThreshold row) {
        Long exists = mapper.selectCount(new LambdaQueryWrapper<SlaThreshold>()
                .eq(SlaThreshold::getScope, row.getScope())
                .eq(SlaThreshold::getTargetCode, row.getTargetCode() == null ? "" : row.getTargetCode())
                .ne(row.getId() != null, SlaThreshold::getId, row.getId()));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该作用域目标已配置 SLA 阈值：" + row.getTargetCode());
        }
    }

    private SlaThresholdVO toVO(SlaThreshold e) {
        SlaThresholdVO v = new SlaThresholdVO();
        v.setId(e.getId());
        v.setScope(e.getScope());
        v.setTargetCode(e.getTargetCode());
        v.setTargetName(e.getTargetName());
        v.setSlaHours(e.getSlaHours());
        v.setEnabled(e.getEnabled());
        v.setBuiltIn(e.getBuiltIn());
        v.setSort(e.getSort());
        return v;
    }
}
