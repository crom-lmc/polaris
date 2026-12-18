package com.laimengchao.sso.settings.module.notice.push.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laimengchao.sso.settings.module.notice.push.dto.PushBindRequest;
import com.laimengchao.sso.settings.module.notice.push.entity.PushDevice;
import com.laimengchao.sso.settings.module.notice.push.mapper.PushDeviceMapper;
import com.laimengchao.sso.settings.module.notice.push.service.PushDeviceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class PushDeviceServiceImpl implements PushDeviceService {

    private static final int PLATFORM_MAX = 16;
    private static final int CLIENT_ID_MAX = 128;

    private final PushDeviceMapper mapper;

    public PushDeviceServiceImpl(PushDeviceMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public boolean bind(Long accountId, PushBindRequest req) {
        if (accountId == null || req == null || !StringUtils.hasText(req.getClientId())) {
            return false;
        }
        String cid = cut(req.getClientId().trim(), CLIENT_ID_MAX);
        String platform = StringUtils.hasText(req.getPlatform())
                ? cut(req.getPlatform().trim().toLowerCase(), PLATFORM_MAX) : "android";

        // 同 cid 已存在（换账号/重装）：改为绑定当前账号并重新启用，避免一个 cid 归多个账号。
        PushDevice exists = mapper.selectOne(new LambdaQueryWrapper<PushDevice>()
                .eq(PushDevice::getClientId, cid).last("LIMIT 1"));
        if (exists != null) {
            mapper.update(null, new LambdaUpdateWrapper<PushDevice>()
                    .eq(PushDevice::getId, exists.getId())
                    .set(PushDevice::getAccountId, accountId)
                    .set(PushDevice::getPlatform, platform)
                    .set(PushDevice::getDeviceId, cut(req.getDeviceId(), CLIENT_ID_MAX))
                    .set(PushDevice::getStatus, 1)
                    .set(PushDevice::getLastSeenAt, LocalDateTime.now()));
            return true;
        }

        PushDevice row = new PushDevice();
        row.setAccountId(accountId);
        row.setClientId(cid);
        row.setPlatform(platform);
        row.setDeviceId(cut(req.getDeviceId(), CLIENT_ID_MAX));
        row.setStatus(1);
        row.setLastSeenAt(LocalDateTime.now());
        mapper.insert(row);
        return true;
    }

    @Override
    @Transactional
    public int unbindAll(Long accountId) {
        if (accountId == null) return 0;
        return mapper.update(null, new LambdaUpdateWrapper<PushDevice>()
                .eq(PushDevice::getAccountId, accountId)
                .eq(PushDevice::getStatus, 1)
                .set(PushDevice::getStatus, 0)
                .set(PushDevice::getLastSeenAt, LocalDateTime.now()));
    }

    @Override
    @Transactional
    public int unbindByClientId(String clientId) {
        if (!StringUtils.hasText(clientId)) return 0;
        return mapper.update(null, new LambdaUpdateWrapper<PushDevice>()
                .eq(PushDevice::getClientId, clientId.trim())
                .set(PushDevice::getStatus, 0)
                .set(PushDevice::getLastSeenAt, LocalDateTime.now()));
    }

    @Override
    public List<String> activeClientIds(Long accountId) {
        if (accountId == null) return List.of();
        return mapper.selectList(new LambdaQueryWrapper<PushDevice>()
                        .select(PushDevice::getClientId)
                        .eq(PushDevice::getAccountId, accountId)
                        .eq(PushDevice::getStatus, 1))
                .stream().map(PushDevice::getClientId).filter(StringUtils::hasText).toList();
    }

    private static String cut(String v, int max) {
        if (v == null) return null;
        return v.length() <= max ? v : v.substring(0, max);
    }
}
