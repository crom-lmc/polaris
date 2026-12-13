package com.laimengchao.sso.ehr.module.attendance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceExceptionNotice;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

@Mapper
public interface AttendanceExceptionNoticeMapper extends BaseMapper<AttendanceExceptionNotice> {

    /**
     * 幂等登记：同一接收人同一考勤日的异常消息只发一次。
     *
     * @return 1 表示本次新登记（可发送），0 表示已发过
     */
    @Insert("INSERT IGNORE INTO ehr_attendance_exception_notice "
            + "(id, employee_id, receiver_id, work_date, biz_type, biz_id, created_at) "
            + "VALUES (#{id}, #{employeeId}, #{receiverId}, #{workDate}, #{bizType}, #{bizId}, NOW())")
    int insertIgnore(@Param("id") Long id, @Param("employeeId") Long employeeId,
                     @Param("receiverId") Long receiverId, @Param("workDate") LocalDate workDate,
                     @Param("bizType") String bizType, @Param("bizId") String bizId);
}
