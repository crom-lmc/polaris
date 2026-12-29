package com.laimengchao.sso.ai.module.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiDraftRecord;
import com.laimengchao.sso.ai.module.ai.mapper.AiDraftRecordMapper;
import com.laimengchao.sso.ai.module.ai.service.DraftRecordService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 草稿留存实现：落库字段与提问均脱敏，状态只记「已生成 / 已带入原表单」，提交由原业务服务负责。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DraftRecordServiceImpl implements DraftRecordService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");
    private static final Pattern PHONE = Pattern.compile("1[3-9]\\d{9}");
    private static final Pattern ID_CARD = Pattern.compile("\\d{17}[\\dXx]");
    private static final TypeReference<List<AiResponses.DraftFieldVO>> FIELDS_TYPE = new TypeReference<>() {
    };

    private final AiDraftRecordMapper recordMapper;
    private final ObjectMapper objectMapper;

    @Override
    public String save(AiResponses.DraftCardVO draft, String question, String modelKey) {
        if (draft == null) {
            return "";
        }
        try {
            AiDraftRecord row = new AiDraftRecord();
            Long accountId = AccountContext.getAccountId();
            row.setAccountId(accountId == null ? "" : String.valueOf(accountId));
            row.setUsername(nvl(AccountContext.getUsername()));
            row.setTplKey(nvl(draft.getKey()));
            row.setLabel(nvl(draft.getLabel()));
            row.setFormTitle(nvl(draft.getFormTitle()));
            row.setFormSystem(nvl(draft.getFormSystem()));
            row.setFormRoute(nvl(draft.getFormRoute()));
            String safeQuestion = mask(question == null ? "" : question);
            row.setQuestion(safeQuestion.length() > 500 ? safeQuestion.substring(0, 500) : safeQuestion);
            List<AiResponses.DraftFieldVO> safeFields = (draft.getFields() == null ? List.<AiResponses.DraftFieldVO>of() : draft.getFields())
                    .stream().map(f -> AiResponses.DraftFieldVO.builder()
                            .label(f.getLabel()).type(f.getType()).fieldKey(f.getFieldKey())
                            .options(f.getOptions()).optionsSource(f.getOptionsSource())
                            .required(f.getRequired()).note(f.getNote())
                            .value(mask(nvl(f.getValue()))).build()).toList();
            row.setFieldsJson(objectMapper.writeValueAsString(safeFields));
            row.setModelKey(nvl(modelKey));
            row.setState("已生成");
            recordMapper.insert(row);
            return row.getId() == null ? "" : String.valueOf(row.getId());
        } catch (Exception e) {
            // 留存是审计能力，不阻断用户生成草稿
            log.warn("AI 草稿留存失败：{}", e.getMessage());
            return "";
        }
    }

    @Override
    public void markGoto(String id) {
        AiDraftRecord row = owned(id);
        if ("已带入原表单".equals(row.getState())) {
            return;
        }
        row.setState("已带入原表单");
        row.setGotoAt(LocalDateTime.now());
        recordMapper.updateById(row);
    }

    @Override
    public void markSubmitted(String id) {
        AiDraftRecord row = owned(id);
        row.setState("已提交业务单据");
        if (row.getGotoAt() == null) {
            row.setGotoAt(LocalDateTime.now());
        }
        recordMapper.updateById(row);
    }

    @Override
    public AiResponses.PageResult<AiResponses.DraftRecordVO> page(String keyword, long page, long size) {
        Page<AiDraftRecord> p = new Page<>(Math.max(1, page), Math.min(200, Math.max(1, size)));
        LambdaQueryWrapper<AiDraftRecord> w = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            w.and(q -> q.like(AiDraftRecord::getUsername, kw)
                    .or().like(AiDraftRecord::getLabel, kw)
                    .or().like(AiDraftRecord::getFormTitle, kw)
                    .or().like(AiDraftRecord::getFormSystem, kw)
                    .or().like(AiDraftRecord::getQuestion, kw)
                    .or().like(AiDraftRecord::getFieldsJson, kw)
                    .or().like(AiDraftRecord::getState, kw));
        }
        w.orderByDesc(AiDraftRecord::getCreatedAt);
        Page<AiDraftRecord> result = recordMapper.selectPage(p, w);
        return AiResponses.PageResult.<AiResponses.DraftRecordVO>builder()
                .records(result.getRecords().stream().map(this::toVO).toList())
                .total(result.getTotal()).page(result.getCurrent()).size(result.getSize()).build();
    }

    @Override
    public List<AiResponses.DraftRecordVO> mine() {
        Long accountId = AccountContext.getAccountId();
        if (accountId == null) {
            return List.of();
        }
        return recordMapper.selectList(new LambdaQueryWrapper<AiDraftRecord>()
                .eq(AiDraftRecord::getAccountId, String.valueOf(accountId))
                .orderByDesc(AiDraftRecord::getCreatedAt)
                .last("LIMIT 50")).stream().map(this::toVO).toList();
    }

    private AiDraftRecord owned(String id) {
        Long accountId = AccountContext.getAccountId();
        if (id == null || id.isBlank() || accountId == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "记录不存在或无权限访问");
        }
        long pk;
        try {
            pk = Long.parseLong(id);
        } catch (NumberFormatException e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "记录不存在或无权限访问");
        }
        AiDraftRecord row = recordMapper.selectById(pk);
        if (row == null || !String.valueOf(accountId).equals(row.getAccountId())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "记录不存在或无权限访问");
        }
        return row;
    }

    private AiResponses.DraftRecordVO toVO(AiDraftRecord r) {
        List<AiResponses.DraftFieldVO> fields = readFields(r.getFieldsJson());
        String summary = fields.stream()
                .map(f -> f.getLabel() + "：" + (f.getValue() == null ? "" : f.getValue()))
                .collect(Collectors.joining("；"));
        if (summary.length() > 200) {
            summary = summary.substring(0, 200) + "…";
        }
        return AiResponses.DraftRecordVO.builder()
                .id(r.getId() == null ? "" : String.valueOf(r.getId()))
                .account(r.getUsername())
                .label(r.getLabel())
                .formTitle(r.getFormTitle())
                .formSystem(r.getFormSystem())
                .question(r.getQuestion())
                .fields(fields)
                .summary(summary)
                .modelKey(r.getModelKey())
                .state(r.getState())
                .time(r.getCreatedAt() == null ? "" : r.getCreatedAt().format(TIME_FMT))
                .gotoAt(r.getGotoAt() == null ? "" : r.getGotoAt().format(TIME_FMT))
                .build();
    }

    private List<AiResponses.DraftFieldVO> readFields(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, FIELDS_TYPE);
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String mask(String text) {
        String s = ID_CARD.matcher(text == null ? "" : text).replaceAll("******************");
        return PHONE.matcher(s).replaceAll("1**********");
    }

    private static String nvl(String s) {
        return s == null ? "" : s.trim();
    }
}
