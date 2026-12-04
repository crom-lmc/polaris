package com.laimengchao.sso.wiki.module.wiki.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiArticle;

import java.util.ArrayList;
import java.util.List;

/**
 * wiki 可见范围 SQL 口径：公开知识对所有有页面权限的人可见，授权知识与指定可见知识按 org_code 前缀过滤。
 * 统计、热门、最近等只读查询统一把过滤下推到 SQL，避免全表载入后再逐行判断。
 */
public final class WikiVisibilityScope {

    private static final String VIS_PUBLIC = "PUBLIC";
    private static final String VIS_ORG = "ORG";
    private static final String VIS_SPECIFIED = "SPECIFIED";
    private static final String NO_ACCESS = "__NO_ACCESS__";

    private WikiVisibilityScope() {}

    /** 逗号分隔的数据范围根组织；空范围保持空列表，由调用方写 fail-closed 条件。 */
    public static List<String> roots(String scopeCode) {
        if (scopeCode == null || scopeCode.isBlank()) {
            return new ArrayList<>();
        }
        List<String> roots = new ArrayList<>();
        for (String raw : scopeCode.split(",")) {
            String root = raw == null ? "" : raw.trim();
            if (!root.isEmpty()) {
                roots.add(root);
            }
        }
        return roots;
    }

    /** 公开 OR 授权（org_code 前缀）OR 指定可见（specified_orgs 交集），用于统计与热门/最近。 */
    public static void applyVisible(LambdaQueryWrapper<WikiArticle> w, List<String> roots) {
        if (roots == null || roots.isEmpty()) {
            w.eq(WikiArticle::getVisibility, VIS_PUBLIC);
            return;
        }
        w.and(q -> {
            q.eq(WikiArticle::getVisibility, VIS_PUBLIC);
            q.or(o -> o.eq(WikiArticle::getVisibility, VIS_ORG)
                    .and(s -> appendOrgRoots(s, roots)));
            q.or(o -> o.eq(WikiArticle::getVisibility, VIS_SPECIFIED)
                    .and(s -> appendSpecifiedRoots(s, roots)));
        });
    }

    /** 聚合查询用普通 QueryWrapper 版本：授权知识 tab 角标同口径，ORG / SPECIFIED，不含 PUBLIC；空范围 fail-closed。 */
    public static void applyScoped(QueryWrapper<WikiArticle> w, List<String> roots) {
        w.and(q -> {
            q.eq("visibility", VIS_ORG);
            appendOrgRoots(q, roots);
            q.or(o -> o.eq("visibility", VIS_SPECIFIED)
                    .and(s -> appendSpecifiedRoots(s, roots)));
        });
    }

    /** 聚合查询用普通 QueryWrapper 版本，便于 select("org_code, COUNT(*) AS cnt") 后 selectMaps。 */
    public static void applyVisible(QueryWrapper<WikiArticle> w, List<String> roots) {
        if (roots == null || roots.isEmpty()) {
            w.eq("visibility", VIS_PUBLIC);
            return;
        }
        w.and(q -> {
            q.eq("visibility", VIS_PUBLIC);
            q.or(o -> o.eq("visibility", VIS_ORG).and(s -> appendOrgRoots(s, roots)));
            q.or(o -> o.eq("visibility", VIS_SPECIFIED).and(s -> appendSpecifiedRoots(s, roots)));
        });
    }

    /** 授权知识 tab：ORG / SPECIFIED，不含 PUBLIC；空范围写 __NO_ACCESS__。 */
    public static void applyScoped(LambdaQueryWrapper<WikiArticle> w, List<String> roots) {
        w.and(q -> {
            q.eq(WikiArticle::getVisibility, VIS_ORG);
            appendOrgRoots(q, roots);
            q.or(o -> o.eq(WikiArticle::getVisibility, VIS_SPECIFIED)
                    .and(s -> appendSpecifiedRoots(s, roots)));
        });
    }

    /** org_code 命中任一范围根；空范围 fail-closed。 */
    public static void appendOrgRoots(LambdaQueryWrapper<WikiArticle> w, List<String> roots) {
        if (roots == null || roots.isEmpty()) {
            w.eq(WikiArticle::getOrgCode, NO_ACCESS);
            return;
        }
        w.and(s -> {
            for (int i = 0; i < roots.size(); i++) {
                if (i == 0) {
                    s.likeRight(WikiArticle::getOrgCode, roots.get(i));
                } else {
                    s.or().likeRight(WikiArticle::getOrgCode, roots.get(i));
                }
            }
        });
    }

    /** specified_orgs 与范围根有交集；空范围 fail-closed。 */
    public static void appendSpecifiedRoots(LambdaQueryWrapper<WikiArticle> w, List<String> roots) {
        if (roots == null || roots.isEmpty()) {
            w.eq(WikiArticle::getOrgCode, NO_ACCESS);
            return;
        }
        w.and(s -> {
            for (int i = 0; i < roots.size(); i++) {
                String pattern = "%," + roots.get(i) + "%";
                if (i == 0) {
                    s.apply("CONCAT(',', specified_orgs, ',') LIKE {0}", pattern);
                } else {
                    s.or().apply("CONCAT(',', specified_orgs, ',') LIKE {0}", pattern);
                }
            }
        });
    }

    private static void appendOrgRoots(QueryWrapper<WikiArticle> w, List<String> roots) {
        if (roots == null || roots.isEmpty()) {
            w.eq("org_code", NO_ACCESS);
            return;
        }
        w.and(s -> {
            for (int i = 0; i < roots.size(); i++) {
                if (i == 0) {
                    s.likeRight("org_code", roots.get(i));
                } else {
                    s.or().likeRight("org_code", roots.get(i));
                }
            }
        });
    }

    private static void appendSpecifiedRoots(QueryWrapper<WikiArticle> w, List<String> roots) {
        if (roots == null || roots.isEmpty()) {
            w.eq("org_code", NO_ACCESS);
            return;
        }
        w.and(s -> {
            for (int i = 0; i < roots.size(); i++) {
                String pattern = "%," + roots.get(i) + "%";
                if (i == 0) {
                    s.apply("CONCAT(',', specified_orgs, ',') LIKE {0}", pattern);
                } else {
                    s.or().apply("CONCAT(',', specified_orgs, ',') LIKE {0}", pattern);
                }
            }
        });
    }
}
