package com.laimengchao.sso.auth.config;

import com.laimengchao.sso.auth.service.qr.MemoryQrLoginStore;
import com.laimengchao.sso.auth.service.qr.QrLoginStore;
import com.laimengchao.sso.auth.service.qr.RedisQrLoginStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/** 二维码会话存储选型：与中心会话共用 Redis 开关，连不上时内存兜底。 */
@Slf4j
@Configuration
public class QrLoginStoreConfig {

    @Bean
    public QrLoginStore qrLoginStore(AuthProperties props,
                                     ObjectProvider<StringRedisTemplate> redisProvider) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (props.isSessionRedis() && redis != null) {
            try {
                String pong = redis.execute(conn -> conn.ping(), true);
                if (pong != null) {
                    log.info("扫码登录会话存储：Redis（TTL {}s）", props.getQrLoginTtlSeconds());
                    return new RedisQrLoginStore(redis);
                }
            } catch (Exception e) {
                log.warn("Redis 不可用，扫码登录会话退回内存存储：{}", e.getMessage());
            }
        }
        log.warn("扫码登录会话存储：内存（单实例；多实例部署请启用 Redis）");
        return new MemoryQrLoginStore();
    }
}
