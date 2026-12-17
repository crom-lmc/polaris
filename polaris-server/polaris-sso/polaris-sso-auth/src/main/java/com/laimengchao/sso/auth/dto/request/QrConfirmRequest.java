package com.laimengchao.sso.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** App 扫码后的确认/取消请求。 */
@Data
public class QrConfirmRequest {

    @NotBlank(message = "二维码凭据不能为空")
    private String token;

    /** CONFIRM / CANCEL */
    @NotBlank(message = "操作不能为空")
    private String action;

    /** App 上报的当前账号，用于二次核对，防止拿别人的扫码结果确认 */
    private Long accountId;
}
