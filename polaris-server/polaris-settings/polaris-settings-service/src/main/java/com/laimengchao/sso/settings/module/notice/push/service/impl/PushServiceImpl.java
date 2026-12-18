package com.laimengchao.sso.settings.module.notice.push.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.laimengchao.sso.settings.module.notice.push.service.PushDeviceService;
import com.laimengchao.sso.settings.module.notice.push.service.PushService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * uni-push 2.0（个推 OpenAPI V2）在线通道推送。
 *
 * <p>走个推 V2「按 cid 单推」接口 /push/single/cid：token 缓存复用，title/content 弹系统通知栏，
 * 深链参数放 notification.payload + click_type=payload，App 点击通知回调里解析跳转。
 * 注意个推 V2 的 notification / transmission / revoke 三选一，不能同时传。
 * 凭证未配置（app-key 为空）时静默跳过，任何异常都只记日志——推送是站内通知的增强通道，绝不能影响主流程。
 */
@Slf4j
@Service
public class PushServiceImpl implements PushService {

    private final PushDeviceService deviceService;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    private final boolean enabled;
    private final String appId;
    private final String appKey;
    private final String masterSecret;
    private final String baseUrl;

    /** token 缓存：个推 token 24h 有效，提前 5 分钟刷新。 */
    private volatile String cachedToken;
    private volatile long tokenExpireAt;

    public PushServiceImpl(PushDeviceService deviceService, ObjectMapper objectMapper,
                           @Value("${push.unipush.enabled:false}") boolean enabled,
                           @Value("${push.unipush.app-id:}") String appId,
                           @Value("${push.unipush.app-key:}") String appKey,
                           @Value("${push.unipush.master-secret:}") String masterSecret,
                           @Value("${push.unipush.base-url:https://restapi.getui.com/v2}") String baseUrl) {
        this.deviceService = deviceService;
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.appId = trim(appId);
        this.appKey = trim(appKey);
        this.masterSecret = trim(masterSecret);
        this.baseUrl = trimTrailingSlash(baseUrl);
        org.springframework.http.client.SimpleClientHttpRequestFactory f =
                new org.springframework.http.client.SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        f.setReadTimeout(5000);
        this.restTemplate = new RestTemplate(f);
        // 凭证不全时明确告警一次，便于运维发现「推了但没生效」
        if (!enabled || !configured()) {
            log.info("uni-push 未启用或凭证未配置，系统通知推送将跳过（站内通知不受影响）");
        }
    }

    @Override
    public void pushToAccount(Long accountId, String title, String content, String payload) {
        try {
            if (accountId == null || !configured()) return;
            List<String> cids = deviceService.activeClientIds(accountId);
            if (cids == null || cids.isEmpty()) return;
            String token = token();
            if (!StringUtils.hasText(token)) return;

            // 个推 V2 单推 /push/single/cid：一次只推一个 cid，逐个下发（内部账号设备数很少）
            for (String cid : cids) {
                pushSingle(token, cid, title, content, payload);
            }
        } catch (Exception e) {
            // 降级：推送失败不影响站内通知
            log.warn("系统通知推送失败（已降级）：accountId={} err={}", accountId, e.getMessage());
        }
    }

    private void pushSingle(String token, String cid, String title, String content, String payload) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("request_id", requestId());
        ObjectNode settings = body.putObject("settings");
        settings.put("ttl", 3 * 60 * 60 * 1000L); // 离线消息保留 3 小时
        ObjectNode audience = body.putObject("audience");
        ArrayNode cidArray = audience.putArray("cid");
        cidArray.add(cid);

        // notification / transmission / revoke 三选一：深链参数放 notification.payload，
        // click_type=payload 让点击通知时启动 App 并把 payload 交给 onPushMessage 回调解析跳转。
        ObjectNode pushMessage = body.putObject("push_message");
        ObjectNode notification = pushMessage.putObject("notification");
        notification.put("title", title == null ? "北极星" : title);
        notification.put("body", content == null ? "" : content);
        if (StringUtils.hasText(payload)) {
            notification.put("click_type", "payload");
            notification.put("payload", payload);
        } else {
            notification.put("click_type", "startapp");
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("token", token);
        String url = baseUrl + "/" + appId + "/push/single/cid";
        ResponseEntity<String> resp = restTemplate.exchange(url, HttpMethod.POST,
                new HttpEntity<>(body.toString(), headers), String.class);
        String respBody = resp.getBody();
        if (respBody == null || !resp.getStatusCode().is2xxSuccessful()) {
            log.warn("推送接口无响应：url={} status={}", url, resp.getStatusCode());
            return;
        }
        JsonNode root = parseJson(respBody);
        int code = root.path("code").asInt(-1);
        if (code != 0) {
            log.warn("推送接口返回错误：code={} msg={}", code, root.path("msg").asText());
            return;
        }
        log.debug("系统通知推送成功：cid={} requestId={}", cid, body.get("request_id").asText());
    }

    /** 获取并缓存鉴权 token。sign = SHA256(appkey + timestamp + masterSecret) 的 16 进制小写（个推 V2 官方算法）。 */
    private String token() {
        long now = System.currentTimeMillis();
        if (StringUtils.hasText(cachedToken) && now < tokenExpireAt) return cachedToken;
        synchronized (this) {
            if (StringUtils.hasText(cachedToken) && now < tokenExpireAt) return cachedToken;
            String ts = String.valueOf(now);
            String sign = sha256(appKey + ts + masterSecret);
            ObjectNode body = objectMapper.createObjectNode();
            body.put("appkey", appKey);
            body.put("timestamp", ts);
            body.put("sign", sign);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            String url = baseUrl + "/" + appId + "/auth";
            ResponseEntity<String> resp = restTemplate.exchange(url, HttpMethod.POST,
                    new HttpEntity<>(body.toString(), headers), String.class);
            JsonNode root = parseJson(resp.getBody() == null ? "{}" : resp.getBody());
            if (root.path("code").asInt(-1) != 0) {
                log.warn("获取推送 token 失败：code={} msg={}", root.path("code").asInt(),
                        root.path("msg").asText());
                return null;
            }
            String t = root.path("data").path("token").asText("");
            if (!StringUtils.hasText(t)) return null;
            cachedToken = t;
            tokenExpireAt = now + 19 * 60 * 60 * 1000L; // 提前 5 分钟过期
            return t;
        }
    }

    private boolean configured() {
        return enabled && StringUtils.hasText(appId) && StringUtils.hasText(appKey) && StringUtils.hasText(masterSecret);
    }

    private static String sha256(String data) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 计算失败", e);
        }
    }

    /** request_id 要求 10-32 位且唯一，用时间戳 + 随机数。 */
    private static String requestId() {
        return String.valueOf(System.currentTimeMillis())
                + String.format("%06d", (int) (Math.random() * 1_000_000));
    }

    /** JSON 解析失败返回空节点（code 缺省 -1），让上层按失败降级处理。 */
    private JsonNode parseJson(String body) {
        try {
            return objectMapper.readTree(body);
        } catch (Exception e) {
            log.warn("推送响应 JSON 解析失败：{}", e.getMessage());
            return objectMapper.createObjectNode();
        }
    }

    private static String trim(String v) { return v == null ? "" : v.trim(); }

    private static String trimTrailingSlash(String v) {
        String s = trim(v);
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }
}
