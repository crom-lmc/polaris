package com.laimengchao.sso.account.service;

import com.laimengchao.sso.account.dto.response.ApplicationVO;

import java.util.List;

public interface AccountAppService {

    /** 账号被授权的应用 ID 列表（含已停用的，便于管理端回显勾选状态） */
    List<Long> appIds(Long accountId);

    /** 账号可用的应用详情（仅启用） */
    List<ApplicationVO> appsOf(Long accountId);

    /** 覆盖式授权：先清空再写入 */
    void grant(Long accountId, List<Long> appIds);

    /**
     * 按账号的权限码反推补应用授权（只增不减）。
     * <p>账号通过角色拥有某应用任意有效权限码时即补该应用授权，口径与 SQL24/172 一致：
     * sso 域映射到 sso-center、file 不参与、只补启用应用、幂等。开户与授角色后调用。
     *
     * @return 本次新增的授权条数
     */
    int grantByPermissions(Long accountId);

    /**
     * 给角色下所有账号按权限码反推补应用授权（只增不减）。
     * <p>角色新勾了某应用的权限码后调用，让存量账号实时获得应用授权，无需再跑反推 SQL。
     *
     * @return 本次新增的授权条数
     */
    int grantByRolePermissions(Long roleId);

}
