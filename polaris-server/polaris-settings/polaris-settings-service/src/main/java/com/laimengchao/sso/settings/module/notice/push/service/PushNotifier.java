package com.laimengchao.sso.settings.module.notice.push.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 推送钩子入口：由 NoticeServiceImpl 在站内消息落库后调用。
 * <p>
 * 独立成 bean 的原因：@Async 必须通过代理调用才生效，NoticeServiceImpl 自调用方法不会走代理。
 * 这里做两件事：① 跨实例去重（同一 bizType+bizId 短时间内只推一次）；② 构造深链 payload。
 * 去重优先走 Redis SETNX 支持多副本；Redis 不可用时降级进程内 Map，单实例仍生效。
 */
@Slf4j
@Component
public class PushNotifier {

    /** 去重窗口：同一业务单据 5 分钟内只弹一次系统通知，避免审批催办风暴 */
    private static final long DEDUPE_WINDOW_MS = 5 * 60 * 1000L;
    private static final Duration DEDUPE_TTL = Duration.ofMillis(DEDUPE_WINDOW_MS);
    private static final String DEDUPE_KEY_PREFIX = "settings:push:dedupe:";

    private final PushService pushService;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redis;
    /** Redis 不可用时的进程内降级去重 */
    private final Map<String, Long> lastPushAt = new ConcurrentHashMap<>();

    @Autowired
    public PushNotifier(PushService pushService, ObjectMapper objectMapper, StringRedisTemplate redis) {
        this.pushService = pushService;
        this.objectMapper = objectMapper;
        this.redis = redis;
    }

    /** 异步推送：绝不阻塞站内通知主流程。 */
    @Async("pushAsyncExecutor")
    public void notifyAsync(Long accountId, String title, String content,
                            String bizType, String bizId, String bizNo, Integer kind, String link) {
        try {
            // 无 bizId 的消息（如纯提醒）不去重，每次都推
            if (StringUtils.hasText(bizId) && !claimDedupe(accountId, bizType, bizId)) {
                return;
            }

            ObjectNode payload = objectMapper.createObjectNode();
            payload.put("bizType", nullToEmpty(bizType));
            payload.put("bizId", nullToEmpty(bizId));
            payload.put("bizNo", nullToEmpty(bizNo));
            payload.put("kind", kind == null ? 2 : kind);
            payload.put("link", nullToEmpty(link));
            pushService.pushToAccount(accountId, title, content, objectMapper.writeValueAsString(payload));
        } catch (Exception e) {
            log.warn("系统通知钩子执行失败（已降级）：accountId={} bizId={} err={}", accountId, bizId, e.getMessage());
        }
    }

    /**
     * 抢占去重窗口：Redis SETNX 成功（首次）才推送，多副本共享同一窗口。
     * Redis 异常降级进程内 Map（多副本时各实例独立窗口，优于完全不去重）。
     *
     * @return true=本次放行推送；false=窗口内重复，跳过
     */
    private boolean claimDedupe(Long accountId, String bizType, String bizId) {
        String key = DEDUPE_KEY_PREFIX + accountId + "|" + nullToEmpty(bizType) + "|" + bizId;
        try {
            Boolean first = redis.opsForValue().setIfAbsent(key, "1", DEDUPE_TTL);
            return Boolean.TRUE.equals(first);
        } catch (DataAccessException e) {
            log.warn("推送去重 Redis 不可用，降级进程内：{}", e.getMessage());
            return claimLocal(key);
        }
    }

    private boolean claimLocal(String key) {
        long now = System.currentTimeMillis();
        Long prev = lastPushAt.get(key);
        if (prev != null && now - prev < DEDUPE_WINDOW_MS) {
            return false;
        }
        lastPushAt.put(key, now);
        if (lastPushAt.size() > 2000) {
            lastPushAt.entrySet().removeIf(e -> now - e.getValue() > DEDUPE_WINDOW_MS);
        }
        return true;
    }

    private static String nullToEmpty(String v) { return v == null ? "" : v; }
}
