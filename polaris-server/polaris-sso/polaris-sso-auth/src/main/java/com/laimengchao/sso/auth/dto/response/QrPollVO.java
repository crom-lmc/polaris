package com.laimengchao.sso.auth.dto.response;

import com.laimengchao.sso.auth.dto.TokenResponse;
import lombok.Data;

/** PC 轮询二维码状态的结果；仅 CONFIRMED 时带 tokens。 */
@Data
public class QrPollVO {

    /** WAITING / SCANNED / CONFIRMED / CANCELLED / EXPIRED */
    private String status;

    /** 已扫描时展示的账号名（脱敏），仅用于 PC 提示 */
    private String accountLabel;

    /** 扫码确认成功后下发的 PC 令牌对，仅 CONFIRMED 时有值 */
    private TokenResponse tokens;
}
