package com.laimengchao.sso.ai.module.ai.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.ai.module.ai.entity.AiKnowledgeChunk;
import com.laimengchao.sso.ai.security.DataScopeService;
import com.laimengchao.sso.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

/**
 * 知识切片权限硬过滤：召回前按 PUBLIC / 归属组织 / 指定组织判定，空范围 fail-closed。
 * 所有检索与切片浏览统一走此处，不依赖模型自觉。
 */
@Component
@RequiredArgsConstructor
public class AclSupport {

    private final DataScopeService dataScopeService;

    /** 当前登录人的组织范围根（空范围返回空集）。超管同样按可见范围过滤，防止越权引用。 */
    public Set<String> currentRoots() {
        String scope = dataScopeService.currentScopeCode();
        if (scope == null || scope.isBlank()) {
            return Set.of();
        }
        Set<String> roots = new HashSet<>();
        for (String raw : scope.split(",")) {
            String s = raw == null ? "" : raw.trim();
            if (!s.isEmpty()) {
                roots.add(s);
            }
        }
        return roots;
    }

    public boolean isSuperAdmin() {
        return SecurityUtils.currentUser().map(u -> u.isSuperAdmin()).orElse(false);
    }

    /** 单条切片是否可见（检索前硬过滤），口径与 wiki 的 PUBLIC / ORG / SPECIFIED 一致。 */
    public boolean visible(AiKnowledgeChunk chunk, Set<String> roots) {
        if (chunk == null) {
            return false;
        }
        String visibility = chunk.getVisibility() == null ? "" : chunk.getVisibility().trim().toUpperCase(java.util.Locale.ROOT);
        if ("PUBLIC".equals(visibility)) {
            return true;
        }
        if (roots.isEmpty()) {
            return false;
        }
        String specified = chunk.getSpecifiedOrgs() == null ? "" : chunk.getSpecifiedOrgs();
        // SPECIFIED 只认指定组织交集，不能凭归属 org_code 越权放行
        if ("SPECIFIED".equals(visibility)) {
            return matchesSpecified(specified, roots);
        }
        String org = chunk.getAclOrgCode() == null ? "" : chunk.getAclOrgCode();
        for (String root : roots) {
            if (org.startsWith(root)) {
                return true;
            }
        }
        // ORG（及旧数据兼容口径）同时允许指定组织交集，供制度文件等使用
        return matchesSpecified(specified, roots);
    }

    private boolean matchesSpecified(String specified, Set<String> roots) {
        if (specified == null || specified.isEmpty()) {
            return false;
        }
        for (String s : specified.split("[,，]")) {
            String item = s.trim();
            if (item.isEmpty()) {
                continue;
            }
            for (String root : roots) {
                if (item.equals(root) || item.startsWith(root)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 把 ACL 硬过滤拼进切片列表查询。 */
    public void applyChunkAcl(LambdaQueryWrapper<AiKnowledgeChunk> wrapper, Set<String> roots) {
        if (roots.isEmpty()) {
            wrapper.eq(AiKnowledgeChunk::getVisibility, "PUBLIC");
            return;
        }
        wrapper.and(w -> {
            w.eq(AiKnowledgeChunk::getVisibility, "PUBLIC");
            for (String root : roots) {
                w.or().likeRight(AiKnowledgeChunk::getAclOrgCode, root);
                w.or().like(AiKnowledgeChunk::getSpecifiedOrgs, root);
            }
        });
    }
}
