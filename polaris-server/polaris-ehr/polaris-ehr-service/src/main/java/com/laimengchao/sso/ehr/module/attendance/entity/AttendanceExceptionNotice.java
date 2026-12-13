package com.laimengchao.sso.ehr.module.attendance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 考勤异常站内消息发送台账。
 * <p>
 * 唯一键 (receiver_id, work_date, biz_type) 保证同一员工同一工作日只发一条消息，
 * 调度重复执行或手动补跑不会产生重复消息。
 */
@Data
@TableName("ehr_attendance_exception_notice")
public class AttendanceExceptionNotice {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long employeeId;

    /** 接收人账号 ID */
    private Long receiverId;

    private LocalDate workDate;

    private String bizType;

    private String bizId;

    private LocalDateTime createdAt;
}
