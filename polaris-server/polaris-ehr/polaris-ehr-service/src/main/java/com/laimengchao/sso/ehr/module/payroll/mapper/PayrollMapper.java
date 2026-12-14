package com.laimengchao.sso.ehr.module.payroll.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.ehr.module.payroll.entity.Payroll;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PayrollMapper extends BaseMapper<Payroll> {

    /** 已有薪资核算单的月份（薪资异动月份选择器需禁用这些月份） */
    @Select("SELECT DISTINCT period FROM ehr_payroll WHERE deleted = 0 AND period IS NOT NULL AND period <> '' ORDER BY period DESC")
    List<String> selectUsedPeriods();
}
