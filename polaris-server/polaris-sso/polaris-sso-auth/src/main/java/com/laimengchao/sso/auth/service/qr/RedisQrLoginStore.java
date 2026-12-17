package com.laimengchao.sso.auth.service.qr;

import com.laimengchao.sso.utils.JsonUtils;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** Redis 版二维码会话存储：多实例共享，重启不丢。 */
public class RedisQrLoginStore implements QrLoginStore {

    private static final String PREFIX = "sso:qrlogin:";

    private final StringRedisTemplate redis;

    public RedisQrLoginStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void save(String token, QrLoginState state, long ttlSeconds) {
        redis.opsForValue().set(PREFIX + token, JsonUtils.toJson(state), Duration.ofSeconds(ttlSeconds));
    }

    @Override
    public QrLoginState get(String token) {
        String json = redis.opsForValue().get(PREFIX + token);
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JsonUtils.fromJson(json, QrLoginState.class);
        } catch (RuntimeException e) {
            // 脏数据直接当不存在，不让二维码登录链路抛 500
            redis.delete(PREFIX + token);
            return null;
        }
    }

    @Override
    public QrLoginState take(String token) {
        String json = redis.opsForValue().getAndDelete(PREFIX + token);
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JsonUtils.fromJson(json, QrLoginState.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public void update(String token, QrLoginState state) {
        String key = PREFIX + token;
        Long left = redis.getExpire(key, TimeUnit.SECONDS);
        if (left == null || left <= 0) {
            redis.delete(key);
            return;
        }
        redis.opsForValue().set(key, JsonUtils.toJson(state), Duration.ofSeconds(left));
    }

    @Override
    public void remove(String token) {
        redis.delete(PREFIX + token);
    }

    @Override
    public long remainingSeconds(String token) {
        Long left = redis.getExpire(PREFIX + token, TimeUnit.SECONDS);
        return left == null || left < 0 ? 0 : left;
    }
}
