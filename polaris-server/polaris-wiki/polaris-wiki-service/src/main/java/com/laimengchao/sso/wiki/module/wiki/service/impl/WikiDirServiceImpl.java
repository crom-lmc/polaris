package com.laimengchao.sso.wiki.module.wiki.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.utils.AccountContext;
import com.laimengchao.sso.wiki.common.WikiErrorCode;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiArticle;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiDir;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiArticleMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiDirMapper;
import com.laimengchao.sso.wiki.module.wiki.service.WikiDirService;
import com.laimengchao.sso.wiki.module.wiki.support.WikiAuditSupport;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;
import com.laimengchao.sso.wiki.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 公开目录树：与组织无关；仅创建人可维护。 */
@Service
@RequiredArgsConstructor
public class WikiDirServiceImpl implements WikiDirService {

    private final WikiDirMapper dirMapper;
    private final WikiArticleMapper articleMapper;
    private final DataScopeService dataScopeService;
    private final WikiAuditSupport auditSupport;

    @Override
    public List<WikiVOs.DirVO> tree() {
        List<WikiDir> rows = dirMapper.selectList(new LambdaQueryWrapper<WikiDir>()
                .orderByAsc(WikiDir::getParentId).orderByAsc(WikiDir::getName));
        String me = currentAccountIdStr();
        List<WikiVOs.DirVO> out = new ArrayList<>();
        for (WikiDir row : rows) {
            WikiVOs.DirVO vo = new WikiVOs.DirVO();
            vo.setId(String.valueOf(row.getId()));
            vo.setParentId(row.getParentId() == null ? null : String.valueOf(row.getParentId()));
            vo.setName(row.getName());
            vo.setCreatorName(row.getCreatorName());
            vo.setMine(me.equals(row.getCreatorId()));
            out.add(vo);
        }
        return out;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WikiVOs.DirVO create(WikiRequests.DirSaveRequest req) {
        if (req == null || req.getName() == null || req.getName().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "目录名称不能为空");
        }
        if (req.getParentId() != null && dirMapper.selectById(req.getParentId()) == null) {
            throw new BizException(WikiErrorCode.DIR_NOT_FOUND);
        }
        WikiDir dir = new WikiDir();
        dir.setParentId(req.getParentId());
        dir.setName(req.getName().trim());
        String me = currentAccountIdStr();
        dir.setCreatorId(me);
        dir.setCreatorName(AccountContext.getUsername() == null ? "" : AccountContext.getUsername());
        dir.setOrgCode(scopeRoot());
        dirMapper.insert(dir);
        auditSupport.report("DIR_CREATE", "WIKI_DIR", String.valueOf(dir.getId()), dir.getName());
        WikiVOs.DirVO vo = new WikiVOs.DirVO();
        vo.setId(String.valueOf(dir.getId()));
        vo.setParentId(dir.getParentId() == null ? null : String.valueOf(dir.getParentId()));
        vo.setName(dir.getName());
        vo.setCreatorName(dir.getCreatorName());
        vo.setMine(true);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rename(Long id, WikiRequests.DirSaveRequest req) {
        WikiDir dir = require(id);
        assertOwner(dir);
        if (req == null || req.getName() == null || req.getName().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "目录名称不能为空");
        }
        dir.setName(req.getName().trim());
        dirMapper.updateById(dir);
        auditSupport.report("DIR_RENAME", "WIKI_DIR", String.valueOf(id), dir.getName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        WikiDir dir = require(id);
        assertOwner(dir);
        List<Long> ids = descendantIds(id);
        // 删除自建目录时连同子孙目录一起移除，目录下文章保留，只解除目录挂接。
        articleMapper.update(null, new LambdaUpdateWrapper<WikiArticle>()
                .in(WikiArticle::getDirId, ids).set(WikiArticle::getDirId, null));
        dirMapper.delete(new LambdaQueryWrapper<WikiDir>().in(WikiDir::getId, ids));
        auditSupport.report("DIR_DELETE", "WIKI_DIR", String.valueOf(id), dir.getName());
    }

    @Override
    public List<Long> descendantIds(Long rootId) {
        List<Long> out = new ArrayList<>();
        if (rootId == null) {
            return out;
        }
        List<WikiDir> all = dirMapper.selectList(new LambdaQueryWrapper<WikiDir>());
        Map<Long, List<Long>> children = new HashMap<>();
        for (WikiDir d : all) {
            if (d.getParentId() == null) {
                continue;
            }
            children.computeIfAbsent(d.getParentId(), k -> new ArrayList<>()).add(d.getId());
        }
        collect(rootId, children, out);
        return out;
    }

    private void collect(Long id, Map<Long, List<Long>> children, List<Long> out) {
        out.add(id);
        List<Long> kids = children.get(id);
        if (kids == null) {
            return;
        }
        for (Long kid : kids) {
            collect(kid, children, out);
        }
    }

    private WikiDir require(Long id) {
        WikiDir dir = id == null ? null : dirMapper.selectById(id);
        if (dir == null) {
            throw new BizException(WikiErrorCode.DIR_NOT_FOUND);
        }
        return dir;
    }

    private void assertOwner(WikiDir dir) {
        if (!currentAccountIdStr().equals(dir.getCreatorId())) {
            throw new BizException(WikiErrorCode.DIR_NOT_OWNER);
        }
    }

    private String currentAccountIdStr() {
        Long id = AccountContext.getAccountId();
        return id == null ? "" : String.valueOf(id);
    }

    private String scopeRoot() {
        String scope = dataScopeService.currentScopeCode();
        if (scope == null || scope.isBlank()) {
            return "";
        }
        return scope.split(",")[0].trim();
    }
}
