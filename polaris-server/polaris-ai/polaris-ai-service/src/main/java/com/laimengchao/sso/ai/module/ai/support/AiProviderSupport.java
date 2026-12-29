package com.laimengchao.sso.ai.module.ai.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.ai.common.AiErrorCode;
import com.laimengchao.sso.ai.module.ai.entity.AiModelConfig;
import com.laimengchao.sso.common.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 大模型调用支撑：仅走 JDK 内置 HttpClient，不引入新依赖。
 * API Key 只从服务端环境变量读取（key_env 指向变量名），DB 中不存明文。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiProviderSupport {

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private final ObjectMapper objectMapper;

    /** 按「指定模型 > 场景匹配 > 默认模型 > 优先级」构造故障转移链。 */
    public List<AiModelConfig> failoverChain(String requestedKey, String scene, List<AiModelConfig> models) {
        List<AiModelConfig> enabled = new ArrayList<>();
        for (AiModelConfig m : models) {
            if (Boolean.TRUE.equals(m.getEnabled()) && hasKey(m)) {
                enabled.add(m);
            }
        }
        enabled.sort(Comparator.comparingInt(m -> m.getPriority() == null ? 100 : m.getPriority()));
        List<AiModelConfig> chain = new ArrayList<>();
        if (requestedKey != null && !requestedKey.isBlank()) {
            enabled.stream().filter(m -> requestedKey.equals(m.getModelKey())).findFirst().ifPresent(chain::add);
        }
        String sc = scene == null ? "" : scene.trim();
        if (!sc.isEmpty()) {
            enabled.stream().filter(m -> containsScene(m.getScenes(), sc) && !chain.contains(m)).forEach(chain::add);
        }
        enabled.stream().filter(m -> Boolean.TRUE.equals(m.getIsDefault()) && !chain.contains(m)).forEach(chain::add);
        enabled.stream().filter(m -> !chain.contains(m)).forEach(chain::add);
        return chain;
    }

    public boolean hasKey(AiModelConfig model) {
        return resolveApiKey(model) != null;
    }

    public String resolveApiKey(AiModelConfig model) {
        if (model == null || model.getKeyEnv() == null || model.getKeyEnv().isBlank()) {
            return null;
        }
        String key = System.getenv(model.getKeyEnv().trim());
        return key == null || key.isBlank() ? null : key.trim();
    }

    /** OpenAI 兼容协议对话；空内容重试一次，仍为空则交由上层故障转移或兜底。 */
    public Completion call(AiModelConfig model, String systemPrompt, String userPrompt) {
        return call(model, systemPrompt, userPrompt, true);
    }

    /** retryOnEmpty=false 用于精简上下文的单次补救调用，避免再次叠加超时。 */
    public Completion call(AiModelConfig model, String systemPrompt, String userPrompt, boolean retryOnEmpty) {
        return call(model, systemPrompt, userPrompt, retryOnEmpty, 25000);
    }

    /** 指定单次 HTTP 超时上限的调用，用于空内容后的短时精简上下文补救。 */
    public Completion call(AiModelConfig model, String systemPrompt, String userPrompt,
                           boolean retryOnEmpty, int maxTimeoutMs) {
        int attempts = retryOnEmpty ? 2 : 1;
        for (int attempt = 0; attempt < attempts; attempt++) {
            Completion c = invokeOnce(model, systemPrompt, userPrompt, maxTimeoutMs);
            if (!truncated(c.content())) {
                return c;
            }
            log.warn("模型返回空内容或半句截断，重试：model={} attempt={} len={}",
                    model.getModelKey(), attempt + 1, c.content() == null ? 0 : c.content().length());
        }
        throw new BizException(AiErrorCode.MODEL_CALL_FAILED, "模型 " + model.getName() + " 返回空内容");
    }

    /** 空内容，或极短且没有句末标点/JSON 结束符的半句输出，均视为无效生成。 */
    private boolean truncated(String content) {
        if (content == null || content.isBlank()) {
            return true;
        }
        String s = content.trim();
        return s.length() < 100 && !s.matches("(?s).*[。！？.!?}\\]]$");
    }

    /** OpenAI 兼容流式对话：逐段回调正文增量，返回累积文本与用量估算。 */
    public Completion stream(AiModelConfig model, String systemPrompt, String userPrompt,
                             Consumer<String> onDelta, int maxTimeoutMs) {
        String apiKey = resolveApiKey(model);
        if (apiKey == null) {
            throw new BizException(AiErrorCode.MODEL_KEY_MISSING, "模型 " + model.getName() + " 的环境变量 " + model.getKeyEnv() + " 未配置");
        }
        String base = baseUrlOf(model);
        Map<String, Object> body = buildBody(model, base, systemPrompt, userPrompt, true);
        int timeoutMs = timeoutOf(model, maxTimeoutMs);
        try {
            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/chat/completions"))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<Stream<String>> response;
            try {
                response = CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofLines()).join();
            } catch (CompletionException e) {
                throw e.getCause() instanceof BizException biz ? biz
                        : new BizException(AiErrorCode.MODEL_CALL_FAILED, "模型 " + model.getName() + " 暂不可用");
            }
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                throw new BizException(AiErrorCode.MODEL_KEY_MISSING, "模型鉴权失败（" + response.statusCode() + "），不切换备用模型");
            }
            if (response.statusCode() >= 400) {
                throw new BizException(AiErrorCode.MODEL_CALL_FAILED, "模型返回 HTTP " + response.statusCode());
            }
            StringBuilder full = new StringBuilder();
            try (Stream<String> lines = response.body()) {
                for (String line : (Iterable<String>) lines::iterator) {
                    String s = line.trim();
                    if (!s.startsWith("data:")) {
                        continue;
                    }
                    String data = s.substring(5).trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) {
                        break;
                    }
                    JsonNode node = objectMapper.readTree(data);
                    JsonNode choices = node.path("choices");
                    if (!choices.isArray() || choices.isEmpty()) {
                        continue;
                    }
                    JsonNode text = choices.get(0).path("delta").path("content");
                    if (text.isTextual() && !text.asText().isEmpty()) {
                        String piece = text.asText();
                        full.append(piece);
                        if (onDelta != null) {
                            onDelta.accept(piece);
                        }
                    }
                }
            }
            String content = full.toString();
            int outputTokens = Math.max(1, content.length() / 2);
            int inputTokens = Math.max(1, ((systemPrompt == null ? 0 : systemPrompt.length())
                    + (userPrompt == null ? 0 : userPrompt.length())) / 2);
            return new Completion(content, inputTokens, outputTokens, estimateCost(model, inputTokens, outputTokens));
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("模型流式调用失败：model={} err={}", model.getModelKey(), e.getMessage());
            throw new BizException(AiErrorCode.MODEL_CALL_FAILED, "模型 " + model.getName() + " 暂不可用");
        }
    }

    private Completion invokeOnce(AiModelConfig model, String systemPrompt, String userPrompt) {
        return invokeOnce(model, systemPrompt, userPrompt, 25000);
    }

    private Completion invokeOnce(AiModelConfig model, String systemPrompt, String userPrompt, int maxTimeoutMs) {
        String apiKey = resolveApiKey(model);
        if (apiKey == null) {
            throw new BizException(AiErrorCode.MODEL_KEY_MISSING, "模型 " + model.getName() + " 的环境变量 " + model.getKeyEnv() + " 未配置");
        }
        String base = baseUrlOf(model);
        Map<String, Object> body = buildBody(model, base, systemPrompt, userPrompt, false);
        int timeoutMs = timeoutOf(model, maxTimeoutMs);
        try {
            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/chat/completions"))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                throw new BizException(AiErrorCode.MODEL_KEY_MISSING, "模型鉴权失败（" + response.statusCode() + "），不切换备用模型");
            }
            if (response.statusCode() >= 500 || response.statusCode() >= 400) {
                throw new BizException(AiErrorCode.MODEL_CALL_FAILED, "模型返回 HTTP " + response.statusCode());
            }
            Map<String, Object> root = objectMapper.readValue(response.body(), Map.class);
            List<Map<String, Object>> choices = (List<Map<String, Object>>) root.get("choices");
            if (choices == null || choices.isEmpty()) {
                throw new BizException(AiErrorCode.MODEL_CALL_FAILED, "模型未返回内容");
            }
            Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
            String content = message == null ? "" : String.valueOf(message.getOrDefault("content", ""));
            Map<String, Object> usage = (Map<String, Object>) root.get("usage");
            int inputTokens = toInt(usage == null ? null : usage.get("prompt_tokens"));
            int outputTokens = toInt(usage == null ? null : usage.get("completion_tokens"));
            return new Completion(content, inputTokens, outputTokens, estimateCost(model, inputTokens, outputTokens));
        } catch (BizException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(AiErrorCode.MODEL_CALL_FAILED, "模型调用被中断");
        } catch (Exception e) {
            log.warn("模型调用失败：model={} err={}", model.getModelKey(), e.getMessage());
            throw new BizException(AiErrorCode.MODEL_CALL_FAILED, "模型 " + model.getName() + " 暂不可用");
        }
    }

    private String baseUrlOf(AiModelConfig model) {
        String base = model.getBaseUrl() == null ? "" : model.getBaseUrl().trim().replaceAll("/+$", "");
        if (base.isEmpty()) {
            throw new BizException(AiErrorCode.MODEL_CALL_FAILED, "模型 " + model.getName() + " 未配置 baseUrl");
        }
        return base;
    }

    private int timeoutOf(AiModelConfig model, int maxTimeoutMs) {
        return Math.min(maxTimeoutMs, model.getTimeoutMs() == null ? 30000 : Math.max(5000, model.getTimeoutMs()));
    }

    private Map<String, Object> buildBody(AiModelConfig model, String base,
                                          String systemPrompt, String userPrompt, boolean stream) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model.getModelId());
        List<Map<String, String>> messages = new ArrayList<>();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            messages.add(Map.of("role", "system", "content", systemPrompt));
        }
        messages.add(Map.of("role", "user", "content", userPrompt == null ? "" : userPrompt));
        body.put("messages", messages);
        body.put("temperature", model.getTemperature() == null ? 0.2 : model.getTemperature().doubleValue());
        body.put("max_tokens", model.getMaxInputTokens() == null ? 4000 : Math.min(model.getMaxInputTokens(), 4096));
        if (stream) {
            body.put("stream", true);
        }
        // TokenHub 混元默认开启 reasoning_content，长上下文下会耗尽输出 token 或超时导致 content 为空；
        // 关闭内部思考后直接生成正文，问答与字段抽取均更稳定，其他兼容协议模型不受影响
        if (base.toLowerCase().contains("tokenhub") || (model.getModelId() != null && model.getModelId().startsWith("hy4"))) {
            body.put("thinking", Map.of("type", "disabled"));
        }
        return body;
    }

    public BigDecimal estimateCost(AiModelConfig model, int inputTokens, int outputTokens) {
        BigDecimal in = model.getInputPrice() == null ? BigDecimal.ZERO : model.getInputPrice();
        BigDecimal out = model.getOutputPrice() == null ? BigDecimal.ZERO : model.getOutputPrice();
        BigDecimal million = BigDecimal.valueOf(1_000_000L);
        return in.multiply(BigDecimal.valueOf(inputTokens)).divide(million, 6, RoundingMode.HALF_UP)
                .add(out.multiply(BigDecimal.valueOf(outputTokens)).divide(million, 6, RoundingMode.HALF_UP))
                .setScale(4, RoundingMode.HALF_UP);
    }

    private boolean containsScene(String scenes, String target) {
        if (scenes == null || scenes.isBlank()) {
            return false;
        }
        for (String s : scenes.split("[,，]")) {
            if (s.trim().equals(target) || target.contains(s.trim())) {
                return true;
            }
        }
        return false;
    }

    private int toInt(Object value) {
        if (value == null) {
            return 0;
        }
        try {
            return ((Number) value).intValue();
        } catch (Exception e) {
            return 0;
        }
    }

    /** 单次模型返回。 */
    public record Completion(String content, int inputTokens, int outputTokens, BigDecimal cost) {
    }
}
