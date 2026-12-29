package com.laimengchao.sso.ai.module.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.ai.common.AiErrorCode;
import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiModelConfig;
import com.laimengchao.sso.ai.module.ai.mapper.AiModelConfigMapper;
import com.laimengchao.sso.ai.module.ai.service.ModelConfigService;
import com.laimengchao.sso.ai.module.ai.support.AiProviderSupport;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** 模型配置实现：Key 只存环境变量名，连通性测试只记健康状态不落明文。 */
@Service
@RequiredArgsConstructor
public class ModelConfigServiceImpl implements ModelConfigService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AiModelConfigMapper modelMapper;
    private final AiProviderSupport providerSupport;

    @Override
    public List<AiModelConfig> listAll() {
        return modelMapper.selectList(new LambdaQueryWrapper<AiModelConfig>()
                .orderByAsc(AiModelConfig::getPriority));
    }

    @Override
    public List<AiResponses.ModelVO> list() {
        List<AiResponses.ModelVO> out = new ArrayList<>();
        for (AiModelConfig m : listAll()) {
            out.add(toVO(m));
        }
        return out;
    }

    @Override
    public AiResponses.PageResult<AiResponses.ModelVO> page(String keyword, long page, long size) {
        Page<AiModelConfig> p = new Page<>(Math.max(1, page), Math.min(200, Math.max(1, size)));
        LambdaQueryWrapper<AiModelConfig> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.and(q -> q.like(AiModelConfig::getName, kw).or().like(AiModelConfig::getModelKey, kw)
                    .or().like(AiModelConfig::getProvider, kw));
        }
        w.orderByAsc(AiModelConfig::getPriority);
        Page<AiModelConfig> result = modelMapper.selectPage(p, w);
        return AiResponses.PageResult.<AiResponses.ModelVO>builder()
                .records(result.getRecords().stream().map(this::toVO).toList())
                .total(result.getTotal()).page(result.getCurrent()).size(result.getSize()).build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponses.ModelVO save(AiRequests.ModelSave req) {
        validate(req);
        if (modelMapper.selectCount(new LambdaQueryWrapper<AiModelConfig>()
                .eq(AiModelConfig::getModelKey, req.getModelKey())) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "模型键已存在：" + req.getModelKey());
        }
        AiModelConfig m = new AiModelConfig();
        apply(m, req);
        requireKeyIfEnabled(m);
        if (Boolean.TRUE.equals(req.getIsDefault())) {
            clearDefault();
        }
        m.setHealth(providerSupport.hasKey(m) ? "未检测" : "未配置 Key");
        modelMapper.insert(m);
        return toVO(m);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponses.ModelVO update(Long id, AiRequests.ModelSave req) {
        validate(req);
        AiModelConfig m = modelMapper.selectById(id);
        if (m == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "模型配置不存在");
        }
        apply(m, req);
        requireKeyIfEnabled(m);
        if (Boolean.TRUE.equals(req.getIsDefault())) {
            clearDefault();
        }
        m.setHealth(providerSupport.hasKey(m) ? "未检测" : "未配置 Key");
        modelMapper.updateById(m);
        return toVO(m);
    }

    @Override
    public void delete(Long id) {
        AiModelConfig m = modelMapper.selectById(id);
        if (m == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "模型配置不存在");
        }
        modelMapper.deleteById(id);
    }

    @Override
    public AiResponses.ModelVO test(String modelKey) {
        AiModelConfig m = modelMapper.selectOne(new LambdaQueryWrapper<AiModelConfig>()
                .eq(AiModelConfig::getModelKey, modelKey));
        if (m == null) {
            throw new BizException(AiErrorCode.MODEL_NOT_FOUND);
        }
        try {
            providerSupport.call(m, "回复 OK 两个字符", "连通性测试");
            m.setHealth("可用");
        } catch (BizException e) {
            m.setHealth(AiErrorCode.MODEL_KEY_MISSING.getCode() == e.getCode() ? "未配置 Key" : "调用失败");
        }
        m.setLastCheckAt(LocalDateTime.now());
        modelMapper.updateById(m);
        return toVO(m);
    }

    @Override
    public List<AiModelConfig> failoverChain(String requestedKey, String scene) {
        return providerSupport.failoverChain(requestedKey, scene, listAll());
    }

    /** 只允许启用已配置 Token 的模型，避免员工侧看到不可用模型。 */
    private void requireKeyIfEnabled(AiModelConfig m) {
        if (Boolean.TRUE.equals(m.getEnabled()) && !providerSupport.hasKey(m)) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "未配置环境变量 " + m.getKeyEnv() + "，无法启用该模型");
        }
    }

    private void clearDefault() {
        List<AiModelConfig> defaults = modelMapper.selectList(new LambdaQueryWrapper<AiModelConfig>()
                .eq(AiModelConfig::getIsDefault, true));
        for (AiModelConfig d : defaults) {
            d.setIsDefault(false);
            modelMapper.updateById(d);
        }
    }

    private void validate(AiRequests.ModelSave req) {
        if (req == null || isBlank(req.getModelKey()) || isBlank(req.getName())
                || isBlank(req.getModelId()) || isBlank(req.getBaseUrl()) || isBlank(req.getKeyEnv())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "模型键、名称、modelId、baseUrl、Key 环境变量名均必填");
        }
        if (req.getPriority() == null) {
            req.setPriority(10);
        }
        if (req.getTemperature() == null) {
            req.setTemperature(new BigDecimal("0.20"));
        }
        if (req.getMaxInputTokens() == null) {
            req.setMaxInputTokens(4000);
        }
        if (req.getTimeoutMs() == null) {
            req.setTimeoutMs(30000);
        }
        if (req.getConcurrency() == null) {
            req.setConcurrency(5);
        }
        if (req.getInputPrice() == null) {
            req.setInputPrice(BigDecimal.ZERO);
        }
        if (req.getOutputPrice() == null) {
            req.setOutputPrice(BigDecimal.ZERO);
        }
        if (req.getEnabled() == null) {
            req.setEnabled(true);
        }
        if (req.getProtocol() == null || req.getProtocol().isBlank()) {
            req.setProtocol("OPENAI_COMPATIBLE");
        }
    }

    private void apply(AiModelConfig m, AiRequests.ModelSave req) {
        m.setModelKey(req.getModelKey().trim());
        m.setName(req.getName().trim());
        m.setProvider(req.getProvider());
        m.setProtocol(req.getProtocol());
        m.setModelId(req.getModelId().trim());
        m.setBaseUrl(req.getBaseUrl().trim());
        m.setKeyEnv(req.getKeyEnv().trim());
        m.setIsDefault(Boolean.TRUE.equals(req.getIsDefault()));
        m.setPriority(req.getPriority());
        m.setScenes(req.getScenes());
        m.setTemperature(req.getTemperature());
        m.setMaxInputTokens(req.getMaxInputTokens());
        m.setTimeoutMs(req.getTimeoutMs());
        m.setConcurrency(req.getConcurrency());
        m.setInputPrice(req.getInputPrice());
        m.setOutputPrice(req.getOutputPrice());
        m.setEnabled(req.getEnabled());
    }

    private AiResponses.ModelVO toVO(AiModelConfig m) {
        boolean hasKey = providerSupport.hasKey(m);
        String health = !hasKey ? "未配置 Key"
                : (Boolean.FALSE.equals(m.getEnabled()) ? "已停用" : m.getHealth());
        return AiResponses.ModelVO.builder()
                .id(m.getId() == null ? null : String.valueOf(m.getId()))
                .modelKey(m.getModelKey())
                .name(m.getName())
                .provider(m.getProvider())
                .protocol(m.getProtocol())
                .modelId(m.getModelId())
                .baseUrl(m.getBaseUrl())
                .keyEnv(m.getKeyEnv())
                .keyState(hasKey ? m.getKeyEnv() + " 已配置" : m.getKeyEnv() + " 未配置")
                .keyConfigured(hasKey)
                .isDefault(m.getIsDefault())
                .priority(m.getPriority())
                .scenes(m.getScenes())
                .temperature(m.getTemperature())
                .maxInputTokens(m.getMaxInputTokens())
                .timeoutMs(m.getTimeoutMs())
                .concurrency(m.getConcurrency())
                .inputPrice(m.getInputPrice())
                .outputPrice(m.getOutputPrice())
                .enabled(m.getEnabled())
                .health(health)
                .lastCheckAt(m.getLastCheckAt() == null ? null : m.getLastCheckAt().format(TIME_FMT))
                .build();
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
