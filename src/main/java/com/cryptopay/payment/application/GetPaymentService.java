package com.cryptopay.payment.application;

import com.cryptopay.merchant.domain.MerchantId;
import com.cryptopay.payment.domain.Payment;
import com.cryptopay.payment.domain.PaymentId;
import com.cryptopay.payment.port.PaymentRepository;
import org.springframework.stereotype.Service;

@Service
public class GetPaymentService implements GetPaymentUseCase {

    private final PaymentRepository payments;

    public GetPaymentService(PaymentRepository payments) {
        this.payments = payments;
    }

    @Override
    public Payment getPayment(PaymentId id, MerchantId merchantId) {
        return payments.findById(id, merchantId).orElseThrow(() -> new PaymentNotFoundException(id));
    }
}
