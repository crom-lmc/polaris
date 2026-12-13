package com.laimengchao.sso.finance.module.finance.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.finance.module.finance.dto.FinanceRequests;
import com.laimengchao.sso.finance.module.finance.vo.FinanceVOs;

public interface PaymentService {

    R.Page<FinanceVOs.PaymentVO> page(String contractNo, String status, String keyword, int page, int size);

    FinanceVOs.PaymentVO detail(Long id);

    /** 手工/跨服创建：合同付款申请生成付款单 */
    FinanceVOs.PaymentVO create(FinanceRequests.PaymentSaveRequest req);

    /** 发薪付款：按 sourceDocNo（薪资单号）幂等创建付款单 */
    FinanceVOs.PaymentVO createPayroll(FinanceRequests.PaymentSaveRequest req);

    /** 按来源单据号查付款单（发薪幂等/回显；无数据返回 null） */
    FinanceVOs.PaymentVO bySourceDocNo(String sourceDocNo);

    /** 按合同号查付款单（发薪应付登记按薪资单号幂等；无数据返回 null） */
    FinanceVOs.PaymentVO byContractNo(String contractNo);

    void pay(Long id);

    /** 支付并记录过账凭证号 */
    void pay(Long id, String voucherNo);

    void cancel(Long id);
}
