package com.laimengchao.sso.auth.service.qr;

/**
 * 二维码会话存储。生产走 Redis，本地无 Redis 时走内存兜底。
 */
public interface QrLoginStore {

    void save(String token, QrLoginState state, long ttlSeconds);

    QrLoginState get(String token);

    /** 原子取删：确认态只能被一个轮询请求消费，防止二维码重放。 */
    QrLoginState take(String token);

    void update(String token, QrLoginState state);

    void remove(String token);

    /** 剩余有效期（秒）；已过期或不存在返回 0 */
    long remainingSeconds(String token);
}
