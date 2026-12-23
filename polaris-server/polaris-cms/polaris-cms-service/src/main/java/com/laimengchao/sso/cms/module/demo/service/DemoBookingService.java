package com.laimengchao.sso.cms.module.demo.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.cms.module.demo.dto.DemoBookingRequest;
import com.laimengchao.sso.cms.module.demo.entity.DemoBooking;

/** 推广平台演示预约 */
public interface DemoBookingService {

    /** 公开提交：落库为待联系（status=0） */
    DemoBooking submit(DemoBookingRequest request);

    /** 管理端分页查询 */
    R.Page<DemoBooking> page(String keyword, Integer status, int page, int size);

    /** 管理端更新跟进状态：0待联系 1已联系 2已关闭 */
    void updateStatus(Long id, Integer status);
}
