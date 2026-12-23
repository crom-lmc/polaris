package com.laimengchao.sso.account.service.impl;
import com.laimengchao.sso.account.security.impl.AccountContextServiceImpl;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.account.constant.PermissionConstants;
import com.laimengchao.sso.account.domain.entity.SsoAccount;
import com.laimengchao.sso.account.domain.entity.SsoAccountApp;
import com.laimengchao.sso.account.domain.entity.SsoAccountRole;
import com.laimengchao.sso.account.domain.entity.SsoApplication;
import com.laimengchao.sso.account.domain.entity.SsoRole;
import com.laimengchao.sso.account.dto.request.CreateAccountRequest;
import com.laimengchao.sso.account.dto.request.InternalOpenAccountRequest;
import com.laimengchao.sso.account.dto.request.ResetPasswordRequest;
import com.laimengchao.sso.account.dto.request.UpdateAccountRequest;
import com.laimengchao.sso.account.dto.response.AccountVO;
import com.laimengchao.sso.account.dto.response.LoginResult;
import com.laimengchao.sso.account.dto.response.OpenAccountResult;
import com.laimengchao.sso.account.dto.response.PermissionVO;
import com.laimengchao.sso.account.integration.EhrOrgClient;
import com.laimengchao.sso.account.mapper.SsoAccountAppMapper;
import com.laimengchao.sso.account.mapper.SsoAccountMapper;
import com.laimengchao.sso.account.mapper.SsoAccountRoleMapper;
import com.laimengchao.sso.account.mapper.SsoApplicationMapper;
import com.laimengchao.sso.account.mapper.SsoRoleMapper;
import com.laimengchao.sso.account.security.PasswordPolicy;
import com.laimengchao.sso.common.security.ScopeCodeCache;
import com.laimengchao.sso.file.client.api.FileApi;
import com.laimengchao.sso.file.client.dto.FileAliasRequest;
import com.laimengchao.sso.file.client.dto.FileMeta;
import com.laimengchao.sso.file.client.dto.FileUploadRequest;
import com.laimengchao.sso.file.client.dto.R;
import com.laimengchao.sso.settings.client.support.SettingsClient;
import com.laimengchao.sso.account.service.AccountAppService;
import com.laimengchao.sso.account.service.AccountService;
import com.laimengchao.sso.account.service.AuditLogService;
import com.laimengchao.sso.account.service.PermissionService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.enums.AccountStatus;
import com.laimengchao.sso.common.enums.PermissionType;
import com.laimengchao.sso.common.security.MenuMeta;
import com.laimengchao.sso.utils.AccountContext;
import com.laimengchao.sso.utils.Asserts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    /** 演示账户用户名，与网关只读拦截保持一致 */
    private static final String DEMO_ACCOUNT_USERNAME = "yanshi";

    private final SsoAccountMapper accountMapper;
    private final SsoAccountRoleMapper accountRoleMapper;
    private final SsoRoleMapper roleMapper;
    private final SsoApplicationMapper applicationMapper;
    private final SsoAccountAppMapper accountAppMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final EhrOrgClient ehrOrgClient;
    private final AuditLogService auditLogService;
    private final ScopeCodeCache scopeCodeCache;
    private final SettingsClient settingsClient;
    private final PermissionService permissionService;
    private final AccountAppService accountAppService;
    private final FileApi fileApi;

    @Value("${sso.security.max-login-fail:5}")
    private int maxLoginFail;
    @Value("${sso.security.lock-minutes:30}")
    private int lockMinutes;

    @Override
    public PageResult<AccountVO> page(int page, int size, String keyword, Long orgId) {
        LambdaQueryWrapper<SsoAccount> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            // nested 必须包起来：否则后面再拼 orgId 的 in() 时，SQL 会变成
            // username LIKE ? OR nickname LIKE ? OR email LIKE ? AND id IN (...)，
            // AND 优先级更高，组织过滤就只作用于最后一个 like 了。
            w.nested(q -> q.like(SsoAccount::getUsername, kw)
                    .or().like(SsoAccount::getNickname, kw)
                    .or().like(SsoAccount::getEmail, kw));
        }

        // 数据权限过滤：自动把当前账号的 scopeCode 转成 orgId 列表灌进查询
        String scopeCode = scopeCodeCache.get(AccountContext.getAccountId());
        if (scopeCode != null && !scopeCode.isBlank()) {
            // scopeCode 转 orgId（scopeCode 是 org.code，需要通过 EhrOrgClient 反查 accountIds）
            // EhrOrgClient.accountIds 内部应该支持按 org_code 拿 account 列表
            // 用可变 List 包装：accountIdsByCode 命中缓存时返回的是不可变 List，retainAll 会抛 UnsupportedOperationException
            List<Long> scopeIds = new ArrayList<>(ehrOrgClient.accountIdsByCode(scopeCode));
            if (orgId != null) {
                // 前端也选了 orgId → 取交集（取更小的范围）
                List<Long> frontendIds = ehrOrgClient.accountIds(orgId);
                scopeIds.retainAll(frontendIds);
            }
            // 交集为空时不能直接 in 空集合：MyBatis-Plus 会生成非法的 `IN ()`，
            // MySQL 报 near '))' 语法错误，被全局兜底成「系统异常」。与下方分支一致返回空页。
            if (scopeIds.isEmpty()) {
                return PageResult.of(List.of(), 0, page, size);
            }
            w.in(SsoAccount::getId, scopeIds);
        } else if (orgId != null) {
            // 没 scopeCode 但前端选了 orgId
            List<Long> ids = ehrOrgClient.accountIds(orgId);
            if (ids.isEmpty()) {
                return PageResult.of(List.of(), 0, page, size);
            }
            w.in(SsoAccount::getId, ids);
        }

        w.orderByDesc(SsoAccount::getCreatedAt);
        IPage<SsoAccount> ip = accountMapper.selectPage(new Page<>(page, size), w);
        List<AccountVO> records = ip.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(records, ip.getTotal(), page, size);
    }

    @Override
    public AccountVO detail(Long id) {
        SsoAccount a = accountMapper.selectById(id);
        Asserts.notNull(a, ErrorCode.NOT_FOUND, "账户不存在");
        return toVO(a);
    }

    @Override
    public List<SsoAccount> contactsByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        return accountMapper.selectContactsByIds(ids);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AccountVO create(CreateAccountRequest req) {
        Asserts.notEmpty(req.getUsername(), ErrorCode.PARAM_ERROR, "登录名必填");
        Asserts.notEmpty(req.getPassword(), ErrorCode.PARAM_ERROR, "密码必填");
        PasswordPolicy.validate(req.getPassword());
        Asserts.isTrue(req.getUsername().matches("^[a-zA-Z0-9_]{3,32}$"),
                ErrorCode.PARAM_ERROR, "登录名需 3-32 位字母/数字/下划线");
        Asserts.isFalse(accountMapper.selectByUsername(req.getUsername()) != null,
                ErrorCode.CONFLICT, "登录名已存在");
        if (req.getEmail() != null && !req.getEmail().isBlank()) {
            Asserts.isFalse(accountMapper.selectByEmail(req.getEmail()) != null,
                    ErrorCode.CONFLICT, "邮箱已存在");
        }

        SsoAccount a = new SsoAccount();
        a.setUsername(req.getUsername());
        a.setNickname(req.getNickname() == null ? req.getUsername() : req.getNickname());
        // 邮箱为空时存 NULL（而非 ""），否则 uk_email 唯一索引会因多个空串冲突
        a.setEmail(req.getEmail() == null || req.getEmail().isBlank() ? null : req.getEmail());
        a.setPhone(req.getPhone() == null ? "" : req.getPhone());
        a.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        a.setStatus(AccountStatus.NORMAL.getCode());
        a.setSource("local");
        a.setPwdResetRequired(0);
        a.setLoginFailCount(0);
        accountMapper.insert(a);

        if (req.getRoleIds() != null && !req.getRoleIds().isEmpty()) {
            linkRoles(a.getId(), req.getRoleIds());
        }
        return toVO(a);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AccountVO update(Long id, UpdateAccountRequest req) {
        SsoAccount a = accountMapper.selectById(id);
        Asserts.notNull(a, ErrorCode.NOT_FOUND, "账户不存在");

        if (req.getEmail() != null && !req.getEmail().isBlank()) {
            Asserts.isTrue(accountMapper.countEmailExceptId(req.getEmail(), id) == 0,
                    ErrorCode.CONFLICT, "邮箱已存在");
            a.setEmail(req.getEmail());
        }
        if (req.getNickname() != null) {
            a.setNickname(req.getNickname());
        }
        if (req.getPhone() != null) {
            a.setPhone(req.getPhone());
        }
        accountMapper.updateById(a);

        accountRoleMapper.delete(new LambdaQueryWrapper<SsoAccountRole>()
                .eq(SsoAccountRole::getAccountId, id));
        if (req.getRoleIds() != null && !req.getRoleIds().isEmpty()) {
            linkRoles(id, req.getRoleIds());
        }
        return toVO(a);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SsoAccount a = accountMapper.selectById(id);
        Asserts.notNull(a, ErrorCode.NOT_FOUND, "账户不存在");
        Asserts.isFalse(isSuperAdminAccount(id), ErrorCode.FORBIDDEN, "超级管理员账户不可删除");
        accountMapper.deleteById(id);
        accountRoleMapper.delete(new LambdaQueryWrapper<SsoAccountRole>()
                .eq(SsoAccountRole::getAccountId, id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enable(Long id) {
        SsoAccount a = require(id);
        a.setStatus(AccountStatus.NORMAL.getCode());
        a.setLockedUntil(null);
        a.setLoginFailCount(0);
        accountMapper.updateById(a);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void disable(Long id) {
        SsoAccount a = require(id);
        Asserts.isFalse(isSuperAdminAccount(id), ErrorCode.FORBIDDEN, "超级管理员账户不可禁用");
        a.setStatus(AccountStatus.DISABLED.getCode());
        accountMapper.updateById(a);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setEnabled(Long id, boolean enabled) {
        SsoAccount a = require(id);
        if (enabled) {
            // 复职同时清掉锁定与失败计数：否则上一次锁定还会继续挡着
            a.setStatus(AccountStatus.NORMAL.getCode());
            a.setLockedUntil(null);
            a.setLoginFailCount(0);
        } else {
            Asserts.isFalse(isSuperAdminAccount(id), ErrorCode.FORBIDDEN, "超级管理员账户不可禁用");
            a.setStatus(AccountStatus.DISABLED.getCode());
        }
        accountMapper.updateById(a);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unlock(Long id) {
        SsoAccount a = require(id);
        a.setStatus(AccountStatus.NORMAL.getCode());
        a.setLockedUntil(null);
        a.setLoginFailCount(0);
        accountMapper.updateById(a);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long id, ResetPasswordRequest req) {
        SsoAccount a = require(id);
        Asserts.notEmpty(req.getNewPassword(), ErrorCode.PARAM_ERROR, "新密码必填");
        PasswordPolicy.validate(req.getNewPassword());
        a.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        a.setPwdResetRequired(req.getForceChange() == null || req.getForceChange() ? 1 : 0);
        a.setLoginFailCount(0);
        a.setLockedUntil(null);
        accountMapper.updateById(a);
        auditLogService.record(AuditLogServiceImpl.PASSWORD_RESET, AuditLogServiceImpl.TARGET_ACCOUNT, id,
                "channel=admin;forceChange=" + (a.getPwdResetRequired() == 1));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeMyPassword(Long id, String oldPassword, String newPassword) {
        SsoAccount a = accountMapper.selectById(id);
        Asserts.notNull(a, ErrorCode.NOT_FOUND, "账户不存在");
        Asserts.notEmpty(oldPassword, ErrorCode.PARAM_ERROR, "原密码必填");
        Asserts.notEmpty(newPassword, ErrorCode.PARAM_ERROR, "新密码必填");
        // 与登录失败锁定解耦：原密码错误只报错，不累加锁定计数
        if (!passwordEncoder.matches(oldPassword, a.getPasswordHash())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "原密码错误");
        }
        PasswordPolicy.validate(newPassword);
        a.setPasswordHash(passwordEncoder.encode(newPassword));
        // 改密后视为已满足改密要求，并清空失败计数/锁定，避免被旧锁定态卡住
        a.setPwdResetRequired(0);
        a.setLoginFailCount(0);
        a.setLockedUntil(null);
        accountMapper.updateById(a);
        auditLogService.record(AuditLogServiceImpl.PASSWORD_CHANGE, AuditLogServiceImpl.TARGET_ACCOUNT, id,
                "channel=self");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPasswordByAccount(Long id, String newPassword, String clientIp, String userAgent) {
        SsoAccount a = require(id);
        Asserts.notEmpty(newPassword, ErrorCode.PARAM_ERROR, "新密码必填");
        PasswordPolicy.validate(newPassword);
        a.setPasswordHash(passwordEncoder.encode(newPassword));
        a.setPwdResetRequired(0);
        a.setLoginFailCount(0);
        a.setLockedUntil(null);
        accountMapper.updateById(a);
        auditLogService.recordInternal(a.getId(), a.getUsername(), AuditLogServiceImpl.PASSWORD_RESET,
                AuditLogServiceImpl.TARGET_ACCOUNT, id, "channel=email", clientIp, userAgent);
    }

    @Override
    public SsoAccount authenticate(String username, String password) {
        // 登录名与邮箱都可作为账号标识：先按登录名查，查不到再按邮箱查（如 yangjinglei / yangjinglei@xckj.com）
        SsoAccount a = accountMapper.selectByUsername(username);
        if (a == null) {
            a = accountMapper.selectByEmail(username);
        }
        if (a == null) {
            // 账号不存在，登录失败可预期；记录用户名便于排查撞库（不记录密码）
            log.warn("登录失败：账号不存在 username={}", username);
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        // 演示账号仅在「演示模式」开启时允许登录。开关在配置中心安全配置维护，
        // 经 settings-client 读取（fail-close：配置中心不可用时按关闭处理，拒绝登录）。
        boolean demoAccount = DEMO_ACCOUNT_USERNAME.equals(username);
        if (demoAccount && !settingsClient.demoMode()) {
            throw new BizException(4032, "演示模式未开启，演示账号暂不可登录");
        }
        // 演示账号不参与登录失败锁定：演示现场输错密码不应把账号锁死，
        // 仍严格校验演示模式开关、账号禁用状态与密码，安全边界不放松。
        if (!demoAccount && a.getStatus() != null && a.getStatus() == AccountStatus.LOCKED.getCode()) {
            log.warn("登录失败：账户已锁定 username={} accountId={}", username, a.getId());
            throw new BizException(ErrorCode.FORBIDDEN, "账户已锁定，请联系管理员解锁");
        }
        if (a.getStatus() != null && a.getStatus() == AccountStatus.DISABLED.getCode()) {
            log.warn("登录失败：账户已禁用 username={} accountId={}", username, a.getId());
            throw new BizException(ErrorCode.FORBIDDEN, "账户已被禁用");
        }
        if (!passwordEncoder.matches(password, a.getPasswordHash())) {
            if (demoAccount) {
                log.warn("登录失败：密码错误（演示账号不触发锁定）username={} accountId={}", username, a.getId());
                throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
            }
            int fails = (a.getLoginFailCount() == null ? 0 : a.getLoginFailCount()) + 1;
            a.setLoginFailCount(fails);
            if (fails >= maxLoginFail) {
                a.setStatus(AccountStatus.LOCKED.getCode());
                a.setLockedUntil(LocalDateTime.now().plusMinutes(lockMinutes));
                // 密码连续错误触发锁定，属安全事件
                log.warn("账户因连续登录失败被锁定：username={} accountId={} fails={} lockMinutes={}",
                        username, a.getId(), fails, lockMinutes);
            } else {
                log.warn("登录失败：密码错误 username={} accountId={} fails={}", username, a.getId(), fails);
            }
            accountMapper.updateById(a);
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        // 成功：清零失败计数
        a.setLoginFailCount(0);
        a.setLastLoginAt(LocalDateTime.now());
        if (a.getStatus() != null && a.getStatus() == AccountStatus.LOCKED.getCode()) {
            a.setStatus(AccountStatus.NORMAL.getCode());
            a.setLockedUntil(null);
        }
        accountMapper.updateById(a);
        log.info("登录成功：username={} accountId={}", username, a.getId());
        return a;
    }

    @Override
    public LoginResult buildLoginResult(Long accountId) {
        return buildLoginResult(accountId, PermissionConstants.PLATFORM_APP);
    }

    @Override
    public LoginResult buildLoginResult(Long accountId, String appCode) {
        SsoAccount a = accountMapper.selectById(accountId);
        Asserts.notNull(a, ErrorCode.NOT_FOUND, "账户不存在");
        String app = (appCode == null || appCode.isBlank())
                ? PermissionConstants.PLATFORM_APP : appCode.trim();
        // 应用写错时宁可报错，也不要签出一个「什么权限都没有」的令牌——那种故障最难查
        if (!PermissionConstants.PLATFORM_APP.equals(app)) {
            Asserts.notNull(applicationMapper.selectByCode(app), ErrorCode.NOT_FOUND,
                    "应用不存在：" + app);
        }
        List<String> roleCodes = accountMapper.selectRoleCodesByAccountId(accountId);
        boolean superAdmin = roleCodes.contains(AccountContextServiceImpl.SUPER_ADMIN_ROLE);
        // 权限码按应用切分：超管拿该应用的全部码，普通账号拿角色在该应用下授权的码
        List<String> permissions = superAdmin
                ? accountMapper.selectAllPermissionCodes(app)
                : accountMapper.selectPermissionCodesByAccountId(accountId, app);
        // 可访问应用：超管视作全部启用应用；普通账号查授权表（已停用的应用不签发）
        List<String> apps = superAdmin
                ? applicationMapper.selectEnabledCodes()
                : accountAppMapper.selectEnabledCodesByAccount(accountId);

        LoginResult r = new LoginResult();
        r.setAccountId(a.getId());
        r.setUsername(a.getUsername());
        r.setNickname(a.getNickname());
        r.setAvatarUrl(a.getAvatarUrl());
        r.setSuperAdmin(superAdmin);
        r.setAppCode(app);
        r.setPermissions(permissions);
        r.setMenus(buildMenus(app, permissions));
        r.setPermissionNames(buildPermissionNames(app, permissions));
        r.setApps(apps);
        return r;
    }

    /**
     * 权限树里的菜单节点随身份快照下发：名称、排序、父子层级只认 SSO 维护的值。
     * 前端据此渲染侧栏，不再保存自己的菜单名称与顺序。
     */
    private List<MenuMeta> buildMenus(String app, List<String> permissions) {
        List<PermissionVO> all = permissionService.listAll(app);
        Map<Long, String> codeById = new HashMap<>();
        for (PermissionVO p : all) {
            codeById.put(p.getId(), p.getCode());
        }
        Set<String> granted = new HashSet<>(permissions);
        List<MenuMeta> menus = new ArrayList<>();
        for (PermissionVO p : all) {
            if (p.getType() == null || p.getType() != PermissionType.MENU.getCode()
                    || !granted.contains(p.getCode())) {
                continue;
            }
            MenuMeta m = new MenuMeta();
            m.setCode(p.getCode());
            m.setName(p.getName());
            m.setSort(p.getSort() == null ? 0 : p.getSort());
            m.setParentCode(p.getParentId() == null || p.getParentId() == 0L
                    ? null : codeById.get(p.getParentId()));
            menus.add(m);
        }
        // listAll 已按 sort 排序；这里再稳定排一次，确保任意调用方拿到的顺序一致
        menus.sort(Comparator.comparingInt(MenuMeta::getSort));
        return menus;
    }

    /**
     * 当前账户在该应用内可见权限点的 code→name 映射，随身份快照下发。
     * 前端按钮/卡片/Tab 的展示名称只认这里的值：改 sso_permission.name 即生效。
     * 只放已授权码，且只取该应用范围，避免下发无关名称。
     */
    private Map<String, String> buildPermissionNames(String app, List<String> permissions) {
        Set<String> granted = new HashSet<>(permissions);
        Map<String, String> names = new HashMap<>();
        for (PermissionVO p : permissionService.listAll(app)) {
            if (p.getCode() != null && granted.contains(p.getCode()) && p.getName() != null) {
                names.put(p.getCode(), p.getName());
            }
        }
        return names;
    }

    // ---------------- 内部工具 ----------------

    @Override
    public LoginResult principal(Long accountId) {
        return principal(accountId, PermissionConstants.PLATFORM_APP);
    }

    @Override
    public LoginResult principal(Long accountId, String appCode) {
        SsoAccount a = require(accountId);
        if (a.getStatus() != null && a.getStatus() == AccountStatus.LOCKED.getCode()) {
            throw new BizException(ErrorCode.FORBIDDEN, "账户已锁定");
        }
        if (a.getStatus() != null && a.getStatus() == AccountStatus.DISABLED.getCode()) {
            throw new BizException(ErrorCode.FORBIDDEN, "账户已被禁用");
        }
        return buildLoginResult(accountId, appCode);
    }

    /**
     * 服务间开户（EHR 创建人员时调用）。
     * <p>
     * 幂等策略：先按登录名、再按邮箱命中已有账号——HR 重复提交不该造出第二个账号；
     * 命中后只补授权，不重置密码（否则会把员工自己改过的密码冲掉）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public OpenAccountResult openAccount(InternalOpenAccountRequest req) {
        String email = trimToNull(req.getEmail());
        String phone = req.getMobile() == null ? "" : req.getMobile().trim();
        String nickname = trimToNull(req.getNickname());

        SsoAccount account = null;
        String wantedUsername = trimToNull(req.getUsername());
        if (wantedUsername != null) {
            account = accountMapper.selectByUsername(wantedUsername);
        }
        if (account == null && email != null) {
            account = accountMapper.selectByEmail(email);
        }

        OpenAccountResult result = new OpenAccountResult();
        if (account == null) {
            String username = generateUniqueUsername(wantedUsername, email, phone);
            String password = trimToNull(req.getPassword());
            if (password == null) {
                password = randomPassword();
            } else {
                PasswordPolicy.validate(password);
            }
            // 邮箱可能已被别的登录名占用（uk_email 唯一索引），此时宁可不写邮箱也不要让开户失败
            String emailToUse = email != null && accountMapper.selectByEmail(email) == null ? email : null;

            SsoAccount a = new SsoAccount();
            a.setUsername(username);
            a.setNickname(nickname == null ? username : nickname);
            a.setEmail(emailToUse);
            a.setPhone(phone);
            a.setPasswordHash(passwordEncoder.encode(password));
            a.setStatus(AccountStatus.NORMAL.getCode());
            a.setSource(trimToNull(req.getSource()) == null ? "ehr" : req.getSource().trim());
            // 初始密码由系统生成时必须首登改密；调用方显式传密码的也保持同样要求
            a.setPwdResetRequired(1);
            a.setLoginFailCount(0);
            accountMapper.insert(a);
            account = a;
            result.setInitialPassword(password);
            result.setCreated(true);
        } else {
            result.setCreated(false);
            result.setNotice("已存在账号 " + account.getUsername() + "（按登录名/邮箱匹配），本次只补齐授权");
        }

        // 应用授权（幂等：已授权不重复插）
        for (String code : safeList(req.getAppCodes())) {
            SsoApplication app = applicationMapper.selectByCode(code);
            if (app == null) {
                continue;
            }
            Long exists = accountAppMapper.selectCount(new LambdaQueryWrapper<SsoAccountApp>()
                    .eq(SsoAccountApp::getAccountId, account.getId())
                    .eq(SsoAccountApp::getAppId, app.getId()));
            if (exists == null || exists == 0) {
                SsoAccountApp link = new SsoAccountApp();
                link.setAccountId(account.getId());
                link.setAppId(app.getId());
                accountAppMapper.insert(link);
            }
            result.getApps().add(app.getCode());
        }

        // 角色授权（幂等）
        for (String code : safeList(req.getRoleCodes())) {
            SsoRole role = roleMapper.selectByCode(code);
            if (role == null) {
                continue;
            }
            Long exists = accountRoleMapper.selectCount(new LambdaQueryWrapper<SsoAccountRole>()
                    .eq(SsoAccountRole::getAccountId, account.getId())
                    .eq(SsoAccountRole::getRoleId, role.getId()));
            if (exists == null || exists == 0) {
                SsoAccountRole link = new SsoAccountRole();
                link.setAccountId(account.getId());
                link.setRoleId(role.getId());
                accountRoleMapper.insert(link);
            }
            result.getRoles().add(role.getCode());
        }

        // 角色授权后按权限码反推补应用授权：员工自助(EMPLOYEE_SELF)等角色带的
        // service/wiki/meeting 等权限码，实时转化为「我的应用」入口与 OAuth 换票权限。
        // 与埋点下发的默认 appCodes 取并集、只增不减，新应用只要挂了权限码就自动开通。
        int granted = accountAppService.grantByPermissions(account.getId());
        if (granted > 0) {
            for (String code : accountAppMapper.selectEnabledCodesByAccount(account.getId())) {
                if (!result.getApps().contains(code)) {
                    result.getApps().add(code);
                }
            }
        }

        result.setAccountId(account.getId());
        result.setUsername(account.getUsername());
        return result;
    }

    /**
     * 生成登录名：有邮箱就直接用邮箱全地址（库内存量账号即此形态，登录接口也支持邮箱登录），
     * 没有邮箱时依次退化为期望登录名 → 手机号 → 随机串，逐个消解冲突（最多试 50 次）。
     */
    private String generateUniqueUsername(String wanted, String email, String phone) {
        String base = trimToNull(email);
        if (base == null) {
            base = trimToNull(wanted);
        }
        if (base != null) {
            base = base.replaceAll("\\s", "").toLowerCase();
            int at = base.indexOf('@');
            if (at > 0) {
                // 邮箱必须保留 @ 与域名：这里若截前缀或清洗掉 @，就会生成 laimengchao 这种短名
                String local = base.substring(0, at).replaceAll("[^a-z0-9_.+-]", "");
                String domain = base.substring(at + 1).replaceAll("[^a-z0-9.-]", "");
                base = local.isEmpty() || domain.isEmpty() ? null : local + "@" + domain;
            } else {
                base = base.replaceAll("[^a-z0-9_]", "");
            }
        }
        if (base == null || base.isEmpty()) {
            base = phone != null && !phone.isBlank() ? phone.replaceAll("[^0-9]", "") : "";
        }
        if (base.isEmpty()) {
            base = "u" + System.currentTimeMillis() % 1000000;
        }
        if (base.length() < 3) {
            base = "u" + base + "001";
        }
        if (base.length() > 64) {
            base = base.substring(0, 64);
        }
        String candidate = base;
        for (int i = 1; i <= 50 && accountMapper.selectByUsername(candidate) != null; i++) {
            candidate = base + i;
        }
        if (accountMapper.selectByUsername(candidate) != null) {
            candidate = base + (System.currentTimeMillis() % 10000);
        }
        return candidate;
    }

    /** 12 位随机初始密码：大小写+数字+特殊各取几位后打乱，天然满足「四类中至少三类」 */
    private String randomPassword() {
        final String upper = "ABCDEFGHJKLMNPQRSTUVWXYZ";
        final String lower = "abcdefghijkmnpqrstuvwxyz";
        final String digit = "23456789";
        // 密码策略黑名单排除了 & $ % ( ) 等元字符，这里只用安全特殊字符
        final String special = "@#^*!?";
        java.security.SecureRandom random = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            sb.append(upper.charAt(random.nextInt(upper.length())));
            sb.append(lower.charAt(random.nextInt(lower.length())));
            sb.append(digit.charAt(random.nextInt(digit.length())));
            sb.append(special.charAt(random.nextInt(special.length())));
        }
        char[] chars = sb.toString().toCharArray();
        for (int i = chars.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char tmp = chars[i];
            chars[i] = chars[j];
            chars[j] = tmp;
        }
        return new String(chars);
    }

    private java.util.List<String> safeList(java.util.List<String> raw) {
        if (raw == null) {
            return java.util.List.of();
        }
        return raw.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList();
    }

    private String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private SsoAccount require(Long id) {
        SsoAccount a = accountMapper.selectById(id);
        Asserts.notNull(a, ErrorCode.NOT_FOUND, "账户不存在");
        return a;
    }

    private void linkRoles(Long accountId, List<Long> roleIds) {
        for (Long roleId : roleIds) {
            SsoAccountRole ar = new SsoAccountRole();
            ar.setAccountId(accountId);
            ar.setRoleId(roleId);
            accountRoleMapper.insert(ar);
        }
        // 变更角色后覆盖式重建应用授权：先清非 file 旧授权，再按当前角色权限重新反推。
        // 这样取消管理员等角色后，旧角色时期的应用入口不会残留（只增不减的 grantByPermissions 做不到）。
        // file 只走显式授权、保留；sso-center 常驻由反推补回。口径与 SQL24/172 统一。
        accountAppService.rebuildByPermissions(accountId);
    }

    private List<String> getRoleCodes(Long accountId) {
        List<Long> roleIds = accountRoleMapper.selectList(
                        new LambdaQueryWrapper<SsoAccountRole>().eq(SsoAccountRole::getAccountId, accountId))
                .stream().map(SsoAccountRole::getRoleId).collect(Collectors.toList());
        if (roleIds.isEmpty()) {
            return new ArrayList<>();
        }
        return roleMapper.selectBatchIds(roleIds).stream()
                .map(SsoRole::getCode).collect(Collectors.toList());
    }

    private boolean isSuperAdminAccount(Long accountId) {
        return getRoleCodes(accountId).contains(AccountContextServiceImpl.SUPER_ADMIN_ROLE);
    }


    private AccountVO toVO(SsoAccount a) {
        AccountVO vo = new AccountVO();
        vo.setId(a.getId());
        vo.setUsername(a.getUsername());
        vo.setNickname(a.getNickname());
        vo.setAvatarUrl(a.getAvatarUrl());
        vo.setEmail(a.getEmail());
        vo.setPhone(a.getPhone());
        vo.setStatus(a.getStatus());
        vo.setStatusDesc(a.getStatus() == null ? ""
                : AccountStatus.of(a.getStatus()).getDesc());
        vo.setSource(a.getSource());
        vo.setPwdResetRequired(a.getPwdResetRequired());
        vo.setLastLoginAt(a.getLastLoginAt());
        vo.setCreatedAt(a.getCreatedAt());
        vo.setRoles(getRoleCodes(a.getId()));
        vo.setDataScopeOrgCode(a.getDataScopeOrgCode());
        return vo;
    }

    @Override
    public String dataScopeCode(Long accountId) {
        return scopeCodeCache.get(accountId);
    }

    @Override
    @Transactional
    public void setDataScope(Long accountId, String dataScopeOrgCode) {
        SsoAccount acc = accountMapper.selectById(accountId);
        if (acc == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        acc.setDataScopeOrgCode(dataScopeOrgCode);
        accountMapper.updateById(acc);
        // 主动删 Redis 缓存，所有节点下次查就走 DB/Feign 拉最新
        scopeCodeCache.invalidate(accountId);
    }

    /** 头像稳定公开直链前缀：网关已把该前缀路由到 file-service 的 legacy 读取端点 */
    private static final String AVATAR_URL_PREFIX = "/api/file/legacy/avatar";
    private static final String AVATAR_BIZ_TYPE = "account_avatar";
    private static final long AVATAR_MAX_BYTES = 5L * 1024 * 1024;

    @Override
    @Transactional
    public void updateAvatar(Long id, String avatarUrl) {
        SsoAccount acc = accountMapper.selectById(id);
        if (acc == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        String value = avatarUrl == null ? "" : avatarUrl.trim();
        if (!value.isEmpty() && !isValidAvatar(value)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "头像格式不正确");
        }
        acc.setAvatarUrl(value.isEmpty() ? null : value);
        accountMapper.updateById(acc);
    }

    /**
     * 校验头像取值：内置卡通 builtin:1..8，或本服务生成的稳定直链，或绝对 http(s) URL。
     * 拒绝任意相对路径，避免把站内其它接口当成图片。
     */
    private boolean isValidAvatar(String value) {
        if (value.matches("builtin:[1-8]")) return true;
        if (value.startsWith(AVATAR_URL_PREFIX)) return true;
        return value.matches("^https?://\\S+$");
    }

    @Override
    public String uploadAvatar(Long accountId, String originalName, String contentType, String base64Content) {
        if (base64Content == null || base64Content.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "图片内容不能为空");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64Content.replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "图片内容格式不正确");
        }
        if (bytes.length == 0 || bytes.length > AVATAR_MAX_BYTES) {
            throw new BizException(ErrorCode.PARAM_ERROR, "头像不能超过 5MB");
        }
        String name = originalName == null || originalName.isBlank() ? "avatar.png" : originalName.trim();
        String type = contentType == null || contentType.isBlank() ? guessImageType(name) : contentType.trim();
        if (!type.toLowerCase().startsWith("image/")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "头像仅支持图片格式");
        }
        String fileId;
        try {
            FileUploadRequest request = new FileUploadRequest();
            request.setBizType(AVATAR_BIZ_TYPE);
            request.setVisibility("PUBLIC");
            request.setOriginalName(name);
            request.setContentType(type);
            request.setContent(Base64.getEncoder().encodeToString(bytes));
            request.setOwnerType("ACCOUNT_AVATAR");
            request.setOwnerId(String.valueOf(accountId));
            request.setUploaderId(accountId);
            R<FileMeta> result = fileApi.upload(request);
            FileMeta meta = result == null ? null : result.getData();
            if (result == null || !result.ok() || meta == null || meta.getId() == null) {
                throw new IllegalStateException(result == null ? "无响应" : result.getMessage());
            }
            fileId = meta.getId();
            // 注册稳定别名：网关 /api/file/legacy/** → file-service，匿名可读，长期有效
            String aliasPath = AVATAR_URL_PREFIX + "/" + fileId + avatarExt(name, type);
            FileAliasRequest alias = new FileAliasRequest();
            alias.setOldPath(aliasPath);
            alias.setFileId(fileId);
            alias.setSourceApp("account");
            R<Void> aliasResult = fileApi.registerAlias(alias);
            if (aliasResult == null || !aliasResult.ok()) {
                throw new IllegalStateException("头像别名注册失败");
            }
            return aliasPath;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("头像上传失败 accountId={}", accountId, e);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "头像上传失败，请稍后重试");
        }
    }

    private String guessImageType(String name) {
        String lower = name.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        return "image/png";
    }

    private String avatarExt(String name, String contentType) {
        String lower = name.toLowerCase();
        for (String ext : new String[]{".png", ".jpg", ".jpeg", ".gif", ".webp"}) {
            if (lower.endsWith(ext)) return ext;
        }
        if (contentType != null && contentType.contains("jpeg")) return ".jpg";
        if (contentType != null && contentType.contains("gif")) return ".gif";
        if (contentType != null && contentType.contains("webp")) return ".webp";
        return ".png";
    }
}
