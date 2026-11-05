package com.cryptopay.payment.application;

import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentId;

public interface GetPaymentUseCase {

    /** @throws PaymentNotFoundException if there is no such payment for this merchant */
    Payment getPayment(PaymentId id, MerchantId merchantId);
}
