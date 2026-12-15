package com.laimengchao.sso.account.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.account.constant.PermissionConstants;
import com.laimengchao.sso.account.domain.entity.SsoAccountApp;
import com.laimengchao.sso.account.domain.entity.SsoAccountRole;
import com.laimengchao.sso.account.domain.entity.SsoApplication;
import com.laimengchao.sso.account.domain.entity.SsoRole;
import com.laimengchao.sso.account.dto.response.ApplicationVO;
import com.laimengchao.sso.account.mapper.SsoAccountAppMapper;
import com.laimengchao.sso.account.mapper.SsoAccountMapper;
import com.laimengchao.sso.account.mapper.SsoAccountRoleMapper;
import com.laimengchao.sso.account.mapper.SsoApplicationMapper;
import com.laimengchao.sso.account.mapper.SsoRoleMapper;
import com.laimengchao.sso.account.service.AccountAppService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AccountAppServiceImpl implements AccountAppService {

    private final SsoAccountAppMapper accountAppMapper;
    private final SsoApplicationMapper applicationMapper;
    private final SsoAccountMapper accountMapper;
    private final SsoRoleMapper roleMapper;
    private final SsoAccountRoleMapper accountRoleMapper;

    @Override
    public List<Long> appIds(Long accountId) {
        return accountAppMapper.selectAppIdsByAccount(accountId);
    }

    @Override
    public List<ApplicationVO> appsOf(Long accountId) {
        List<Long> ids = accountAppMapper.selectAppIdsByAccount(accountId);
        if (ids.isEmpty()) {
            return List.of();
        }
        LambdaQueryWrapper<SsoApplication> w = new LambdaQueryWrapper<>();
        w.in(SsoApplication::getId, ids)
                .eq(SsoApplication::getStatus, 1)
                // 隐藏应用不进「我的应用」磁贴（NULL 视为显示，兼容存量）
                .and(q -> q.isNull(SsoApplication::getShowInMyApps)
                        .or().ne(SsoApplication::getShowInMyApps, 0))
                .orderByAsc(SsoApplication::getSort).orderByAsc(SsoApplication::getId);
        return applicationMapper.selectList(w).stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int grantByPermissions(Long accountId) {
        if (accountId == null) {
            return 0;
        }
        return accountAppMapper.grantAppsByPermissions(accountId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int rebuildByPermissions(Long accountId) {
        if (accountId == null) {
            return 0;
        }
        // 先清非 file 授权（file 只走显式授权，保留），再按当前角色权限重新反推。
        // 同一事务内完成，避免中间态导致「我的应用」短暂全空。
        accountAppMapper.deleteNonFileByAccount(accountId);
        return accountAppMapper.grantAppsByPermissions(accountId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int grantByRolePermissions(Long roleId) {
        if (roleId == null) {
            return 0;
        }
        return accountAppMapper.grantAppsByRolePermissions(roleId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void grant(Long accountId, List<Long> appIds) {
        if (accountMapper.selectById(accountId) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "账户不存在");
        }
        // 去重并剔除空值，避免重复插入撞复合主键
        Set<Long> wanted = new LinkedHashSet<>();
        if (appIds != null) {
            for (Long id : appIds) {
                if (id != null) {
                    wanted.add(id);
                }
            }
        }
        // 只允许授权真实存在的应用（已停用的也允许保留授权，等启用后自然生效）
        List<SsoApplication> found = wanted.isEmpty() ? List.of() : applicationMapper.selectBatchIds(wanted);
        if (!wanted.isEmpty() && found.size() != wanted.size()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "存在无效的应用 ID");
        }

        accountAppMapper.delete(new LambdaQueryWrapper<SsoAccountApp>()
                .eq(SsoAccountApp::getAccountId, accountId));
        for (Long appId : wanted) {
            SsoAccountApp link = new SsoAccountApp();
            link.setAccountId(accountId);
            link.setAppId(appId);
            accountAppMapper.insert(link);
        }
        syncForumMemberRole(accountId, found.stream()
                .anyMatch(app -> PermissionConstants.FORUM_APP.equals(app.getCode())));
    }

    /**
     * 论坛应用访问权与「论坛用户」角色保持同步：授权论坛时补角色，取消时收回角色。
     * 角色只含北极星空前台的写操作权限，查看类接口不判权。
     */
    private void syncForumMemberRole(Long accountId, boolean hasForumApp) {
        SsoRole memberRole = roleMapper.selectByCode(PermissionConstants.FORUM_MEMBER_ROLE_CODE);
        if (memberRole == null) {
            return;
        }
        long bound = accountRoleMapper.selectCount(new LambdaQueryWrapper<SsoAccountRole>()
                .eq(SsoAccountRole::getAccountId, accountId)
                .eq(SsoAccountRole::getRoleId, memberRole.getId()));
        if (hasForumApp && bound == 0) {
            SsoAccountRole link = new SsoAccountRole();
            link.setAccountId(accountId);
            link.setRoleId(memberRole.getId());
            accountRoleMapper.insert(link);
        } else if (!hasForumApp && bound > 0) {
            accountRoleMapper.delete(new LambdaQueryWrapper<SsoAccountRole>()
                    .eq(SsoAccountRole::getAccountId, accountId)
                    .eq(SsoAccountRole::getRoleId, memberRole.getId()));
        }
    }


    private ApplicationVO toVO(SsoApplication app) {
        ApplicationVO vo = new ApplicationVO();
        vo.setId(app.getId());
        vo.setCode(app.getCode());
        vo.setName(app.getName());
        vo.setAppType(app.getAppType());
        vo.setBaseUrl(app.getBaseUrl());
        vo.setRedirectUri(app.getRedirectUri());
        vo.setIcon(app.getIcon());
        vo.setRemark(app.getRemark());
        vo.setStatus(app.getStatus());
        vo.setSort(app.getSort());
        vo.setShowInMyApps(app.getShowInMyApps() == null ? 1 : app.getShowInMyApps());
        vo.setCreatedAt(app.getCreatedAt());
        return vo;
    }
}
