package com.cryptopay.dto.payment.response;

import com.cryptopay.dto.common.BasePageResponse;
import lombok.NoArgsConstructor;

/** One page of payments (without history; open a payment to see it). */
@NoArgsConstructor
public class PagePaymentResponse extends BasePageResponse<PaymentResponse> {}
