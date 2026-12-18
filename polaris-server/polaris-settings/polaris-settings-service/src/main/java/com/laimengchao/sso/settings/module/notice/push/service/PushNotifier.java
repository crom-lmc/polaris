package com.laimengchao.sso.settings.module.notice.push.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 推送钩子入口：由 NoticeServiceImpl 在站内消息落库后调用。
 * <p>
 * 独立成 bean 的原因：@Async 必须通过代理调用才生效，NoticeServiceImpl 自调用方法不会走代理。
 * 这里做两件事：① 进程内去重（同一 bizType+bizId 短时间内只推一次）；② 构造深链 payload。
 */
@Slf4j
@Component
public class PushNotifier {

    /** 去重窗口：同一业务单据 5 分钟内只弹一次系统通知，避免审批催办风暴 */
    private static final long DEDUPE_WINDOW_MS = 5 * 60 * 1000L;

    private final PushService pushService;
    private final ObjectMapper objectMapper;
    private final Map<String, Long> lastPushAt = new ConcurrentHashMap<>();

    @Autowired
    public PushNotifier(PushService pushService, ObjectMapper objectMapper) {
        this.pushService = pushService;
        this.objectMapper = objectMapper;
    }

    /** 异步推送：绝不阻塞站内通知主流程。 */
    @Async("pushAsyncExecutor")
    public void notifyAsync(Long accountId, String title, String content,
                            String bizType, String bizId, String bizNo, Integer kind, String link) {
        try {
            String dedupeKey = accountId + "|" + nullToEmpty(bizType) + "|" + nullToEmpty(bizId);
            long now = System.currentTimeMillis();
            Long prev = lastPushAt.get(dedupeKey);
            // 无 bizId 的消息（如纯提醒）不去重，每次都推
            if (StringUtils.hasText(bizId) && prev != null && now - prev < DEDUPE_WINDOW_MS) {
                return;
            }
            lastPushAt.put(dedupeKey, now);
            // 顺手清理过期键，避免长期运行内存膨胀
            if (lastPushAt.size() > 2000) {
                lastPushAt.entrySet().removeIf(e -> now - e.getValue() > DEDUPE_WINDOW_MS);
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

    private static String nullToEmpty(String v) { return v == null ? "" : v; }
}
