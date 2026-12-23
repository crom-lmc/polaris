package com.laimengchao.sso.cms.module.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.cms.common.CmsErrorCode;
import com.laimengchao.sso.cms.module.demo.dto.DemoBookingRequest;
import com.laimengchao.sso.cms.module.demo.entity.DemoBooking;
import com.laimengchao.sso.cms.module.demo.mapper.DemoBookingMapper;
import com.laimengchao.sso.cms.module.demo.service.DemoBookingService;
import com.laimengchao.sso.cms.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Set;

/** 推广平台演示预约 */
@Service
@RequiredArgsConstructor
public class DemoBookingServiceImpl implements DemoBookingService {

    private static final Set<String> ALLOWED_TOPICS = Set.of("all", "hr", "finance", "mobile", "openapi", "custom");
    private static final Set<Integer> ALLOWED_STATUS = Set.of(0, 1, 2);

    private final DemoBookingMapper demoBookingMapper;
    private final DataScopeService dataScopeService;

    @Override
    public DemoBooking submit(DemoBookingRequest request) {
        if (request == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "预约信息不能为空");
        }
        String company = trim(request.getCompany());
        String contact = trim(request.getContact());
        if (!StringUtils.hasText(company) || !StringUtils.hasText(contact)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请填写单位名称与联系方式");
        }
        String topic = trim(request.getTopic());
        if (!StringUtils.hasText(topic)) {
            topic = "all";
        }
        if (!ALLOWED_TOPICS.contains(topic)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "关注场景不合法");
        }
        String note = trim(request.getNote());

        DemoBooking row = new DemoBooking();
        row.setCompany(company);
        row.setContact(contact);
        row.setTopic(topic);
        row.setNote(note);
        row.setSource("landing");
        row.setStatus(0);
        demoBookingMapper.insert(row);
        return row;
    }

    @Override
    public R.Page<DemoBooking> page(String keyword, Integer status, int page, int size) {
        LambdaQueryWrapper<DemoBooking> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, DemoBooking::getOrgCode);
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            w.and(q -> q.like(DemoBooking::getCompany, kw)
                    .or().like(DemoBooking::getContact, kw)
                    .or().like(DemoBooking::getNote, kw));
        }
        if (status != null) {
            w.eq(DemoBooking::getStatus, status);
        }
        w.orderByDesc(DemoBooking::getCreatedAt);
        w.orderByDesc(DemoBooking::getId);
        IPage<DemoBooking> p = demoBookingMapper.selectPage(Page.of(page, size), w);
        return R.Page.of(p.getRecords(), p.getTotal());
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        if (id == null || status == null || !ALLOWED_STATUS.contains(status)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态不合法");
        }
        DemoBooking existing = demoBookingMapper.selectById(id);
        if (existing == null) {
            throw new BizException(CmsErrorCode.DATA_NOT_FOUND, "预约记录不存在");
        }
        dataScopeService.assertCanAccessOrg(existing.getOrgCode());
        DemoBooking patch = new DemoBooking();
        patch.setId(id);
        patch.setStatus(status);
        demoBookingMapper.updateById(patch);
    }

    private String trim(String s) {
        return StringUtils.hasText(s) ? s.trim() : "";
    }
}
