package com.laimengchao.sso.auth.service.qr;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 内存兜底：单实例/本地调试用，生产必须走 Redis。 */
public class MemoryQrLoginStore implements QrLoginStore {

    private static class Entry {
        final QrLoginState state;
        final long expiresAt;

        Entry(QrLoginState state, long expiresAt) {
            this.state = state;
            this.expiresAt = expiresAt;
        }
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    @Override
    public void save(String token, QrLoginState state, long ttlSeconds) {
        entries.put(token, new Entry(copy(state), System.currentTimeMillis() + ttlSeconds * 1000));
    }

    @Override
    public QrLoginState get(String token) {
        Entry entry = entries.get(token);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt <= System.currentTimeMillis()) {
            entries.remove(token);
            return null;
        }
        return copy(entry.state);
    }

    @Override
    public QrLoginState take(String token) {
        Entry entry = entries.remove(token);
        if (entry == null || entry.expiresAt <= System.currentTimeMillis()) {
            return null;
        }
        return copy(entry.state);
    }

    @Override
    public void update(String token, QrLoginState state) {
        Entry entry = entries.get(token);
        if (entry == null || entry.expiresAt <= System.currentTimeMillis()) {
            entries.remove(token);
            return;
        }
        entries.put(token, new Entry(copy(state), entry.expiresAt));
    }

    @Override
    public void remove(String token) {
        entries.remove(token);
    }

    @Override
    public long remainingSeconds(String token) {
        Entry entry = entries.get(token);
        if (entry == null) {
            return 0;
        }
        long left = (entry.expiresAt - System.currentTimeMillis()) / 1000;
        if (left <= 0) {
            entries.remove(token);
            return 0;
        }
        return left;
    }

    private QrLoginState copy(QrLoginState state) {
        if (state == null) {
            return null;
        }
        return new QrLoginState(state.getStatus(), state.getAccountId(), state.getSid(),
                state.getAccountLabel(), state.getUsername());
    }
}
