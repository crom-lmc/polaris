package com.laimengchao.sso.ehr.module.attendance.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.ehr.module.attendance.dto.AttendanceCorrectionApproveRequest;
import com.laimengchao.sso.ehr.module.attendance.dto.AttendanceCorrectionRequest;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendanceCorrectionVO;
import com.laimengchao.sso.ehr.module.employee.dto.ApprovalCallbackRequest;

public interface AttendanceCorrectionService {

    AttendanceCorrectionVO apply(AttendanceCorrectionRequest req);

    R.Page<AttendanceCorrectionVO> page(Integer status, String month, int page, int size);

    AttendanceCorrectionVO approve(Long id, AttendanceCorrectionApproveRequest req);

    AttendanceCorrectionVO reject(Long id, AttendanceCorrectionApproveRequest req);

    void cancel(Long id);

    /** 审批中心终审回调：通过则插打卡并重算，驳回/撤回仅置状态。 */
    void handleApprovalResult(ApprovalCallbackRequest req);
}
