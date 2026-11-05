package com.cryptopay.payment.application;

import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentId;
import java.util.List;

public interface GetPaymentUseCase {

    /** @throws PaymentNotFoundException if there is no such payment for this merchant */
    Payment getPayment(PaymentId id, MerchantId merchantId);

    /** Latest payments of the merchant, newest first; {@code limit} is kept between 1 and 100. */
    List<Payment> recentPayments(MerchantId merchantId, int limit);
}
