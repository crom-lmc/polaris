package com.laimengchao.sso.settings.module.notice.service.impl;

import com.laimengchao.sso.settings.module.notice.service.NoticeService;
import com.laimengchao.sso.settings.module.notice.service.NoticeAttachmentService;
import com.laimengchao.sso.settings.module.notice.service.NoticeMailSender;
import com.laimengchao.sso.settings.module.notice.push.service.PushNotifier;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.settings.module.approval.entity.ApprovalTemplate;
import com.laimengchao.sso.settings.module.approval.mapper.ApprovalTemplateMapper;
import com.laimengchao.sso.settings.module.notice.dto.NoticeFeedQuery;
import com.laimengchao.sso.settings.module.notice.dto.NoticeSendRequest;
import com.laimengchao.sso.settings.module.notice.entity.NoticeMessage;
import com.laimengchao.sso.settings.module.notice.entity.NoticeRule;
import com.laimengchao.sso.settings.module.notice.mapper.NoticeMessageMapper;
import com.laimengchao.sso.settings.module.notice.mapper.NoticeRuleMapper;
import com.laimengchao.sso.settings.module.notice.vo.NoticeAttachmentVO;
import com.laimengchao.sso.settings.module.notice.vo.NoticeFeedVO;
import com.laimengchao.sso.settings.module.notice.vo.NoticeMessageVO;
import com.laimengchao.sso.settings.module.notice.vo.NoticeRuleVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 待办/消息服务：
 * 1. 配置维护（模块/描述/模板/站内方式/邮件开关）；
 * 2. 跨服务发送（按事件编码渲染模板 → 落站内消息 → 可选邮件）；
 * 3. 我的消息（未读数、列表、已读）。
 * <p>
 * 站内待办与站内消息互斥由 channel 单值保证，邮件只是叠加通道。
 */
@Slf4j
@Service
public class NoticeServiceImpl implements NoticeService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9._-]{1,63}$");
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private final NoticeRuleMapper ruleMapper;
    private final NoticeMessageMapper messageMapper;
    private final NoticeMailSender mailSender;
    private final ApprovalTemplateMapper templateMapper;
    private final NoticeAttachmentService attachmentService;
    private final PushNotifier pushNotifier;

    public NoticeServiceImpl(NoticeRuleMapper ruleMapper, NoticeMessageMapper messageMapper,
                         NoticeMailSender mailSender, ApprovalTemplateMapper templateMapper,
                         NoticeAttachmentService attachmentService, PushNotifier pushNotifier) {
        this.ruleMapper = ruleMapper;
        this.messageMapper = messageMapper;
        this.mailSender = mailSender;
        this.templateMapper = templateMapper;
        this.attachmentService = attachmentService;
        this.pushNotifier = pushNotifier;
    }

    /* ---------------- 发送 ---------------- */

    /**
     * 按事件编码发送。规则停用或不存在且调用方未给兜底内容时返回 false，不产生任何数据。
     * <p>
     * 不加 @Transactional：调用方（审批引擎）在自己事务里调用，这里若抛异常被外层 catch，
     * 事务已标记 rollback-only，会把审批主流程一起回滚。单条 insert + 已兜底的邮件足够安全。
     */
    public boolean send(NoticeSendRequest req) {
        if (req == null || req.getAccountId() == null) {
            return false;
        }
        NoticeRule rule = null;
        if (StringUtils.hasText(req.getRuleCode())) {
            rule = ruleMapper.selectOne(new LambdaQueryWrapper<NoticeRule>()
                    .eq(NoticeRule::getCode, req.getRuleCode().trim())
                    .last("LIMIT 1"));
            if (rule == null) {
                log.warn("消息规则未配置，跳过发送：ruleCode={} accountId={}", req.getRuleCode(), req.getAccountId());
                return false;
            }
            if (!Integer.valueOf(1).equals(rule.getEnabled())) {
                log.info("消息规则已停用，跳过发送：ruleCode={} accountId={}", req.getRuleCode(), req.getAccountId());
                return false;
            }
        } else {
            // 没有 ruleCode 的一律不发——所有消息必须先在配置中心注册规则
            log.warn("消息未带 ruleCode，跳过发送：accountId={} title={}", req.getAccountId(), req.getTitle());
            return false;
        }
        String title = StringUtils.hasText(rule.getTitleTpl())
                ? render(rule.getTitleTpl(), req) : render(req.getTitle(), req);
        String content = StringUtils.hasText(rule.getContentTpl())
                ? render(rule.getContentTpl(), req) : render(req.getContent(), req);
        if (!StringUtils.hasText(title) && !StringUtils.hasText(content)) {
            log.warn("消息规则模板为空且调用方无兜底内容，跳过：ruleCode={} accountId={}",
                    req.getRuleCode(), req.getAccountId());
            return false;
        }

        NoticeMessage msg = new NoticeMessage();
        msg.setAccountId(req.getAccountId());
        msg.setRuleCode(rule == null ? safe(req.getRuleCode()) : rule.getCode());
        msg.setKind(req.getChannel() != null ? req.getChannel()
                : (rule == null || rule.getChannel() == null ? 2 : rule.getChannel()));
        msg.setModule(StringUtils.hasText(req.getModule()) ? safe(req.getModule())
                : (rule == null ? "" : safe(rule.getModule())));
        msg.setTitle(title);
        msg.setContent(content);
        msg.setBizType(safe(req.getBizType()));
        msg.setBizId(safe(req.getBizId()));
        msg.setBizNo(safe(req.getBizNo()));
        msg.setApplicantName(safe(req.getApplicantName()));
        msg.setLink(safe(req.getLink()));
        messageMapper.insert(msg);
        // 系统通知（方案B）：站内消息落库后异步推系统通知栏。钩子内部去重、失败降级，
        // 且走独立线程池，绝不阻塞审批主链路（与站内信/邮件互不拖累）。
        pushNotifier.notifyAsync(req.getAccountId(), title, content,
                req.getBizType(), req.getBizId(), req.getBizNo(), msg.getKind(), req.getLink());
        // 附件只是已上传文件的关联，单独失败不影响消息本身送达
        if (req.getAttachments() != null && !req.getAttachments().isEmpty()) {
            try {
                attachmentService.bind(msg.getId(), req.getAttachments(), req.getAccountId());
            } catch (Exception e) {
                log.error("站内消息附件绑定失败：noticeId={} accountId={}", msg.getId(), req.getAccountId(), e);
            }
        }

        boolean sendMail = req.getEmail() != null
                ? Boolean.TRUE.equals(req.getEmail())
                : rule != null && Integer.valueOf(1).equals(rule.getEmail());
        if (sendMail) {
            mailSender.send(req.getAccountId(), title, content);
        }
        return true;
    }

    /**
     * 异步发送（专供 SLA 批量扫描等定时场景）：在 noticeAsyncExecutor 线程池执行 send，
     * 避免定时任务线程被逐条站内信/邮件阻塞。调用方需从外部 bean 调用本方法才会走代理生效。
     * 同步业务（审批引擎主流程）仍走 {@link #send(NoticeSendRequest)}，行为不变。
     */
    @org.springframework.scheduling.annotation.Async("noticeAsyncExecutor")
    public void sendAsync(NoticeSendRequest req) {
        try {
            send(req);
        } catch (Exception e) {
            log.warn("异步通知发送失败：ruleCode={} accountId={} err={}",
                    req == null ? null : req.getRuleCode(),
                    req == null ? null : req.getAccountId(), e.getMessage());
        }
    }

    /**
     * 群发：同一条业务待办发给多个账号（如「HR 部门全员」）。
     * 逐条落库，返回成功条数；单条失败不影响其它人。
     */
    public int sendBatch(NoticeSendRequest req) {
        if (req == null || req.getAccountIds() == null || req.getAccountIds().isEmpty()) {
            return 0;
        }
        int sent = 0;
        for (Long accountId : req.getAccountIds()) {
            if (accountId == null) {
                continue;
            }
            req.setAccountId(accountId);
            if (send(req)) {
                sent++;
            }
        }
        return sent;
    }

    /* ---------------- 管理端配置 ---------------- */

    public List<NoticeRuleVO> listRules(String keyword) {
        LambdaQueryWrapper<NoticeRule> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(NoticeRule::getCode, keyword.trim())
                    .or().like(NoticeRule::getName, (keyword == null ? null : keyword.trim()))
                    .or().like(NoticeRule::getModule, keyword.trim()));
        }
        qw.orderByAsc(NoticeRule::getSort).orderByAsc(NoticeRule::getCode);
        return ruleMapper.selectList(qw).stream().map(this::toRuleVO).toList();
    }

    @Transactional
    public NoticeRuleVO createRule(NoticeRule req) {
        if (req.getCode() == null || !CODE_PATTERN.matcher(req.getCode().trim()).matches()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "事件编码需小写字母开头，仅小写字母/数字/点/下划线/中划线");
        }
        String code = req.getCode().trim();
        Long exists = ruleMapper.selectCount(new LambdaQueryWrapper<NoticeRule>().eq(NoticeRule::getCode, code));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "事件编码已存在：" + code);
        }
        NoticeRule rule = new NoticeRule();
        rule.setCode(code);
        rule.setAppCode(safe(req.getAppCode()));
        rule.setModule(safe(req.getModule()));
        rule.setName(requireName(req.getName()));
        rule.setTitleTpl(safe(req.getTitleTpl()));
        rule.setContentTpl(safe(req.getContentTpl()));
        rule.setChannel(normalizeChannel(req.getChannel()));
        rule.setEmail(normalizeFlag(req.getEmail()));
        rule.setEnabled(req.getEnabled() == null ? 1 : normalizeFlag(req.getEnabled()));
        rule.setBuiltIn(0);
        rule.setSort(req.getSort() == null ? 0 : req.getSort());
        rule.setReceiverAccountIds(safe(req.getReceiverAccountIds()));
        rule.setReceiverOrgIds(safe(req.getReceiverOrgIds()));
        ruleMapper.insert(rule);
        return toRuleVO(rule);
    }

    @Transactional
    public NoticeRuleVO updateRule(Long id, NoticeRule req) {
        NoticeRule rule = requireRule(id);
        if (req.getName() != null) {
            rule.setName(requireName(req.getName()));
        }
        if (req.getAppCode() != null) {
            rule.setAppCode(safe(req.getAppCode()));
        }
        if (req.getModule() != null) {
            rule.setModule(safe(req.getModule()));
        }
        if (req.getTitleTpl() != null) {
            rule.setTitleTpl(req.getTitleTpl());
        }
        if (req.getContentTpl() != null) {
            rule.setContentTpl(req.getContentTpl());
        }
        if (req.getChannel() != null) {
            rule.setChannel(normalizeChannel(req.getChannel()));
        }
        if (req.getEmail() != null) {
            rule.setEmail(normalizeFlag(req.getEmail()));
        }
        if (req.getEnabled() != null) {
            rule.setEnabled(normalizeFlag(req.getEnabled()));
        }
        if (req.getSort() != null) {
            rule.setSort(req.getSort());
        }
        if (req.getReceiverAccountIds() != null) {
            rule.setReceiverAccountIds(safe(req.getReceiverAccountIds()));
        }
        if (req.getReceiverOrgIds() != null) {
            rule.setReceiverOrgIds(safe(req.getReceiverOrgIds()));
        }
        ruleMapper.updateById(rule);
        return toRuleVO(rule);
    }

    @Transactional
    public void deleteRule(Long id) {
        NoticeRule rule = requireRule(id);
        if (Integer.valueOf(1).equals(rule.getBuiltIn())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "内置配置不可删除，停用即可");
        }
        ruleMapper.deleteById(id);
    }

    /* ---------------- 我的消息 ---------------- */

    public List<NoticeMessageVO> myMessages(Long accountId, Integer kind, Boolean unreadOnly, Integer limit) {
        int size = limit == null || limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        LambdaQueryWrapper<NoticeMessage> qw = new LambdaQueryWrapper<NoticeMessage>()
                .eq(NoticeMessage::getAccountId, accountId);
        if (kind != null) {
            qw.eq(NoticeMessage::getKind, kind);
        }
        if (Boolean.TRUE.equals(unreadOnly)) {
            qw.isNull(NoticeMessage::getReadAt);
        }
        qw.orderByDesc(NoticeMessage::getCreatedAt).last("LIMIT " + size);
        List<NoticeMessage> list = messageMapper.selectList(qw);
        // 左侧树按「业务应用 → 业务类型」分组：审批消息从审批模板取；
        // 非审批消息从消息规则取归属应用（规则的 appCode），不能从 bizType 猜——
        // 服务台 / 调度中心的 bizType 是 SERVICE_TICKET / job_alarm，推不出应用编码 service / job。
        Map<String, ApprovalTemplate> tplMap = resolveTemplates(list);
        Map<String, NoticeRule> ruleMap = resolveRules(list);
        Map<Long, List<NoticeAttachmentVO>> attMap = attachmentService.listByNoticeIds(
                list.stream().map(NoticeMessage::getId).toList());
        return list.stream()
                .map(m -> toMessageVO(m, m.getBizType() == null ? null : tplMap.get(m.getBizType()),
                        ruleMap.get(m.getRuleCode()), attMap.getOrDefault(m.getId(), List.of())))
                .toList();
    }

    @Override
    public PageResult<NoticeMessageVO> myMessagePage(Long accountId, Integer kind, Boolean unreadOnly,
                                                      String ruleCode, String keyword, long current, long size) {
        long pageNo = Math.max(1, current);
        long pageSize = Math.min(Math.max(1, size), 500L);
        LambdaQueryWrapper<NoticeMessage> qw = new LambdaQueryWrapper<NoticeMessage>()
                .eq(NoticeMessage::getAccountId, accountId);
        if (kind != null) {
            qw.eq(NoticeMessage::getKind, kind);
        }
        if (Boolean.TRUE.equals(unreadOnly)) {
            qw.isNull(NoticeMessage::getReadAt);
        } else if (Boolean.FALSE.equals(unreadOnly)) {
            qw.isNotNull(NoticeMessage::getReadAt);
        }
        if (StringUtils.hasText(ruleCode)) {
            qw.eq(NoticeMessage::getRuleCode, ruleCode);
        }
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        if (kw != null) {
            // 编号/标题/内容/业务号都纳入关键词匹配，与前端列展示口径一致。
            qw.and(i -> i.like(NoticeMessage::getBizNo, kw)
                    .or().like(NoticeMessage::getTitle, kw)
                    .or().like(NoticeMessage::getContent, kw)
                    .or().like(NoticeMessage::getBizId, kw));
        }
        qw.orderByDesc(NoticeMessage::getCreatedAt).orderByDesc(NoticeMessage::getId);
        Page<NoticeMessage> page = messageMapper.selectPage(new Page<>(pageNo, pageSize), qw);
        List<NoticeMessage> list = page.getRecords();
        Map<String, ApprovalTemplate> tplMap = resolveTemplates(list);
        Map<String, NoticeRule> ruleMap = resolveRules(list);
        Map<Long, List<NoticeAttachmentVO>> attMap = attachmentService.listByNoticeIds(
                list.stream().map(NoticeMessage::getId).toList());
        List<NoticeMessageVO> vos = list.stream()
                .map(m -> toMessageVO(m, m.getBizType() == null ? null : tplMap.get(m.getBizType()),
                        ruleMap.get(m.getRuleCode()), attMap.getOrDefault(m.getId(), List.of())))
                .toList();
        return PageResult.of(vos, page.getTotal(), pageNo, pageSize);
    }

    @Override
    public PageResult<NoticeFeedVO> feedPage(Long accountId, NoticeFeedQuery q) {
        long pageNo = Math.max(1, q.getCurrent());
        long pageSize = Math.min(Math.max(1, q.getSize()), 500L);
        q.setCurrent(pageNo);
        q.setSize(pageSize);
        q.setAccountId(accountId);
        long total = messageMapper.countFeed(q);
        List<NoticeFeedVO> rows = total == 0 ? List.of() : messageMapper.pageFeed(q);
        // 附件按本页 notice 主键回填；审批合成项 id 为负数，listByNoticeIds 查不到，天然为空。
        List<Long> ids = rows.stream().map(NoticeFeedVO::getId).filter(id -> id != null && id > 0).toList();
        if (!ids.isEmpty()) {
            Map<Long, List<NoticeAttachmentVO>> attMap = attachmentService.listByNoticeIds(ids);
            rows.forEach(r -> r.setAttachments(
                    r.getId() != null && r.getId() > 0
                            ? attMap.getOrDefault(r.getId(), List.of()) : List.of()));
        }
        return PageResult.of(rows, total, pageNo, pageSize);
    }

    @Override
    public Map<String, Long> myMessageStats(Long accountId, String ruleCode) {
        long all = messageMapper.selectCount(statsWrapper(accountId, ruleCode));
        long waiting = messageMapper.selectCount(
                statsWrapper(accountId, ruleCode).isNull(NoticeMessage::getReadAt));
        long done = messageMapper.selectCount(
                statsWrapper(accountId, ruleCode).isNotNull(NoticeMessage::getReadAt));
        LocalDateTime today = LocalDateTime.now().toLocalDate().atStartOfDay();
        long dueToday = messageMapper.selectCount(
                statsWrapper(accountId, ruleCode).ge(NoticeMessage::getCreatedAt, today));
        Map<String, Long> stats = new HashMap<>();
        stats.put("all", all);
        stats.put("waiting", waiting);
        stats.put("done", done);
        stats.put("dueToday", dueToday);
        return stats;
    }

    private LambdaQueryWrapper<NoticeMessage> statsWrapper(Long accountId, String ruleCode) {
        LambdaQueryWrapper<NoticeMessage> qw = new LambdaQueryWrapper<NoticeMessage>()
                .eq(NoticeMessage::getAccountId, accountId);
        if (StringUtils.hasText(ruleCode)) {
            qw.eq(NoticeMessage::getRuleCode, ruleCode);
        }
        return qw;
    }

    /** 审批单办结后，把该单下的待办消息一并置为已读，前端待办自然消失 */
    @Transactional
    public int markBizHandled(String bizType, String bizId) {
        return markBizHandled(bizType, bizId, null);
    }

    /** 单个审批任务处理后只清当前审批人自己的待办，避免误清其他审批节点 */
    @Transactional
    public int markBizHandled(String bizType, String bizId, Long accountId) {
        if (!StringUtils.hasText(bizType) || !StringUtils.hasText(bizId)) {
            return 0;
        }
        return messageMapper.update(null, new LambdaUpdateWrapper<NoticeMessage>()
                .eq(NoticeMessage::getBizType, bizType)
                .eq(NoticeMessage::getBizId, bizId)
                .eq(NoticeMessage::getKind, 1)
                .eq(accountId != null, NoticeMessage::getAccountId, accountId)
                .isNull(NoticeMessage::getReadAt)
                .set(NoticeMessage::getReadAt, LocalDateTime.now()));
    }

    /** 单据删除：待办随单移除；只删 kind=1 待办，不碰已发通知（kind=2） */
    @Transactional
    public int deleteBizTodos(String bizType, String bizId) {
        if (!StringUtils.hasText(bizType) || !StringUtils.hasText(bizId)) {
            return 0;
        }
        return messageMapper.delete(new LambdaQueryWrapper<NoticeMessage>()
                .eq(NoticeMessage::getBizType, bizType)
                .eq(NoticeMessage::getBizId, bizId)
                .eq(NoticeMessage::getKind, 1));
    }

    public long unreadCount(Long accountId, Integer kind) {
        Long n = messageMapper.selectCount(new LambdaQueryWrapper<NoticeMessage>()
                .eq(NoticeMessage::getAccountId, accountId)
                .eq(kind != null, NoticeMessage::getKind, kind)
                .isNull(NoticeMessage::getReadAt));
        return n == null ? 0L : n;
    }

    @Transactional
    public int markRead(Long accountId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        // 待办（kind=1）只能由业务办结（markBizHandled）置读；点击/手动已读只作用于消息（kind=2）
        return messageMapper.update(null, new LambdaUpdateWrapper<NoticeMessage>()
                .eq(NoticeMessage::getAccountId, accountId)
                .eq(NoticeMessage::getKind, 2)
                .isNull(NoticeMessage::getReadAt)
                .in(NoticeMessage::getId, ids)
                .set(NoticeMessage::getReadAt, LocalDateTime.now()));
    }

    @Transactional
    public int markAllRead(Long accountId) {
        // 一键已读只清消息，不动待办；待办必须由业务办理结果驱动
        return messageMapper.update(null, new LambdaUpdateWrapper<NoticeMessage>()
                .eq(NoticeMessage::getAccountId, accountId)
                .eq(NoticeMessage::getKind, 2)
                .isNull(NoticeMessage::getReadAt)
                .set(NoticeMessage::getReadAt, LocalDateTime.now()));
    }

    /* ---------------- 内部 ---------------- */

    private NoticeRule requireRule(Long id) {
        NoticeRule rule = ruleMapper.selectById(id);
        if (rule == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "消息配置不存在");
        }
        return rule;
    }

    private String requireName(String name) {
        if (!StringUtils.hasText(name)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "配置描述不能为空");
        }
        return name.trim();
    }

    /** 站内方式只允许 1待办 / 2消息，缺省按消息 */
    private int normalizeChannel(Integer channel) {
        return Integer.valueOf(1).equals(channel) ? 1 : 2;
    }

    private int normalizeFlag(Integer v) {
        return Integer.valueOf(1).equals(v) ? 1 : 0;
    }

    private String render(String tpl, NoticeSendRequest req) {
        if (!StringUtils.hasText(tpl)) {
            return "";
        }
        String out = tpl;
        if (req.getVars() != null) {
            for (var e : req.getVars().entrySet()) {
                out = out.replace("{" + e.getKey() + "}", e.getValue() == null ? "" : e.getValue());
            }
        }
        // 调用方没传的变量留空，避免把 {xxx} 原样展示给用户
        return out.replaceAll("\\{[A-Za-z0-9_]+}", "").trim();
    }

    private String safe(String v) {
        return v == null ? "" : v;
    }

    private NoticeRuleVO toRuleVO(NoticeRule r) {
        NoticeRuleVO vo = new NoticeRuleVO();
        vo.setId(r.getId());
        vo.setCode(r.getCode());
        vo.setAppCode(r.getAppCode());
        vo.setModule(r.getModule());
        vo.setName(r.getName());
        vo.setTitleTpl(r.getTitleTpl());
        vo.setContentTpl(r.getContentTpl());
        vo.setChannel(r.getChannel());
        vo.setEmail(r.getEmail());
        vo.setEnabled(r.getEnabled());
        vo.setBuiltIn(r.getBuiltIn());
        vo.setSort(r.getSort());
        vo.setReceiverAccountIds(r.getReceiverAccountIds());
        vo.setReceiverOrgIds(r.getReceiverOrgIds());
        vo.setCreatedAt(r.getCreatedAt());
        return vo;
    }

    /** 取规则上配置的指定接收人（账号 ID 列表 + 组织节点 ID 列表），供业务方自行展开部门。 */
    public Map<String, List<Long>> ruleReceivers(String code) {
        NoticeRule rule = ruleMapper.selectOne(new LambdaQueryWrapper<NoticeRule>()
                .eq(NoticeRule::getCode, code == null ? "" : code.trim())
                .last("LIMIT 1"));
        Map<String, List<Long>> out = new HashMap<>();
        out.put("accountIds", parseIdList(rule == null ? null : rule.getReceiverAccountIds()));
        out.put("orgIds", parseIdList(rule == null ? null : rule.getReceiverOrgIds()));
        return out;
    }

    private static List<Long> parseIdList(String csv) {
        List<Long> ids = new ArrayList<>();
        if (csv == null || csv.isBlank()) {
            return ids;
        }
        for (String part : csv.split(",")) {
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException ignored) {
                // 忽略无效项
            }
        }
        return ids;
    }

    /** 批量取审批模板，用于给消息补「业务应用 / 业务类型」分组名 */
    private Map<String, ApprovalTemplate> resolveTemplates(List<NoticeMessage> list) {
        List<String> bizTypes = list.stream()
                .map(NoticeMessage::getBizType)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        if (bizTypes.isEmpty()) {
            return Map.of();
        }
        return templateMapper.selectList(new LambdaQueryWrapper<ApprovalTemplate>()
                        .in(ApprovalTemplate::getBizType, bizTypes))
                .stream()
                .collect(java.util.stream.Collectors.toMap(
                        ApprovalTemplate::getBizType, t -> t, (a, b) -> a));
    }

    /** 非审批消息的归属应用从消息规则取（配置中心规则上维护的 appCode），避免在前端猜 bizType。 */
    private Map<String, NoticeRule> resolveRules(List<NoticeMessage> list) {
        List<String> codes = list.stream()
                .map(NoticeMessage::getRuleCode)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        if (codes.isEmpty()) {
            return Map.of();
        }
        return ruleMapper.selectList(new LambdaQueryWrapper<NoticeRule>().in(NoticeRule::getCode, codes))
                .stream()
                .collect(java.util.stream.Collectors.toMap(NoticeRule::getCode, r -> r, (a, b) -> a));
    }

    private NoticeMessageVO toMessageVO(NoticeMessage m, ApprovalTemplate tpl, NoticeRule rule,
                                        List<NoticeAttachmentVO> attachments) {
        NoticeMessageVO vo = new NoticeMessageVO();
        vo.setId(m.getId());
        vo.setModule(m.getModule());
        vo.setRuleCode(m.getRuleCode());
        vo.setKind(m.getKind());
        vo.setTitle(m.getTitle());
        vo.setContent(m.getContent());
        vo.setBizType(m.getBizType());
        vo.setBizId(m.getBizId());
        vo.setBizNo(m.getBizNo());
        vo.setApplicantName(m.getApplicantName());
        vo.setLink(m.getLink());
        vo.setReadAt(m.getReadAt());
        vo.setCreatedAt(m.getCreatedAt());
        vo.setAttachments(attachments == null ? List.of() : attachments);
        if (tpl != null) {
            vo.setGroupApp(tpl.getAppCode());
            vo.setGroupName(tpl.getBizName());
        } else {
            // 规则上配了归属应用就用它（service / job 等），没配才归「通用」
            vo.setGroupApp(rule == null ? "" : safe(rule.getAppCode()));
            vo.setGroupName(StringUtils.hasText(m.getModule()) ? m.getModule()
                    : (rule == null ? "" : safe(rule.getName())));
        }
        return vo;
    }
}
