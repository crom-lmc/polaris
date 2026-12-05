package com.laimengchao.sso.cms.module.content.service.impl;

import com.laimengchao.sso.cms.module.content.service.CategoryService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.BizException;
import org.springframework.util.StringUtils;
import com.laimengchao.sso.cms.common.CmsErrorCode;
import com.laimengchao.sso.cms.security.DataScopeService;
import com.laimengchao.sso.cms.module.content.dto.CategorySaveRequest;
import com.laimengchao.sso.cms.module.content.dto.TagVO;
import com.laimengchao.sso.cms.module.content.entity.Category;
import com.laimengchao.sso.cms.module.content.mapper.ArticleMapper;
import com.laimengchao.sso.cms.module.content.mapper.CategoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** 分类：软删除 + 占用保护 */
@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final CategoryMapper categoryMapper;
    private final ArticleMapper articleMapper;
    private final DataScopeService dataScopeService;

    public List<TagVO> listAll() {
        LambdaQueryWrapper<Category> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, Category::getOrgCode);
        w.orderByAsc(Category::getSort);
        w.orderByAsc(Category::getId);
        return categoryMapper.selectList(w).stream()
                .map(c -> {
                    TagVO vo = TagVO.of(c.getId(), c.getName(), 0);
                    vo.setSort(c.getSort());
                    vo.setArticleCount(articleMapper.countByCategory(c.getId(), dataScopeService.currentScopeRoots()));
                    return vo;
                }).toList();
    }

    @Override
    public R.Page<TagVO> page(String keyword, int page, int size) {
        LambdaQueryWrapper<Category> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, Category::getOrgCode);
        if (StringUtils.hasText(keyword)) {
            w.like(Category::getName, keyword.trim());
        }
        w.orderByAsc(Category::getSort);
        w.orderByAsc(Category::getId);
        IPage<Category> p = categoryMapper.selectPage(Page.of(page, size), w);
        var roots = dataScopeService.currentScopeRoots();
        return R.Page.of(p.getRecords().stream().map(c -> {
            TagVO vo = TagVO.of(c.getId(), c.getName(), 0);
            vo.setSort(c.getSort());
            vo.setArticleCount(articleMapper.countByCategory(c.getId(), roots));
            return vo;
        }).toList(), p.getTotal());
    }

    public void save(CategorySaveRequest req) {
        String name = req.getName().trim();
        Category dup = categoryMapper.selectOne(new LambdaQueryWrapper<Category>()
                .eq(Category::getName, name));
        if (dup != null && !dup.getId().equals(req.getId())) {
            throw new BizException(CmsErrorCode.DATA_ALREADY_EXISTS, "分类名已存在");
        }
        Category c;
        if (req.getId() == null) {
            c = new Category();
            c.setOrgCode(dataScopeService.currentScopeCode());
        } else {
            c = categoryMapper.selectById(req.getId());
            if (c == null) {
                throw new BizException(CmsErrorCode.DATA_NOT_FOUND, "分类不存在");
            }
            dataScopeService.assertCanAccessOrg(c.getOrgCode());
        }
        c.setName(name);
        c.setSort(req.getSort() == null ? 0 : req.getSort());
        if (req.getId() == null) {
            categoryMapper.insert(c);
        } else {
            categoryMapper.updateById(c);
        }
    }

    public void delete(Long id) {
        Category c = categoryMapper.selectById(id);
        if (c == null) {
            throw new BizException(CmsErrorCode.DATA_NOT_FOUND, "分类不存在");
        }
        dataScopeService.assertCanAccessOrg(c.getOrgCode());
        if (articleMapper.countByCategory(id, dataScopeService.currentScopeRoots()) > 0) {
            throw new BizException(CmsErrorCode.CATEGORY_IN_USE);
        }
        categoryMapper.deleteById(id);
    }
}
