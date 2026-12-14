package com.laimengchao.sso.ehr.module.payroll.service;

import com.laimengchao.sso.ehr.module.employee.entity.Employee;

import java.util.Map;

/** 市场薪资基准：按城市 + 岗位 + 工龄推荐五项薪资组成。 */
public interface SalaryMarketService {

    /** 按员工档案生成定薪参考预览，未命中基准时 matched=false 并给出提示（入职建档自动预填用） */
    Map<String, Object> preview(Employee emp);
}
