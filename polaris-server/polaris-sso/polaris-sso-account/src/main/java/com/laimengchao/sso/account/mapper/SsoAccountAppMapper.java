package com.laimengchao.sso.account.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.account.domain.entity.SsoAccountApp;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SsoAccountAppMapper extends BaseMapper<SsoAccountApp> {

    @Select("SELECT app_id FROM sso_account_app WHERE account_id = #{accountId}")
    List<Long> selectAppIdsByAccount(@Param("accountId") Long accountId);

    /** 账号被授权且处于启用状态的应用编码——写进 JWT 的 apps claim */
    @Select("""
            SELECT a.code FROM sso_account_app aa
            JOIN sso_application a ON aa.app_id = a.id
            WHERE aa.account_id = #{accountId} AND a.status = 1 AND a.deleted = 0
            ORDER BY a.sort, a.id
            """)
    List<String> selectEnabledCodesByAccount(@Param("accountId") Long accountId);

    @Select("SELECT account_id FROM sso_account_app WHERE app_id = #{appId}")
    List<Long> selectAccountIdsByApp(@Param("appId") Long appId);

    /**
     * 按账号的权限码反推补应用授权（只增不减）。
     * <p>
     * 口径与 deploy/sql/24、172 完全一致：账号 -> 角色 -> 角色权限 -> 权限 app_code -> 应用。
     * 权限域 sso 映射到内置应用 sso-center；file 是非全员应用，只走显式授权，不参与反推；
     * 只补启用且未删除的应用。INSERT IGNORE 保证重复执行不冲突（复合主键 account_id+app_id）。
     */
    @Insert("""
            INSERT IGNORE INTO sso_account_app (account_id, app_id)
            SELECT DISTINCT #{accountId}, p.id
            FROM sso_account_role ar
            JOIN sso_role r ON r.id = ar.role_id AND r.deleted = 0
            JOIN sso_role_permission rp ON rp.role_id = r.id
            JOIN sso_permission pm ON rp.permission_id = pm.id AND pm.deleted = 0
            JOIN sso_application p
              ON p.code = CASE pm.app_code WHEN 'sso' THEN 'sso-center' ELSE pm.app_code END
             AND p.status = 1 AND p.deleted = 0
            WHERE ar.account_id = #{accountId} AND pm.app_code <> 'file'
            """)
    int grantAppsByPermissions(@Param("accountId") Long accountId);

    /**
     * 覆盖式重建时先清掉该账号「非 file」的应用授权：file 只走显式授权、不参与反推，
     * 必须保留；其余应用全部按当前角色权限重新反推，避免取消角色后旧授权残留。
     */
    @Delete("""
            DELETE FROM sso_account_app
            WHERE account_id = #{accountId}
              AND app_id <> (SELECT id FROM sso_application WHERE code = 'file' AND deleted = 0)
            """)
    int deleteNonFileByAccount(@Param("accountId") Long accountId);

    /**
     * 角色权限变更后，按该角色下所有账号的权限码反推补应用授权（只增不减）。
     * <p>
     * 与 {@link #grantAppsByPermissions(Long)} 同口径，区别是按角色维度批量补：
     * 给角色新勾了某应用的权限码时，持有该角色的存量账号实时获得对应应用授权，
     * 不再依赖手工跑反推 SQL。已授权的行由 INSERT IGNORE 跳过。
     */
    @Insert("""
            INSERT IGNORE INTO sso_account_app (account_id, app_id)
            SELECT DISTINCT ar.account_id, p.id
            FROM sso_account_role ar
            JOIN sso_role r ON r.id = ar.role_id AND r.deleted = 0
            JOIN sso_role_permission rp ON rp.role_id = r.id
            JOIN sso_permission pm ON rp.permission_id = pm.id AND pm.deleted = 0
            JOIN sso_application p
              ON p.code = CASE pm.app_code WHEN 'sso' THEN 'sso-center' ELSE pm.app_code END
             AND p.status = 1 AND p.deleted = 0
            WHERE ar.role_id = #{roleId} AND pm.app_code <> 'file'
            """)
    int grantAppsByRolePermissions(@Param("roleId") Long roleId);
}
