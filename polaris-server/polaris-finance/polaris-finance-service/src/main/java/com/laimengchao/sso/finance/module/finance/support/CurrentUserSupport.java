package com.laimengchao.sso.finance.module.finance.support;

import com.laimengchao.sso.client.api.AccountApi;
import com.laimengchao.sso.client.dto.Contact;
import com.laimengchao.sso.client.dto.R;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 当前操作人显示名：按账号 ID 调账号中心 contacts 反查昵称（真实姓名），
 * 账号中心不可用或昵称为空时回落登录账号，无登录上下文时回落 system。
 * 供制单人/审核人/过账人落库，避免展示登录账号而非姓名。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CurrentUserSupport {

    private final AccountApi accountApi;

    public String displayName() {
        AccountContext.AccountInfo info = AccountContext.get();
        if (info == null) {
            return "system";
        }
        String username = info.getUsername() == null ? "" : info.getUsername().trim();
        if (info.getAccountId() == null || username.isEmpty()) {
            return username.isEmpty() ? "system" : username;
        }
        try {
            R<List<Contact>> resp = accountApi.contacts(String.valueOf(info.getAccountId()));
            if (resp != null && resp.ok() && resp.getData() != null) {
                for (Contact c : resp.getData()) {
                    if (c != null && c.getNickname() != null && !c.getNickname().isBlank()) {
                        return c.getNickname().trim();
                    }
                }
            }
        } catch (Exception e) {
            log.warn("账号中心反查昵称失败，回落登录账号，accountId={}，原因={}",
                    info.getAccountId(), e.getMessage());
        }
        return username;
    }
}
