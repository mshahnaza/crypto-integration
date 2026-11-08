package com.cryptopay.service;

import com.cryptopay.db.entity.Payment;
import com.cryptopay.dto.payment.filter.PaymentFilter;
import com.cryptopay.dto.payment.request.ChargeRequest;
import com.cryptopay.dto.payment.response.ChargeResult;
import com.cryptopay.dto.payment.response.PagePaymentResponse;
import com.cryptopay.dto.payment.response.PaymentResponse;
import com.cryptopay.security.AuthenticatedMerchant;

/** Charging clients and reading payments. */
public interface PaymentService {

    /**
     * The main scenario: check client and wallet, get client data, check balance, withdraw, answer.
     * The same Idempotency-Key never charges twice.
     */
    ChargeResult charge(AuthenticatedMerchant merchant, String idempotencyKey, ChargeRequest request);

    /** A payment with its full status history. */
    PaymentResponse get(Long id, Long merchantId);

    /** For internal use: the entity, only if it belongs to the merchant. */
    Payment findById(Long id, Long merchantId);

    PagePaymentResponse findAllWithFilter(Long merchantId, PaymentFilter filter);
}
