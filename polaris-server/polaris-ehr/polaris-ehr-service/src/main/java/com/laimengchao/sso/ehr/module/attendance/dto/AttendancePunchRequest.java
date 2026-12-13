package com.laimengchao.sso.ehr.module.attendance.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 补卡请求：HR 手工补录（可指定员工）或员工自助补卡（服务端强制本人）。 */
@Data
public class AttendancePunchRequest {

    private Long employeeId;
    private LocalDateTime punchTime;
    /** IN / OUT，可空（自动判定） */
    private String punchType;
    private String remark;
}
