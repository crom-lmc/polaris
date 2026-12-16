package com.laimengchao.sso.ehr.module.attendance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceLocation;
import org.apache.ibatis.annotations.Mapper;

/** 打卡地点配置。 */
@Mapper
public interface AttendanceLocationMapper extends BaseMapper<AttendanceLocation> {
}
